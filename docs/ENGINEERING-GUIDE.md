# DevIntel 2.0 — Engineering guide

This guide is for a Java developer who wants to understand the source, run the system, and explain its trade-offs in an interview. Start with the [README](../README.md) for installation.

## Package layout (current)

The knowledge service now has controller, dto, service/impl, dao, repository, exception, kafka and config packages. JpaKnowledgeDao implements KnowledgeDao and delegates to Spring Data JPA repositories. The entity package maps all four PostgreSQL tables. Native SQL remains in the repositories for vector search, outbox locking and idempotent inserts. Kafka producer and consumer are separate classes. REST JSON and topic names are unchanged.

## 1. What problem are we solving?

An engineer receives an alert: checkout is slow. Before fixing it, they need to understand the Java API, find its database operations, inspect logs and latency, and consult a trusted runbook. DevIntel connects these investigations. It does not automatically repair production.

There are three independent evidence paths: static Java analysis, submitted incident observations, and runbook retrieval. The public demo also records real requests handled by its own gateway. Synthetic replay data is never evidence about a real external service.

## 2. Trace the backend like a developer

A controller handles the HTTP contract. A DTO carries typed input/output. A service interface describes the operation; its implementation validates requests and coordinates business logic. A DAO abstracts persistence. Its JPA implementation delegates to Spring Data repositories, which own JPQL and native SQL. Central exception advice turns expected failures into HTTP errors.

Example: upload a runbook.

```text
POST /api/knowledge/documents
  KnowledgeController.upload(Upload)
    KnowledgeService.submit(...)
      KnowledgeServiceImpl.submit(...)
        JpaKnowledgeDao.insertDocument(...)
        JpaKnowledgeDao.enqueue(...)
  HTTP 202 + Receipt(id, PENDING)
```

The two inserts share one PostgreSQL transaction. The HTTP request does not wait for embeddings. The scheduled Kafka publisher and consumer complete that work later.

Example: view live gateway statistics.

```text
RequestMetricsFilter -> TelemetryService.record -> TelemetryDao.append
GET /api/ai/telemetry/live?minutes=15
  TelemetryController.live
    TelemetryServiceImpl.window
      JdbcTelemetryDao.since -> gateway_samples
    HealthWindowDto (counts, latency, routes, buckets)
```

The source uses Java records for several DTOs. Some incident/chat endpoints still use nested records or maps, and several gateway classes have not been reorganized into feature packages. Do not claim that all endpoints follow an identical pattern.

## 3. Source map

| Concern | Read this code |
| --- | --- |
| Knowledge HTTP API | [KnowledgeController](../knowledge-service/src/main/java/io/devintel/knowledgeservice/controller/KnowledgeController.java) |
| Typed request and response records | [request/response DTOs](../knowledge-service/src/main/java/io/devintel/knowledgeservice/dto) |
| Business interface and transactions | [KnowledgeService](../knowledge-service/src/main/java/io/devintel/knowledgeservice/service/KnowledgeService.java), [KnowledgeServiceImpl](../knowledge-service/src/main/java/io/devintel/knowledgeservice/service/impl/KnowledgeServiceImpl.java) |
| SQL and persistence | [KnowledgeDao](../knowledge-service/src/main/java/io/devintel/knowledgeservice/dao/KnowledgeDao.java), [JpaKnowledgeDao](../knowledge-service/src/main/java/io/devintel/knowledgeservice/dao/JpaKnowledgeDao.java) |
| Producer, consumer, retry | [Kafka producer and consumer](../knowledge-service/src/main/java/io/devintel/knowledgeservice/kafka) |
| HTTP error handling | [GlobalExceptionHandler](../knowledge-service/src/main/java/io/devintel/knowledgeservice/exception/GlobalExceptionHandler.java), [ApiExceptionHandler](../ai-gateway/src/main/java/io/devintel/aigateway/exception/ApiExceptionHandler.java) |
| Live monitoring | [Telemetry package](../ai-gateway/src/main/java/io/devintel/aigateway/telemetry) |
| Incident rules and impact | [IncidentAnalyzer](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/IncidentAnalyzer.java), [Correlation](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/Correlation.java) |
| Incident history and reports | [CaseServiceImpl](../ai-gateway/src/main/java/io/devintel/aigateway/service/impl/CaseServiceImpl.java), [CaseStore](../ai-gateway/src/main/java/io/devintel/aigateway/repository/CaseStore.java) |
| Java code understanding | [CodeGraph](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/CodeGraph.java), [JavaEvidence](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/JavaEvidence.java), [CodeAssistant](../ai-gateway/src/main/java/io/devintel/aigateway/controller/CodeAssistantController.java) |
| RAG orchestration | [RunbookService](../ai-gateway/src/main/java/io/devintel/aigateway/service/RunbookService.java), [MCP server module](../mcp-server) |
| Tests | [Gateway tests](../ai-gateway/src/test), [Knowledge tests](../knowledge-service/src/test), [CI](../.github/workflows/ci.yml) |

## Spring Data JPA persistence

The knowledge service uses Hibernate and four Spring Data repositories: DocumentRepository, OutboxRepository, ChunkRepository and DeadLetterRepository. Entity mappings are in the entity package. JpaKnowledgeDao implements the original DAO interface so controller, service and Kafka contracts stay stable. Standard saves use JpaRepository; JPQL handles metadata and document status; native queries preserve pgvector cosine search, outbox SKIP LOCKED and duplicate-safe inserts. schema.sql remains the database authority; Hibernate does not create or update tables. The H2 gateway telemetry module retains JdbcTemplate.

## 4. Database design

Read the actual [PostgreSQL schema](../knowledge-service/src/main/resources/schema.sql) and [H2 schema](../ai-gateway/src/main/resources/schema.sql).

```mermaid
erDiagram
    DOCUMENTS ||--o| INGESTION_OUTBOX : queues
    DOCUMENTS ||--o{ CHUNKS : contains
    DOCUMENTS {
        uuid id PK
        text title
        text body
        text status
        timestamptz created_at
    }
    INGESTION_OUTBOX {
        uuid document_id PK, FK
        timestamptz published_at
    }
    CHUNKS {
        uuid document_id PK, FK
        integer ordinal PK
        text body
        vector embedding
    }
    INGESTION_DEAD_LETTERS {
        text topic PK
        integer partition_id PK
        bigint offset_id PK
        text payload
        text failure
        timestamptz failed_at
    }
    GATEWAY_SAMPLES {
        int slot PK
        bigint observed_ms
        varchar operation
        int status_code
        bigint elapsed_us
    }
```

The dead-letter table is independent; gateway_samples lives in a separate H2 database. Redis stores recent evaluated cases and idempotency keys, not relational tables. There is no durable PostgreSQL incident history in this implementation.

## 5. Kafka, transaction boundaries and failure handling

Topic: devintel.documents.requested.v1. Three partitions, replication factor one for local development. Consumer group: knowledge-ingestion-v1. Key and payload are the document UUID. Producer waits for acknowledgement; consumer acknowledges per record.

1. Commit the document and pending outbox entry together.
2. Poll pending rows every two seconds with FOR UPDATE SKIP LOCKED (up to ten).
3. Publish each UUID, wait for broker acknowledgement, mark the row published.
4. If publishing fails, roll back the publisher transaction. An already acknowledged event can be delivered again.
5. The consumer reads a PENDING snapshot and embeds overlapping chunks outside the transaction. IndexCommitter then locks the row, rechecks state and content, inserts vectors and marks READY in one transaction.
6. Retry retryable failures twice with a three-second delay. After recovery is invoked, persist the failed Kafka record and mark a valid pending document FAILED in a database transaction.

Delivery is at-least-once in this design; exactly-once is not promised. The primary key (document_id, ordinal) prevents duplicate chunks. Concurrent deliveries may repeat embedding work. Only the first successful commit can publish the index.

### Inspect real Kafka events

Run from the repository directory while the full Compose stack is running:

```bash
docker compose -f compose.yaml -f compose.models.yaml exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
docker compose -f compose.yaml -f compose.models.yaml exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic devintel.documents.requested.v1 --from-beginning --property print.key=true
docker compose -f compose.yaml -f compose.models.yaml exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group knowledge-ingestion-v1
```

Upload a runbook in the dashboard and observe the UUID in the consumer. Press Ctrl+C to stop the console consumer.

## 6. RAG and MCP

RAG retrieves external knowledge before the language model drafts an answer. MCP is the protocol that exposes knowledge tools; it is not itself a vector database or LLM.

At indexing time the service creates 900-character chunks with 150-character overlap and generates 768-dimensional nomic embeddings. PostgreSQL pgvector uses cosine similarity and an HNSW index.

At question time the AI gateway explicitly locates and invokes the MCP search_documents tool. MCP calls the knowledge REST search endpoint. The knowledge service embeds the query and retrieves nearest READY chunks. The gateway supplies those chunks and the question to the Ollama chat model through Spring AI. Empty retrieval returns an error instead of generating an unsupported draft. The citation check detects missing or unknown identifiers; it cannot prove that each assertion follows from the evidence.

Use MCP Inspector at http://localhost:8082/mcp with Streamable HTTP. List tools and call search_documents after indexing a runbook.

## 7. REST failure handling and design quality

Validation belongs at the request/business boundary; SQL belongs in the DAO. Input errors use 400, storage unavailability uses 503, conflicting idempotency keys use 409, and missing retrieval evidence uses 422. Some gateway dependency failures use 502. Exception advice uses Spring ProblemDetail and avoids returning raw SQL exceptions.

Constructor injection and service/DAO interfaces demonstrate separation of concerns and dependency inversion. Interfaces alone do not prove all SOLID principles. Unit tests added for request validation and write ordering are not a substitute for an actual transactional integration test. See the previous CI run and rerun Maven verification before trusting this revision.

## 8. Verification and engineering limits

Use the [demo walkthrough](../DEMO.md) to reproduce the UI scenario. Use Maven verify, dashboard tests, disposable Redis and the full-stack smoke script for backend and integration behavior. The latest documentation/code edits have not been locally built by the author of this revision.

Next work: add a continuous telemetry collector and real instrumented demo services; migrate durable incident history to PostgreSQL; strengthen per-user authorization; add persistent retry/replay controls; improve Java symbol resolution; test exception responses and transaction rollback at integration level.

## 9. Existing technical reference

The following preserves the detailed architecture, operational limits and setup notes from the prior feature-branch README. Where wording differs, the newer README and sections above describe the current changes.

# DevIntel 2.0

[Open the incident dashboard](https://devintel-ops-pranit.onrender.com) · [Interview walkthrough](DEMO.md) · [CI](https://github.com/pranitrathod/devintel-mcp/actions)

DevIntel investigates an incident from two angles. The incident workspace connects time-ordered observations to candidate causes and potential callers. The Java explorer traces a controller to the types it depends on, then walks the same graph backwards to estimate which APIs a code change could affect.

| Capability | Public Render deployment | Local Docker stack |
|---|---|---|
| Incident timeline, topology and latency | Three labeled synthetic windows | Replay plus submitted telemetry |
| Missing-service experiment | Recomputed for each replay | Same replays |
| Java explorer | Build-time DevIntel source | Snapshot plus on-demand public GitHub imports |
| Report | Deterministic evidence export | Evidence export plus optional model draft |
| Redis history, Kafka indexing, PGVector, MCP and Ollama | Disabled | Separate processes |
| Access | Public aggregates and stateless log analysis | Trusted localhost viewer plus bearer-authorized analyst operations |

Free hosting can sleep. The public service runs one unprivileged container. The dashboard shows actual gateway measurements and a separate synthetic replay. Visitors can analyze sanitized events. Public repository imports, persistent incident submissions and model requests are disabled. The older MCP service is independent of this deployment.

## Live request path

[Live traffic](https://devintel-ops-pranit.onrender.com/#live) is the default screen. [Analyze logs](https://devintel-ops-pranit.onrender.com/#investigate) accepts up to 100 sanitized events in a JSON body of at most 32 KiB on the public service. Never submit confidential data. The application processes the message in memory and does not store it in the telemetry database.

1. RequestMetricsFilter times completed requests to a fixed list of gateway routes. It saves only a route label, timestamp, HTTP status and duration. Health polling and static files are excluded. A failed telemetry insert increments a dropped-samples counter.
2. TelemetryController accepts GET /api/ai/telemetry/live?minutes=15. TelemetryServiceImpl validates the time window, groups calls by operation and derives nearest-rank p95, HTTP 4xx and 5xx counts and twelve time buckets. HealthWindowDto defines the response. ApiExceptionHandler produces structured errors.
3. JdbcTelemetryDao uses a bounded 5,000-slot H2 table per process. This free-tier choice loses data on restart. High traffic can truncate the requested window. Database writes add request overhead. The dashboard includes its own code and case fetches. These figures describe this instance only. A successful HTTP response does not prove all downstream dependencies are healthy.
4. CaseController delegates to CaseServiceImpl. Report generation and chat share RunbookService. KnowledgeServiceImpl owns PostgreSQL transaction boundaries and depends on KnowledgeDao. JpaKnowledgeDao delegates to Spring Data JPA repositories; native SQL lives in the repositories. Typed request, receipt, document and hit records are in request/response DTOs. PostgreSQL indexing is independent of the H2 request monitor.

## Architecture

```mermaid
flowchart TD
  A[Angular] --> G[Spring Boot gateway]
  G --> C[JavaParser and type graph]
  C --> R[GitHub archive]
  G --> E[Window detector]
  E --> S[(Redis)]
  G --> M[MCP server]
  M --> K[Knowledge service]
  A --> K
  K --> P[(PostgreSQL and pgvector)]
  K --> Q[Kafka]
  Q --> W[Document worker]
  W --> P
  W --> O[Ollama]
  K --> O
  G --> O
```

### Data and failure boundaries

- **Detection.** Submit one correlated window of 1–100 sanitized events spanning at most 30 minutes. A p95 sample at or above 1,000 ms or signature hits from two distinct signal types on one service within five minutes trigger an alert. A deployment alone cannot trigger one. Mixed signals can have unrelated causes. Submit a separate batch per trace group or incident. This service does not continuously collect logs or join spans across batches.
- **Ranking.** Rank by distinct evidence kinds, count, earliest matching event, then name. Evidence IDs retain input position even after sorting by time. A signature can match benign text. Verify the numbers before acting. The chart plots supplied p95 samples in sample order. Use one latency series per window.
- **Impact.** Follow caller → target links in reverse from triggering services until no more callers are reachable. Cycles terminate because each service is added once. Three exposed services produce SEV 1, fewer produce SEV 2. This is a demo policy. Historical retrieval ranks strictly earlier windows by shared cause labels. Synthetic and submitted histories stay separate. The topology comes from declared links. It is independent of the Java type graph.
- **Replay.** At startup, remove all signals from one observed service at a time, keep edges fixed, then rerun detection and ranking. These comparisons expose monitoring blind spots. They do not establish causality.
- **Idempotency.** One Redis Lua script writes the evaluated case and updates a 30-key recent list atomically. Same UUID and evaluated content replay safely for 24 hours. Conflicting reuse returns 409. The list can evict a case before its key expires. Redis is single-node and ephemeral history is unsuitable for compliance. A deployment that changes evaluation can change the compared payload.
- **Source ingestion.** A token-authorized analyst supplies owner/repository. The gateway fetches the default HEAD archive from a fixed GitHub host without following redirects. It parses in memory and never runs build scripts. Limits include 5 MB compressed, 16 MB expanded, 4,000 entries, 1 MB per entry, 150 Java files and 150 KB per source. The response lives in browser memory. The built-in snapshot uses Maven resources. JavaParser extracts top-level declarations, Spring mapping literals, method names, scoped calls, and unique local type references. Duplicate names, dynamic routes, indirect dispatch, reflection and dependency injection can hide edges. Calls are candidates in source order. Change impact is transitive by type and can overestimate affected endpoints.
- **Indexing.** Document and outbox inserts commit together. A scheduled publisher locks pending rows, sends document IDs and records broker acknowledgement. A crash after publish can redeliver. The worker locks the document and skips non-pending IDs. It indexes overlapping chunks using 768-dimensional nomic embeddings and HNSW cosine search. The worker stages embeddings before taking the write lock. After two retries of retryable failures, a database transaction records the Kafka topic, partition, offset, payload and exception class in ingestion_dead_letters and marks a valid pending document FAILED. Review the failure before resubmitting the document. No automatic recovery actions run.
- **Generation.** The gateway discovers search_documents over MCP Streamable HTTP, explicitly retrieves chunks and sends them with the request to Spring AI's Ollama chat model. The RCA prompt includes a bounded event excerpt, potential impact and earlier matching IDs. The UI shows the retrieved material alongside the draft. Empty retrieval blocks generation. The server flags missing or unknown bracketed document and chunk IDs. Matching identifiers cannot establish factual support, completeness or event accuracy. Review every generated recommendation against the original runbook. The rules view remains independent of model generation.
- **Operations.** Spring Boot Actuator exposes health. Micrometer records incident.ingest.requests by severity. To send OpenTelemetry traces, set TRACING_ENABLED=true and OTLP_ENDPOINT to a reachable OTLP HTTP traces endpoint before starting Compose. No collector or tracing backend is provisioned.

## Run locally

Use Docker Compose v2. The model override runs Ollama on an internal network. Run these commands from a Bash shell. Keep the generated token in this shell and paste it into the local dashboard's analyst field when needed.

```sh
export DEVINTEL_TOKEN="$(openssl rand -hex 32)"
export COMPOSE_FILE=compose.yaml:compose.models.yaml
docker compose up -d ollama
docker compose exec ollama ollama pull nomic-embed-text
docker compose exec ollama ollama pull qwen2.5:3b
docker compose up -d --build
```

Open [localhost:4200](http://localhost:4200). Under Knowledge, upload [the example runbook](examples/hikari-runbook.txt), wait for READY, then open INC-1042 → View report → Generate AI RCA. For an existing host Ollama installation omit the model override and ensure the containers can reach the host. For MCP Inspector use Streamable HTTP at http://localhost:8082/mcp and list tools.

**Trust boundary.** Use only sanitized data on a trusted machine. Compose binds published ports to loopback. Viewer access permits browsing, ad hoc analysis, local chat and the existing knowledge workspace. The analyst bearer capability gates case submission, GitHub import and RCA generation. Tokens shorter than 24 characters disable analyst writes. This is a small shared-role implementation. There is no per-user identity, tenant isolation or single sign-on. The internal MCP and knowledge endpoints trust the local network. Do not expose Compose publicly. Replace local database defaults, add identity-aware authorization across services, request limits, auditing, retention and redaction before production use.

### Exercise the APIs

```sh
base=http://localhost:8083/api/ai
key=$(python3 -c 'import uuid;print(uuid.uuid4())')
curl -fsS "$base/cases" -H "Authorization: Bearer $DEVINTEL_TOKEN" \
  -H "Idempotency-Key: $key" -H 'Content-Type: application/json' --data @examples/events.json
curl -fsS "$base/code?repo=pranitrathod/devintel-mcp" -X POST -H "Authorization: Bearer $DEVINTEL_TOKEN"
```

Reload the dashboard to see submitted cases. The sample file uses fabricated inputs. Submitted data is labeled by ingestion channel. The original stateless POST /api/ai/incidents/investigate endpoint is available in the full profile.

### Reproduce the checks

- Java 21 and Maven 3.9 — run `mvn verify`. Set TEST_REDIS_PORT to a disposable local Redis port to include the concurrent retry integration test.
- Node 22 — run `cd dashboard && npm ci && npm test && npm run build`.
- Full integration — run `bash scripts/stack-check.sh` in a fresh Compose project. It pulls real Ollama models, defaults to a smaller Qwen model for CI, ingests a runbook, polls indexing, checks vector retrieval, exercises MCP chat and requests an RCA. Model output varies. Run `docker compose -f compose.yaml -f compose.models.yaml down` when finished.
- Public profile — run `docker build -f Dockerfile.demo -t devintel-demo .` then `docker run --rm -p 127.0.0.1:8080:8080 devintel-demo`. Install Python Playwright and Chromium and run `python scripts/browser-check.py`. Set DEVINTEL_URL for a remote deployment.

## Ask DevIntel and service health

[Ask DevIntel](https://devintel-ops-pranit.onrender.com/#ask) accepts a class, method or HTTP verb and path. Try “Which tables does POST /api/knowledge/documents write to?” and compare it with GET on the same path. KnowledgeController calls KnowledgeServiceImpl.submit through KnowledgeService. The transaction invokes JpaKnowledgeDao.insertDocument and enqueue to write documents and ingestion_outbox. The Kafka worker indexes chunks later, outside that synchronous path.

- The public client ranks method facts from JavaParser and follows unique local type and method names through injected fields. It shows clickable declarations, a data-access summary and source line references. Raw query strings stay out of the response. Ask about the deployed snapshot, or import a public repository through Code explorer on the analyst stack.
- The extractor recognizes literal JDBC statements, simple Spring Data queries and explicit entity mappings. It identifies procedure calls, without inspecting database-side procedure bodies. SQL token matching can miss nested or dynamically constructed statements. Inherited repository methods show a JPA candidate. Ambiguous names, overloaded methods and indirect calls require manual verification. Links target the branch or imported HEAD, which may move after indexing.
- The analyst-only Explain with AI action uses the local Ollama embedding model to rerank up to 12 graph matches by cosine similarity and supplies up to six to the chat model. This is a transient search over code metadata. The separate runbook index still uses pgvector. Generated explanations need review against source.
- [Service health](https://devintel-ops-pranit.onrender.com/#health) compares synthetic IST samples from 10 PM on December 11 through 9:14 AM on December 12. Use the service cards and timeline to compare traffic, errors, latency and pool pressure. Thresholds are evaluated in the browser. The gateway status link checks the deployed Spring health endpoint when the view opens. It does not measure any of the fictional services.


## Ask for rows

POST /api/ai/tables/ask accepts a JSON question and returns the source, UTC read time, selected rows and a hasMore flag. The gateway uses fixed queries and reads one extra row to detect truncation. The default is ten rows and the maximum is 25. See [live analytics](LIVE-ANALYTICS.md) for supported time windows, counts, joins and reporting views. Arbitrary SQL is unsupported. The language model never receives preview results.

- Public gateway_samples shows recent gateway timings, route labels and status codes from the in-memory H2 database. It resets on restart.
- In Compose, set DEVINTEL_TOKEN to a random secret of at least 24 characters and enter it in the dashboard header. Both services check it. TablePreviewDao exposes document metadata, chunk lengths, outbox delivery times and dead-letter coordinates. Only connect trusted services on the private Compose network.
- An unknown table returns 404. A protected preview without access returns 403. An empty table returns an empty list. The gateway never connects to databases named in imported source code.
- Up to two GitHub imports can run per gateway instance. Further requests receive 429. The dashboard polls the document list only while Knowledge is visible.

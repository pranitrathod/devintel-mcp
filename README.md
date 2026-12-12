# DevIntel 2.0

## Latest developer documentation

For the newest Windows setup, source-code walkthrough, REST APIs, PostgreSQL tables, Kafka inspection and MCP instructions, see the [updated DevIntel 2.0 README on the feature branch](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/README.md) and [engineering guide](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/docs/ENGINEERING-GUIDE.md). The latest validation and Kafka changes are on the feature branch; use that branch to follow the current guide.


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
4. CaseController delegates to CaseServiceImpl. Report generation and chat share RunbookService. KnowledgeServiceImpl owns PostgreSQL transaction boundaries and depends on KnowledgeDao. JdbcKnowledgeDao holds the SQL. Typed request, receipt, document and hit records are in KnowledgeDto. PostgreSQL indexing is independent of the H2 request monitor.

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
- **Indexing.** Document and outbox inserts commit together. A scheduled publisher locks pending rows, sends document IDs and records broker acknowledgement. A crash after publish can redeliver. The worker locks the document and skips non-pending IDs. It indexes overlapping chunks using 768-dimensional nomic embeddings and HNSW cosine search. Model calls hold a row lock. Scale by staging embeddings before a short commit. After two retries of retryable failures, a database transaction records the Kafka topic, partition, offset, payload and exception class in ingestion_dead_letters and marks a valid pending document FAILED. Review the failure before resubmitting the document. No automatic recovery actions run.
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

[Ask DevIntel](https://devintel-ops-pranit.onrender.com/#ask) accepts a class, method or HTTP verb and path. Try “Which tables does POST /api/knowledge/documents write to?” and compare it with GET on the same path. KnowledgeController calls KnowledgeServiceImpl.submit through KnowledgeService. The transaction invokes JdbcKnowledgeDao.insertDocument and enqueue to write documents and ingestion_outbox. The Kafka worker indexes chunks later, outside that synchronous path.

- The public client ranks method facts from JavaParser and follows unique local type and method names through injected fields. It shows clickable declarations, a data-access summary and source line references. Raw query strings stay out of the response. Ask about the deployed snapshot, or import a public repository through Code explorer on the analyst stack.
- The extractor recognizes literal JDBC statements, simple Spring Data queries and explicit entity mappings. It identifies procedure calls, without inspecting database-side procedure bodies. SQL token matching can miss nested or dynamically constructed statements. Inherited repository methods show a JPA candidate. Ambiguous names, overloaded methods and indirect calls require manual verification. Links target the branch or imported HEAD, which may move after indexing.
- The analyst-only Explain with AI action uses the local Ollama embedding model to rerank up to 12 graph matches by cosine similarity and supplies up to six to the chat model. This is a transient search over code metadata. The separate runbook index still uses pgvector. Generated explanations need review against source.
- [Service health](https://devintel-ops-pranit.onrender.com/#health) compares synthetic IST samples from 10 PM on December 11 through 9:14 AM on December 12. Use the service cards and timeline to compare traffic, errors, latency and pool pressure. Thresholds are evaluated in the browser. The gateway status link checks the deployed Spring health endpoint when the view opens. It does not measure any of the fictional services.

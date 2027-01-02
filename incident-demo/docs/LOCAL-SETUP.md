# DevIntel 2.0
For the three-service incident exercise, use [Traffic lab setup](TRAFFIC-LAB.md).
After startup, see [live questions and optional PostgreSQL reporting views](LIVE-ANALYTICS.md).

**Engineering and incident intelligence for Java applications**

DevIntel helps engineers understand unfamiliar Java code, trace REST APIs to database operations, investigate incidents and retrieve relevant runbooks before generating an AI-assisted root cause analysis (RCA).

[Public demo](https://devintel-ops-pranit.onrender.com) · [Engineering guide](ENGINEERING-GUIDE.md) · [Interview walkthrough](../DEMO.md) · [CI](https://github.com/pranitrathod/devintel-mcp/actions)

## 1. What can I do with DevIntel?

Imagine an order service worked last night but is failing this morning. An engineer needs to find the relevant API and database operations, inspect evidence, identify potentially affected services and decide what to investigate next.

- **Ask DevIntel:** trace a Java method or HTTP route to candidate method calls, SQL operations and source references.
- **Code explorer:** inspect dependencies and potential change impact using JavaParser.
- **Incident workspace:** analyze submitted events, examine ranked hypotheses, compare earlier incidents and investigate affected callers.
- **Live traffic:** view measured HTTP request counts, p95 latency and status codes for DevIntel's own gateway.
- **Knowledge and AI:** upload a runbook, index it through Kafka, retrieve evidence via MCP and use Spring AI to draft an answer or RCA.

DevIntel is an engineering prototype, not an autonomous production monitoring or remediation system.

## 2. Which version should I run?

| Feature | Public Render demo | Full local Docker stack |
| --- | --- | --- |
| Angular dashboard and source analysis | Yes, built-in snapshot | Yes, plus authorized public GitHub imports |
| Incident scenarios | Labeled synthetic replay | Replay and submitted telemetry |
| Live DevIntel gateway request statistics | Yes | Yes |
| Stateless analysis of sanitized logs | Yes | Yes |
| Redis history and idempotent case submissions | No | Yes |
| Kafka, PostgreSQL and pgvector | No | Yes |
| MCP tools, Spring AI and Ollama | No | Yes |
| AI-generated RCA and runbook indexing | No | Yes |
| Continuous external service monitoring | No | No |

**For the complete backend experience, run locally.** The public deployment uses a smaller read-only replay profile with stateless analysis and real gateway metrics. Free hosting can sleep. The fictional orders/checkout/catalog metrics are not live production measurements.

## 3. Architecture

```mermaid
flowchart TD
    UI[Angular dashboard] --> G[AI gateway :8083]
    UI --> K[Knowledge service :8081]
    G --> J[JavaParser and type graph]
    J --> GH[Public GitHub source archive]
    G --> I[Incident correlation]
    I --> R[(Redis)]
    G --> H[(H2 gateway samples)]
    G -->|MCP Streamable HTTP| M[MCP server :8082]
    M -->|REST search| K
    K -->|Document and outbox transaction| P[(PostgreSQL + pgvector)]
    K -->|Publish UUID| Q[Kafka]
    Q --> W[Knowledge indexing worker]
    W -->|Chunks and vectors| P
    W -->|Embeddings| O[Ollama]
    K -->|Query embeddings| O
    G -->|Chat generation| O
```

Three Java 21/Spring Boot services:

| Module | Responsibility |
| --- | --- |
| ai-gateway | REST orchestration, Java analysis, incident detection, Redis case storage, gateway metrics and AI answers |
| knowledge-service | Document lifecycle, SQL persistence, outbox publishing, Kafka consumption, embeddings and vector retrieval |
| mcp-server | Exposes knowledge retrieval tools over MCP Streamable HTTP |
| dashboard | Angular user interface |

The indexing worker runs inside the knowledge service; it is not a fourth Java microservice.

## 4. Start locally on Windows

Prerequisites: Git, Docker Desktop running Linux containers, sufficient disk space and memory, and internet access to download images and models. A 16 GB machine can be tight with all containers and an IDE running. The default model container is not configured for GPU passthrough.

Clone the feature branch to get the latest developer documentation and code changes (the earlier DevIntel 2.0 revision was reviewed in PR #2):

```powershell
git clone -b feature/incident-intelligence https://github.com/pranitrathod/devintel-mcp.git
cd devintel-mcp
```

If you already cloned the repository, fetch the branch and switch to it without overwriting uncommitted changes.

In PowerShell, create a local analyst token. Keep it private and use the same terminal for subsequent commands.

```powershell
$env:DEVINTEL_TOKEN = [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")
docker compose -f compose.yaml -f compose.models.yaml up -d ollama
docker compose -f compose.yaml -f compose.models.yaml exec ollama ollama pull nomic-embed-text
docker compose -f compose.yaml -f compose.models.yaml exec ollama ollama pull qwen2.5:3b
docker compose -f compose.yaml -f compose.models.yaml up -d --build
docker compose -f compose.yaml -f compose.models.yaml ps
```

On Git Bash or Linux/macOS, use the same Docker commands but generate the token with:

```bash
export DEVINTEL_TOKEN="$(openssl rand -hex 32)"
```

If using a host Ollama installation instead of the container, follow the [engineering guide](ENGINEERING-GUIDE.md); do not start both unintentionally.

| Component | Address |
| --- | --- |
| Dashboard | http://localhost:4200 |
| Knowledge API | http://localhost:8081 |
| MCP server | http://localhost:8082/mcp |
| AI gateway | http://localhost:8083 |
| Gateway health | http://localhost:8083/actuator/health |

Paste the token into the local dashboard analyst field for protected actions. In PowerShell, use the following to view it locally if needed; do not share it.

```powershell
$env:DEVINTEL_TOKEN
```

## 5. Your first end-to-end demo

1. Open the dashboard and navigate to Knowledge.
2. Upload the sample [HikariCP runbook](../examples/hikari-runbook.txt).
3. Observe its status change from PENDING to READY as Kafka indexing completes.
4. Ask a question about HikariCP timeouts in the knowledge chat.
5. Open INC-1042, choose View report and generate an AI RCA with the analyst token.
6. Compare the generated recommendations against the retrieved runbook chunks.
7. Open Ask DevIntel and compare GET and POST on /api/knowledge/documents. Follow the source references to the DAO.

If indexing fails or the model is unavailable, examine service logs before retrying. An AI draft is not a verified root cause.

## 6. Backend code: where should I start?

Read the layers in this order:

```text
REST Controller
    -> Request DTO
    -> Service interface
    -> ServiceImpl (validation, business logic, transactions)
    -> DAO interface
    -> JPA DAO implementation
    -> Database
    -> Response DTO
```

This is the design used by the knowledge and telemetry modules, not a claim that every gateway endpoint already follows the same package structure.

| Layer | Actual source |
| --- | --- |
| REST API | [KnowledgeController](../knowledge-service/src/main/java/io/devintel/knowledgeservice/controller/KnowledgeController.java) |
| DTO | [request/response DTOs](../knowledge-service/src/main/java/io/devintel/knowledgeservice/dto) |
| Service | [KnowledgeService](../knowledge-service/src/main/java/io/devintel/knowledgeservice/service/KnowledgeService.java) |
| Service implementation | [KnowledgeServiceImpl](../knowledge-service/src/main/java/io/devintel/knowledgeservice/service/impl/KnowledgeServiceImpl.java) |
| DAO | [KnowledgeDao](../knowledge-service/src/main/java/io/devintel/knowledgeservice/dao/KnowledgeDao.java) |
| SQL implementation | [JpaKnowledgeDao](../knowledge-service/src/main/java/io/devintel/knowledgeservice/dao/JpaKnowledgeDao.java) |
| Exception handling | [GlobalExceptionHandler](../knowledge-service/src/main/java/io/devintel/knowledgeservice/exception/GlobalExceptionHandler.java), [ApiExceptionHandler](../ai-gateway/src/main/java/io/devintel/aigateway/ApiExceptionHandler.java) |
| Kafka | [Kafka producer and consumer](../knowledge-service/src/main/java/io/devintel/knowledgeservice/kafka) |
| MCP and RAG | [MCP module](../mcp-server), [RunbookService](../ai-gateway/src/main/java/io/devintel/aigateway/RunbookService.java) |
| Live monitoring | [Telemetry package](../ai-gateway/src/main/java/io/devintel/aigateway/telemetry) |

## 7. REST APIs

| Method and route | Service | Purpose |
| --- | --- | --- |
| POST /api/knowledge/documents | Knowledge | Upload document; returns HTTP 202 and a PENDING receipt |
| GET /api/knowledge/documents | Knowledge | List document metadata |
| POST /api/knowledge/search | Knowledge | Vector similarity search |
| GET /api/ai/telemetry/live?minutes=15 | Gateway | Measured gateway traffic |
| POST /api/ai/incidents/investigate | Gateway | Stateless log investigation |
| GET /api/ai/cases | Gateway | Case feed |
| POST /api/ai/cases | Gateway | Submit a case (analyst token and UUID Idempotency-Key) |
| POST /api/ai/cases/{id}/rca | Gateway | Generate RCA (analyst token, local profile) |
| GET /api/ai/code | Gateway | Built-in Java graph |
| POST /api/ai/code?repo=owner/repository | Gateway | Authorized public repository import |
| POST /api/ai/chat | Gateway | MCP-backed knowledge chat, local profile |

Try real requests from PowerShell:

```powershell
Invoke-RestMethod -Uri http://localhost:8081/api/knowledge/documents -Method Post -ContentType "application/json" -Body (@{title="Pool runbook"; text="Check HikariCP active connections, query duration and pending threads."} | ConvertTo-Json)
Invoke-RestMethod -Uri http://localhost:8081/api/knowledge/documents
Invoke-RestMethod -Uri "http://localhost:8083/api/ai/telemetry/live?minutes=15"
```

Expected error handling includes 400 for invalid input, 409 for idempotency conflicts, 422 for missing retrieval evidence, and 503 for unavailable dependencies where mapped. Spring ProblemDetail is used by centralized advice. Not every unexpected failure has a custom domain exception yet.

## 8. Database tables and how to see them

| Table | Storage | Purpose |
| --- | --- | --- |
| documents | PostgreSQL | Runbook content, status and timestamps |
| ingestion_outbox | PostgreSQL | Pending/published Kafka document events |
| chunks | PostgreSQL/pgvector | Text chunks and 768-dimensional embeddings |
| ingestion_dead_letters | PostgreSQL | Failed Kafka records by topic, partition and offset |
| gateway_samples | H2 | Bounded per-instance HTTP request measurements |

Actual DDL: [PostgreSQL schema](../knowledge-service/src/main/resources/schema.sql) and [H2 schema](../ai-gateway/src/main/resources/schema.sql).

```powershell
docker compose -f compose.yaml -f compose.models.yaml exec postgres psql -U devintel -d devintel
```

Inside psql:

```sql
\dt
SELECT id, title, status FROM documents;
SELECT document_id, published_at FROM ingestion_outbox;
SELECT document_id, ordinal, vector_dims(embedding) FROM chunks;
SELECT topic, partition_id, offset_id, failure FROM ingestion_dead_letters;
\q
```

Redis is separate from these tables. Inspect it locally with:

```powershell
docker compose -f compose.yaml -f compose.models.yaml exec redis redis-cli INFO keyspace
```

## 9. See actual Kafka messages

Document upload inserts both the document and outbox row in the same database transaction. A scheduled publisher sends the document UUID to Kafka; the worker consumes it, generates embeddings and updates document status.

```powershell
docker compose -f compose.yaml -f compose.models.yaml exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
docker compose -f compose.yaml -f compose.models.yaml exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic devintel.documents.requested.v1 --from-beginning --property print.key=true
```

Upload a document in another terminal or the dashboard to see its event. Stop the console consumer with Ctrl+C.

Topic: devintel.documents.requested.v1; group: knowledge-ingestion-v1. Delivery is at-least-once, not exactly-once. Document row locking, status checks and unique chunk keys protect repeat processing. Retryable failures get two retries before database dead-letter recovery. The producer transaction now rolls back on checked publication failures; broker-acknowledged messages can still be redelivered.

## 10. MCP and Spring AI

MCP is how the gateway discovers and calls knowledge tools. RAG is the process of retrieving relevant evidence before generating an answer.

```text
Question -> AI gateway -> MCP search_documents
         -> Knowledge REST API -> query embedding -> pgvector
         -> retrieved runbook chunks -> Spring AI / Ollama
         -> draft answer with evidence for review
```

With Node.js installed, launch the MCP Inspector:

```powershell
npx @modelcontextprotocol/inspector
```

Select Streamable HTTP, enter http://localhost:8082/mcp, connect, list tools and call search_documents with a query about the runbook you indexed. This exercises the real MCP server, not a mocked response.

## 11. Tests, logs and shutdown

Java 21 and Maven 3.9 are needed for host-side Maven tests; Docker builds can use container tooling.

```powershell
mvn verify
docker compose -f compose.yaml -f compose.models.yaml logs --tail=100 knowledge-service ai-gateway mcp-server
docker compose -f compose.yaml -f compose.models.yaml down
```

The last command preserves named volumes. Do not add -v unless you intentionally want to remove stored database and model data.

For frontend verification use Node 22, then run npm ci, npm test and npm run build inside dashboard. For full integration use scripts/stack-check.sh in Bash. The [engineering guide](ENGINEERING-GUIDE.md) includes operational detail and limitations.

A previous [CI run](https://github.com/pranitrathod/devintel-mcp/actions/runs/48952675312) is documented as passing backend, frontend and Docker model checks for an earlier revision. The new validation and Kafka changes require a fresh CI run. No new build or deployment is claimed here.

## 12. Current engineering boundaries

- No continuous external telemetry collector, automatic remediation or production SSO.
- Real live metrics describe the DevIntel gateway only; service replay data is synthetic.
- Java source analysis is heuristic, not a full compiler or runtime tracing engine.
- AI output and citation identifiers require human review; a matching ID is not proof of factual support.
- Redis case history and H2 measurements have bounded retention and are not durable incident audit storage.
- Local services use trusted-loopback access and a shared analyst token, not multi-tenant identity. Never expose this Compose configuration directly to the internet or submit confidential logs to the public demo.

The next engineering milestone is instrumented sample microservices with real telemetry ingestion, durable incident storage and stronger authentication.

Developed by Pranit Rathod.

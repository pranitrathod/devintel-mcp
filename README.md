# DevIntel MCP

Local-first engineering knowledge assistant. **Iteration 1 source implementation, not a verified production deployment.**

## Architecture

```mermaid
flowchart LR
  UI[Angular dashboard] --> G[AI gateway]
  EXT[External MCP client] --> M[MCP server]
  G -->|MCP Streamable HTTP| M
  UI -->|REST upload| K[Knowledge service]
  M -->|REST semantic search| K
  K -->|Transactional outbox| Q[Kafka]
  Q -->|Document ID| W[Ingestion worker inside knowledge service]
  W --> E[Ollama embedding model]
  W --> P[(Postgres + pgvector)]
  K --> P
  G --> L[Ollama chat model]
```

Three Java 21 / Spring Boot 3.5.15 applications, Spring AI 1.1.8. Only the knowledge service owns persistent data; the MCP and AI gateway are stateless business layers (MCP transport can maintain sessions). The gateway explicitly calls a discovered MCP search tool before LLM generation; this is deterministic retrieval, not autonomous agentic tool selection. Search results carry actual evidence and document identifiers; model citations are not yet independently verified.

## Run locally

Install Docker Desktop and Ollama. Make Ollama reachable from Docker (on some hosts set `OLLAMA_HOST=0.0.0.0:11434` before starting Ollama; restrict access using your firewall, never expose it publicly). Download models:

```sh
ollama pull nomic-embed-text
ollama pull qwen2.5:3b
docker compose up --build
```

Open http://localhost:4200. Paste `examples/hikari-runbook.txt` into the knowledge form, wait for READY, then ask about HikariCP timeouts. Alternatively run `python scripts/smoke.py` after services and models are ready. Each run creates a new demo document.

MCP Inspector: `npx @modelcontextprotocol/inspector` → Streamable HTTP → `http://localhost:8082/mcp` → connect → List Tools → `search_documents` with `{"query":"HikariCP connection timeouts"}`. There is also a read-only `list_documents` tool. The dashboard uses real MCP calls, not a simulated response.

## Engineering choices

- Document and outbox insert are one transaction. Poller sends IDs to Kafka, waits for broker acknowledgement, and marks the outbox row published. A crash between publish and commit can produce duplicates. This is at-least-once, not exactly-once.
- Consumer uses row locking and a transaction; deterministic chunk keys and READY check prevent duplicate vector rows. Retries are bounded and mark a failed document FAILED. A DLT, replay API and backlog alerts are future work. A long transaction holds a lock while the embedding model works; improve with staged batches before scaling.
- pgvector cosine similarity with HNSW; fixed 768-dimensional model. Model changes require re-embedding. Character splitting is a baseline; token-aware chunking and evaluation are next.
- No secret model API keys required for local Ollama. Database password is a local-only default. Compose binds exposed ports to loopback.
- **No authentication yet. Do not publish this build to the internet.** Production requires MCP authorization, service authentication, per-user permissions, rate limits, TLS, audit trail, document upload hardening, and prompt-injection/evidence validation. The prototype tools are read-only and do not execute commands.

## Build status

CI definitions and unit/smoke test source are included. Full dependency resolution, Spring startup, Angular compilation, and end-to-end behavior require external verification; no successful build or live deployment is claimed.

## Next iteration

Build with CI, fix integration failures, add authentication and tool tracing, evaluate retrieval, add PDF ingestion, lock npm dependencies, then deploy. Do not claim implemented or benchmarked features before verifying them.

References: [Spring AI 1.1 MCP server](https://docs.spring.io/spring-ai/reference/1.1/api/mcp/mcp-server-boot-starter-docs.html), [MCP client](https://docs.spring.io/spring-ai/reference/1.1/api/mcp/mcp-client-boot-starter-docs.html).

## Incident Intelligence (iteration 2)

The dashboard now accepts up to 100 manually supplied, sanitized telemetry events. Load the labeled synthetic incident to try a database pool pressure scenario. The gateway's `POST /api/ai/incidents/investigate` accepts `{"events":[{"time":"2026-12-12T09:03:00Z","kind":"LOG","service":"orders","message":"HikariPool connection is not available"}]}`.

The Java analyzer sorts the timeline, preserves evidence IDs, and ranks predefined hypotheses by distinct matching signal types then event count. This is deterministic signature matching, not ML, calibrated confidence, or causal inference. Observed services are not a verified dependency graph. The optional AI runbook button calls the existing MCP-backed chat API with a hypothesis label, not raw incident logs. Import the example runbook before using this feature. No automatic remediation occurs. Incident events are processed in memory and are not persisted by this feature. Use synthetic or sanitized inputs only.

JUnit tests cover ranking, evidence ordering, input validation and deployment-only cases. Live collectors, incident persistence, RBAC, alert deduplication, OpenTelemetry trace correlation, and verified code-to-incident linkage remain future work. Local development only until authentication and deployment readiness are established.

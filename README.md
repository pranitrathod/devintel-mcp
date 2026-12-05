# DevIntel MCP · v0.2

Private engineering intelligence workspace built with Java 21, Spring Boot, Spring AI, Angular, Kafka and PostgreSQL/pgvector. This release candidate is not yet certified for public production.

## Architecture

```mermaid
flowchart LR
  Browser --> Edge[Nginx authenticated edge]
  MCPClient[External MCP client] --> Edge
  Edge --> Gateway[AI gateway]
  Edge --> MCP[MCP server]
  Edge --> Knowledge[Knowledge service]
  Gateway -->|MCP Streamable HTTP| MCP
  Gateway --> Chat[Ollama chat]
  MCP -->|REST| Knowledge
  Knowledge -->|Outbox| Kafka
  Kafka -->|At least once| Knowledge
  Knowledge --> Embedding[Ollama embedding]
  Knowledge --> DB[(Postgres + pgvector)]
```

Knowledge service owns data and ingestion; MCP server exposes read-only tools; AI gateway orchestrates explicit retrieval then generation. The LLM is not an autonomous tool selector in this release. All three Java applications are independently deployable. Only the edge is published by Compose.

## Local launch

Requirements: Docker Desktop with Compose, Python 3 and Ollama. Pull the two models first:

```bash
ollama pull nomic-embed-text
ollama pull qwen2.5:3b
python scripts/setup.py
docker compose up --build
```

Ollama must be reachable from Docker at host.docker.internal:11434. On some systems configure its bind address and restrict access with the host firewall. Do not expose the Ollama API publicly. Open http://localhost:4200 and sign in as `devintel` with the password you selected. Load the example runbook, queue it, wait for READY, then investigate the default question. Retrieved document IDs, chunk numbers, similarity scores and observed request durations are displayed.

MCP Inspector: `npx @modelcontextprotocol/inspector`. Use Streamable HTTP at `http://localhost:4200/mcp` with an Authorization: Basic header for your configured credentials (not an OAuth token). List tools and call search_documents. Supported tools are search_documents and list_documents. Never share your credential in source or screenshots. Some clients require OAuth and will not support this simple private-demo authentication.

## Security boundary

Nginx Basic authentication using bcrypt password hashes, request size limits, per-IP rate limiting, internal-only Java service ports, bounded concurrent LLM requests, read-only MCP tools, input limits and evidence normalization. Use only localhost HTTP or an external TLS reverse proxy. This is a single trusted workspace, NOT multi-tenant RBAC or a complete MCP OAuth authorization implementation. Treat retrieved documents as untrusted; prompt instructions are not a complete prompt-injection defense. Do not upload proprietary data. Model citations still need independent validation.

## Reliability

Document creation and outbox insertion share a transaction. Kafka publishes at least once; row locks and chunk keys protect duplicate deliveries. Retries mark terminal failures. No claim of exactly-once delivery. HNSW indexes cosine distance; the 0.45 relevance threshold is a starting heuristic and needs a labeled evaluation dataset. A long embedding transaction and single-node Kafka remain deliberate demo tradeoffs. No production SLA is claimed.

## Verification

Iteration 1 Java and Angular builds passed GitHub Actions. Iteration 2 adds tests for embedding validation, duplicate ingestion and MCP evidence envelopes. A full smoke script checks indexing and genuine MCP retrieval. Build success alone does not establish runtime correctness. Before public rollout verify the complete stack, TLS, auth boundaries, backup and restore, model costs, timeouts, capacity and monitoring.

## Cloud deployment

The Docker Compose stack is suitable for a Linux VM with sufficient RAM for Kafka, Postgres and the model. Keep the backend private and place TLS termination in front of the edge. For separate managed services supply a reachable model endpoint and secured Kafka/Postgres credentials; the current Compose defaults are local-only. Do not deploy only the Angular UI and call the product live.

See [Spring AI MCP docs](https://docs.spring.io/spring-ai/reference/1.1/api/mcp/mcp-overview.html).

### Self-contained model deployment

If Ollama is not installed on the host, run `python scripts/setup.py`, then `docker compose -f compose.yaml -f compose.ollama.yaml up --build -d`. The internal Ollama container downloads models on initial startup; allow sufficient disk, RAM and CPU. `End-to-end MCP smoke` runs the same stack with a smaller chat model in CI. A green smoke run is required before considering the application verified. The workflow definition is not itself proof of a passing runtime test.

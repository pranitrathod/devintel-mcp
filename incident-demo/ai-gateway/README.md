# AI Gateway

Spring Boot REST entry point for Java code analysis, incident investigation and AI-assisted answers.

## Read the code in this order

| Package | Responsibility |
| --- | --- |
| controller | HTTP endpoints and request validation only |
| dto | Typed request/response records, including incident and code graph models |
| service / service.impl | Use-case interfaces and business orchestration |
| analysis | JavaParser static analysis, incident rules and correlation |
| client | Public GitHub archive download, MCP tool calls and evidence decoding |
| repository | Redis case storage and atomic idempotency |
| config | Local analyst access policy |
| exception | Central HTTP error contract |
| demo | Explicitly synthetic incident examples |
| telemetry | Independent H2 request metrics with controller/service/DAO |

## Follow one real request

- POST /api/ai/cases -> CaseController -> CaseServiceImpl -> Correlation -> IncidentAnalyzer -> CaseRepository / CaseStore (Redis).
- POST /api/ai/chat -> ChatController -> RunbookServiceImpl -> McpRunbookClient -> Spring AI / Ollama.
- POST /api/ai/code -> RepositoryController -> RepositoryServiceImpl -> GitHubArchiveClient -> CodeGraph / JavaEvidence.
- POST /api/ai/code/explain -> CodeAssistantController -> CodeExplanationServiceImpl -> embeddings and chat.
- GET /api/ai/telemetry/live -> TelemetryController -> TelemetryServiceImpl -> JdbcTelemetryDao -> gateway_samples.

The gateway stores recent cases in Redis, not JPA. PostgreSQL and JPA belong to knowledge-service. The existing API paths, request JSON and response JSON are preserved by design. Public demo metrics for external services remain synthetic; only gateway request metrics are measured. Local model calls require the full stack.

See [API error handling](../docs/API-ERRORS.md) and [local setup](../docs/LOCAL-SETUP.md).

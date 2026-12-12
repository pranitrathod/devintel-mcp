# API exception handling

The knowledge service and AI gateway validate request DTOs at the controller boundary with Jakarta Bean Validation. Services retain their own business validation so non-HTTP callers are also protected. Controllers do not repeat broad try/catch blocks.

Both controller advice classes return Spring ProblemDetail (application/problem+json), with an HTTP status, stable code, safe detail and requestId. The X-Request-Id response header matches the body ID. Validation failures include fieldErrors without rejected values. Gateway access-filter errors use the same fields.

Example: POST /api/knowledge/documents with an empty title.

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "One or more request fields are invalid.",
  "code": "VALIDATION_FAILED",
  "fieldErrors": {"title": "Title is required"},
  "requestId": "example-uuid"
}
```

| HTTP | Code examples |
| --- | --- |
| 400 | VALIDATION_FAILED, INVALID_REQUEST, MALFORMED_JSON |
| 403 | FORBIDDEN |
| 404 | NOT_FOUND, DOCUMENT_NOT_FOUND |
| 405 | METHOD_NOT_ALLOWED |
| 409 | DATA_CONFLICT, CONFLICT |
| 413 | PAYLOAD_TOO_LARGE |
| 415 | UNSUPPORTED_MEDIA_TYPE |
| 422 | INSUFFICIENT_EVIDENCE |
| 500 | INTERNAL_ERROR |
| 502 | UPSTREAM_FAILURE |
| 503 | STORAGE_UNAVAILABLE, EMBEDDING_UNAVAILABLE, DEPENDENCY_UNAVAILABLE |

The topK field is optional (default 5); values outside 1–10 now return 400 instead of being silently clamped. Dependency exceptions are translated at external model boundaries. Kafka processing remains asynchronous: a 202 upload receipt does not guarantee successful indexing. Consumer exceptions still propagate to Kafka retries and dead-letter recovery; failed indexing is visible through document status.

5xx logs contain the generated error request ID, status and exception class. Response bodies never expose stack traces, SQL messages or dependency URLs. Request IDs are generated for error responses; they are not distributed trace IDs. Full ingress body-size limits, rate limiting, production authentication and distributed error tracing remain separate work.

Tests: KnowledgeControllerErrorTest and ApiErrorContractTest exercise invalid inputs, malformed JSON, database/model failures, unexpected errors, conflicts and authorization. They use MockMvc and service mocks; the full Docker smoke test covers real integration separately.

# MCP Server

A read-only bridge between an AI client and the Knowledge Service. It does not own a database, generate answers or index documents.

```text
AI Gateway / MCP client
  -> KnowledgeTools (@Tool)
  -> KnowledgeClient (REST)
  -> KnowledgeController
  -> KnowledgeServiceImpl
  -> JPA / PostgreSQL
```

- `tool/KnowledgeTools`: exposes `search_documents` and `list_documents`.
- `client/KnowledgeClient`: calls the Knowledge Service with typed JSON.
- `dto/`: request and response contracts.
- `config/`: HTTP timeouts and MCP tool registration.
- `exception/`: safe dependency failure message.

Local MCP endpoint: `http://localhost:8082/mcp` (Streamable HTTP). See [local setup](../docs/LOCAL-SETUP.md).

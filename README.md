# DevIntel 2.0

**Understand Java applications. Investigate incidents. Find evidence with AI.**

DevIntel helps engineers trace REST APIs to Java methods and database tables, analyze failures and retrieve troubleshooting runbooks for AI-assisted root cause analysis.

[Live demo](https://devintel-ops-pranit.onrender.com) · [Local setup](docs/LOCAL-SETUP.md) · [Code walkthrough](docs/CODE-WALKTHROUGH.md) · [Engineering guide](docs/ENGINEERING-GUIDE.md)

## What it does

- **Code intelligence:** explore Java source, API flows, SQL tables and dependencies.
- **Incident intelligence:** analyze logs and metrics, compare cases and identify possible root causes.
- **Knowledge assistant:** upload runbooks, index them through Kafka and retrieve evidence via MCP before generating an AI answer.

## Architecture

```mermaid
flowchart LR
    UI[Angular] --> G[Spring Boot gateway]
    G --> J[JavaParser / incident rules]
    G --> R[(Redis)]
    G --> M[MCP server]
    UI --> K[Knowledge service]
    M --> K
    K --> P[(PostgreSQL / pgvector)]
    K --> Q[Kafka]
    Q --> K
    K --> O[Ollama embeddings]
    G --> C[Ollama chat]
```

Java 21 · Spring Boot · Spring Data JPA · Hibernate · Angular · Spring AI · Kafka · Redis · PostgreSQL · pgvector · MCP · Docker.

## Read the backend

Start with the [knowledge service](knowledge-service/src/main/java/io/devintel/knowledgeservice):

```text
controller/   KnowledgeController
dto/          UploadDocumentRequest, DocumentReceipt, SearchRequest...
service/      KnowledgeService
service/impl/ KnowledgeServiceImpl
entity/       DocumentEntity, OutboxEntity, ChunkEntity, DeadLetterEntity
dao/          KnowledgeDao, JpaKnowledgeDao
repository/   DocumentRepository, OutboxRepository, ChunkRepository, DeadLetterRepository
exception/    GlobalExceptionHandler, custom exceptions
kafka/        DocumentEventProducer, DocumentEventConsumer
config/       KafkaConfiguration
```

Upload flow: controller → service → DAO → JPA repository → PostgreSQL. Document and outbox rows commit together; Kafka indexes the document asynchronously. Native JPA queries keep pgvector search and outbox locking explicit. See the [JPA repositories](knowledge-service/src/main/java/io/devintel/knowledgeservice/repository) and [entities](knowledge-service/src/main/java/io/devintel/knowledgeservice/entity) and [database schema](knowledge-service/src/main/resources/schema.sql).

API requests use Bean Validation and centralized RFC 9457 ProblemDetail errors with stable codes, field errors and request IDs. See [API error contract](docs/API-ERRORS.md).

The [AI Gateway](ai-gateway/src/main/java/io/devintel/aigateway) follows the same layered style: controllers, DTOs, services, Redis repository, Java analysis, MCP/GitHub clients, configuration and exceptions. See the [gateway code map](ai-gateway/README.md).

The [MCP server](mcp-server/README.md) exposes read-only tools and delegates database operations to the Knowledge Service through a typed REST client.

## Run locally

Clone the latest feature branch and follow [local setup](docs/LOCAL-SETUP.md) to start Docker, download Ollama models and generate the analyst token.

```bash
git clone -b feature/incident-intelligence https://github.com/pranitrathod/devintel-mcp.git
cd devintel-mcp
```

Dashboard: http://localhost:4200 · Knowledge API: 8081 · MCP: 8082/mcp · AI gateway: 8083.

The public demo shows Java analysis, synthetic incident replay and real gateway request metrics. Kafka, Redis, vector indexing and AI generation require the full local stack. Continuous monitoring of external services is not implemented. Do not expose the local stack publicly.

**Developed by Pranit Rathod**

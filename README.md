# DevIntel 2.0

**Understand Java applications. Investigate incidents. Find evidence with AI.**

DevIntel is an engineering assistant for Java developers. It traces REST APIs to Java methods and database tables, analyzes incident evidence and retrieves troubleshooting runbooks for AI-assisted root cause analysis.

[Live demo](https://devintel-ops-pranit.onrender.com) · [Local setup](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/docs/LOCAL-SETUP.md) · [Engineering guide](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/docs/ENGINEERING-GUIDE.md)

Open [Ask DevIntel](https://devintel-ops-pranit.onrender.com/#ask) and try **“What data is in the gateway_samples table?”** for measured requests. Try **“Which tables does POST /api/knowledge/documents write to?”** for a source trace. Local analysts can also ask **“Show 5 rows from documents”** after indexing a runbook. Importing a repository gives access to source code only.

[Live analytics and PostgreSQL setup](docs/LIVE-ANALYTICS.md) · Try **“Show traffic by route in the last 15 minutes”** and enable automatic refresh.

[Run the local traffic lab](docs/TRAFFIC-LAB.md) to trace checkout → orders → inventory, measure overload and investigate recovery. The public demo cannot launch traffic.

## Features

- **Code intelligence:** Java source analysis, API flows, SQL tables and dependencies.
- **Incident intelligence:** logs, metrics, service impact and possible root causes.
- **Knowledge assistant:** Kafka-based runbook indexing and MCP-backed retrieval for AI answers.

## Architecture

```mermaid
flowchart LR
    UI[Angular] --> G[Spring Boot gateway]
    G -->|Read selected fields| K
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

## Explore the code

The latest refactoring is on [feature/incident-intelligence](https://github.com/pranitrathod/devintel-mcp/tree/feature/incident-intelligence). The knowledge service now separates controllers, DTOs, service interfaces, service implementations, DAOs, JPA entities, Spring Data repositories, exceptions and Kafka components.

Start with the [REST controller](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/knowledge-service/src/main/java/io/devintel/knowledgeservice/controller/KnowledgeController.java), [JPA repositories](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/knowledge-service/src/main/java/io/devintel/knowledgeservice/repository/DocumentRepository.java) and [database schema](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/knowledge-service/src/main/resources/schema.sql).

## Run locally

```bash
git clone -b feature/incident-intelligence https://github.com/pranitrathod/devintel-mcp.git
cd devintel-mcp
```

Follow the [local setup guide](https://github.com/pranitrathod/devintel-mcp/blob/feature/incident-intelligence/docs/LOCAL-SETUP.md) for Docker, models and the analyst token. Open http://localhost:4200.

The public demo uses synthetic external incident replay and real gateway metrics. Kafka, Redis, vector indexing and AI generation require the local stack. Continuous monitoring of external services is not implemented.

**Developed by Pranit Rathod**

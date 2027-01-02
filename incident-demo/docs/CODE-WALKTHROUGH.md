# DevIntel — hiring manager code walkthrough

Start with the problem: engineers waste time understanding unfamiliar code and investigating incidents. DevIntel traces Java API paths to persistence operations, correlates submitted evidence and retrieves relevant runbooks before drafting an RCA.

## 1. Follow a document upload (JPA + Kafka)

`POST /api/knowledge/documents`

1. [KnowledgeController](../knowledge-service/src/main/java/io/devintel/knowledgeservice/controller/KnowledgeController.java) validates the DTO.
2. [KnowledgeServiceImpl.submit](../knowledge-service/src/main/java/io/devintel/knowledgeservice/service/impl/KnowledgeServiceImpl.java) creates an ID, saves the document and writes an outbox entry in one transaction.
3. [JpaKnowledgeDao](../knowledge-service/src/main/java/io/devintel/knowledgeservice/dao/JpaKnowledgeDao.java) delegates to Spring Data JPA repositories. [DocumentEntity](../knowledge-service/src/main/java/io/devintel/knowledgeservice/entity/DocumentEntity.java) maps to `documents`; [OutboxEntity](../knowledge-service/src/main/java/io/devintel/knowledgeservice/entity/OutboxEntity.java) maps to `ingestion_outbox`.
4. [DocumentEventProducer](../knowledge-service/src/main/java/io/devintel/knowledgeservice/kafka/DocumentEventProducer.java) publishes committed outbox rows. It marks them published only after the broker acknowledges delivery.
5. [DocumentEventConsumer](../knowledge-service/src/main/java/io/devintel/knowledgeservice/kafka/DocumentEventConsumer.java) calls the indexing transaction. The row lock, status check and chunk uniqueness handle repeated delivery. Embeddings go into `chunks`.
6. [KafkaConfiguration](../knowledge-service/src/main/java/io/devintel/knowledgeservice/config/KafkaConfiguration.java) retries eligible failures twice, then persists the failed record and marks the document FAILED.

Why: atomic DB writes avoid a lost event if the application crashes between saving a document and publishing. This is at-least-once delivery, not exactly-once.

## 2. Follow an incident investigation (Redis + correlation)

`POST /api/ai/cases`

[CaseController](../ai-gateway/src/main/java/io/devintel/aigateway/controller/CaseController.java) → [CaseServiceImpl](../ai-gateway/src/main/java/io/devintel/aigateway/service/impl/CaseServiceImpl.java) → [IncidentAnalyzer](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/IncidentAnalyzer.java) and [Correlation](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/Correlation.java) → [CaseStore](../ai-gateway/src/main/java/io/devintel/aigateway/repository/CaseStore.java).

Read buildTimeline, rankHypotheses and correlateSignals. The engine uses explicit signatures and time windows, retains evidence IDs, and walks caller edges to estimate exposed services. Redis atomically deduplicates case submissions and maintains a bounded recent-case list with 24-hour case TTL. A ranked hypothesis is not a confirmed root cause.

## 3. Follow an AI question (MCP + RAG)

`POST /api/ai/chat`

[ChatController](../ai-gateway/src/main/java/io/devintel/aigateway/controller/ChatController.java) → [RunbookServiceImpl](../ai-gateway/src/main/java/io/devintel/aigateway/service/impl/RunbookServiceImpl.java) → [McpRunbookClient](../ai-gateway/src/main/java/io/devintel/aigateway/client/McpRunbookClient.java) → [KnowledgeTools](../mcp-server/src/main/java/io/devintel/mcpserver/tool/KnowledgeTools.java) → [KnowledgeClient](../mcp-server/src/main/java/io/devintel/mcpserver/client/KnowledgeClient.java) → Knowledge Service → [ChunkRepository](../knowledge-service/src/main/java/io/devintel/knowledgeservice/repository/ChunkRepository.java).

The repository uses a native pgvector cosine-distance query. Only READY documents are returned. The gateway supplies retrieved evidence to Ollama through Spring AI, then checks whether bracketed chunk references match the retrieved IDs. This is not proof of factual correctness. No evidence means no generated answer.

## 4. Trace a REST API to its table

[RepositoryController](../ai-gateway/src/main/java/io/devintel/aigateway/controller/RepositoryController.java) → [RepositoryServiceImpl](../ai-gateway/src/main/java/io/devintel/aigateway/service/impl/RepositoryServiceImpl.java) → [CodeGraph](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/CodeGraph.java) → [JavaEvidence](../ai-gateway/src/main/java/io/devintel/aigateway/analysis/JavaEvidence.java).

JavaParser reads declarations, annotations and scoped calls. It extracts literal SQL, JPA mappings and likely call edges. It does not run arbitrary code or prove dynamic dispatch, runtime SQL or production behavior.

## 5. Show reliability, not just features

Open the [API error contract](API-ERRORS.md), [PostgreSQL schema](../knowledge-service/src/main/resources/schema.sql), and JUnit/MockMvc tests under each module. Test examples include repeated delivery, model failure, invalid requests, Redis concurrency and JPA mappings.

Public demo: synthetic external-service incidents and actual gateway request metrics. Full local stack: Kafka, Redis, pgvector, MCP and Ollama. Continuous external-service monitoring and permanent incident storage are not implemented. Never claim synthetic incident data is production telemetry.

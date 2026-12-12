# Engineering walkthrough

## Follow an order lookup

Import `src/test/java/devintel/example`. This compiled test fixture is excluded from the executable JAR. It gives the parser a small example with a real SQL literal. Importing code never runs it.

1. SourceController accepts a project path. ProjectReader confines local paths to SOURCE_ROOT or streams the GitHub default-branch ZIP into memory. It never extracts files onto disk.
2. JavaAnalyzer calls JavacTask.parse with annotation processing off. SourcePositions and LineMap locate the original text. A tree visitor records calls, SQL and JPQL candidates, catch blocks and throws. Entity annotations and field declarations remain visible in the class snippet.
3. For OrderController.getOrder the receiver field is declared as OrderService. Its findOrder signature can lead to DefaultOrderService.findOrder. That implementation rejects nonpositive IDs and delegates to OrderDao.lookup. Inspect the DAO text to see how the asset joins to its order.
4. SourceServiceImpl optionally embeds each declaration with all-minilm. It replaces the JPA index in one transaction after parsing and embedding succeed. An import failure leaves the old project available.
5. EvidenceSearch scores identifiers, annotation text, body text and optional cosine similarity. It follows candidate edges in both directions for caller and impact questions. For this laptop-sized index it loads the declarations from PostgreSQL and ranks them in Java. This avoids a separate vector store. Larger repositories need a different indexing strategy.
6. LocalModel passes numbered excerpts to Spring AI and Ollama. The service filters missing citations and checks symbols against snippets. These checks cannot prove business logic. Static references remain available when the explanation is uncertain. With embeddings disabled, source search also works without Ollama.

To discuss impact, change the signature of lookup in a disposable checkout. Compare declared callers before and after reimport. The graph uses simple type and method names. A possible caller is a place to investigate. Only tests or runtime tracing can confirm that execution path. A JPA save call alone cannot prove whether Hibernate will insert or update.

## Follow asset 100245

DatabaseController accepts JSON containing a question. SqlServiceImpl rejects obvious write and multi-statement requests. PostgresDao opens a separate JDBC connection, starts a read-only transaction and checks role capabilities before reading DatabaseMetaData. Only configured relations enter the catalog. Every request gets fresh metadata, at the cost of an extra connection and catalog queries.

For an ordinary lookup or join, Spring AI sends the question and the allowed schema to local Qwen. The model returns JSON describing tables, projections, filters and optional grouping or sorting. It receives no result rows. For example, a simple plan is

```json
{"tables":["rm_asset_master"],"filters":[{"column":"asset_id","operator":"=","value":"100245"}]}
```

SqlCompiler resolves asset_id as a PostgreSQL bigint and binds a Java Long. It quotes catalog identifiers and selects operators and aggregates from fixed lists. A join must connect the next table to exactly one declared FK. Repeated tables, missing keys and ambiguous columns fail validation. A narrow normalization handles models that repeat a single explicit ID across every table in a join. Always verify that the selected columns and values match the user's intention.

The model cannot submit SQL to JDBC. Executable statements come from the Java compiler or two fixed analytic templates. Clear count and duplicate patterns also bypass inference. These examples work with other allowed names that fit the same grammar.

| Request | Java operation |
| --- | --- |
| Count rows in rm_asset_master grouped by status | GROUP BY and COUNT |
| Find duplicate external_id in rm_tech_instance | GROUP BY with HAVING COUNT greater than one |
| Show a CTE using row_number over each status ordered by asset_id on rm_asset_master | Ranked CTE with a window partition |
| Show product_master where monthly_price is above average | Scalar AVG subquery |
| Explain SELECT asset_id FROM rm_asset_master | Local explanation only |

A model draft is untrusted text. Do not paste a preview into a production client without review. Supported reads use named JDBC parameters, a 5-second statement timeout, a 2-second lock timeout, a maximum of 100 rows and rollback on completion. elapsedMs measures the JDBC query and row mapping only. Indexing, generation and catalog lookup add latency.

## Fictional inventory schema

The devintel database holds the private source index. The assets database contains the following inventory objects.

| Relation | Key and relationship | Sample size |
| --- | --- | ---: |
| customer_master | customer_id, customer name and region | 20 |
| product_master | product_id, unique product name and monthly price | 3 |
| order_master | order_id, customer_id refers to customer_master | 150 |
| order_details | detail_id, order_id and product_id refer to their masters | 300 |
| rm_asset_master | asset_id, detail_id refers to order_details | 300 |
| rm_tech_instance | instance_id, asset_id refers to rm_asset_master | 225 |
| rm_asset_relationship | parent_id and child_id form the primary key and both reference assets | 150 |
| active_assets | View of active rows in rm_asset_master | 225 |

The two relationships from rm_asset_relationship to assets are deliberately ambiguous. Automatic joins must reject that pair. Child lookup indexes are explicit in [assets.sql](../db/assets.sql). Primary keys and unique constraints also create indexes.

Compare the demo to this independent query as asset_reader in psql.

```sql
SELECT a.asset_name, o.order_id
FROM inventory.rm_asset_master a
JOIN inventory.order_details d ON d.detail_id = a.detail_id
JOIN inventory.order_master o ON o.order_id = d.order_id
WHERE a.asset_id = 100245;
```

Expected row **node-245, 123**.

## Failure guide

| Symptom | Check |
| --- | --- |
| Startup fails before the page loads | Internal devintel database, JDK version and DEVINTEL_PASSWORD |
| HTTP 503 from a model call | Run ollama list, verify the local server and pull the configured models |
| HTTP 503 during schema discovery | Reader credentials, host, port, database and TLS |
| HTTP 422 for a join | Inspect the foreign keys and include intermediate tables in order |
| Empty result | Check generated filters against the question and compare with a direct read |
| Indexing fails | Verify path, file limits, syntax, GitHub permissions and embedding service |

This is a local workstation tool. Do not expose it as a shared service. Use only reviewed views and trusted PostgreSQL types. The application does not audit database-side view definitions or role membership chains. Restrict the account at the database level and keep secrets out of prompts and source files.

## One project conversation

ChatController exposes /api/chat. ProjectChatImpl loads the indexed declarations and builds ProjectContext. It collects explicit JPA mappings and SQL candidates, keeps production code ahead of tests, and selects entry points and annotated types for overview questions. This differs from sending every file to a small model. Only a limited set of excerpts fits into the context.

ChatIntent splits common read and explanation clauses. It uses explicit language rules for routing, so unfamiliar phrasing can require a rewording. General reads use the existing schema-aware planner. Straightforward table reads and numeric equalities use Java directly. Both paths go through the SQL compiler and the restricted JDBC account. Rows are rendered separately and never passed back into the model. The model summary is an interpretation. Expand the retrieved snippets before relying on it.

The HTTP session remembers the last question, associated tables and an explicit numeric primary-key filter. A related request such as “Show his pets” after “Show owners where id = 3” requires a single matching foreign key from pets to owners. No result rows are cached in the session. A new import invalidates the old topic on the next request. This is short follow-up context, not permanent conversation memory.

### Reproduce the Petclinic check

Use the public spring-projects/spring-petclinic repository at commit 1a87d2987d2cb7bd4247859db286b068cad1c40c. Create a separate petclinic database, review and load its src/main/resources/db/postgres/schema.sql and data.sql as an administrator, then grant a dedicated reader schema USAGE and SELECT on the seven sample tables. Use the actual folder name in your checkout. Set TARGET_DB to petclinic, TARGET_SCHEMA to public and TARGET_TABLES to owners,pets,types,visits,vets,specialties,vet_specialties. Set the reader credentials and SOURCE_ROOT to the checkout directory. Start DevIntel without running the asset fixture tests against this database.

Import the folder, then ask “Explain how OwnerController.processCreationForm saves owners and show me data from owners where id = 3”. Follow with “Show his pets”. The fixture data contains Rosy and Jewel. This describes an association in the current records. Identifying the API that originally wrote a specific row would require audit history.

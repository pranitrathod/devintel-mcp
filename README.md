# DevIntel 2.0

DevIntel is a local Spring Boot app for exploring a codebase, checking PostgreSQL records and investigating service failures. Ask **“Explain OrderDao.lookup and show rm_asset_master where asset_id = 100245”** to see source lines and database results side by side.

[Architecture](#architecture) · [Windows setup](#windows-setup) · [Try it](#try-it) · [Troubleshooting](#troubleshooting) · [Tests](#tests)

## Architecture

One Java 21 process serves the browser and handles requests. It keeps two types of data separate. The **source index** stores copies of imported code. The **business database** holds the records you have permission to read. Importing a repository never grants access to its database.

~~~mermaid
flowchart TD
  UI["Browser · HTML and JavaScript"] --> API["Spring Boot controllers"]
  API --> Chat["ProjectChatImpl · route the question"]
  API --> Import["SourceServiceImpl · import and search"]
  Import --> Index[("PostgreSQL · source index")]
  Chat --> Search["ProjectIndex and EvidenceSearch"]
  Search --> Index
  Chat --> SQL["SqlServiceImpl and SqlCompiler"]
  SQL --> DAO["PostgresDao · read-only JDBC"]
  DAO --> DB[("PostgreSQL · allowed tables")]
  Chat --> Monitor["IncidentMonitor · checks and logs"]
  Chat --> AI["Spring AI and local Ollama"]
  SQL -.-> AI
  Import -.-> AI
~~~

### Follow one question

1. **Import the [order example](src/test/java/devintel/example/OrderController.java).** ProjectReader reads a folder, ZIP or GitHub archive. JavaAnalyzer uses the JDK parser to locate declarations and calls without running the code. TextSources keeps line-numbered excerpts for HTML, other text and Java that cannot be parsed. A successful import replaces the shared index in one transaction.
2. **Ask about OrderDao.lookup.** ChatController passes the question to ProjectChatImpl. EvidenceSearch finds the method and related calls. In this example, OrderController.getOrder delegates to DefaultOrderService.findOrder, which rejects nonpositive IDs before calling OrderDao.lookup. The DAO joins three tables. Open the citations to check the actual conditions. Static calls show possible paths. Runtime tracing is needed to confirm execution.
3. **Ask for asset 100245.** SqlServiceImpl recognizes simple reads directly. For other supported questions, Qwen proposes a structured query plan. SqlCompiler checks names, operators and relationships against the allowed schema and binds values. PostgresDao executes approved reads. The sample data returns **node-245**. A matching ID alone cannot tell you which request wrote that row.
4. **Ask a follow-up.** The HTTP session remembers the previous topic, table names and an eligible numeric key. A new import changes the index revision and clears that context on the next question. All tabs share one project. Use **New question** to reset the topic.

### Where to read the code

Start in [src/main/java/devintel](src/main/java/devintel). Follow the row that matches the feature you want to explain.

| Feature | Entry point | Next step |
| --- | --- | --- |
| Browser | [app.js](src/main/resources/static/app.js) | The browser calls the same server under `/api` |
| Chat | [ProjectChatImpl](src/main/java/devintel/service/impl/ProjectChatImpl.java) | ChatRoute chooses a topic. ChatIntent separates code and data requests |
| Import | [SourceServiceImpl](src/main/java/devintel/service/impl/SourceServiceImpl.java) | Parse, optionally embed, then save through SourceRepository |
| Search | [ProjectIndex](src/main/java/devintel/service/ProjectIndex.java) | Share the current project between chat and the explorer |
| Model | [LocalModel](src/main/java/devintel/ai/LocalModel.java) | Generate explanations from excerpts or request optional vectors |
| SQL | [SqlCompiler](src/main/java/devintel/validation/SqlCompiler.java) | [PostgresDao](src/main/java/devintel/dao/impl/PostgresDao.java) reads with a restricted account |
| Incidents | [IncidentMonitor](src/main/java/devintel/service/IncidentMonitor.java) | Record state changes and export the visible event log |

### What happens when Ollama is offline?

Search still works. Both chat and the explorer check the index revision and reuse the same in-memory snapshot until a new import. Ranking still scans the project in Java, so large projects cost more time and memory.

Optional embeddings add a similarity score to Java search. DevIntel sends up to 32 declarations per request and skips text-only files. If a batch fails, it discards partial vectors so the first files get no unfair advantage. Search falls back to words and call links. General chat and questions that require model planning still need Ollama. Verify generated explanations against their references.

## Windows setup

Install a full JDK 21, Maven 3.9+, Git, PostgreSQL 16+ with psql, and Ollama. Start PostgreSQL and Ollama. Use PowerShell in your existing checkout or clone this branch once.

~~~powershell
git clone --single-branch -b feature/devintel-code-sql-intelligence https://github.com/pranitrathod/devintel-mcp.git DevIntel
cd DevIntel
ollama pull qwen2.5-coder:3b
~~~

**First installation only.** Review [setup.sql](db/setup.sql) and [the fictional inventory](db/assets.sql). On a fresh local cluster, run the command below. Save the separate passwords for `devintel_app` and `asset_reader`. Skip this step if the databases already exist.

~~~powershell
psql -h 127.0.0.1 -U postgres -d postgres -f db/setup.sql
~~~

**Build after cloning or updating.** Run `.\Start-DevIntel.ps1 -Build`. It runs tests, saves the JAR and checksum in `.runtime`, checks the local services and prompts for credentials. Open [localhost:8080](http://localhost:8080). Stop with Ctrl+C. For later starts, run `.\Start-DevIntel.ps1`. Add `-CheckOnly` to check prerequisites without starting the app. These checks do not validate passwords.

**Start without Ollama.** The Windows launcher checks for installed models. To use source search independently, set the database credentials and start Spring Boot directly.

~~~powershell
$env:DEVINTEL_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'devintel_app password' -AsSecureString)).Password
$env:TARGET_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'asset_reader password' -AsSecureString)).Password
mvn spring-boot:run
~~~

## Try it

| Action | What to check |
| --- | --- |
| Import project → Select bundled order example | Search for `OrderDao.lookup` in Source explorer and expand the method |
| Ask “How was DevIntel built?” | BuildGuide explains this app using bundled source, independently of the imported project |
| Upload a ZIP containing index.html and ask “Explain this website” | Check the page title, headings and links against the file preview |
| In SQL workspace, ask “Count rows in rm_asset_master grouped by status” | Inspect the SQL and grouped counts. A preview is never executed |
| Open Incident monitor | Payment and Inventory initially fail synthetic checks. Catalog passes. Retry with valid inputs, reproduce the failures and download the filtered log |

## Configuration and limits

- **Local use.** Keep the server on loopback. The display name only personalizes the interface. Anyone with local access can use the app. Use only approved files without secrets. The index persists in PostgreSQL. The optional weather lookup sends the city and coordinates to Open-Meteo.
- **Import.** Set `SOURCE_ROOT` to allow another folder. Use a repository URL for the default branch or `/tree/branch/folder` for a subfolder. For private repos or branch names containing slashes, prefer a local checkout or ZIP. Reimport after changes. Limits are 1,500 files, 1 MB per file, 12 MB total, 10,000 excerpts and a 50 MB ZIP. Generated folders, binaries and some sensitive filenames are skipped.
- **Models.** Start with the default `qwen2.5-coder:3b` and embeddings off. To enable similarity search, run `ollama pull all-minilm`, set `$env:EMBEDDINGS = 'true'` before starting and reimport. Set `CHAT_MODEL` to select another installed chat model.
- **Database.** Configure `TARGET_HOST`, `TARGET_PORT`, `TARGET_DB`, `TARGET_SCHEMA`, `TARGET_TABLES` (comma-separated), `TARGET_USER` and `TARGET_PASSWORD` before launch. Use a dedicated reader with only USAGE and SELECT on trusted objects. Remote connections require verified TLS. The model can see the question and allowed schema. Result rows stay out of model prompts. Reads have a 100-row cap, a five-second statement timeout and a two-second lock timeout. Check filters and bindings before trusting the result.
- **Monitoring.** The last 60 events live in memory. Export before restarting. To check real local services, set `$env:MONITOR_ENDPOINTS='Payment=http://localhost:8081/health,Inventory=http://localhost:8082/health,Catalog=http://localhost:8083/health'` before launch. Supply authorized endpoints. A 2xx response passes. The probe ignores bodies and cannot locate a failure inside a remote service.

## Troubleshooting

| Symptom | First check |
| --- | --- |
| GitHub import fails | Check the branch and permissions. Try a downloaded ZIP. A failed import preserves the previous project |
| Search works but generation fails | Run `ollama list`, check `CHAT_MODEL` and start Ollama. Reimport to rebuild missing vectors |
| Database explorer cannot connect | Check the PostgreSQL service, reader password and schema grants. Avoid rerunning setup |
| A join is rejected | Include intermediate tables and check for a unique single-column foreign key |
| Port 8080 is busy | Stop the previous instance or set `$env:SERVER_PORT = '8085'` before launch |

## Tests

Run `mvn test` for isolated tests. [SourceIndexTest](src/test/java/devintel/service/impl/SourceIndexTest.java) checks batch sizes, partial failures, offline lookup and cache refresh with a local test endpoint.

For the [59-question interview suite](src/test/resources/interview.tsv), start an isolated instance with the supplied assets, synthetic incidents, embeddings off and Ollama stopped. Import the `helpdesk-platform` folder from [this HelpDesk revision](https://github.com/pranitrathod/HelpDesk/tree/10b167c5b2a9853113b493eeadc61c38bec614a6/helpdesk-platform). From a second terminal run `mvn test "-Dtest=InterviewTest,ChatHttpTest" "-Dinterview=true"`.

For live model checks use `mvn test "-Dlive=true"` with Ollama and the sample databases running. **Live tests replace the active index.** Use a disposable instance. Inspect answer quality manually against the cited code.

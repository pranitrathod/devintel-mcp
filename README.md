# DevIntel

[Save a tested build and restart on Windows](docs/RESTART.md) with the included PowerShell launcher.

Import a source project once in **Ask DevIntel**. In the same conversation you can ask how it works, look up PostgreSQL records, and compare the results with source files. The reader account and allowed tables are configured by the person running the app. Cloning a repository grants no database access.

The single-user sidebar and name questions use the same local display name, **Pranit** by default. Set `$env:DEVINTEL_DISPLAY_NAME = "Your preferred name"` before startup to change it. This is a display preference shared by all tabs, independent of the developer credit. It provides no authentication.

## Verify what DevIntel says about itself

Ask “How was DevIntel built?” and then “Which model does it use?” Expand **Source references** to inspect the cited methods. The **Build guide** pairs reviewed explanations with methods parsed from Java sources bundled by Maven. It reads the configured model name, which does not guarantee that Ollama is running. It works without an import and leaves the active project unchanged.

Use “Code: explain OrderDao.lookup” to switch explicitly to imported code, or “General: explain dependency injection” for an ungrounded local model answer. Topic selection is rule-based. The guide covers architecture, indexing, model integration, SQL safeguards and monitoring. Unsupported details can return an evidence warning. Treat generated explanations as interpretations and verify them against the excerpts.

## Incident monitor and general chat

Open **Incident monitor** without importing a project. Synthetic monitoring runs three in-process checks with 15 seconds between rounds. Payment validates an invalid currency, Inventory requests five units when three are available, and Catalog finds its SKU. Choose **Retry with valid inputs** to retry with INR and two units. **Run failure scenario** restores the bad inputs. These are controlled transactions. No production data changes.

Ask “Which services failed? Show logs and RCA” in **Ask DevIntel**. The monitor uses the check results and deterministic explanations. The server logs transitions and retains the last 60 events in memory until restart. Read them with `GET /api/incidents`. Scenario controls use `POST /api/incidents/recover` and `POST /api/incidents/reproduce`.

In **Incident monitor → Event log**, choose **Failures only** and **Download log** to save the visible selection as a UTF-8 .log file. It includes UTC timestamps, service, level, observation, available file and method locations, code, cause and suggested action. Clear the filter to include recoveries. Export before restart. Synthetic exceptions use the application stack frame, and rule rejections use the matching condition in the bundled Java source. HTTP failures point to the local probe. They cannot identify a remote failure line.

For real checks, configure three authorized loopback GET health endpoints in PowerShell before startup. Substitute the actual names and ports. The following example starts no additional services.

```powershell
$env:MONITOR_ENDPOINTS='Payment=http://localhost:8081/health,Inventory=http://localhost:8082/health,Catalog=http://localhost:8083/health'
mvn spring-boot:run
```

The app accepts HTTP 2xx as a pass and logs status codes or connection errors. Choose endpoints that signal failures with non-2xx codes. Response bodies are ignored. The app cannot establish internal causes or repair remote services from these signals. Scenario controls are disabled in this mode. To restore synthetic monitoring, stop the app, run `Remove-Item Env:MONITOR_ENDPOINTS` and restart.

General questions use local Ollama. Try “What is a deadlock?” Use `General:` or `Code:` to override automatic routing. General answers have no project evidence or browsing. For current weather ask “Weather in Mumbai”. Only use a public city name. That lookup sends the city and coordinates to [Open-Meteo](https://open-meteo.com/) and uses the first location match. Check the returned location and UTC timestamp.

## Start with one prompt

With the sample database configured below, import `src/test/java/devintel/example`. Send these messages in order.

1. “Explain OrderDao.lookup and show rm_asset_master where asset_id = 100245”
2. “Give me data of this table”
3. “How does this project work?”

Ask **“Explain me this project in simple words”** for examples drawn from Java methods, mapped endpoints and request types. The short summary prioritizes a class with many operations. It can miss the main business purpose, especially in a multi-module project. Ask **“Explain the architecture of this project”** for a technical inventory.

Ask **“How does this project work?”** for a representative request, or name the operation, for example **“Explain the complete ticket creation flow”** in HelpDesk. Open **Static call trace** under the model answer to compare it with the Java calls. DevIntel follows up to four outgoing call levels and ten methods. It skips ambiguous overloads and follows a single matching implementation as a candidate. The Java compiler supplies parameter and return types. Ollama explains processing and returns supporting excerpt IDs separately. Reimport after upgrading to refresh the method metadata. DevIntel checks the IDs, but a valid ID cannot guarantee a correct interpretation. If a model answer is unavailable, DevIntel shows static evidence.

Expand **Source references** to check the Java. Select an API or table from the project index to prepare a question. The project index and service checks stay beside the chat. On narrow screens, use **Project index** above the conversation to toggle both panels. Selecting a method or table adds it to your draft. Use **New question** to forget the previous topic while keeping the project. A new import replaces the index for all tabs. If several tables are in scope, name the one you want. The project overview uses production Java first. The index includes Java tests as well.

### Import your own project

1. Choose **Import project**. Paste a GitHub repository URL such as `https://github.com/mdn/beginner-html-site-styled`, upload a ZIP, or supply a local folder under `SOURCE_ROOT`. Remove credentials and confidential files first. The app stores indexed content in PostgreSQL. Filename exclusions cannot identify every secret.
2. Open **Project index → Files**, filter by filename or path, and select a file to preview indexed excerpts. Choose **Ask about this file** to prepare an editable question. Try “Explain this website” and “Which stylesheets are linked in index.html?”
3. Java uses compiler analysis for method traces. HTML summaries extract headings, links and resources. Other UTF-8 sources, documentation and unparseable Java files are searchable text with line references. DevIntel does not execute imported projects. Ollama can interpret retrieved excerpts. Import and preview also work offline with a local folder or ZIP.

If GitHub is unreachable, use **Code → Download ZIP** on GitHub. A failed import keeps the previous index. Reimport after changing source. Database access is configured separately.

**Stack** · Java 21 JDK, Maven, Spring Boot, Spring AI, Ollama, PostgreSQL, Spring Data JPA and JDBC. Spring Boot serves plain HTML, CSS and JavaScript.

## Run on Windows

Install a full JDK 21, Maven 3.9+, PostgreSQL 16 or later with psql, Git and Ollama. Put their commands on PATH and start PostgreSQL. Use a fresh local cluster or check that the database and role names in [setup.sql](db/setup.sql) are free.

In PowerShell, start `ollama serve` in a separate terminal if the desktop app is not already running. Then run the following.

```powershell
git clone --single-branch -b feature/devintel-code-sql-intelligence https://github.com/pranitrathod/devintel-mcp.git DevIntel
cd DevIntel
ollama pull qwen2.5-coder:3b
ollama pull all-minilm
psql -h 127.0.0.1 -U postgres -d postgres -f db/setup.sql
```

The one-time script prompts for the administrator password and two new passwords. Remember the separate passwords for devintel_app and asset_reader. On subsequent runs start here in the repository root.

```powershell
$env:DEVINTEL_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'devintel_app password' -AsSecureString)).Password
$env:TARGET_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'asset_reader password' -AsSecureString)).Password
$env:EMBEDDINGS = 'true'
mvn clean package -Dlive=true
java -Xmx1536m -jar target/devintel-1.0.0.jar
```

Open [127.0.0.1:8080](http://127.0.0.1:8080). The live tests require the supplied databases and Ollama and replace the current source index. Run `mvn test` for isolated tests or `mvn spring-boot:run` to start directly. Set EMBEDDINGS to false for faster keyword and graph retrieval. Start with the 3B model on a 16 GB laptop. GPU use depends on Ollama and the driver. Check `ollama ps`.

## Chat API

POST a JSON question to `/api/chat`. Keep the session cookie for follow-ups. GET shows the active index size, candidate table names and configured database. DELETE clears the previous topic. Credentials stay in the environment.

```powershell
$api = 'http://127.0.0.1:8080/api'
Invoke-RestMethod "$api/source/import" -Method Post -ContentType application/json -Body '{"path":"src/test/java/devintel/example"}'
Invoke-RestMethod "$api/chat" -Method Post -SessionVariable chat -ContentType application/json -Body '{"question":"Explain OrderDao.lookup and show rm_asset_master where asset_id = 100245"}' | ConvertTo-Json -Depth 6
Invoke-RestMethod "$api/chat" -Method Post -WebSession $chat -ContentType application/json -Body '{"question":"Give me data of this table"}'
```

## Five-minute walkthrough

1. In **Source Code Explorer**, import `src/test/java/devintel/example`. Search for `rm_asset_master`. Expand OrderDao.lookup to inspect the query. The fixture is source for analysis only.
2. In **Ask DevIntel**, ask “Trace getOrder to SQL”. Compare the interface and implementation against the numbered snippets. Import `src/main/java` to inspect DevIntel itself, then find `source_unit`.
3. In **Database Explorer**, connect and inspect inventory, columns, indexes and foreign keys.
4. In **SQL Workspace**, run the asset lookup, three-table join and group examples. Expect node-245, order 123, then 225 active and 75 retired assets. Try the duplicate, CTE and subquery buttons. Try “drop table rm_asset_master” to check rejection.

## Design

| Path under src/main/java/devintel | Responsibility |
| --- | --- |
| controller, dto | REST input validation, requests and responses |
| service/impl, util | Parse Java syntax trees, rank evidence, follow candidate calls and coordinate queries |
| entity, repository | JPA stores declarations, snippets, citations and optional vectors in devintel.source_unit |
| ai | Spring AI calls local Ollama for explanations, query plans and optional all-minilm embeddings |
| config, dao/impl, validation | Discover the target catalog over JDBC, compile allowed plans and execute bounded reads |
| exception | Return sanitized HTTP problem details |

The [engineering walkthrough](docs/ENGINEERING.md) covers both request paths, the failure cases and the demo schema. [assets.sql](db/assets.sql) defines all columns, keys and fictional records.

## API examples

From a second PowerShell window, with the app running, use these requests.

```powershell
$api = 'http://127.0.0.1:8080/api'
Invoke-RestMethod "$api/source/import" -Method Post -ContentType application/json -Body '{"path":"src/test/java/devintel/example"}'
Invoke-RestMethod "$api/source/ask" -Method Post -ContentType application/json -Body '{"question":"Trace getOrder to SQL"}'
Invoke-RestMethod "$api/schema"
Invoke-RestMethod "$api/query" -Method Post -ContentType application/json -Body '{"question":"Get me all the details from RM_ASSET_MASTER where asset ID is 100245."}' | ConvertTo-Json -Depth 6
```

Example query response with variable database timing

```json
{
  "sql": "SELECT *\nFROM \"inventory\".\"rm_asset_master\"\nWHERE \"rm_asset_master\".\"asset_id\" = :p0\nLIMIT 100 OFFSET 0",
  "parameters": {"p0":100245},
  "explanation": "Read rows from rm_asset_master. 1 bound filters. Up to 100 rows.",
  "preview": false,
  "rows": [{"asset_id":100245,"detail_id":245,"asset_name":"node-245","status":"ACTIVE","created_on":"2026-05-05"}],
  "count": 1,
  "elapsedMs": 1
}
```

## Use your own authorized data

- Configure SOURCE_ROOT before startup to allow a different local project. Import a path under it or a GitHub repository URL. Repository URLs use the default branch. For a subfolder use /tree/branch/folder with a single-segment branch name. For branch names containing slashes, use a ZIP or checkout. For private repositories prefer a local checkout or set GITHUB_READ_TOKEN with read-only access.
- Set TARGET_HOST, TARGET_PORT, TARGET_DB, TARGET_SCHEMA, TARGET_TABLES (comma-separated), TARGET_USER and TARGET_PASSWORD before startup. Use one trusted schema and a dedicated reader with only USAGE and SELECT. Remote connections require verified TLS. Keep the internal JPA database separate. Skip live fixture tests against custom data.
- Keep this single-user app on loopback. Import only approved, secret-free sources. Source text persists locally. Use local models only. No database rows or credentials are sent to the model.

## Boundaries

One active index, up to 1,500 text files, 1 MB each, 12 MB total and 10,000 declarations or excerpts. ZIP uploads are limited to 50 MB. Archives may expand to 150 MB and contain up to 30,000 entries. Large files, binaries, dependency folders, common key files and generated output can be skipped. For large repositories import a module. Parsing does not resolve the entire classpath. Overloads, duplicate simple names, reflection, dynamic SQL and Spring dispatch can be ambiguous. Citations identify evidence. Verify model interpretations against the snippets.

Queries can be misunderstood. Inspect SQL and bindings. Execution supports one grouping key, one aggregate, AND filters, one sort, one join style and uniquely linked single-column foreign keys. Some explicit analytic requests use fixed Java templates. Other complex requests may be rejected or shown as unverified previews. A preview never reaches JDBC. A returned count covers this page only.

## Rehearse an interview

Reimport your project after updating. This refreshes method branches, table references and source line numbers. Ask “What does HelpDesk do?”, “Explain PortfolioController.create” and “How are duplicate tickets prevented?” Inspect the referenced conditions before describing retries. An identical request can return the existing ticket. A changed payload with the same key can produce a conflict.

DevIntel derives overviews, endpoint lists and supported decision flows from source. An annotation shows a declaration. Active profiles, overload resolution, reflection and actual execution still need runtime verification. The decision view handles simple nested conditions and early exits. It skips complex control flow. Open-ended questions still use Ollama, which can make mistakes.

The [interview suite](src/test/resources/interview.tsv) sends 59 questions to a running app. It checks selected source symbols, branches, error responses, results and follow-ups. The HTTP tests also check malformed prompts, stale follow-ups and 16 separate sessions with up to eight running at once. These tests do not grade every sentence of model output. Select a citation to check the source. Citation validation checks excerpt numbers and cannot prove the meaning of a sentence.

1. Use an isolated demo instance with the supplied asset database, demo failures enabled, embeddings off and the default Qwen model name. To isolate retrieval from generation, stop Ollama for this run.
2. Import the `helpdesk-platform` directory of [HelpDesk at the tested revision](https://github.com/pranitrathod/HelpDesk/tree/10b167c5b2a9853113b493eeadc61c38bec614a6/helpdesk-platform). Keep the sample asset reader connected separately.
3. In a second terminal at the DevIntel root, run `mvn test "-Dtest=InterviewTest,ChatHttpTest" "-Dinterview=true"`. Use `"-DinterviewPort=8081"` for a different port. The test uses the existing index and reads sample data.
4. Restart Ollama and inspect a free-form answer against the cited method. Check the conditions, exceptions and return values. Use the source explorer if an interpretation conflicts with the code.

# DevIntel 2.0

[Run the local workspace](#install-and-run-on-windows) · [Open the public incident demo](https://devintel-ops-pranit.onrender.com) · [Incident demo source](incident-demo/)

The local workspace supports account sign-in, project imports and read-only database queries. The public demo runs separately with sample incidents and restricted access. It has no connection to your local files or databases.

[Search sample runbooks](https://devintel-mcp-portfolio.onrender.com) or [run the portfolio demo locally](portfolio-demo/PORTFOLIO.md). The portfolio demo has its own build. Run its commands from `portfolio-demo/`.

## What is DevIntel for?

DevIntel helps developers understand an unfamiliar project. You can ask how a feature works, look up database records and check which services are failing from one browser window.

For example, ask **“How does the app find an order?”** DevIntel can show the Java methods involved and point you to the lines where the database query is written.

## Architecture

DevIntel runs as one Spring Boot application on your computer. It serves the web page and handles your questions.

```mermaid
flowchart TD
    A["Browser"] --> S["Spring Security · session login"]
    S --> B["Spring Boot application"]
    S --> F[("PostgreSQL · accounts and source indexes")]
    B --> C["Code search"]
    B --> D["Database lookup"]
    B --> E["Incident monitor"]
    C --> F
    D --> G[("PostgreSQL · read-only records")]
    E --> H["Service checks and event logs"]
    C --> I["Local AI · Ollama"]
    D --> I
```

The two databases have separate jobs. DevIntel saves imported code in one and reads business records from the other. Importing a project does not connect DevIntel to that project's database.

## Technologies used

| Technology | What it does |
| --- | --- |
| HTML, CSS and JavaScript | Display the chat, source files, query results and logs |
| Java 21 and Spring Boot | Run the application and handle requests |
| PostgreSQL, Spring Data JPA and JDBC | Store imported code and read database records |
| Spring AI, Ollama and Qwen 2.5 Coder | Run the AI model locally to explain code and help plan queries |
| Flyway | Apply versioned changes to the workspace database at startup |
| Maven | Build and test the application |

## How DevIntel was built

1. **Import the project.** The app reads a GitHub repository, local folder or ZIP. It uses the Java compiler to find classes and methods. It saves other files, such as HTML, as searchable text.
2. **Answer code questions.** The app finds relevant code first, then sends those excerpts to the local AI for an explanation. You can open the original lines to check the answer.
3. **Look up records.** Java handles simple questions directly. For more complex ones, the AI can suggest a query plan. Java checks the tables and columns, builds the SQL and runs it with a read-only account.
4. **Monitor services.** The app checks services regularly and logs changes. When no endpoints are configured, the incident monitor offers three sample checks. They run inside DevIntel.

## Install and run on Windows

### 1. Install the tools

Install JDK 21, Maven 3.9 or newer, Git, PostgreSQL 16 or newer with `psql`, and Ollama. Start PostgreSQL and Ollama, then open PowerShell.

### 2. Download DevIntel and the AI model

```powershell
git clone --single-branch -b main https://github.com/pranitrathod/devintel-mcp.git DevIntel
cd DevIntel
ollama pull qwen2.5-coder:3b
```

For an existing clone, read [the upgrade notes](#operate-an-existing-installation) before rebuilding. On `main`, run `git pull --ff-only origin main`. If you cloned the accounts branch, commit or stash local changes before switching to `main`.

```powershell
git fetch origin main:refs/remotes/origin/main
git switch main
git pull --ff-only origin main
```

### 3. Create the local databases once

Skip this step if you have already set up DevIntel's databases.

```powershell
psql -h 127.0.0.1 -U postgres -d postgres -f db/setup.sql
```

Enter your PostgreSQL administrator password. The script creates the databases and loads sample records. Save the two passwords you choose for `devintel_app` and `asset_reader`. You will need them at startup.

### 4. Build and start DevIntel

Run this after the first download and whenever you update the code.

```powershell
.\Start-DevIntel.ps1 -Build
```

Enter the two passwords when prompted. Once the app starts, open [http://localhost:8080](http://localhost:8080).

### 5. Sign in

For your first visit, choose **Create account**. Pick a username and a password of 12–128 characters, then enter the **New account code** from the startup terminal. Keep the code private. Anyone with it can register while this server is running. The launcher generates a new code on restart. Existing accounts only need their username and password.

If you start the JAR directly, supply a private `DEVINTEL_REGISTRATION_CODE` to enable registration. Leaving it unset disables registration for that process. If you supply it before running the PowerShell launcher, the launcher uses your value without printing it.

Choose **Import project → Select bundled order example → Import project**. Ask **“Explain OrderDao.lookup”** to see your first result.

Press **Ctrl+C** to stop. Next time, start PostgreSQL and Ollama, then run this from the project folder.

```powershell
.\Start-DevIntel.ps1
```

## Workspace access

- DevIntel listens on the local computer. Each account has its own source index. Importing another project replaces only that account’s index.
- When upgrading from the single-user version, import your project again after signing in. Older rows stay unassigned in PostgreSQL so no new account inherits them. Do not rerun the database setup script.
- The local folders under `SOURCE_ROOT`, the read-only business database and the incident monitor are shared. Only give accounts to people who should have access to all three. Use a dedicated source folder without secrets.
- **New question** clears the conversation. **Sign out** closes the session. Tabs in one browser profile share a login. Use separate browser profiles for simultaneous accounts.

## Monitor a running service

Importing source reads files without launching the project or contacting the API routes it declares. To check an application you control, start it separately and verify that it exposes a read-only health endpoint. For example, if Orders listens on port 8081, run the following in the DevIntel terminal.

```powershell
$env:MONITOR_ENDPOINTS = "Orders=http://127.0.0.1:8081/actuator/health"
.\Start-DevIntel.ps1
```

Configure one to three comma-separated `Name=URL` entries on localhost or 127.0.0.1. DevIntel sends one GET per endpoint per round and waits 15 seconds after each round. A pass means the endpoint returned HTTP 2xx. The monitor ignores the body and does not follow redirects. Results apply to those endpoints across all workspaces. Remove the variable with `Remove-Item Env:MONITOR_ENDPOINTS` and restart to return to sample incidents.

Run functional and load tests separately in an authorized test environment with synthetic data. A health check cannot establish throughput or validate business operations.

## Follow a request through the Java code

### Import a project

Open [SourceServiceImpl.importSources](src/main/java/devintel/service/impl/SourceServiceImpl.java) first. Folder, GitHub and ZIP imports all reach this method.

1. [ProjectReader](src/main/java/devintel/util/ProjectReader.java) reads eligible files without running them. [SourceParser.parse](src/main/java/devintel/service/impl/SourceParser.java) extracts Java declarations and keeps other files as searchable text.
2. [DeclarationEmbeddings](src/main/java/devintel/service/impl/DeclarationEmbeddings.java) optionally encodes Java declarations. If a batch fails, the import discards partial vectors so every file remains equally searchable by text.
3. [SourceIndexWriter.replace](src/main/java/devintel/service/impl/SourceIndexWriter.java) locks the signed-in account, deletes that account’s previous index and saves the replacement in one transaction. A failed insert rolls back the deletion. Parsing and model calls finish before the lock is acquired.

### Ask about code and data together

Import the bundled order example. With the sample database loaded, ask **“Explain OrderDao.lookup and show rm_asset_master where asset_id = 100245”**. You should see the Java source reference and a row for `node-245`.

| Step | Open this method | What to look for |
| --- | --- | --- |
| 1 | [ChatController.ask](src/main/java/devintel/controller/ChatController.java) | Receives `POST /api/chat`. Spring validates the question before the controller forwards it. |
| 2 | [ChatSession.ask](src/main/java/devintel/service/ChatSession.java) | Takes the previous topic and keeps one question in flight per browser session. |
| 3 | [ProjectChatImpl.ask](src/main/java/devintel/service/impl/ProjectChatImpl.java) | Chooses the handler. A project follow-up must match the current import revision. |
| 4 | [ProjectQuestions.answer](src/main/java/devintel/service/impl/ProjectQuestions.java) | Splits the request into a source question and a record lookup. A `Code:` prefix keeps the entire request in source search. |
| 5 | [CodeQuestions.answer](src/main/java/devintel/service/impl/CodeQuestions.java) | Locates `OrderDao.lookup` and attaches excerpts from the signed-in user’s project. |
| 6 | [RecordLookup.find](src/main/java/devintel/service/impl/RecordLookup.java) | Resolves references such as “this table” and checks which tables are available in the configured database. |
| 7 | [SqlServiceImpl.runReadRequest](src/main/java/devintel/service/impl/SqlServiceImpl.java) | Verifies names and requested operations. Simple lookups use a parser. For other questions, the model can suggest a plan. A preview ends here. |
| 8 | [SqlCompiler.compile](src/main/java/devintel/validation/SqlCompiler.java) and [PostgresDao.execute](src/main/java/devintel/dao/impl/PostgresDao.java) | Build parameterized SQL and bind `100245` as a value. The reader checks database privileges, enforces a five-second statement timeout and returns up to 100 rows. |

[ProjectQuestions.readRecords](src/main/java/devintel/service/impl/ProjectQuestions.java) combines the two results. Source citations explain the code. Only the database supplies row values. If the lookup fails after the source is found, the reply retains the evidence, includes a warning and clears the follow-up topic.

Try **“Give me data of this table”** immediately after a successful lookup. Then choose **New question** and repeat it. DevIntel should ask for a table name. [LiveTest.projectConversation](src/test/java/devintel/LiveTest.java) checks this behavior across sessions and after a fresh import.

### Operate an existing installation

- Before the first upgrade, stop DevIntel and back up the `devintel` database containing accounts and imported code. Keep the backup outside `SOURCE_ROOT`. Do not rerun `db/setup.sql`.
- Confirm `spring.datasource.url` points to the workspace database. Flyway records the previous schema at version 0 and applies [the first migration](src/main/resources/db/migration/V1__workspace_accounts_and_source.sql). On a new database it creates the schema directly. Hibernate then validates the mappings. The reader database stays separate. Restrict access to PostgreSQL logs and backups because they can contain imported code.
- During an import, two writes to the same account run one at a time. The last committed replacement becomes active. In chat, HTTP 409 means another operation is in progress. For an unexpected server failure, match the reference in the response with `reference=` in the application log.
- Keep this configuration on a trusted machine. The source folder, business database permissions and monitors are shared between accounts. Before offering access to unrelated users, isolate those resources, put login behind HTTPS with rate limiting and test backup restoration and capacity in the deployment environment.

## Verification

Run `mvn clean package` with JDK 21. The default suite uses an in-memory database and local HTTP fixtures. It covers login, account isolation, concurrent imports, rollback, citation checks and SQL validation.

For the optional integration suites, use a disposable workspace database and the seeded assets database. Set `DEVINTEL_PASSWORD` and `TARGET_PASSWORD` in the test process. The HTTP suites also require a running DevIntel instance with the sample incidents, a test account and `INTERVIEW_USERNAME` and `INTERVIEW_PASSWORD` in the test process. Import the Java sources from [the tested HelpDesk revision](https://github.com/pranitrathod/HelpDesk/tree/653734f22eecc4983268fb99f760b7e6b2a9e4d3/helpdesk-platform/src/main/java) under that account.

```powershell
mvn "-Dlive=true" "-Dtest=LiveTest" test
mvn "-Dinterview=true" "-DinterviewPort=8080" "-Dtest=ChatHttpTest,InterviewTest" test
```

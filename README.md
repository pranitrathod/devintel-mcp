# DevIntel 2.0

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
git clone --single-branch -b feature/devintel-accounts https://github.com/pranitrathod/devintel-mcp.git DevIntel
cd DevIntel
ollama pull qwen2.5-coder:3b
```

If you already have DevIntel, open PowerShell in the project folder and run `git pull --ff-only` on this branch. You can skip the model download if it is already installed.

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

## Verification

Run `mvn test` with JDK 21. The default tests use an in-memory account database and local HTTP fixtures. The opt-in interview tests use a separate running instance with seeded assets. Set `INTERVIEW_USERNAME` and `INTERVIEW_PASSWORD` for a test account and import the HelpDesk fixture under that account before running the full interview suite.

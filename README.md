# DevIntel 2.0

## What is DevIntel for?

DevIntel helps developers understand an unfamiliar project. You can ask how a feature works, look up database records and check which services are failing from one browser window.

For example, ask **“How does the app find an order?”** DevIntel can show the Java methods involved and point you to the lines where the database query is written.

## Architecture

DevIntel runs as one Spring Boot application on your computer. It serves the web page and handles your questions.

```mermaid
flowchart TD
    A["Browser"] --> B["Spring Boot application"]
    B --> C["Code search"]
    B --> D["Database lookup"]
    B --> E["Incident monitor"]
    C --> F[("PostgreSQL · saved code")]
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
4. **Monitor services.** The app checks services regularly and logs changes. It starts with three simulated checks so you can explore failures without running extra services.

## Install and run on Windows

### 1. Install the tools

Install JDK 21, Maven 3.9 or newer, Git, PostgreSQL 16 or newer with `psql`, and Ollama. Start PostgreSQL and Ollama, then open PowerShell.

### 2. Download DevIntel and the AI model

```powershell
git clone --single-branch -b feature/devintel-code-sql-intelligence https://github.com/pranitrathod/devintel-mcp.git DevIntel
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

Choose **Import project → Select bundled order example → Import project**. Ask **“Explain OrderDao.lookup”** to see your first result.

Press **Ctrl+C** to stop. Next time, start PostgreSQL and Ollama, then run this from the project folder.

```powershell
.\Start-DevIntel.ps1
```

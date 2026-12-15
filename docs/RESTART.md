# Run DevIntel again on Windows

This guide assumes you already set up PostgreSQL and Ollama. For a new machine, follow [first-time setup](../README.md#run-on-windows). The app binds to localhost. Keep it private and use fictional or approved data.

## Save a tested build today

Open PowerShell in your existing clone. Stop the previous application with Ctrl+C first. Check that the current branch is `feature/devintel-code-sql-intelligence` before pulling.

```powershell
Set-Location 'G:\DevIntell-2.0\DevIntelAI'
git branch --show-current
git pull --ff-only
.\Start-DevIntel.ps1 -Build -CheckOnly
git rev-parse HEAD | Set-Content .runtime\revision.txt
ollama list | Set-Content .runtime\models.txt
```

The build runs Maven tests and saves the executable JAR and its SHA-256 checksum in `.runtime`. Keep this folder with the repository, including the example Java sources. A fresh clone excludes the saved JAR. Keep both database passwords in a password manager. Preserve your installed model files and the existing `OLLAMA_MODELS` location on your project drive. The checksum checks for file changes. It does not authenticate a download.

## Start in six months

1. Start Ollama Desktop. If you use the command line instead, keep `ollama serve` running in another window.
2. Run these commands in PowerShell.

```powershell
Set-Location 'G:\DevIntell-2.0\DevIntelAI'
Get-Service -Name '*postgres*'
.\Start-DevIntel.ps1 -CheckOnly
.\Start-DevIntel.ps1
```

Enter the **devintel_app** and **asset_reader** passwords if prompted. Wait for **Started DevIntel**, then open [localhost:8080](http://localhost:8080). Stop with Ctrl+C. The normal launch uses the saved build without fetching code, invoking Maven, pulling models or running database setup. Use the same database and matching source checkout. Rebuild only when deliberately upgrading.

The launcher checks Java 21, the saved build, the local PostgreSQL port, the app port and the Ollama model list. It cannot verify passwords, data or answer quality in advance. Run these checks the day before your interview.

| In the app | Expected result |
| --- | --- |
| Ask “How was DevIntel built?” | A concise architecture explanation with links to bundled code |
| Ask “General: Explain a Java record in one sentence” | A fresh response from local Ollama |
| Open Database explorer and refresh | The configured reader can see the expected schema |
| Ask “Show asset 100245” | One row containing node-245 when using the supplied assets |
| Open Incident monitor | Synthetic checks show two failures and one pass initially. Retry with valid inputs, then run the failure scenario again. HTTP mode displays endpoint results and hides both controls. |

For a source walkthrough, first check the active project. Importing replaces the shared index. With the default source root, select the bundled order example and ask “Explain OrderDao.lookup and show rm_asset_master where asset_id = 100245”. Expand the code reference and SQL parameters. The example uses fictional records. A matching table name cannot prove which code wrote a row.

## Recovery

- If PostgreSQL is stopped, start its service in Windows Services. Check the installed name first. For the existing PostgreSQL 19 installation, an administrator can run `Start-Service -Name postgresql-x64-19`. Do not rerun `db/setup.sql` on an existing database.
- For missing models, compare `ollama list` with `.runtime\models.txt`. Check the model directory before downloading again. The default is `ollama pull qwen2.5-coder:3b`. Only embeddings need `all-minilm`.
- If port 8080 is busy, check whether DevIntel is already running. To choose another port, set `$env:SERVER_PORT = '8085'` before launch.
- If PowerShell blocks scripts, respect your device policy. With the two password environment variables set as in the README, run `java -jar .runtime\devintel.jar` after checking the saved hash with `Get-FileHash`. This skips the launcher checks.
- If the saved build is lost, inspect `.runtime\revision.txt` from your backup, use a separate checkout of that commit and rebuild with Maven. Keep your original project folder intact.
- With no internet, use a local source folder. GitHub imports and external weather lookups need network access.

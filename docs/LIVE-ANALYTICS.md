# Live questions in DevIntel

Start the [local stack](LOCAL-SETUP.md), open [Ask DevIntel](http://localhost:4200/#ask) and enter your analyst token. The public dashboard needs no credentials for gateway metrics.

| Ask | Source |
| --- | --- |
| List connected tables | Reporting catalog allowed for your role |
| Show traffic by route in the last 15 minutes | Measured gateway HTTP requests |
| Which service experienced the highest failure rate between 8 AM and 10 AM yesterday? | service_events when configured, otherwise only the gateway |
| Count rows in gateway_samples | Retained H2 request samples |
| Count documents by status | PostgreSQL runbook indexing state |
| Show chunks per document | PostgreSQL left join including documents with zero chunks |
| Show columns in orders table | Metadata for an approved reporting view named orders |
| What are the data in orders table? | Up to ten rows from that view |
| Which tables does POST /api/knowledge/documents write to? | Java source snapshot |

Queries run at submission. **Update every 15 seconds** repeats a query while the tab is visible. Each result shows its source and read time. Times default to Asia/Kolkata, configurable with ANALYTICS_ZONE. Windows include the start and exclude the end. The default is the past hour. Relative windows support up to seven days. Use a date like 2026-12-10 or yesterday for historical queries. Overnight windows start on the specified day.

Failure percentage is HTTP 5xx responses divided by all requests in the window. Check the denominator before comparing rates. Average latency uses milliseconds. The gateway keeps 5,000 selected requests in memory and resets on restart. Missing samples do not prove health. Health Replay is synthetic and does not populate these queries.

## Connect your own PostgreSQL measurements

This is optional. Ask an operator to expose only safe fields through named views in the devintel_reports schema. Give a dedicated login USAGE on that schema and SELECT on those specific views only. Do not use a database owner. Use verified TLS when crossing hosts. The example assumes an existing request log with one completed request per row. Adjust its name and columns to your schema.

```sql
CREATE SCHEMA IF NOT EXISTS devintel_reports;
CREATE VIEW devintel_reports.service_events AS
SELECT service, observed_at, status_code, elapsed_us FROM public.request_log;
GRANT USAGE ON SCHEMA devintel_reports TO devintel_reader;
GRANT SELECT ON devintel_reports.service_events TO devintel_reader;
```

Use a service label, timestamptz, HTTP status integer and elapsed microseconds. Index the underlying timestamp for range scans. For additional tables, create a view for each approved projection. Every field in an approved view is visible to analysts. Exclude secrets, bodies, personal data and large objects. Use lowercase identifiers with at most 24 columns per view.

Set these environment variables in the same PowerShell session as DEVINTEL_TOKEN. The example uses a local database reachable from Docker Desktop.

```powershell
$env:REPORTS_URL = "jdbc:postgresql://host.docker.internal:5432/your_database"
$env:REPORTS_USER = "devintel_reader"
$env:REPORTS_PASSWORD = [System.Net.NetworkCredential]::new("", (Read-Host "Reader password" -AsSecureString)).Password
$env:REPORTS_VIEWS = "service_events"
docker compose -f compose.yaml -f compose.models.yaml up -d --build
```

Supply additional approved views as a comma-separated list. The gateway checks the view catalog, uses a separate read-only pool of at most three connections and sets a four-second statement timeout. Generic previews have no guaranteed order and truncate cells to 256 characters. Counts include all rows visible through the view.

## Demonstrate freshness

1. Ask for a count of gateway_samples.
2. Open Code explorer in another tab and reload it. Return and refresh the count. Below capacity, new measured requests increase it.
3. Ask for chunks per document. Upload a new runbook in Knowledge and repeat the question after indexing. Find its actual title and chunk count.
4. Use **Ask runbooks with AI** to retrieve evidence via MCP and Ollama. Review citations before relying on a draft. Use **Explain with AI** for retrieved Java facts. Reindex imported repositories after source changes.

Analytics uses a bounded question grammar and SQL projections. The model cannot execute arbitrary SQL or see result rows. Unsupported questions may need rephrasing. The service cannot see unconnected databases, reconstruct unrecorded traffic or establish causality from a correlated spike.

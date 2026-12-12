# Run a measured incident locally

Run three Spring Boot processes in Docker Desktop with one request path. Checkout calls orders, which calls inventory. A stock lookup holds one of two permits for 200 ms. There is no hardcoded failure percentage. Real contention at the semaphore causes an immediate HTTP 503. Orders and checkout translate downstream failures into HTTP 502.

The workload and stock data are synthetic. The HTTP responses, trace IDs, handler durations and recovery checks are measured. This is an isolated exercise, never a production health indicator.

## Start on Windows

From the repository root on the feature/incident-intelligence branch, start Docker Desktop in Linux container mode. Keep the same PowerShell window open. Use an existing analyst token if you already have one. The final command copies the token to your clipboard so you can paste it into the dashboard. Keep the token private.

```powershell
if (!$env:DEVINTEL_TOKEN) {
  $env:DEVINTEL_TOKEN = [guid]::NewGuid().ToString("N") + [guid]::NewGuid().ToString("N")
}
$files = @("-f", "compose.yaml", "-f", "compose.models.yaml", "-f", "compose.lab.yaml")
docker compose @files up -d ollama
docker compose @files exec -T ollama ollama pull nomic-embed-text
docker compose @files exec -T ollama ollama pull qwen2.5:3b
docker compose @files build inventory
docker compose @files up -d --build
docker compose @files ps
Set-Clipboard -Value $env:DEVINTEL_TOKEN
```

On a lower-memory machine set `$env:CHAT_MODEL = "qwen2.5:0.5b"` before startup and pull that model in place of the 3B model. The small model can produce weaker drafts. The traffic exercise itself does not call the model.

On Linux or macOS use the [local setup](LOCAL-SETUP.md) token and model instructions. Include `-f compose.lab.yaml` after the other two files and build inventory before starting the stack. All three services run separate JVMs from the same image with different profiles.

## Demonstrate it in three minutes

1. Open [Traffic lab](http://localhost:4200/#lab) and paste the analyst token in the header. Select **1** and **Run traffic**. Check the measured baseline, burst and recovery.
2. Select **12** and run again. Compare failure counts and latency. Select a failed 502 request. Follow the shared trace ID through checkout and orders to inventory. Look for 503 and capacity_rejected. Each service has its own span ID.
3. Select **Recovery** to verify the three checks after the burst. A run can retain a high incident severity after traffic has recovered. Each phase card describes just that phase.
4. Open **Investigate incident**. Inspect the trace evidence, impact graph and next check. Only runs meeting the correlation rules appear in incident history. **View report** opens the evidence report.
5. For AI, add [the inventory runbook](../examples/inventory-runbook.txt) in Knowledge and wait for READY. Open the LAB incident again and choose **View report → Generate AI RCA**. Compare the draft to the referenced events and retrieved text. A citation check cannot verify causal reasoning.
6. In Ask DevIntel, enter **Which lab service had the highest failure rate in the last 15 minutes?** Look at the request counts. All three services may tie because failures propagate. Trace evidence distinguishes the rejected stock lookup from its upstream symptoms.

## Limits and troubleshooting

- Only the local lab Compose overlay enables traffic generation. The workloads have no published ports. The gateway calls a configured checkout URL. Users can choose 1 to 16 concurrent requests and cannot provide arbitrary targets. Only one run per gateway instance is allowed at a time.
- Each run makes three sequential baseline requests, a concurrent burst, then three sequential recovery requests. It collects measurements from instrumented HTTP responses using W3C trace propagation through Micrometer and OpenTelemetry. The bars show inclusive handler time. They are not a full OTLP trace export. Phase p95 uses nearest rank. With few samples it is effectively the maximum.
- The gateway keeps the last 30 runs in H2 until restart. Replaying the same idempotency key and burst reuses a completed run within this retention window. A Redis outage can be retried without repeating that load. An interrupted run before commit can repeat traffic. Triggered incidents enter the existing Redis history with a 24-hour TTL.
- A missing service or incomplete trace fails the run. Inspect `docker compose @files logs --tail 60 checkout orders inventory ai-gateway`. A 403 means the gateway and header tokens need to match. Reopen the lab after the gateway finishes starting.
- Run `python scripts/lab-check.py` for a control, burst, retry and analytics test. Set LAB_VERIFY_AI=true to also index a test runbook and check retrieval and generation. Run `docker compose @files down` to stop the stack while preserving named volumes.

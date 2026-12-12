# Hiring-manager walkthrough

Allow about three minutes. Open [DevIntel](https://devintel-ops-pranit.onrender.com) before the interview so the free instance can wake up.

Start in **Live traffic**. Choose **Analyze logs** and submit a sanitized line such as `2026-12-12T03:30:00Z | LOG | checkout | deadlock detected`. Return to Live traffic. The Log analysis count reflects completed HTTP requests. In Ask DevIntel, trace GET /api/ai/telemetry/live to the gateway_samples table. Select Incidents to open the synthetic scenario.

### 0:00 — Investigate an alert

“INC-1042 is a synthetic checkout incident. The highest recorded p95 is 1,840 ms. I want to know which signals support a connection pool hypothesis and which customers might be affected.”

Click **orders**. Read the deployment, utilization metric and connection failure in time order. Click **Show evidence** under the first hypothesis. The deployment disappears because it contributes no signature match. Explain why a nearby release is insufficient evidence for rollback.

### 0:40 — Challenge the finding

Open **View report** and select **orders** under the missing-service experiment. The alert drops to NORMAL when the detector loses that source. Checkout and gateway still show timeouts. Explain how a monitoring outage can hide a real incident. Recommend checking telemetry freshness independently before clearing an alert. Export the evidence.

### 1:20 — Compare incidents

Close the report, open **INC-1021** from similar history, then select **INC-1038**. Contrast repeated database pressure with consumer lag. Explain why matching a generic downstream timeout alone can return an irrelevant historical case.

### 1:50 — Walk through the code

Open **Code explorer**, find **CaseController**, and inspect the API mapping and scoped calls. Select **CaseServiceImpl**, then **Correlation** under dependencies. Review reverse dependencies and the routes that might need regression tests. Explain that this graph is derived from Java source while the incident graph comes from service links.

### 2:30 — Explain reliability and AI

“In the full stack, simultaneous retries use a single Redis operation. Kafka delivery can repeat, so the worker checks document state under a row lock. Spring AI retrieves runbook evidence through MCP before drafting an RCA. I review the draft against its sources before making any change.”

For a live model demonstration start the local stack first. Upload the synthetic HikariCP runbook, wait for READY and generate a draft from INC-1042. Expand the retrieved evidence. Compare one recommendation with the original text. If the model is unavailable, show the evidence export and explain the dependency failure. The public replay has model access disabled.

### Additional walkthrough — overnight traffic and code tracing

1. Open [Service health](https://devintel-ops-pranit.onrender.com/#health). Select the 10 PM baseline and then the 9:09 AM peak. Orders moves from 80 to 960 requests per second. Its pool is full, but catalog stays healthy. Select checkout to compare downstream symptoms.
2. Open INC-1042. Compare the 03:32:30 UTC deployment with the 03:36:10 UTC connection pool signal. The service health view uses IST, so these are 9:02:30 and 9:06:10 AM. Both traffic and the release deserve investigation. Check recovery at 9:14 AM.
3. Open [Ask DevIntel](https://devintel-ops-pranit.onrender.com/#ask). Compare GET and POST on /api/knowledge/documents. Follow the JPA mappings to DocumentEntity and OutboxEntity and the repository calls in JpaKnowledgeDao.java. Explain why an asynchronous worker's later writes do not appear on the upload request path.

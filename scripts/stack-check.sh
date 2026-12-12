#!/usr/bin/env bash
set -euo pipefail
export COMPOSE_FILE=compose.yaml:compose.models.yaml
export CHAT_MODEL=${CHAT_MODEL:-qwen2.5:0.5b}
export DEVINTEL_TOKEN=${DEVINTEL_TOKEN:-$(openssl rand -hex 32)}
docker compose up -d ollama postgres kafka redis
for model in nomic-embed-text "$CHAT_MODEL"; do
  for attempt in 1 2 3; do
    docker compose exec -T ollama ollama pull "$model" && break
    if [ "$attempt" = 3 ];then exit 1;fi
    sleep 5
  done
done
# CI-only synthetic records use an isolated Compose project and a SELECT-only reader.
if [[ "${GITHUB_ACTIONS:-}" == true ]]; then
  export REPORTS_URL=jdbc:postgresql://postgres:5432/devintel
  export REPORTS_USER=ci_reports
  export REPORTS_PASSWORD=$(openssl rand -hex 24)
  export REPORTS_VIEWS=service_events
  docker compose exec -T postgres psql -U devintel -d devintel -v ON_ERROR_STOP=1 -v pwd="$REPORTS_PASSWORD" <<'SQL'
CREATE ROLE ci_reports LOGIN PASSWORD :'pwd';
CREATE SCHEMA devintel_reports;
CREATE TABLE public.ci_events(service text,observed_at timestamptz,elapsed_us bigint,status_code int,private_text text);
INSERT INTO public.ci_events VALUES ('ci-a',now()-interval '1 minute',1000,500,'private'),('ci-b',now()-interval '1 minute',1000,200,'private');
CREATE VIEW devintel_reports.service_events AS SELECT service,observed_at,elapsed_us,status_code FROM public.ci_events;
GRANT USAGE ON SCHEMA devintel_reports TO ci_reports;
GRANT SELECT ON devintel_reports.service_events TO ci_reports;
SQL
fi
if [[ "${GITHUB_ACTIONS:-}" == true || "${VERIFY_LAB:-}" == true ]]; then
  export COMPOSE_FILE="$COMPOSE_FILE:compose.lab.yaml"
  docker compose build inventory
fi
docker compose up -d --build knowledge-service mcp-server ai-gateway
curl --retry 35 --retry-delay 3 --retry-all-errors -fsS http://localhost:8083/actuator/health
python3 scripts/smoke.py
python3 - <<'PYTHON'
import json, os, urllib.request, urllib.error
base = "http://localhost:8083/api/ai/"
headers = {"Authorization": "Bearer " + os.environ["DEVINTEL_TOKEN"], "Content-Type": "application/json"}
for table in ("documents", "chunks", "ingestion_outbox", "ingestion_dead_letters"):
    body = json.dumps({"question": f"What are the data in {table} table?"}).encode()
    req = urllib.request.Request(base+"tables/ask", data=body, headers=headers)
    preview = json.load(urllib.request.urlopen(req, timeout=10))
    assert preview["table"] == table
    assert preview["rows"] or table == "ingestion_dead_letters"
    assert all(not set(row).intersection({"body","embedding","payload","failure"}) for row in preview["rows"])
req = urllib.request.Request(base+"chat", data=body, headers=headers)
assert json.load(urllib.request.urlopen(req, timeout=10))["tool"] == "table_preview"
for req in [urllib.request.Request(base+"tables/ask", data=body, headers={"Content-Type":"application/json"}),
            "http://localhost:8081/api/knowledge/tables/documents?limit=1"]:
    try:
        urllib.request.urlopen(req, timeout=10)
        raise AssertionError("Preview allowed without analyst token")
    except urllib.error.HTTPError as error:
        assert error.code == 403
def ask(prompt, path="tables/ask"):
    req = urllib.request.Request(base+path, data=json.dumps({"question":prompt}).encode(), headers=headers)
    return json.load(urllib.request.urlopen(req, timeout=15))

assert ask("Count rows in documents")["rows"][0]["row_count"] >= 1
assert any(row["status"]=="READY" for row in ask("Count documents by status")["rows"])
assert any(row["chunks"]>0 for row in ask("Show chunks per document")["rows"])
if os.environ.get("GITHUB_ACTIONS")=="true":
    import subprocess
    assert {r["column"] for r in ask("Show columns in service_events table")["rows"]}=={"service","status_code","observed_at","elapsed_us"}
    assert "private_text" not in ask("Show data in service_events table")["rows"][0]
    q="Which service experienced the highest failure rate in the last 15 minutes?"
    first=ask(q)["rows"]
    assert first[0]["service"]=="ci-a" and first[0]["failure_pct"]==100
    subprocess.run(["docker","compose","exec","-T","postgres","psql","-U","devintel","-d","devintel","-v","ON_ERROR_STOP=1","-c",
        "INSERT INTO public.ci_events VALUES ('ci-a',now()-interval '1 minute',2000,200,'private')"],check=True)
    assert ask(q)["rows"][0]["failure_pct"]==50
    assert ask(q,"chat")["tool"]=="table_preview"
    print("Verified the same prompt against changed PostgreSQL events")
print("PostgreSQL table previews and access checks passed")
PYTHON
python3 - <<'PY'
import json,os,urllib.request
req=urllib.request.Request("http://localhost:8083/api/ai/cases/INC-1042/rca",data=b"",headers={"Authorization":"Bearer "+os.environ["DEVINTEL_TOKEN"]})
response=json.load(urllib.request.urlopen(req,timeout=200))
assert "search_documents" in response["tool"]
assert "HikariCP" in response["evidence"] and response["answer"].strip() and response["answer"]!="No model response"
assert response["citationReview"]
print("Citation audit",response["citationReview"])
print("RCA generated with retrieved evidence",len(response["answer"]))
PY
python3 - <<'PY'
import json,os,urllib.request
base="http://localhost:8083/api/ai/code"
graph=json.load(urllib.request.urlopen(base))
facts=[json.dumps(f)[:900] for f in graph["evidence"] if f["owner"]=="JpaKnowledgeDao" and f["method"] in ("insertDocument","enqueue")]
assert facts and any("documents" in f for f in facts) and any("ingestion_outbox" in f for f in facts), facts
req=urllib.request.Request(base+"/explain",data=json.dumps({"question":"Which tables do insertDocument and enqueue write to?", "facts":facts}).encode(),headers={"Content-Type":"application/json","Authorization":"Bearer "+os.environ["DEVINTEL_TOKEN"]})
result=json.load(urllib.request.urlopen(req,timeout=180))
assert result["answer"].strip() and any("ingestion_outbox" in f for f in result["retrieved"])
print("Code retrieval and generation passed",len(result["answer"]))
PY

if [[ "${GITHUB_ACTIONS:-}" == true || "${VERIFY_LAB:-}" == true ]]; then
  LAB_VERIFY_AI=true python3 scripts/lab-check.py
fi

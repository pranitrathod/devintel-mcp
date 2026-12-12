"""Real HTTP smoke test against an opt-in, local lab only."""
import json, os, uuid, urllib.request, urllib.error
from collections import defaultdict

api = "http://127.0.0.1:8083/api/ai/"
token = os.environ["DEVINTEL_TOKEN"]

def call(path, key=None, expected=200, authorized=True, body=None):
    headers = {"Content-Type": "application/json"}
    if key:
        headers["Idempotency-Key"] = key
    if authorized:
        headers["Authorization"] = "Bearer " + token
    data = json.dumps(body).encode() if body is not None else b"" if key else None
    req = urllib.request.Request(api+path, data=data, headers=headers)
    try:
        with urllib.request.urlopen(req,timeout=180) as response:
            assert response.status == expected
            return json.load(response)
    except urllib.error.HTTPError as error:
        if error.code != expected:
            raise
        return None

assert call("lab/enabled") is True
path = "lab/runs?burst="
call(path+"12",str(uuid.uuid4()),403,False)
call(path+"17",str(uuid.uuid4()),400)
control = call(path+"1",str(uuid.uuid4()))
assert len(control["measurements"])==21
assert all(row["hop"]["statusCode"]==200 for row in control["measurements"])
key = str(uuid.uuid4())
run = call(path+"12",key)
by_trace = defaultdict(dict)
for item in run["measurements"]:
    hop = item["hop"]
    by_trace[hop["traceId"]][hop["service"]] = hop
    if item["phase"] != "BURST":
        assert hop["statusCode"]==200
assert len(by_trace)==18
rejected=0
for trace, services in by_trace.items():
    assert len(trace)==32 and set(services)=={"checkout","orders","inventory"}
    assert len({h["spanId"] for h in services.values()})==3
    if services["inventory"]["statusCode"]==503:
        assert services["inventory"]["signal"]=="capacity_rejected"
        assert services["orders"]["statusCode"]==services["checkout"]["statusCode"]==502
        rejected+=1
assert 0 < rejected < 12
incident=run["incident"]
assert incident["synthetic"] and incident["severity"]=="SEV 1"
assert incident["investigation"]["hypotheses"][0]["cause"]=="Inventory concurrency limit reached"
assert set(incident["exposed"])=={"checkout","orders","inventory"}
assert call(path+"12",key)==run
call(path+"1",key,409)
assert sum(c["incident"]["id"]==incident["id"] for c in call("cases")["cases"])==1
print("Trace propagation, baseline, saturation, recovery and replay passed.", rejected, "rejections out of 12",flush=True)
q={"question":"Which lab service had the highest failure rate in the last 15 minutes?"}
call("tables/ask",body=q,expected=403,authorized=False)
stats=call("tables/ask",body=q)
assert stats["table"]=="lab_samples" and len(stats["rows"])==3
assert all(r["requests"]>=25 and r["failures"]>=rejected for r in stats["rows"])
print("Analyst traffic query verified on all three services")

if os.environ.get("LAB_VERIFY_AI")=="true":
    import time
    from pathlib import Path
    knowledge="http://127.0.0.1:8081/api/knowledge/documents"
    text=(Path(__file__).resolve().parents[1]/"examples/inventory-runbook.txt").read_text()
    request=urllib.request.Request(knowledge,data=json.dumps({"title":"Inventory concurrency","text":text}).encode(),
                                   headers={"Content-Type":"application/json"})
    document=json.load(urllib.request.urlopen(request,timeout=15))["id"]
    for _ in range(90):
        docs=json.load(urllib.request.urlopen(knowledge,timeout=10))
        status=next((d["status"] for d in docs if d["id"]==document),None)
        if status=="READY":break
        if status=="FAILED":raise RuntimeError("Runbook indexing failed")
        time.sleep(2)
    else:
        raise RuntimeError("Runbook indexing timed out")
    draft=call("cases/"+incident["id"]+"/rca",body={})
    assert "search_documents" in draft["tool"] and draft["answer"].strip()
    assert document in draft["evidence"] and "capacity_rejected" in draft["evidence"]
    print("Generated lab RCA with retrieved inventory runbook.",draft["citationReview"])

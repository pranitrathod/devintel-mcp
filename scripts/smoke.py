import json, time, urllib.request
from pathlib import Path

def request(url, body=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(url, data=data, headers={"Content-Type":"application/json"})
    with urllib.request.urlopen(req, timeout=180) as res:
        return json.load(res)

base = "http://localhost:8081/api/knowledge"
text = (Path(__file__).resolve().parents[1]/"examples/hikari-runbook.txt").read_text()
id = request(base+"/documents", {"title":"HikariCP troubleshooting", "text":text})["id"]
for _ in range(120):
    item = next((d for d in request(base+"/documents") if d["id"]==id),None)
    if item and item["status"]=="READY": break
    if item and item["status"]=="FAILED": raise RuntimeError("Ingestion failed")
    time.sleep(2)
else: raise RuntimeError("Indexing timed out")
hits = request(base+"/search", {"query":"HikariCP connection timeouts", "topK":5})
assert any(h["documentId"]==id for h in hits), hits
result = request("http://localhost:8083/api/ai/chat", {"question":"What causes HikariCP connection timeouts?"})
assert result["answer"] and "search_documents" in result["tool"]
print(json.dumps(result,indent=2))

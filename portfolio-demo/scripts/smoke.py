import base64
import getpass
import os
import json
import time
import urllib.request
from pathlib import Path

password = os.environ.get("DEVINTEL_SMOKE_PASSWORD") or getpass.getpass("DevIntel password: ")
auth = base64.b64encode(("devintel:" + password).encode()).decode()
base = "http://localhost:4200"

def request(path, body=None):
    data = None if body is None else json.dumps(body).encode()
    headers = {"Content-Type": "application/json", "Authorization": "Basic " + auth}
    req = urllib.request.Request(base + path, data=data, headers=headers)
    with urllib.request.urlopen(req, timeout=180) as response:
        return json.load(response)

knowledge = "/api/knowledge"
text = (Path(__file__).resolve().parents[1] / "examples/hikari-runbook.txt").read_text()
doc_id = request(knowledge + "/documents", {"title": "HikariCP troubleshooting", "text": text})["id"]
for _ in range(120):
    item = next((d for d in request(knowledge + "/documents") if d["id"] == doc_id), None)
    if item and item["status"] == "READY":
        break
    if item and item["status"] == "FAILED":
        raise RuntimeError("Ingestion failed")
    time.sleep(2)
else:
    raise RuntimeError("Indexing timed out")
hits = request(knowledge + "/search", {"query": "HikariCP connection timeouts", "topK": 5})
assert any(h["documentId"] == doc_id for h in hits), hits
result = request("/api/ai/chat", {"question": "What causes HikariCP connection timeouts?"})
assert result["answer"] and "search_documents" in result["tool"]
assert any(h["documentId"] == doc_id for h in json.loads(result["evidence"])), result
print(json.dumps(result, indent=2))

"""Verify the portfolio MCP protocol and exact class inventory against a running server."""
import json
import sys
import urllib.request

url = (sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080").rstrip("/") + "/mcp"
session = None
protocol = "2025-11-25"
request_id = 0

def rpc(method, params, notification=False):
    global session, protocol, request_id
    request_id += 1
    data = {"jsonrpc": "2.0", "method": method, "params": params}
    if not notification:
        data["id"] = request_id
    headers = {"Content-Type": "application/json", "Accept": "application/json, text/event-stream"}
    if method != "initialize":
        headers["MCP-Protocol-Version"] = protocol
    if session:
        headers["Mcp-Session-Id"] = session
    req = urllib.request.Request(url, json.dumps(data).encode(), headers)
    with urllib.request.urlopen(req, timeout=45) as response:
        session = response.headers.get("Mcp-Session-Id", session)
        if notification:
            return None
        raw = response.read().decode()
        if "text/event-stream" in response.headers.get("Content-Type", ""):
            raw = next(line[5:].strip() for line in raw.splitlines()
                       if line.startswith("data:") and ('"result"' in line or '"error"' in line))
    result = json.loads(raw)
    assert "error" not in result, result
    return result["result"]

def hits(obj):
    if isinstance(obj, str):
        try:
            return hits(json.loads(obj))
        except json.JSONDecodeError:
            return []
    if isinstance(obj, list):
        return [hit for item in obj for hit in hits(item)]
    if isinstance(obj, dict):
        assert not obj.get("isError"), obj
        if "documentId" in obj and "similarity" in obj:
            return [obj]
        for key in ("content", "text", "structuredContent"):
            if key in obj:
                return hits(obj[key])
    return []

protocol = rpc("initialize", {"protocolVersion": protocol, "capabilities": {},
                             "clientInfo": {"name": "portfolio-smoke", "version": "1"}})["protocolVersion"]
rpc("notifications/initialized", {}, notification=True)
tools = {tool["name"] for tool in rpc("tools/list", {})["tools"]}
assert {"search_documents", "list_documents", "list_java_classes"} <= tools, tools
inventory = hits(rpc("tools/call", {"name": "list_java_classes", "arguments": {}}))
assert any(hit["title"] == "io.devintel.aigateway.ChatController" for hit in inventory), inventory
assert any(hit["title"] == "io.devintel.mcpserver.PortfolioTools" for hit in inventory), inventory
assert all(hit["documentId"].startswith("SRC:") and "#L" in hit["documentId"] for hit in inventory), inventory
routed = hits(rpc("tools/call", {"name": "search_documents",
                                 "arguments": {"query": "Which Java class used in this project?"}}))
assert routed == inventory, routed
runbooks = hits(rpc("tools/call", {"name": "search_documents",
                                   "arguments": {"query": "HikariCP connection pool exhaustion"}}))
assert runbooks and runbooks[0]["documentId"] == "RB-001", runbooks
print(f"PASS: MCP handshake, 3 tools, {len(inventory)} exact declarations, query routing, runbook regression")

# Free Render portfolio profile

This is a public, read-only Spring AI MCP server plus Angular interface. Its actual eight synthetic runbooks are indexed with sparse TF-IDF cosine similarity. The browser executes real MCP initialize, tools/list and tools/call requests. It does not fabricate an LLM response. Connect a compatible external AI client to generate answers grounded in the tool evidence.

The full private microservices system remains on iteration-2, with Kafka, pgvector, neural embeddings, Ollama and authenticated ingress. This profile deliberately omits them because Render's free instance is 512 MB and does not accept private network traffic. The public corpus contains no secrets, uploads, or mutating tools. No authentication is needed for the intentionally public sample data. No SLA or production claim is made. Render can sleep on inactivity.

Build: docker build -f Dockerfile.portfolio -t devintel-portfolio .
Run: docker run --rm -p 8080:8080 devintel-portfolio
Open http://localhost:8080 and use the investigation form. MCP endpoint: http://localhost:8080/mcp.

## Java source intelligence

Ask "Which Java classes are used in this project?" in the web interface, or invoke the read-only `list_java_classes` MCP tool. The portfolio Docker build uses the JDK parser to generate an exact snapshot of named top-level and member Java declarations across main sources (classes, interfaces, records, enums and annotations). It reports fully qualified names, paths and source lines; excludes tests, local/anonymous types and third-party dependencies. The GitHub links target the portfolio branch, so line numbers may move after later commits. No runtime GitHub credentials, source uploads, or LLM needed. Other engineering questions still use the synthetic runbook retrieval path. This is not arbitrary-repository analysis or method-level code understanding.

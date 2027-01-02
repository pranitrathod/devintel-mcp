import { CommonModule } from '@angular/common';
import { Component } from '@angular/core';
import { FormsModule } from '@angular/forms';

interface Evidence {
  documentId: string;
  chunk: number;
  title: string;
  category: string;
  text: string;
  similarity: number;
}

interface RpcMessage {
  result?: unknown;
  error?: { message: string };
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './portfolio.html'
})
export class PortfolioComponent {
  question = 'Why are requests timing out while waiting for a database connection?';
  hits: Evidence[] = [];
  tools: string[] = [];
  trace: string[] = [];
  elapsed = 0;
  busy = false;
  attempted = false;
  error = '';
  readonly endpoint = location.origin + '/mcp';
  readonly examples = [
    'Which classes are used in this project?',
    'Connection pool exhaustion',
    'Consumer lag',
    'Duplicate event processing',
    'Connection troubleshooting',
    'Poor retrieval quality'
  ];
  private protocol = '2025-11-25';
  private session = '';
  private nextId = 1;

  async investigate(): Promise<void> {
    if (!this.question.trim() || this.busy) return;
    this.busy = true;
    this.attempted = true;
    this.error = '';
    this.hits = [];
    this.tools = [];
    this.trace = [];
    this.session = '';
    const started = performance.now();

    try {
      const initialized = await this.rpc('initialize', {
        protocolVersion: '2025-11-25',
        capabilities: {},
        clientInfo: { name: 'devintel-portfolio-ui', version: '0.2.0' }
      }, false) as { protocolVersion?: string };
      this.protocol = initialized.protocolVersion || '2025-11-25';
      this.trace.push('01 · Connected to the knowledge base');

      await this.rpc('notifications/initialized', {}, true);
      const listed = await this.rpc('tools/list', {}) as { tools: { name: string }[] };
      const labels: Record<string, string> = {
        search_documents: 'Search runbooks',
        list_java_classes: 'List project classes',
        list_documents: 'Browse runbooks'
      };
      this.tools = listed.tools.map(tool => labels[tool.name] ?? tool.name);
      this.trace.push('02 · Found ' + this.tools.length + ' search tools');
      const result = await this.rpc('tools/call', {
        name: 'search_documents',
        arguments: { query: this.question.trim() }
      });
      this.hits = this.extractHits(result);
      this.trace.push('03 · Retrieved ' + this.hits.length + ' sources');
    } catch {
      this.error = 'Search is temporarily unavailable. Please try again.';
    } finally {
      this.elapsed = Math.round(performance.now() - started);
      this.busy = false;
    }
  }

  sourceUrl(hit: Evidence): string {
    return 'https://github.com/pranitrathod/devintel-mcp/blob/render-portfolio/' + hit.documentId.slice(4);
  }

  private async rpc(method: string, params: object, notification = false): Promise<unknown> {
    const headers: Record<string, string> = {
      'Content-Type': 'application/json',
      'Accept': 'application/json, text/event-stream'
    };
    if (method !== 'initialize') headers['MCP-Protocol-Version'] = this.protocol;
    if (this.session) headers['Mcp-Session-Id'] = this.session;
    const response = await fetch('/mcp', {
      method: 'POST',
      headers,
      body: JSON.stringify({
        jsonrpc: '2.0',
        ...(notification ? {} : { id: this.nextId++ }),
        method,
        params
      }),
      signal: AbortSignal.timeout(45_000)
    });
    if (!response.ok) throw new Error('MCP ' + method + ' returned HTTP ' + response.status);
    this.session = response.headers.get('Mcp-Session-Id') || this.session;
    if (notification) return {};
    const text = await response.text();
    const payload = response.headers.get('Content-Type')?.includes('text/event-stream')
      ? text.split('\n').filter(line => line.startsWith('data:')).map(line => line.slice(5).trim()).find(line => line.includes('"result"') || line.includes('"error"'))
      : text;
    if (!payload) throw new Error('No JSON-RPC response for ' + method);
    const message = JSON.parse(payload) as RpcMessage;
    if (message.error) throw new Error(message.error.message);
    return message.result;
  }

  private extractHits(result: unknown): Evidence[] {
    const hits: Evidence[] = [];
    const visit = (value: unknown, depth = 0): void => {
      if (depth > 8 || value === null || value === undefined) return;
      if (typeof value === 'string') {
        visit(JSON.parse(value), depth + 1);
      } else if (Array.isArray(value)) {
        value.forEach(item => visit(item, depth + 1));
      } else if (typeof value === 'object') {
        const item = value as Record<string, unknown>;
        if (item['isError']) throw new Error('MCP tool reported an error');
        if (typeof item['documentId'] === 'string' && typeof item['similarity'] === 'number') {
          hits.push(item as unknown as Evidence);
        } else if (item['content'] !== undefined) {
          visit(item['content'], depth + 1);
        } else if (item['text'] !== undefined) {
          visit(item['text'], depth + 1);
        } else if (item['structuredContent'] !== undefined) {
          visit(item['structuredContent'], depth + 1);
        }
      }
    };
    visit(result);
    return hits;
  }
}

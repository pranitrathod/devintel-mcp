import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';

export interface KnowledgeDocument {
  id: string;
  title: string;
  status: 'PENDING' | 'READY' | 'FAILED';
  created_at: string;
}

export interface Evidence {
  documentId: string;
  chunk: number;
  title: string;
  text: string;
  similarity: number;
}

export interface Investigation {
  answer: string;
  evidence: string;
  tool: string;
  retrievalMs: number;
  generationMs: number;
  requestId: string;
}

@Injectable({ providedIn: 'root' })
export class ApiService {
  constructor(private readonly http: HttpClient) {}

  documents(): Observable<KnowledgeDocument[]> {
    return this.http.get<KnowledgeDocument[]>('/api/knowledge/documents');
  }

  upload(title: string, text: string): Observable<unknown> {
    return this.http.post('/api/knowledge/documents', { title, text });
  }

  investigate(question: string): Observable<Investigation> {
    return this.http.post<Investigation>('/api/ai/chat', { question });
  }
}

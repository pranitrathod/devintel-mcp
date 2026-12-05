import { CommonModule } from '@angular/common';
import { Component, OnInit, OnDestroy } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { EMPTY, Subscription, timer } from 'rxjs';
import { catchError, exhaustMap } from 'rxjs/operators';
import { ApiService, Evidence, Investigation, KnowledgeDocument } from './api.service';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './app.html'
})
export class AppComponent implements OnInit, OnDestroy {
  documents: KnowledgeDocument[] = [];
  title = '';
  body = '';
  question = 'Why does HikariCP report connection timeouts?';
  result: Investigation | null = null;
  sources: Evidence[] = [];
  busy = false;
  uploading = false;
  connected = false;
  error = '';
  notice = '';
  private readonly subscriptions = new Subscription();

  constructor(private readonly api: ApiService) {}

  ngOnInit(): void {
    this.subscriptions.add(timer(0, 3500).pipe(
      exhaustMap(() => this.api.documents().pipe(
        catchError(() => {
          this.connected = false;
          return EMPTY;
        })
      ))
    ).subscribe(documents => {
      this.documents = documents;
      this.connected = true;
    }));
  }

  ngOnDestroy(): void {
    this.subscriptions.unsubscribe();
  }

  get ready(): number {
    return this.documents.filter(document => document.status === 'READY').length;
  }

  get pending(): number {
    return this.documents.filter(document => document.status === 'PENDING').length;
  }

  loadExample(): void {
    this.title = 'HikariCP troubleshooting';
    this.body = 'Symptoms: HikariPool connection request timed out; all connections active; rising HTTP 503 errors. Inspect connection leaks, long transactions, slow SQL and database CPU. Close leaked resources, shorten transactions and verify recovery using latency and connection metrics. Do not blindly increase pool size.';
  }

  upload(): void {
    if (!this.title.trim() || !this.body.trim()) return;
    this.uploading = true;
    this.error = '';
    this.notice = '';
    this.subscriptions.add(this.api.upload(this.title.trim(), this.body.trim()).subscribe({
      next: () => {
        this.title = '';
        this.body = '';
        this.uploading = false;
        this.notice = 'Document queued. Wait for READY before investigating.';
      },
      error: () => {
        this.uploading = false;
        this.error = 'Upload failed. Check the knowledge service.';
      }
    }));
  }

  ask(): void {
    if (!this.question.trim()) return;
    this.busy = true;
    this.error = '';
    this.result = null;
    this.sources = [];
    this.subscriptions.add(this.api.investigate(this.question.trim()).subscribe({
      next: result => {
        this.result = result;
        this.busy = false;
        try {
          this.sources = JSON.parse(result.evidence) as Evidence[];
        } catch {
          this.error = 'The evidence response could not be parsed.';
        }
      },
      error: () => {
        this.busy = false;
        this.error = 'Investigation failed. Check MCP and model availability, then retry.';
      }
    }));
  }
}

import { Component, Input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient } from '@angular/common/http';

interface Evidence {id:number;time:string;kind:string;service:string;message:string;}
interface Hypothesis {cause:string;signalTypes:number;evidenceIds:number[];nextCheck:string;}
interface Investigation {timeline:Evidence[];hypotheses:Hypothesis[];observedServices:string[];deploymentIds:number[];assessment:string;}
interface Runbook {citationReview:string;answer:string;evidence:string;tool:string;}

@Component({selector:'incident-workspace', standalone:true, imports:[CommonModule,FormsModule],
template: `
<section class="incident">
  <div class="eyebrow">STATELESS ANALYSIS</div>
  <h2>Analyze your logs</h2>
  <p class="muted">Use sanitized events only. The gateway processes the text without storing the body. Signature matches are hypotheses.</p>
  <label for="events">Events · UTC timestamp | LOG / METRIC / DEPLOYMENT / TRACE | service | message</label>
  <textarea placeholder="2026-12-12T09:03:00Z | LOG | orders | deadlock detected" id="events" rows="7" [(ngModel)]="raw" maxlength="220000" [disabled]="busy||aiBusy"></textarea>
  <button class="secondary" (click)="loadSample()" [disabled]="busy||aiBusy">Load synthetic incident</button>
  <button (click)="investigate()" [disabled]="busy||aiBusy||!raw.trim()">{{busy?'Correlating…':'Investigate evidence →'}}</button>
  <p *ngIf="error" class="error">{{error}}</p>
  <div *ngIf="result as r" class="result">
    <p>{{r.assessment}}</p>
    <p>Observed services: {{r.observedServices.join(', ')}} · Deployment events: {{r.deploymentIds.length}}</p>
    <h3>Ranked hypotheses</h3>
    <p *ngIf="!r.hypotheses.length">No matching signatures.</p>
    <article *ngFor="let h of r.hypotheses" class="hypothesis">
      <strong>{{h.cause}}</strong><p>{{h.signalTypes}} distinct signal type(s) · Evidence #{{h.evidenceIds.join(', #')}}</p>
      <p>{{h.nextCheck}}</p>
      <button *ngIf="!demo" class="secondary" [disabled]="aiBusy" (click)="askRunbook(h)">{{aiBusy?'Retrieving…':'Retrieve AI-assisted runbook'}}</button>
    </article>
    <div *ngIf="runbook as a" class="result">
      <h3>Runbook guidance ({{selectedCause}})</h3><p class="warn">{{a.citationReview}}</p><p class="answer">{{a.answer}}</p>
      <details><summary>MCP evidence · {{a.tool}}</summary><pre>{{a.evidence}}</pre></details>
    </div>
    <p *ngIf="aiError" class="error">{{aiError}}</p>
    <h3>Evidence timeline</h3>
    <article *ngFor="let e of r.timeline" class="event">
      <small>#{{e.id}} · {{e.time}} · {{e.kind}} · {{e.service}}</small><p>{{e.message}}</p>
    </article>
  </div>
</section>`,
styles:[`.incident{margin-top:24px}.incident button{margin:8px 8px 0 0}.hypothesis,.event{border-top:1px solid #64748b55;padding:12px 0;overflow-wrap:anywhere}.event p{margin:4px 0}.incident pre{white-space:pre-wrap;overflow-wrap:anywhere}`]
})
export class IncidentWorkspace {
  @Input() demo=true;
  raw=''; busy=false; aiBusy=false; error=''; aiError=''; selectedCause='';
  result:Investigation|null=null; runbook:Runbook|null=null;
  constructor(private http:HttpClient){}
  loadSample(){
    this.raw=[
      '2026-12-12T09:00:00Z|DEPLOYMENT|orders|release 42 deployed',
      '2026-12-12T09:02:00Z|METRIC|orders|pool utilization 100%; pending connections 24',
      '2026-12-12T09:03:00Z|LOG|orders|HikariPool connection is not available',
      '2026-12-12T09:04:00Z|TRACE|checkout|upstream timeout'
    ].join('\n');
    this.result=null;this.runbook=null;this.error='';this.aiError='';
  }
  investigate(){
    this.error='';this.aiError='';this.result=null;this.runbook=null;
    const events=[];
    for(const line of this.raw.split(/\r?\n/).filter(l=>l.trim())){
      const [time,kind,service,...parts]=line.split('|').map(s=>s.trim());
      if(!time||!kind||!service||!parts.join('|').trim()||!['LOG','METRIC','DEPLOYMENT','TRACE'].includes(kind)||!Number.isFinite(Date.parse(time))){
        this.error='Each event must have a valid timestamp, type, service and message.';return;
      }
      events.push({time:new Date(time).toISOString(),kind,service,message:parts.join('|')});
    }
    if(!events.length||events.length>100){this.error='Provide 1 to 100 events.';return;}
    if(this.demo&&new Blob([JSON.stringify({events})]).size>32768){this.error='Public analysis accepts up to 32 KiB. Try fewer lines.';return;}
    this.busy=true;
    this.http.post<Investigation>('/api/ai/incidents/investigate',{events}).subscribe({
      next:r=>{this.result=r;this.busy=false;},error:()=>{this.error='Investigation failed. Check event limits and the AI gateway.';this.busy=false;}
    });
  }
  askRunbook(h:Hypothesis){
    this.aiBusy=true;this.aiError='';this.runbook=null;this.selectedCause=h.cause;
    this.http.post<Runbook>('/api/ai/chat',{question:'What runbook steps help investigate '+h.cause+'? Include evidence and verification steps.'}).subscribe({
      next:a=>{this.runbook=a;this.aiBusy=false;},error:()=>{this.aiError='Runbook retrieval unavailable. Check MCP, indexed runbooks and Ollama. The signature investigation remains available.';this.aiBusy=false;}
    });
  }
}

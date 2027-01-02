import {Component, EventEmitter, Input, Output} from '@angular/core';
import {CommonModule} from '@angular/common';
import {HttpClient} from '@angular/common/http';
import {Case} from './models';

interface Hop {
  service:string;
  traceId:string;
  spanId:string;
  observedAt:string;
  elapsedUs:number;
  statusCode:number;
  signal:string;
}
interface Measurement {phase:string;hop:Hop}
interface LabRun {id:string;burst:number;measurements:Measurement[];incident:Case}

@Component({
  selector:'traffic-lab',standalone:true,imports:[CommonModule],
  templateUrl:'./lab.html',styleUrl:'./lab.css'
})
export class TrafficLab {
  @Input() token='';
  @Output() investigate=new EventEmitter<string>();
  @Output() analytics=new EventEmitter<string>();
  @Output() completed=new EventEmitter<void>();
  readonly phases=['BASELINE','BURST','RECOVERY'];
  readonly services=['checkout','orders','inventory'];
  phase='BURST';
  burst=12;
  busy=false;
  error='';
  result?:LabRun;
  traceId='';
  retryKey='';

  constructor(private http:HttpClient){}

  run(){
    if(!this.token.trim()||this.busy)return;
    this.error='';this.busy=true;this.result=undefined;
    this.retryKey ||= crypto.randomUUID();
    this.http.post<LabRun>('/api/ai/lab/runs',null,{
      params:{burst:this.burst},
      headers:{Authorization:'Bearer '+this.token.trim(),'Idempotency-Key':this.retryKey}
    }).subscribe({
      next:run=>{
        this.busy=false;this.retryKey='';this.result=run;
        this.choose('BURST');this.completed.emit();
      },
      error:e=>{
        this.busy=false;
        const messages:Record<number,string>={
          403:'Check the analyst token in the header.',
          409:'That run already used a different burst size. Start a new run.',
          429:'Another run is active. Wait for it to finish and retry.',
          502:'A complete trace was unavailable. Check the three lab services.',
          503:'Storage unavailable. Check Redis and retry the same run.'
        };
        if(e.status===409)this.retryKey='';
        this.error=messages[e.status]||'Run interrupted. Retry to retrieve any completed result.';
      }
    });
  }

  choose(phase:string){
    this.phase=phase;
    this.traceId=(this.entries.find(h=>h.statusCode>=500)??this.entries[0])?.traceId||'';
  }

  samples(phase:string,service:string){
    return (this.result?.measurements||[]).filter(m=>m.phase===phase&&m.hop.service===service).map(m=>m.hop);
  }

  get entries(){return this.samples(this.phase,'checkout');}
  get trace(){return (this.result?.measurements||[]).filter(m=>m.hop.traceId===this.traceId).map(m=>m.hop).reverse();}
  get duration(){return Math.max(1,...this.trace.map(h=>h.elapsedUs));}

  summary(phase:string,service:string){
    const hops=this.samples(phase,service);
    const times=hops.map(h=>h.elapsedUs).sort((a,b)=>a-b);
    const failures=hops.filter(h=>h.statusCode>=500).length;
    return {total:hops.length,failures,p95:times[Math.ceil(times.length*0.95)-1]/1000};
  }
}

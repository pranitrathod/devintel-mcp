import {Component,EventEmitter,Output,OnDestroy,OnInit} from '@angular/core';
import {CommonModule} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {HttpClient} from '@angular/common/http';
import {Subscription} from 'rxjs';

interface Route {
  operation:string; requests:number; failures:number; rejected:number;
  p95Ms:number; state:string; lastSeen:string;
}
interface WindowDto {
  measuredAt:string; minutes:number; requests:number; failures:number; p95Ms:number;
  routes:Route[]; buckets:{start:string;requests:number;failures:number}[];
}

@Component({selector:'live-telemetry',standalone:true,imports:[CommonModule,FormsModule],templateUrl:'./live.html'})
export class LiveTelemetry implements OnInit,OnDestroy {
  @Output() navigate=new EventEmitter<string>();
  data?:WindowDto;
  Math=Math;
  minutes=15;
  error='';
  busy=false;
  private timer?:ReturnType<typeof setInterval>;
  private request?:Subscription;

  constructor(private http:HttpClient){}
  ngOnInit(){
    this.refresh();
    this.timer=setInterval(()=>{if(!document.hidden&&!this.busy)this.refresh();},10000);
  }
  ngOnDestroy(){clearInterval(this.timer);this.request?.unsubscribe();}
  refresh(){
    this.request?.unsubscribe();
    this.busy=true;
    this.request=this.http.get<WindowDto>('/api/ai/telemetry/live',{params:{minutes:this.minutes}}).subscribe({
      next:data=>{this.data=data;this.busy=false;this.error='';},
      error:()=>{this.busy=false;this.error='Telemetry unavailable. The last reading may be stale.';}
    });
  }
  get scale(){return Math.max(1,...(this.data?.buckets.map(b=>b.requests)||[]));}
}

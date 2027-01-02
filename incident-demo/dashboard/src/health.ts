import {HttpClient} from '@angular/common/http';
import {Component,Output,EventEmitter,Input} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {services,hours,condition} from './models';

@Component({selector:'health-replay',standalone:true,imports:[FormsModule],templateUrl:'./health.html'})
export class HealthReplay {
  @Input() demo=true;
  gateway="Checking…";
  constructor(private http:HttpClient){}
  ngOnInit(){if(this.demo)this.http.get<{status:string}>("/actuator/health").subscribe({next:r=>this.gateway=r.status==="UP"?"UP":"Check failed",error:()=>this.gateway="Unavailable"});}
  @Output() investigate=new EventEmitter<void>();
  hours=hours;services=services;status=condition;service=services[0];index=12;
  get sample(){return this.service.series[this.index];}
  get start(){return this.service.series[0];}
  get multiplier(){return Number((this.sample.rps/this.start.rps).toFixed(1));}
  get date(){return this.index<2?'11 Dec':'12 Dec';}
  get comparison(){
    return [{name:'Traffic',unit:'req/s',then:this.start.rps,now:this.sample.rps},
      {name:'HTTP 5xx',unit:'%',then:this.start.errors,now:this.sample.errors},
      {name:'p95 latency',unit:'ms',then:this.start.p95,now:this.sample.p95},
      {name:'Pool usage',unit:'%',then:this.start.pool,now:this.sample.pool}];
  }
  get insight(){
    if(this.index===0)return 'This is the baseline before the morning traffic increase.';
    if(this.sample.pool>=95&&this.sample.errors>=5)return 'Traffic rose before the connection pool filled. The orders service reported pending connections and timeouts. Traffic is a plausible contributor. Check the 9:02 AM release, slow queries and leaks before assigning a cause.';
    if(condition(this.sample)==='Degraded')return 'Requests are still being served, but latency or errors crossed a warning threshold. Compare the orders timeline for downstream timeouts.';
    if(this.index===13&&this.service.name!=='catalog')return 'This sample is back within thresholds as traffic falls. Verify sustained recovery across more windows.';
    return 'Latency, pool usage and errors are within thresholds at this sample.';
  }
}

import {TrafficLab} from './lab';
import {LiveTelemetry} from './live';
import {isTableQuestion} from './table-question';
import {AskCode} from './ask';
import {HealthReplay} from './health';
import {Case,View,Graph,Unit,layout,impact} from './models';
import { Component, HostListener, OnInit, OnDestroy } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient, provideHttpClient } from '@angular/common/http';
import { IncidentWorkspace } from './incident';
interface Doc {id:string;title:string;status:string;created_at:string;}
interface Answer {citationReview:string;answer:string;evidence:string;tool:string;}
@Component({selector:'app-root',standalone:true,imports:[CommonModule,FormsModule,IncidentWorkspace,AskCode,HealthReplay,LiveTelemetry,TrafficLab],templateUrl:'./app.html'})
class App implements OnInit,OnDestroy {
  docs:Doc[]=[]; title=''; body=''; question='Why is the database connection pool timing out?'; answer:Answer|null=null;
  busy=false; uploading=false; error=''; timer?:ReturnType<typeof setInterval>;
  constructor(private http:HttpClient){}
  Math=Math;
  labEnabled=false;
  seed="";codeRef="feature/incident-intelligence";
  askAbout(q:string){this.seed=q;this.go("Ask DevIntel");}
  page='Live traffic'; light=false; demo=true; loading=true; loadError=''; views:View[]=[]; current!:Case;
  related:string[]=[]; map!:ReturnType<typeof layout>; selected=''; focus:number[]=[]; showMetrics=false;
  token=''; repo=''; graph?:Graph; unit?:Unit; filter=''; affected:Unit[]=[]; report=false; generated?:Answer;
  omitted=""; sensitivity:View["sensitivity"]=[];
  point=-1; peak=0; line=''; ceiling=0;
  routes:Record<string,string>={'#lab':'Traffic lab','#live':'Live traffic','#investigate':'Investigate','#health':'Service health','#ask':'Ask DevIntel','#code':'Code explorer','#incidents':'Incidents'};
  go(page:string){
    this.page=page;
    if(page==='Knowledge')this.refresh();
    const hash=Object.keys(this.routes).find(k=>this.routes[k]===page);
    if(hash&&location.hash!==hash)history.pushState(null,'',hash);
    window.scrollTo(0,0);
  }
  @HostListener('window:hashchange')
  readPage(){this.page=this.routes[location.hash]||'Live traffic';}
  ngOnInit(){this.readPage();this.reload();this.loadCode();}
  reload(id?:string){
    this.loadError='';
    this.http.get<{demo:boolean,cases:View[]}>('/api/ai/cases').subscribe({next:data=>{
      this.demo=data.demo;this.views=data.cases;this.select(id||this.views[0].incident.id);this.loading=false;
      if(!data.demo&&!this.timer){
        this.http.get<boolean>('/api/ai/lab/enabled').subscribe({next:on=>this.labEnabled=on,error:()=>this.labEnabled=false});
        this.timer=setInterval(()=>{if(!document.hidden&&this.page==='Knowledge')this.refresh();},10000);}
    },error:()=>{this.loading=false;this.loadError='The incident feed is unavailable. Please try again.';}});
  }
  select(id:string){
    const v=this.views.find(x=>x.incident.id===id);
    if(!v){this.loadError='This incident is no longer in the recent list.';return;}
    this.sensitivity=v.sensitivity;this.omitted="";this.current=v.incident;this.related=v.related;this.map=layout(this.current);this.selected='';this.focus=[];this.showMetrics=false;this.report=false;this.generated=undefined;this.error='';
    this.point=-1;this.peak=Math.max(0,...this.current.latency.map(p=>p.millis));
    this.ceiling=Math.max(1200,Math.ceil(this.peak/500)*500);
    this.line=this.current.latency.map((p,i)=>this.x(i)+','+this.y(p.millis)).join(' ');
  }
  x(i:number){return i*400/Math.max(1,this.current.latency.length-1);}
  y(ms:number){return 120-120*ms/this.ceiling;}
  get timeline(){return this.current.investigation.timeline.filter(e=>this.focus.length?this.focus.includes(e.id):
    (!this.selected||e.service===this.selected)&&(this.showMetrics||!e.message.startsWith('p95_ms=')));}
  private readonly sampleLabels = new Map([
    ['postgres', 'Database'], ['redis', 'Cache'], ['kafka', 'Event stream'],
    ['Kafka consumer backlog', 'Message backlog']
  ]);
  displayLabel(incident: Case, name = '') {
    return incident.synthetic ? this.sampleLabels.get(name) ?? name : name;
  }
  get titleText(){return this.displayLabel(this.current, this.current.investigation.hypotheses[0]?.cause)||'Telemetry investigation';}
  get headers(){return {Authorization:'Bearer '+this.token};}
  loadCode(importing=false){
    this.busy=true;this.error='';
    const path='/api/ai/code';
    (importing?this.http.post<Graph>(path,null,{params:{repo:this.repo},headers:this.headers}):this.http.get<Graph>(path))
      .subscribe({next:g=>{this.busy=false;this.codeRef=importing?"HEAD":"feature/incident-intelligence";this.graph=g;this.filter='';this.unit=undefined;
        const start=g.units.find(x=>x.name==='CaseController')||g.units.find(x=>x.routes.length)||g.units[0];if(start)this.inspect(start);
      },error:e=>{this.busy=false;this.error=e.status===429?'Two imports are already running. Try again shortly.':'Cannot index repository. Check analyst access, GitHub availability and archive size.';}});
  }
  inspect(u:Unit){this.unit=u;this.affected=impact(this.graph!.units,u);}
  openUnit(name:string){const target=this.graph?.units.find(u=>u.name===name);if(target)this.inspect(target);}
  get matches(){return this.graph?.units.filter(u=>[u.name,...u.methods,...u.routes.map(r=>r.mapping)].join(' ').toLowerCase().includes(this.filter.toLowerCase()));}
  generate(){
    const id=this.current.id;this.busy=true;this.error='';
    this.http.post<Answer>('/api/ai/cases/'+id+'/rca',null,{headers:this.headers}).subscribe({
      next:r=>{if(this.current.id===id)this.generated=r;this.busy=false;},
      error:()=>{this.busy=false;this.error='Analysis is unavailable. Check your analyst access and try again.';}});
  }
  download(){
    const c=this.current;
    const text=[c.id+' · '+this.titleText,c.synthetic?'Synthetic telemetry':'Submitted telemetry',c.investigation.assessment,
      'Potential impact: '+c.exposed.join(', '),...c.investigation.hypotheses.map(h=>h.cause+' [#'+h.evidenceIds.join(', #')+'] '+h.nextCheck),
      ...c.investigation.timeline.map(e=>'#'+e.id+' '+e.time+' '+e.service+' '+e.message),
      this.generated?.answer||'',this.generated?.evidence||''].join('\n');
    const a=document.createElement('a');a.href=URL.createObjectURL(new Blob([text],{type:'text/plain'}));a.download=c.id+'.txt';a.click();setTimeout(()=>URL.revokeObjectURL(a.href),500);
  }
  ngOnDestroy(){clearInterval(this.timer);}
  refresh(){this.http.get<Doc[]>('/api/knowledge/documents').subscribe({next:d=>this.docs=d,error:()=>{}});}
  upload(){this.uploading=true;this.error='';this.http.post('/api/knowledge/documents',{title:this.title,text:this.body}).subscribe({next:()=>{this.title='';this.body='';this.uploading=false;this.refresh();},error:()=>{this.error='Upload failed. Check the knowledge service.';this.uploading=false;}});}
  ask(){if(isTableQuestion(this.question)){this.askAbout(this.question);return;}this.busy=true;this.error='';this.answer=null;this.http.post<Answer>('/api/ai/chat',{question:this.question}).subscribe({next:a=>{this.answer=a;this.busy=false;},error:()=>{this.error='The investigation could not finish. Please try again.';this.busy=false;}});}
  get ready(){return this.docs.filter(d=>d.status==='READY').length;}
}
bootstrapApplication(App,{providers:[provideHttpClient()]}).catch(console.error);

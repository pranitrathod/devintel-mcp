import {CommonModule} from '@angular/common';
import {isTableQuestion,TableAnswer} from './table-question';
import {Subscription} from 'rxjs';
import {Component,Input,OnChanges,OnDestroy} from '@angular/core';
import {FormsModule} from '@angular/forms';
import {HttpClient} from '@angular/common/http';
import {Graph,Fact,key,searchCode,describe} from './models';

@Component({selector:'ask-code',standalone:true,imports:[FormsModule,CommonModule],templateUrl:'./ask.html'})
export class AskCode implements OnChanges,OnDestroy {
  @Input({required:true}) graph!:Graph;
  @Input() demo=true;
  @Input() token='';
  @Input() refName='HEAD';
  @Input() initial='';
  question=''; submitted=''; key=key;describe=describe;
  result:ReturnType<typeof searchCode>=[];
  ai='';pending=false;revision=0;
  table?:TableAnswer;
  tableError='';
  reading=false;
  watching=false;
  runbook?:{answer:string,evidence:string,citationReview:string};
  private timer?:ReturnType<typeof setInterval>;
  private query?:Subscription;
  constructor(private http:HttpClient){}
  ngOnDestroy(){this.query?.unsubscribe();this.watch(false);}
  watch(enabled:boolean){
    clearInterval(this.timer);
    this.watching=enabled;
    if(enabled)this.timer=setInterval(()=>{
      if(!document.hidden&&!this.reading&&this.table)this.preview(this.submitted);
    },15000);
  }
  askRunbooks(){
    if(!this.question.trim()||this.demo)return;
    if(isTableQuestion(this.question)){this.run(this.question);return;}
    this.reset(this.question);
    this.pending=true;
    this.query=this.http.post<{answer:string,evidence:string,citationReview:string}>('/api/ai/chat',
      {question:this.submitted},{headers:{Authorization:'Bearer '+this.token}}).subscribe({
        next:r=>{this.pending=false;this.runbook=r;},
        error:e=>{this.pending=false;this.ai=e.status===422?'No indexed runbook evidence. Add a relevant document in Knowledge.':'Runbook search is unavailable. Please try again.';}
      });
  }
  get columns(){return Object.keys(this.table?.rows[0]||{});}
  get tables(){return this.demo?['gateway_samples']:['gateway_samples','documents','chunks','ingestion_outbox','ingestion_dead_letters'];}

  preview(q:string){
    this.reading=true;
    this.query=this.http.post<TableAnswer>('/api/ai/tables/ask',{question:q},{
      headers:this.token&&!this.demo?{Authorization:'Bearer '+this.token}:{}
    }).subscribe({
      next:data=>{this.table=data;this.reading=false;},
      error:failure=>{
        this.reading=false;
        const messages:Record<number,string>={
          400:'Unsupported query. Try “Show traffic by route in the last 15 minutes” or “Count rows in gateway_samples”. Custom filters and raw SQL are unavailable.',
          403:this.demo?'This table requires the local stack and an analyst token. Try gateway_samples here.':'Enter a valid analyst token in the header and try again.',
          404:'No matching table. Select a listed DevIntel table below. Imported repositories provide code only.',
          502:'The knowledge database could not be reached. Check the knowledge service and its analyst configuration.'
        };
        this.watch(false);this.table=undefined;
        this.tableError=messages[failure.status]||'Could not retrieve rows. Please retry.';
      }
    });
  }
  ngOnChanges(){
    const first=this.graph.units.flatMap(u=>u.routes).find(r=>r.mapping==='POST /api/knowledge/documents')?.mapping;
    if(!this.submitted||this.initial&&this.initial!==this.submitted&&this.question===''){
      this.run(this.initial||(first?'Which tables does '+first+' write to?':this.examples[0]||''));
    }
  }
  get examples(){
    const defaultRepo=this.graph.units.some(u=>u.name==='KnowledgeController');
    if(defaultRepo)return ['Which tables does POST /api/knowledge/documents write to?','Trace GET /api/ai/telemetry/live','Explain KnowledgeServiceImpl.java','Trace POST /api/knowledge/search','Explain KnowledgeController'];
    return [...this.graph.units.flatMap(u=>u.routes.map(r=>'Trace '+r.mapping)).slice(0,3),...this.graph.units.slice(0,2).map(u=>'Explain '+u.name)];
  }
  reset(q:string){
    this.watch(false);this.runbook=undefined;
    this.revision++;this.pending=false;this.ai='';this.question=q;this.submitted=q.trim();
    this.query?.unsubscribe();
    this.table=undefined;this.tableError='';this.reading=false;this.result=[];
  }
  run(q:string){
    this.reset(q);
    if(isTableQuestion(this.submitted)){this.preview(this.submitted);return;}
    this.result=searchCode(this.graph,this.submitted);
  }
  get rows(){return this.result.flatMap(({fact})=>fact.data.map(a=>({...a,fact})));}
  get summary(){
    const roots=this.result.filter(x=>!x.depth).map(x=>x.fact);
    const first=roots[0];
    if(!first)return '';
    const routes=this.graph.units.flatMap(u=>u.routes.filter(r=>roots.some(f=>f.owner===u.name&&f.path===u.path&&f.method===r.method)).map(r=>r.mapping));
    const subject=routes.length===1?routes[0]+' is handled by '+key(first)+'().':new Set(roots.map(f=>f.owner)).size===1?
      first.owner+' has '+roots.length+' matching declaration'+(roots.length===1?'':'s')+'.':roots.length+' possible entry points match.';
    const groups=new Map<string,Set<string>>();
    for(const row of this.rows){
      const verb=({MERGE:'Upserts rows in',INSERT:'Writes new rows to',SELECT:'Reads from',UPDATE:'Updates',DELETE:'Deletes from',CALL:'Calls',ENTITY:'Maps to'} as Record<string,string>)[row.operation]||row.operation;
      if(!groups.has(verb))groups.set(verb,new Set());
      groups.get(verb)!.add(row.target);
    }
    const operations=[...groups].map(([verb,names])=>verb+' '+[...names].join(', ')+'.').join(' ');
    const deps=[...new Set(this.result.flatMap(x=>x.fact.invokes))];
    return [subject,deps.length?'The call path includes '+deps.slice(0,4).join(', ')+'.':'',operations||'No direct database mapping was found on this path.'].join(' ');
  }
  source(f:Fact,line=f.line){
    return 'https://github.com/'+this.graph.repository+'/blob/'+this.refName+'/'+f.path.split('/').map(encodeURIComponent).join('/')+'#L'+line;
  }
  generate(){
    const revision=this.revision;
    const facts=this.result.slice(0,12).map(({fact})=>(fact.path+'#L'+fact.line+' '+key(fact)+' '+describe(fact)+' '+fact.calls.join(' ')).slice(0,900));
    this.pending=true;
    this.http.post<{answer:string}>('/api/ai/code/explain',{question:this.submitted,facts},
      {headers:{Authorization:'Bearer '+this.token}}).subscribe({
        next:r=>{if(this.revision===revision){this.ai=r.answer;this.pending=false;}},
        error:()=>{if(this.revision===revision){this.ai='Analysis is unavailable. Check your analyst access and try again.';this.pending=false;}}
      });
  }
}

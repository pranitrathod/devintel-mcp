import { Component, OnInit, OnDestroy } from '@angular/core';
import { bootstrapApplication } from '@angular/platform-browser';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient, provideHttpClient } from '@angular/common/http';
import { IncidentWorkspace } from './incident';
interface Doc {id:string;title:string;status:string;created_at:string;}
interface Answer {answer:string;evidence:string;tool:string;}
@Component({selector:'app-root',standalone:true,imports:[CommonModule,FormsModule,IncidentWorkspace],templateUrl:'./app.html'})
class App implements OnInit,OnDestroy {
  docs:Doc[]=[]; title=''; body=''; question='Why does HikariCP report connection timeouts?'; answer:Answer|null=null;
  busy=false; uploading=false; error=''; timer?:ReturnType<typeof setInterval>;
  constructor(private http:HttpClient){}
  ngOnInit(){this.refresh(); this.timer=setInterval(()=>this.refresh(),3000);}
  ngOnDestroy(){clearInterval(this.timer);}
  refresh(){this.http.get<Doc[]>('/api/knowledge/documents').subscribe({next:d=>this.docs=d,error:()=>{}});}
  upload(){this.uploading=true;this.error='';this.http.post('/api/knowledge/documents',{title:this.title,text:this.body}).subscribe({next:()=>{this.title='';this.body='';this.uploading=false;this.refresh();},error:()=>{this.error='Upload failed. Check the knowledge service.';this.uploading=false;}});}
  ask(){this.busy=true;this.error='';this.answer=null;this.http.post<Answer>('/api/ai/chat',{question:this.question}).subscribe({next:a=>{this.answer=a;this.busy=false;},error:()=>{this.error='Investigation failed. Check the MCP server and Ollama model.';this.busy=false;}});}
  get ready(){return this.docs.filter(d=>d.status==='READY').length;}
}
bootstrapApplication(App,{providers:[provideHttpClient()]}).catch(console.error);

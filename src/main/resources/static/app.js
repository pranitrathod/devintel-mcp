const select = selector => document.querySelector(selector);
function add(parent,tag,text,style) {
  const item=document.createElement(tag);
  if(text!=null)item.textContent=text;
  if(style)item.className=style;
  parent.append(item);
  return item;
}
const paths={
  grid:'M3 3h7v7H3ZM14 3h7v7h-7ZM3 14h7v7H3ZM14 14h7v7h-7Z',
  spark:'M10 3Q9 11 2 12Q9 13 10 21Q11 13 18 12Q11 11 10 3ZM19 2v6m-3-3h6',
  right:'M4 12h16m-6-6 6 6-6 6',next:'m9 6 6 6-6 6',
  clock:'M3 12a9 9 0 1 0 18 0 9 9 0 1 0-18 0M12 7v5l4 2',
  box:'m3 7 9-5 9 5v10l-9 5-9-5ZM3 7l9 5 9-5m-9 5v10M7.5 4.5l9 5',
  card:'M2 5h20v14H2ZM2 10h20m-16 5h4',pause:'M8 5v14M16 5v14',
  pulse:'M2 12h5l3-9 4 18 3-9h5',
  panel:'M5 4h14q2 0 2 2v12q0 2-2 2H5q-2 0-2-2V6q0-2 2-2M9 4v16',
  layers:'m12 3 10 5-10 5L2 8zM2 12l10 5 10-5M2 16l10 5 10-5',
  plus:'M12 5v14M5 12h14',close:'M6 6l12 12M18 6 6 18',
  folder:'M3 5h7l2 3h9v11H3Z',
  folderPlus:'M3 5h7l2 3h9v11H3ZM12 11v5m-2.5-2.5h5',
  swap:'m8 9 4-4 4 4m-8 6 4 4 4-4',down:'m6 9 6 6 6-6',
  chat:'M6 4h12q3 0 3 3v8q0 3-3 3H9l-6 3V7q0-3 3-3Z',
  code:'m7 7-5 5 5 5m10-10 5 5-5 5M14 4l-4 16',
  database:'M4 6a8 3 0 1 0 16 0 8 3 0 1 0-16 0v12a8 3 0 0 0 16 0V6M4 12a8 3 0 0 0 16 0',
  terminal:'M3 4h18v16H3ZM7 9l3 3-3 3m6 0h4',
  help:'M12 3a9 9 0 1 0 .01 0M9.5 9a2.6 2.6 0 1 1 4 2.2Q12 12 12 13.5M12 17v.1',
  laptop:'M5 5h14v11H5ZM2 19h20',
  sun:'M12 8a4 4 0 1 0 .01 0M12 2v2m0 16v2M2 12h2m16 0h2M5 5l1.5 1.5m11 11L19 19M5 19l1.5-1.5m11-11L19 5',
  moon:'M20 15A9 9 0 0 1 9 4a9 9 0 1 0 11 11Z',
  chip:'M5 5h14v14H5ZM9 9h6v6H9ZM9 2v3m6-3v3M9 19v3m6-3v3M2 9h3m-3 6h3m14-6h3m-3 6h3',
  up:'M12 20V4m-7 7 7-7 7 7', arrow:'M6 18 18 6M7 6h11v11',
  lock:'M5 10h14v11H5ZM8 10V7a4 4 0 0 1 8 0v3m-4 4v3',
  search:'M10 3a7 7 0 1 0 .01 0M15 15l6 6',
  refresh:'M20 10a8 8 0 1 0-2 8M20 4v6h-6',
  play:'m6 4 13 8-13 8Z',upload:'M12 16V3m-5 5 5-5 5 5M4 15v6h16v-6',
  flow:'M4 3h6v5H4ZM14 16h6v5h-6ZM7 8v4h10v4M4 16h6v5H4Zm3-4v4'
};
function icon(name){
  const svg=document.createElementNS('http://www.w3.org/2000/svg','svg');
  const line=document.createElementNS(svg.namespaceURI,'path');
  for(const [attr,value] of Object.entries({viewBox:'0 0 24 24',fill:'none',stroke:'currentColor','stroke-width':1.7,'stroke-linecap':'round','stroke-linejoin':'round','aria-hidden':true}))svg.setAttribute(attr,value);
  line.setAttribute('d',paths[name]);
  svg.append(line);
  return svg;
}
document.querySelectorAll('[data-icon]').forEach(el=>el.prepend(icon(el.dataset.icon)));
const ask=select('#ask');
let view='home';
function navigate(){
  const next=location.hash.slice(1);
  view=['home','incidents','source','database','sql'].includes(next)?next:'home';
  document.querySelectorAll('main section').forEach(page=>page.hidden=page.id!==view);
  for(const link of document.querySelectorAll('nav a')){
    if(link.hash==='#'+view){
      link.setAttribute('aria-current','page');
      document.title='DevIntel · '+link.firstChild.nextSibling.textContent;
    }else link.removeAttribute('aria-current');
  }
  if(ask.open)ask.close();
  if(view==='home'||view==='incidents')refreshMonitor();
  window.scrollTo(0,0);
}
window.addEventListener('hashchange',navigate);
function openAsk(){
  if(!ask.open){
    suggest();
    ask.showModal();
  }
  promptBox.focus();
}
select('#openAsk').onclick=openAsk;
ask.addEventListener('click',event=>{
  if(event.target===ask && event.clientX<ask.getBoundingClientRect().left)ask.close();
});
function theme(light){
  document.documentElement.classList.toggle('light',light);
  const button=select('#theme');
  button.replaceChildren(icon(light?'moon':'sun'));
  button.title=light?'Switch to dark theme':'Switch to light theme';
  button.setAttribute('aria-label',button.title);
  window.dispatchEvent(new Event('appearance'));
}
theme(localStorage.getItem('devintel-theme')!=='dark');
select('#theme').onclick=()=>{
  const light=!document.documentElement.classList.contains('light');
  localStorage.setItem('devintel-theme',light?'light':'dark');
  theme(light);
};
const importer=select('#importer');
function openImport(){

  select('#importStatus').replaceChildren();
  importer.showModal();
  select('#location').focus();
}
document.querySelectorAll('[data-import]').forEach(b=>b.onclick=openImport);
select('#fixture').onclick=()=>{select('#location').value='src/test/java/devintel/example'};
select('#help').onclick=()=>select('#guide').showModal();
document.querySelectorAll('.close').forEach(b=>b.onclick=()=>b.closest('dialog').close());
let timer;
function notify(message){
  const box=select('#toast');
  box.textContent=message;
  box.hidden=false;
  clearTimeout(timer);
  timer=setTimeout(()=>box.hidden=true,4000);
}
const examples={
  'Asset lookup':'Get me all the details from RM_ASSET_MASTER where asset ID is 100245.',
  'Three tables':'Join rm_asset_master with order_details and order_master for asset_id 100245. Show asset_name and order_master.order_id',
  'Group by':'Count assets by status in rm_asset_master',
  'Duplicates':'Find duplicate external_id in rm_tech_instance',
  'Subquery':'Show product_master where monthly_price is above average',
  'CTE & window':'Show a CTE using row_number over each status ordered by asset_id on rm_asset_master'
};
for(const [name,q] of Object.entries(examples)){
  add(select('#examples'),'button',name).onclick=()=>select('#query textarea').value=q;
}
function showEvidence(out,items){
  items.forEach((u,i)=>{
    const box=add(out,'details');
    add(box,'summary','['+(i+1)+'] '+u.symbol+' · '+u.path+':'+u.firstLine+'–'+u.lastLine);
    add(box,'p',u.facts);
    if(out===select('#source article')){
      add(box,'button','Explain this code','secondary').onclick=()=>fillPrompt('Code: Explain '+u.symbol);
    }
    add(box,'pre',u.body.split('\n').map((line,n)=>String(n+u.firstLine).padStart(4)+'  '+line).join('\n'));
  });
}
function showSchema(out,catalog){
  add(out,'h3',catalog.schema+' · '+Object.keys(catalog.tables).length+' objects');
  for(const [name,t] of Object.entries(catalog.tables)){
    const box=add(out,'details');
    add(box,'summary',name+' · '+t.type);
    add(box,'pre',Object.entries(t.columns).map(([key,type])=>key+'  '+type+(t.primaryKey.includes(key)?'  PK':'')).join('\n'));
    add(box,'p',t.indexes.join(' · '));
  }
  add(out,'h3','Foreign keys');
  for(const k of catalog.links)add(out,'p',k.child+'.'+k.column+' → '+k.parent+'.'+k.referenced);
}
function showResult(out,data){
  add(out,'small',data.preview?'PREVIEW ONLY · UNVERIFIED':data.count+' ROWS · '+data.elapsedMs+' MS IN DATABASE');
  add(out,'pre',data.sql);
  add(out,'p',data.explanation);
  if(data.preview)return;
  add(out,'p','Parameters  '+JSON.stringify(data.parameters));
  if(!data.rows.length)return;
  const table=add(add(out,'div',null,'scroll'),'table');
  const head=add(table,'tr');
  const keys=Object.keys(data.rows[0]);
  keys.forEach(k=>add(head,'th',k));
  for(const row of data.rows){
    const tr=add(table,'tr');
    keys.forEach(k=>add(tr,'td',row[k]??'NULL'));
  }
}
function bind(id,path,display){
  const form=select('#'+id);
  const out=id==='import'?select('#importStatus'):form.parentElement.querySelector('article');
  out.setAttribute('aria-live','polite');
  form.onsubmit=async event=>{
    event.preventDefault();
    const button=form.querySelector('button');
    button.disabled=true;
    out.textContent='Working locally…';
    try{
      const options=id==='schema'?{}:{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(Object.fromEntries(new FormData(form)))};
      const response=await fetch('/api/'+path,options);
      const body=await response.json();
      if(!response.ok)throw Error(body.detail||body.error||'HTTP '+response.status);
      out.replaceChildren();
      display(out,body);
      if(id==='schema')select('#dbStatus').textContent=Object.keys(body.tables).length+' accessible objects';
      logAction({schema:'Refreshed database schema',search:'Searched project source',query:body.preview?'Previewed SQL':'Ran a read-only query'}[id]);
    }catch(error){
      out.replaceChildren();
      add(out,'div',error.message,'error');
    }finally{button.disabled=false;}
  };
}
bind('search','source/search',showEvidence);
bind('schema','schema',showSchema);
bind('query','query',showResult);
const thread=select('#conversation');
const promptBox=select('#chat textarea');
const statusLine=select('#status');
function resetView(){
  thread.replaceChildren();
  promptBox.value='';
}
function busy(value){
  for(const button of document.querySelectorAll('#chat button,#project button,#clear,[data-import],#suggestions button'))button.disabled=value;
  promptBox.disabled=value;
}
async function request(path,body,method='POST'){
  const response=await fetch('/api/'+path,{method,headers:{'Content-Type':'application/json'},body:body?JSON.stringify(body):undefined});
  if(method==='DELETE'&&response.ok)return;
  const data=await response.json();
  if(!response.ok)throw Error(data.detail||'Request failed ('+response.status+')');
  return data;
}
let workspaceInfo;
function suggest(){
  const items=select('#suggestions');
  items.replaceChildren();
  const code=workspaceInfo?.declarations;
  const example=workspaceInfo?.tables[0];
  const context={
    incidents:['pulse','Which services failed? Show logs and recommended fixes.'],
    source:['code','How does this project work?'],
    database:['database','Which tables are used in this project?'],
    sql:['terminal','How does DevIntel validate SQL?']
  };
  select('#askContext').textContent=code?'Explore '+select('#projectName').textContent+', investigate a check or ask a general question.':'You can investigate a check now. Import a Java project to explore its code.';
  const options=[context[view],context.incidents,code?context.source:null,code&&example?['database','Where is '+example+' used?']:null,['layers','How was DevIntel built?']];
  const seen=new Set();
  for(const option of options){
    if(!option||seen.has(option[1])||(!code&&['database','code'].includes(option[0])))continue;
    seen.add(option[1]);
    const button=add(items,'button');
    button.append(icon(option[0]));
    add(button,'span',option[1]);
    button.append(icon('right'));
    button.onclick=()=>fillPrompt(option[1]);
    if(seen.size===3)break;
  }
}
function fillPrompt(text){
  if(promptBox.disabled)return;
  openAsk();
  promptBox.value=text;
  promptBox.focus();
  promptBox.setSelectionRange(text.length,text.length);
}
async function workspace(){
  const health=select('#health');
  try{
    workspaceInfo=await request('chat',null,'GET');
    const info=workspaceInfo;
    const name=info.declarations?(sessionStorage.getItem('devintel-label')||'Java project'):'Choose project';
    select('#projectName').textContent=select('#scopeName').textContent=name;
    statusLine.textContent=info.declarations?info.declarations+' declarations':'No active index';
    select('#target').textContent=info.database;
    select('#projectCard').href=info.declarations?'#source':'#import';
    health.textContent='Server online';
    health.classList.add('online');
  }catch(error){
    workspaceInfo=null;
    health.textContent='Server unavailable';
    health.classList.remove('online');
    statusLine.textContent='Index unavailable';
    notify(error.message);
  }
}
function resetChat(){
  resetView();
  ask.classList.remove('started');
  select('#history').replaceChildren();
  select('#recent').hidden=true;
}
select('#project').onsubmit=async event=>{
  event.preventDefault();
  const path=select('#location').value.trim();
  if(!path)return;
  const out=select('#importStatus');
  out.textContent='Reading Java files and building the index…';
  out.className='pending';
  busy(true);
  const keepOpen=e=>e.preventDefault();
  importer.addEventListener('cancel',keepOpen);
  importer.querySelector('.close').disabled=true;
  try{
    const draft=workspaceInfo?.declarations?'':promptBox.value;
    const result=await request('source/import',{path});
    const label=path==='src/test/java/devintel/example'?'Sample orders':path.split(/[\\/]/).filter(Boolean).pop()?.replace(/\.git$/,'');
    sessionStorage.setItem('devintel-label',label&&label!=='.'?label:'Local project');
    resetChat();
    promptBox.value=draft;
    select('#source article').replaceChildren();
    select('#search input').value='';
    importer.close();
    await workspace();
    logAction('Indexed '+select('#projectName').textContent);
    if(ask.open)suggest();
    else if(view==='home')location.hash='source';
    notify(result.declarations+' declarations indexed');
  }catch(error){out.className='error';out.textContent=error.message;}
  finally{
    importer.removeEventListener('cancel',keepOpen);
    importer.querySelector('.close').disabled=false;
    busy(false);
  }
};
select('#clear').onclick=async()=>{
  busy(true);
  try{
    await request('chat',null,'DELETE');
    resetChat();
    suggest();
    await workspace();
  }catch(error){notify(error.message);}
  finally{busy(false);promptBox.focus();}
};
document.addEventListener('keydown',event=>{
  if(select('dialog[open]'))return;

  if((event.ctrlKey||event.metaKey)&&event.key.toLowerCase()==='k'){
    event.preventDefault();
    openAsk();
  }
});
promptBox.onkeydown=event=>{
  if(event.key==='Enter'&&!event.shiftKey&&!event.isComposing){
    event.preventDefault();
    select('#chat').requestSubmit();
  }
};
function remember(question){
  const history=select('#history');
  const button=add(history,'button',question);
  button.title=question;
  button.onclick=()=>fillPrompt(question);
  history.prepend(button);
  if(history.childElementCount>5)history.lastChild.remove();
  select('#recent').hidden=false;
}
select('#chat').onsubmit=async event=>{
  event.preventDefault();
  const question=promptBox.value.trim();
  if(!question||promptBox.disabled)return;
  if(!workspaceInfo)await workspace();
  if(!workspaceInfo)return;

  busy(true);
  select('#ask').classList.add('started');
  remember(question);
  add(thread,'div',question,'question');
  const turn=add(thread,'article','Preparing an answer…','pending');
  turn.scrollIntoView({block:'nearest'});
  try{
    const reply=await request('chat',{question});
    turn.replaceChildren();
    add(turn,'small','DEVINTEL');
    if(reply.answer)add(turn,'p',reply.answer);
    reply.warnings.forEach(message=>add(turn,'p',message,'error'));
    if(reply.data){
      add(turn,'h3',reply.database);
      showResult(turn,reply.data);
    }
    if(reply.evidence.length){
      const refs=add(turn,'details');
      add(refs,'summary','Source references ('+reply.evidence.length+')');
      showEvidence(refs,reply.evidence);
    }
    logAction(reply.data?'Reviewed database results':'Asked DevIntel');
    promptBox.value='';
  }catch(error){turn.replaceChildren();add(turn,'p',error.message,'error');}
  finally{
    turn.className='';
    busy(false);
    if(ask.open){
      turn.scrollIntoView({block:'start'});
      promptBox.focus({preventScroll:true});
    }
  }
};
const today=select('#today');
function greet(){
  const now=new Date();
  today.textContent=now.toLocaleDateString('en-US',{weekday:'long',month:'long',day:'numeric'});
  const hour=now.getHours();
  select('#greeting').textContent='Good '+(hour<12?'morning':hour<17?'afternoon':'evening')+'.';
}
greet();
setInterval(greet,60000);
const localEvents=[];
function logAction(message){
  localEvents.unshift({time:new Date(),message});
  localEvents.splice(5);
  renderActivity();
}
let serviceEvents=[];
function renderActivity(){
  const list=select('#activity');
  list.replaceChildren();
  const recent=[...localEvents,...serviceEvents].sort((a,b)=>new Date(b.time)-new Date(a.time)).slice(0,4);
  for(const item of recent){
    const li=add(list,'li',null,item.level==='ERROR'?'bad':item.service?'good':'action');
    add(li,'span',item.service?item.service+(item.level==='ERROR'?' check failed':item.message.startsWith('Recovered')?' recovered':' check passed'):item.message);
    add(li,'time',new Date(item.time).toLocaleTimeString([],{hour:'2-digit',minute:'2-digit'}));
  }
  if(!recent.length)add(list,'li','No recent activity.');
}
function demoSummary(message){
  return message.replace(/^IllegalArgumentException at Currency\.getInstance\((\w+)\)$/, 'Invalid currency code “$1”')
    .replace(/^RESERVATION_REJECTED (\S+) requested=(\d+) available=(\d+)$/, '$1 · $2 requested, only $3 available');
}

function renderHome(snapshot){
  const count=snapshot.checks.filter(c=>!c.up).length;
  select('#mode').textContent=snapshot.demo?'Demo':'Local HTTP';
  select('#brief').textContent=count===0?'All service checks passed.':count===1?'One service check needs your attention.':count+' service checks need your attention.';
  select('#badge').hidden=!count;
  select('#badge').textContent=count;
  select('#checked').textContent='Checked at '+new Date(snapshot.checkedAt).toLocaleTimeString();
  const list=select('#services');
  const state=JSON.stringify([snapshot.demo,snapshot.checks]);
  if(list.childElementCount && list.dataset.state===state){
    serviceEvents=snapshot.history;
    renderActivity();
    return;
  }
  list.dataset.state=state;
  list.replaceChildren();
  for(const [i,check] of snapshot.checks.entries()){
    const row=add(list,'a',null,check.up?'good':'bad');
    row.href='#incidents';
    row.append(icon(['card','box','layers'][i]||'pulse'));
    add(row,'b',check.service);
    const detail=add(row,'span',snapshot.demo?demoSummary(check.observation):check.observation,'obs');
    detail.title=check.observation;
    add(row,'span',check.up?'Passed':'Failed','pill');
    row.append(icon('next'));
  }
  serviceEvents=snapshot.history;
  renderActivity();
}

select('#projectCard').onclick=event=>{
  if(!workspaceInfo?.declarations){event.preventDefault();openImport();}
};
select('#refresh').onclick=()=>{workspace();refreshMonitor();};
function renderMonitor(snapshot){
  renderHome(snapshot);
  if(!snapshot.demo){
    select('.labLabel').textContent='LOCAL HTTP • 15 SECONDS BETWEEN ROUNDS';
    select('#incidents>p').textContent='Monitoring three local health endpoints. HTTP 2xx counts as passing. A failed probe alone cannot establish the internal root cause.';
    select('#recover').hidden=select('#reproduce').hidden=true;
  }
  const checks=select('#checks');
  const findings=select('#findings');
  const events=select('#events');
  const time=value=>new Date(value).toLocaleTimeString();
  const failed=snapshot.checks.filter(check=>!check.up);
  select('#checkTime').textContent=failed.length+' failed · '+(snapshot.checks.length-failed.length)+' passed · Checked '+time(snapshot.checkedAt);
  checks.replaceChildren();
  findings.replaceChildren();
  events.replaceChildren();
  for(const check of snapshot.checks){
    const card=add(checks,'div',null,check.up?'passed':'failed');
    add(card,'small',check.up?'●  PASSED':'●  FAILED');
    add(card,'strong',check.service);
    add(card,'code',check.observation);
    if(!check.up){
      const report=add(findings,'div');
      add(report,'b',check.service);
      add(report,'p',check.cause);
      add(report,'small','Suggested fix');
      add(report,'p',check.fix);
    }
  }
  if(!failed.length)add(findings,'p','All three checks passed. Earlier failures remain in the log.');
  for(const event of snapshot.history){
    const row=add(events,'div');
    add(row,'time',time(event.time));
    add(row,'b',event.level,event.level==='ERROR'?'failed':'passed');
    add(row,'code',event.service+' · '+event.message);
  }
}
let refreshing=false;
async function refreshMonitor(action=''){
  if(refreshing)return;
  refreshing=true;
  const buttons=[select('#recover'),select('#reproduce')];
  buttons.forEach(button=>button.disabled=true);
  try{
    const snapshot=await request('incidents'+action,null,action?'POST':'GET');
    renderMonitor(snapshot);
  }catch(error){
    select('#brief').textContent='Service checks are unavailable.';
    select('#services').textContent='Could not load service status.';
    select('#badge').hidden=true;
    select('#checked').textContent=error.message;
    select('#checkTime').textContent='Status unavailable. '+error.message;
    for(const id of ['#checks','#findings','#events'])select(id).replaceChildren();
  }finally{
    buttons.forEach(button=>button.disabled=false);
    refreshing=false;
  }
}
select('#recover').onclick=()=>refreshMonitor('/recover');
select('#reproduce').onclick=()=>refreshMonitor('/reproduce');
select('#investigate').onclick=()=>fillPrompt('Which services failed? Show the RCA and recommended fixes.');
setInterval(()=>{
  if(!document.hidden && ['home','incidents'].includes(view))refreshMonitor();
},5000);

workspace();
navigate();

const select = selector => document.querySelector(selector);
function add(parent,tag,text,style) {
  const item=document.createElement(tag);
  if(text!=null)item.textContent=text;
  if(style)item.className=style;
  parent.append(item);
  return item;
}
const panels=[...document.querySelectorAll('section')];
for(const panel of panels){
  const tab=add(select('nav'),'button',panel.querySelector('h1').textContent);
  tab.onclick=()=>{
    panels.forEach(p=>p.hidden=p!==panel);
    for(const b of select('nav').children)b.setAttribute('aria-pressed',b===tab);
  };
}
select('nav button').click();
const examples={
  'Asset lookup':select('#query textarea').value,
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
    }catch(error){
      out.replaceChildren();
      add(out,'div',error.message,'error');
    }finally{button.disabled=false;}
  };
}
bind('import','source/import',(out,r)=>{out.textContent=r.declarations+' declarations indexed.'; select('#source article').replaceChildren();resetView(); workspace();});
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
  for(const button of document.querySelectorAll('#chat button,#project button,#clear,#import button'))button.disabled=value;
  promptBox.disabled=value;
}
async function request(path,body,method='POST'){
  const response=await fetch('/api/'+path,{method,headers:{'Content-Type':'application/json'},body:body?JSON.stringify(body):undefined});
  if(method==='DELETE'&&response.ok)return;
  const data=await response.json();
  if(!response.ok)throw Error(data.detail||'Request failed ('+response.status+')');
  return data;
}
async function workspace(){
  try{
    const info=await request('chat',null,'GET');
    statusLine.textContent=(info.declarations?info.declarations+' indexed declarations':'No project imported')+' · Reader target '+info.database;
    const examples=select('#suggestions');
    examples.replaceChildren();
    const suggestions=['How does this project work?','Which tables are used?'];
    if(info.tables.length){
      const table=info.tables[0];
      suggestions.push('Where is '+table+' used and show me 5 rows from '+table);
    }
    for(const question of suggestions)add(examples,'button',question).onclick=()=>{promptBox.value=question;promptBox.focus()};
  }catch(error){statusLine.textContent=error.message;}
}
select('#project').onsubmit=async event=>{
  event.preventDefault();
  busy(true);statusLine.textContent='Reading Java files and building the index…';
  try{
    await request('source/import',{path:select('#project input').value.trim()});
    resetView();
    select('#source article').replaceChildren();
    await workspace();
  }catch(error){statusLine.textContent=error.message;}
  finally{busy(false);}
};
select('#clear').onclick=async()=>{
  try{await request('chat',null,'DELETE');resetView();await workspace();}
  catch(error){statusLine.textContent=error.message;}
};
promptBox.onkeydown=event=>{
  if(event.key==='Enter'&&!event.shiftKey){event.preventDefault();select('#chat').requestSubmit();}
};
select('#chat').onsubmit=async event=>{
  event.preventDefault();
  const question=promptBox.value.trim();
  if(!question)return;
  busy(true);
  add(thread,'div',question,'question');
  const turn=add(thread,'article','Reading the project and checking your request…');
  turn.scrollIntoView({block:'nearest'});
  try{
    const reply=await request('chat',{question});
    turn.replaceChildren();
    if(reply.answer){
      add(turn,'small','DEVINTEL');
      add(turn,'p',reply.answer);
    }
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
    promptBox.value='';
  }catch(error){turn.replaceChildren();add(turn,'p',error.message,'error');}
  finally{busy(false);turn.scrollIntoView({block:'start'});}
};
workspace();

const select = selector => document.querySelector(selector);
function add(parent,tag,text,style) {
  const item=document.createElement(tag);
  if(text!=null)item.textContent=text;
  if(style)item.className=style;
  parent.append(item);
  return item;
}
const paths={
  branch:'M6 8v8M6 14c0-4 12 0 12-6M3 5a3 3 0 1 0 6 0 3 3 0 1 0-6 0M15 5a3 3 0 1 0 6 0 3 3 0 1 0-6 0M3 19a3 3 0 1 0 6 0 3 3 0 1 0-6 0',
  download:'M12 3v12m-5-5 5 5 5-5M4 16v5h16v-5',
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
const phone=matchMedia('(max-width:860px)');
function sidebar(open){
  document.body.classList.toggle('open',phone.matches&&open);
  document.body.classList.toggle('compact',!phone.matches&&!open);
  select('#shade').hidden=!phone.matches||!open;
  select('#rail').inert=phone.matches&&!open;
}
phone.onchange=()=>sidebar(!phone.matches);
sidebar(!phone.matches);
select('#menu').onclick=()=>{sidebar(true);select('#collapse').focus()};
select('#shade').onclick=select('#collapse').onclick=()=>{sidebar(false);select('#menu').focus()};
function openView(id){
  document.querySelectorAll('main section').forEach(s=>s.hidden=s.id!==id);
  document.querySelectorAll('[data-view]').forEach(b=>{
    if(b.dataset.view===id){
      b.setAttribute('aria-current','page');
      select('#page').textContent=b.textContent;
    }else b.removeAttribute('aria-current');
  });
  if(phone.matches)sidebar(false);
  window.scrollTo(0,0);
  document.title='DevIntel · '+select('#page').textContent;
  if(id==='incidents')refreshMonitor();
  if(id==='ask'&&thread.childElementCount){setPanel(false);promptBox.focus({preventScroll:true});}
}
document.querySelectorAll('[data-view]').forEach(b=>b.onclick=()=>openView(b.dataset.view));
function theme(light){
  document.documentElement.classList.toggle('light',light);
  const button=select('#theme');
  button.replaceChildren(icon(light?'moon':'sun'));
  button.title=light?'Switch to dark theme':'Switch to light theme';
  button.setAttribute('aria-label',button.title);
  window.dispatchEvent(new Event('appearance'));
}
theme(localStorage.getItem('devintel-theme')==='light');
select('#theme').onclick=()=>{
  const light=!document.documentElement.classList.contains('light');
  localStorage.setItem('devintel-theme',light?'light':'dark');
  theme(light);
};
const importer=select('#importer');
function openImport(){
  if(phone.matches)sidebar(false);
  select('#importStatus').replaceChildren();
  importer.showModal();
  select('#location').focus();
}
document.querySelectorAll('[data-import]').forEach(b=>b.onclick=openImport);
const archive=select('#archive');
archive.onchange=()=>{if(archive.files.length)select('#location').value='';};
select('#location').oninput=()=>{archive.value='';};
select('#fixture').onclick=()=>{archive.value='';select('#location').value='src/test/java/devintel/example'};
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
  showRows(out,data);
}
function showRows(out,data){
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
    out.textContent={schema:'Reading PostgreSQL metadata…',search:'Searching the source index…',query:'Preparing a read-only query…'}[id];
    try{
      const body=id==='schema'?await request(path,null,'GET'):await request(path,Object.fromEntries(new FormData(form)));
      out.replaceChildren();
      display(out,body);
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
  const controller=new AbortController();
  const timeout=setTimeout(()=>controller.abort(),method==='GET'?15000:210000);
  const health=select('#health');
  try{
    const upload=body instanceof FormData;
    const response=await fetch('/api/'+path,{method,signal:controller.signal,cache:'no-store',
      headers:upload?{}:{'Content-Type':'application/json'},body:upload?body:body?JSON.stringify(body):undefined});
    if(response.ok){
      health.textContent='API online';
      health.classList.add('online');
      if(method==='DELETE')return;
    }
    const data=await response.json().catch(error=>{
      if(error.name==='AbortError')throw error;
      throw Error('Unexpected server response (HTTP '+response.status+'). Check the application log.');
    });
    if(!response.ok)throw Error(data.detail||'Request failed (HTTP '+response.status+')');
    return data;
  }catch(error){
    if(error.name==='AbortError'){
      health.textContent='Timed out';
      health.classList.remove('online');
      throw Error('Request timed out. Check the service before retrying.');
    }
    if(error instanceof TypeError){
      health.textContent='Disconnected';
      health.classList.remove('online');
      throw Error('Cannot reach DevIntel. Check that Spring Boot is running and try again.');
    }

    throw error;
  }finally{clearTimeout(timeout);}
}
let workspaceInfo;
for(const button of document.querySelectorAll('[data-open]')){
  button.onclick=()=>openView(button.dataset.open);
}
const shortcuts=[
  ['flow','Trace a request','How does this project work?'],
  ['pulse','Investigate failures','Which services failed? Show the RCA and recommended fixes.'],
  ['database','Look up an asset','Show me all details from RM_ASSET_MASTER where asset ID is 100245.']
];
for(const [image,title,text] of shortcuts){
  const button=add(select('#suggestions'),'button',title);
  button.prepend(icon(image));
  if(image==='database'){button.id='assetShortcut';button.hidden=true;}
  if(image==='flow')button.id='flowShortcut';
  button.onclick=()=>fillPrompt(text);
}

const preview=select('#filePreview');
async function inspectFile(path){
  select('#fileName').textContent=path;
  const out=select('#fileExcerpts');
  out.textContent='Loading indexed source…';
  const askFile=select('#askFile');
  askFile.disabled=true;
  preview.showModal();
  try{
    const items=await request('source/file',{path});
    if(!preview.open||select('#fileName').textContent!==path)return;
    out.replaceChildren();
    showEvidence(out,items);
    out.querySelector('details').open=true;
    askFile.disabled=false;
    askFile.onclick=()=>{preview.close();selectSource('Code: Explain file '+path,path);};
  }catch(error){out.textContent=error.message;}
}
let indexMode='api';
function showIndex(){
  const showTables=indexMode==='table';
  const showFiles=indexMode==='file';
  const filter=select('#filterIndex').value.toLowerCase().trim();
  const out=select('#indexRows');
  out.replaceChildren();
  out.scrollTop=0;
  const info=workspaceInfo;
  select('#apiList').setAttribute('aria-pressed',String(indexMode==='api'));
  select('#tableList').setAttribute('aria-pressed',String(showTables));
  select('#fileList').setAttribute('aria-pressed',String(showFiles));
  select('#fileList span').textContent=info?.files.length??'–';
  select('#apiList span').textContent=info?.endpoints.length??'–';
  select('#tableList span').textContent=info?.tables.length??'–';
  if(!info?.declarations){
    add(out,'p',info?'Import a project to browse its source files.':'Source index unavailable.');
    return;
  }
  const rows=showFiles?info.files:showTables?info.tables.slice().sort():info.endpoints;
  if(!rows.length){
    add(out,'p',showTables?'No explicit table references found.':'No Spring API methods found.');
    return;
  }
  for(const item of rows){
    const title=showFiles?item.split('/').pop():showTables?item:item.symbol;
    const subtitle=showFiles?(title===item?'':item):showTables?'':item.path.split('/').pop()+':'+item.line;
    if(!((showFiles||showTables)?item:item.verb+' '+title+' '+item.path).toLowerCase().includes(filter))continue;
    const row=add(out,'button');
    row.title=showFiles?item:showTables?'Find source references to '+item:item.path+':'+item.line;
    if(showFiles)row.append(icon('code'));
    else if(showTables)row.append(icon('database'));
    else add(row,'span',item.verb,'verb '+item.verb);
    const label=add(row,'span',title,'method');
    if(subtitle)add(label,'small',subtitle);
    row.append(icon('arrow'));
    row.onclick=()=>{
      if(showFiles){inspectFile(item);return;}
      selectSource(showTables?'Where is '+item+' used in the project?':'Explain the flow of '+item.symbol,title);
    };
  }
  if(!out.childElementCount)add(out,'p','No matches. Try another filter.');
}
function selectSource(question,title){
  const draft=promptBox.disabled?queuedDraft:promptBox.value;
  const next=draft.trim()?draft.trimEnd()+' '+title:question;
  if(next.length>promptBox.maxLength){notify('The selection would exceed the question limit.');return;}
  if(promptBox.disabled){
    queuedDraft=next;
    notify('Selection saved for the next question.');
  }else fillPrompt(next);
}
function changeIndex(mode){
  indexMode=mode;
  select('#filterIndex').value='';
  showIndex();
}
select('#apiList').onclick=()=>changeIndex('api');
select('#tableList').onclick=()=>changeIndex('table');
select('#fileList').onclick=()=>changeIndex('file');
select('#filterIndex').oninput=showIndex;
let queuedDraft='';
function fillPrompt(text){
  if(promptBox.disabled)return;
  openView('ask');
  promptBox.value=text;
  promptBox.focus();
  promptBox.setSelectionRange(text.length,text.length);
}
let workspaceRequest=0;
async function workspace(importedName){
  const current=++workspaceRequest;
  const health=select('#health');
  try{
    const info=await request('chat',null,'GET');
    if(current!==workspaceRequest)return;
    if(workspaceInfo && workspaceInfo.revision!==info.revision && !importedName){
      resetChat();
      select('#source article').replaceChildren();
      notify('The source index changed. Previous answers were cleared.');
    }
    const indexChanged=workspaceInfo?.revision!==info.revision;
    workspaceInfo=info;
    if(importedName){
      sessionStorage.setItem('devintel-label',importedName);
      sessionStorage.setItem('devintel-revision',String(info.revision));
    }
    const sameIndex=sessionStorage.getItem('devintel-revision')===String(info.revision);
    const name=info.declarations?(sameIndex&&sessionStorage.getItem('devintel-label')||info.application||'Indexed project'):'Choose project';
    select('#assetShortcut').hidden=select('#assetExamples').hidden=!info.assetExamples;
    select('#projectName').textContent=select('#scopeName').textContent=name;
    select('#projectTitle').textContent=info.declarations?name:'Project workspace';
    select('#switchProject').replaceChildren(icon('folderPlus'),info.declarations?'Switch project':'Import project');
    select('#flowShortcut').hidden=!info.declarations;
    select('#flowShortcut').lastChild.textContent=info.endpoints.length?'Trace a request':'Explain project';
    select('#askHint').textContent=info.declarations
      ? info.files.length.toLocaleString()+' files  ·  '+info.endpoints.length+' API methods  ·  '+info.tables.length+' table references'
      : 'Import a GitHub repository, local folder or ZIP.';
    if(indexChanged)changeIndex(info.endpoints.length?'api':'file');
    statusLine.textContent=info.declarations?info.files.length+' files':'No active index';
    select('#target').textContent=info.database;
    select('#displayName').textContent=info.displayName||'Local user';
    select('#avatar').textContent=Array.from(info.displayName||'?')[0].toUpperCase();
    health.textContent='API online';
    health.classList.add('online');
  }catch(error){
    if(current!==workspaceRequest)return;
    workspaceInfo=null;
    select('#projectTitle').textContent='Project workspace';
    select('#flowShortcut').hidden=true;
    showIndex();
    select('#assetShortcut').hidden=select('#assetExamples').hidden=true;
    health.textContent='Unavailable';
    health.classList.remove('online');
    select('#askHint').textContent='Reconnect to the server to ask a question.';
    statusLine.textContent='Index unavailable';
    select('#target').textContent='Unavailable';
    notify(error.message);
  }
}
const ask=select('#ask');
const panelToggle=select('#switchMode');
function setPanel(expanded){
  ask.classList.toggle('panelOpen',expanded);
  panelToggle.setAttribute('aria-expanded',String(expanded));
}
function showConversation(active){
  ask.classList.toggle('started',active);
  thread.hidden=!active;
  setPanel(false);
}
panelToggle.onclick=()=>setPanel(!ask.classList.contains('panelOpen'));
ask.addEventListener('keydown',event=>{
  if(event.key==='Escape'&&ask.classList.contains('panelOpen')){
    setPanel(false);
    panelToggle.focus();
  }
});
promptBox.addEventListener('focus',()=>setPanel(false));
function resetChat(){
  queuedDraft='';
  resetView();
  showConversation(false);
  select('#history').replaceChildren();
  select('#recent').hidden=true;
}
select('#project').onsubmit=async event=>{
  event.preventDefault();
  const path=select('#location').value.trim();
  const zip=archive.files[0];
  if(!path&&!zip){select('#importStatus').textContent='Enter a GitHub URL, folder path or select a ZIP.';return;}
  if(zip?.size>50*1024*1024){select('#importStatus').textContent='Choose a ZIP smaller than 50 MB.';return;}
  const out=select('#importStatus');
  out.textContent='Reading source files and building the index…';
  out.className='pending';
  busy(true);
  const keepOpen=e=>e.preventDefault();
  importer.addEventListener('cancel',keepOpen);
  importer.querySelector('.close').disabled=true;
  try{
    const draft=workspaceInfo?.declarations?'':promptBox.value;
    const body=zip?new FormData():{path};
    if(zip)body.append('file',zip);
    const result=await request(zip?'source/import/zip':'source/import',body);
    const label=zip?zip.name.replace(/\.zip$/i,''):path.split(/[?#]/)[0].split('/tree/')[0].split(/[\\/]/).filter(Boolean).pop()?.replace(/\.git$/i,'');
    const name=path==='src/test/java/devintel/example'?'Order lookup example':label&&label!=='.'?label:'Local project';
    resetChat();
    promptBox.value=draft;
    select('#source article').replaceChildren();
    select('#search input').value='';
    importer.close();
    openView('ask');
    await workspace(name);
    const report=[result.files+' files indexed'];
    if(result.javaFallbacks)report.push(result.javaFallbacks+' Java files indexed as text');
    if(result.skipped)report.push(result.skipped+' unreadable, empty or oversized files skipped');
    if(result.embeddingFailed)report.push('Embeddings unavailable. Text search remains active.');
    notify(report.join(' · '));
    archive.value='';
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
    openView('ask');
    await workspace();
  }catch(error){notify(error.message);}
  finally{busy(false);promptBox.focus();}
};
document.addEventListener('keydown',event=>{
  if(select('dialog[open]'))return;
  if(event.key==='Escape'&&phone.matches)sidebar(false);
  if((event.ctrlKey||event.metaKey)&&event.key.toLowerCase()==='k'){
    event.preventDefault();
    select('#clear').click();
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
// Keep AI output and repository text inert. Only create controls for real source references.
function inlineText(parent,text,refs){
  for(const token of text.split(/(\[\d{1,3}\]|\*\*[^*\n]+\*\*|`[^`\n]+`)/g)){
    if(!token)continue;
    const ref=refs[Number(token.slice(1,-1))-1];
    if(/^\[\d+\]$/.test(token)&&ref){
      const link=add(parent,'button',token,'citation');
      link.title=ref.querySelector('summary').textContent;
      link.setAttribute('aria-label','Open source '+link.title);
      link.onclick=()=>{
        ref.parentElement.open=true;
        ref.open=true;
        ref.querySelector('summary').focus({preventScroll:true});
        ref.scrollIntoView({block:'start'});
      };
    }else if(token.startsWith('**')&&token.endsWith('**')&&token.length>4){
      add(parent,'strong',token.slice(2,-2));
    }else if(token.startsWith('`')&&token.endsWith('`')&&token.length>2){
      add(parent,'code',token.slice(1,-1));
    }else parent.append(token);
  }
}

function showReply(turn,reply){
  let text=reply.answer.trim();
  const refs=document.createElement('details');
  add(refs,'summary','Source references ('+reply.evidence.length+')');
  showEvidence(refs,reply.evidence);
  const targets=Array.from(refs.querySelectorAll('details'));
  const heading=text.split('\n')[0];
  const labeled=/^(About DevIntel • Build guide|Project in brief|Static project overview|General answer • Local Ollama|Model interpretation|(?:Synthetic|HTTP) checks at .+)$/.test(heading);
  const label=labeled?heading:reply.data?'Database':targets.length?'Indexed source':'DevIntel';
  add(turn,'small',label);
  if(labeled)text=text.slice(heading.length).trim();
  // Keep the plain-language summary readable. All linked files and lines remain below it.
  if(heading==='Project in brief')text=text.replace(/ \[\d+\]/g,'');
  const [body,trace]=text.split('\n\nStatic call trace\n',2);
  let block=null;
  for(const line of body.split('\n')){
    if(line.trimStart().startsWith('```')){
      if(block)block=null;
      else block=add(turn,'pre','');
    }else if(block){
      block.textContent+=line+'\n';
    }else if(line.trim()){
      const row=add(turn,'p');
      const prefix=line.match(/^(Root cause|Fix|Observation|Next step|Payment|Inventory|Catalog) (?:—|•) /);
      if(prefix)add(row,'strong',prefix[0]);
      inlineText(row,prefix?line.slice(prefix[0].length):line,targets);
    }
  }
  if(trace){
    const links=add(turn,'details');
    add(links,'summary','Static call trace');
    for(const line of trace.split('\n'))inlineText(add(links,'p'),line,targets);
  }
  reply.warnings.forEach(message=>add(turn,'p',message,'error'));
  if(reply.data){
    const data=reply.data;
    const title=data.preview?'Preview only · SQL was not executed':
      (data.count===0?'No matching rows':data.count===1?'1 row returned':data.count+' rows returned')+' · '+data.elapsedMs+' ms';
    add(turn,'h3',title);
    add(turn,'p',reply.database);
    if(!data.preview)showRows(turn,data);
    const sql=add(turn,'details');
    sql.open=data.preview;
    add(sql,'summary',data.preview?'SQL preview':'SQL and parameters');
    add(sql,'pre',data.sql);
    if(!data.preview)add(sql,'pre',JSON.stringify(data.parameters,null,2));
    add(sql,'p',data.explanation);
  }
  if(targets.length)turn.append(refs);
}

select('#chat').onsubmit=async event=>{
  event.preventDefault();
  const question=promptBox.value.trim();
  if(promptBox.disabled)return;
  if(!question){notify('Enter a question before sending.');promptBox.focus();return;}
  busy(true);
  if(!workspaceInfo||!select('#health').classList.contains('online'))await workspace();
  if(!workspaceInfo){busy(false);return;}
  showConversation(true);
  remember(question);
  const heading=add(thread,'h2',question,'question');
  const turn=add(thread,'article','Checking your question…','pending');
  const timer=setTimeout(()=>{turn.textContent='Still working. Local inference can take a moment.';},8000);
  turn.scrollIntoView({block:'nearest'});
  try{
    const reply=await request('chat',{question});
    turn.replaceChildren();
    showReply(turn,reply);
    promptBox.value='';
  }catch(error){turn.replaceChildren();add(turn,'p',error.message,'error');}
  finally{
    clearTimeout(timer);
    turn.className='';
    busy(false);
    if(queuedDraft){promptBox.value=queuedDraft;queuedDraft='';}
    if(!ask.hidden){
      heading.scrollIntoView({block:'start'});
      if(!ask.classList.contains('panelOpen')&&!select('#overview').contains(document.activeElement))
        promptBox.focus({preventScroll:true});
    }
  }
};
workspace();
window.addEventListener('focus',()=>{
  if(!promptBox.disabled&&!importer.open)workspace();
});
window.addEventListener('online',()=>workspace());
window.addEventListener('offline',()=>{
  // A loopback application can remain available without an internet connection.
  workspace();
});

let logSnapshot=null;
const failureFilter=select('#failuresOnly');
const downloadLog=select('#downloadLog');

function sourceLabel(source,synthetic){
  if(!source)return 'Source location unavailable';
  const file=(source.file||'Unknown file')+(source.line>0?':'+source.line:'');
  return (synthetic?'Source':'Local probe')+' · '+file+' · '+source.method+'()';
}

function showFailureLine(parent,source,synthetic){
  const line=add(parent,'div',null,'failureLine');
  add(line,'span',sourceLabel(source,synthetic));
  if(source?.code)add(line,'code',source.code);
}

function visibleEvents(){
  return (logSnapshot?.history||[]).filter(e=>!failureFilter.checked||e.level==='ERROR');
}

function renderLog(){
  const events=select('#events');
  const rows=visibleEvents();
  events.replaceChildren();
  downloadLog.disabled=!rows.length;
  failureFilter.disabled=!logSnapshot;
  select('#eventCount').textContent=logSnapshot?rows.length+' of '+logSnapshot.history.length+' retained events':'';
  if(!logSnapshot)return;
  if(!rows.length)add(events,'p','No matching events in the retained history.');
  for(const event of rows){
    const row=add(events,'div');
    const stamp=add(row,'time',new Date(event.time).toLocaleString());
    stamp.dateTime=stamp.title=event.time;
    add(row,'b',event.level,event.level==='ERROR'?'failed':'passed');
    const info=add(row,'div',null,'eventInfo');
    add(info,'strong',event.service);
    add(info,'code',event.message);
    if(event.level==='ERROR'){
      showFailureLine(info,event.source,logSnapshot.demo);
      const details=add(info,'details');
      add(details,'summary',logSnapshot.demo?'Root cause and suggested fix':'Observation and next step');
      add(details,'p',event.cause);
      add(details,'p',event.fix);
    }
  }
}
failureFilter.onchange=renderLog;

// Export the displayed snapshot. A background poll must not change the selected rows mid-download.
downloadLog.onclick=()=>{
  const rows=visibleEvents();
  if(!logSnapshot||!rows.length)return;
  const synthetic=logSnapshot.demo;
  const lines=['DevIntel | '+(synthetic?'Synthetic transactions':'HTTP health checks'),
    'Checked through '+logSnapshot.checkedAt+' | UTC | newest first | '+rows.length+' events',
    failureFilter.checked?'Failures only':'All retained state changes'];
  if(!synthetic)lines.push('Code locations identify the DevIntel probe. Remote source and stack traces are unavailable.');
  for(const event of rows){
    lines.push('',event.time+' '+event.level+' '+event.service+' | '+event.message);
    if(event.level==='ERROR'){
      lines.push(sourceLabel(event.source,synthetic));
      if(event.source?.code)lines.push('  '+event.source.code);
      lines.push((synthetic?'Root cause: ':'Observation: ')+event.cause,
        (synthetic?'Suggested fix: ':'Next step: ')+event.fix);
    }
  }
  const blob=new Blob([lines.join('\r\n')+'\r\n'],{type:'text/plain;charset=utf-8'});
  const link=document.createElement('a');
  link.href=URL.createObjectURL(blob);
  link.download='devintel-'+(failureFilter.checked?'failures':'events')+'-'+new Date().toISOString().replace(/[:.]/g,'-')+'.log';
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(()=>URL.revokeObjectURL(link.href),30000);
};

function serviceSummary(snapshot){
  const panel=select('#serviceRows');
  panel.replaceChildren();
  const label=select('#monitorLabel');
  const summary=select('#checkSummary');
  const failures=snapshot?.checks.filter(check=>!check.up).length;
  summary.classList.toggle('alert',Boolean(failures));
  if(!snapshot){summary.textContent='Checks unavailable';label.textContent='Service checks unavailable';return;}
  summary.textContent=(snapshot.demo?'Synthetic':'HTTP')+' · '+(failures?failures+' failed':'All passed');
  const time=new Date(snapshot.checkedAt).toLocaleTimeString();
  label.textContent=(snapshot.demo?'Synthetic transactions':'HTTP probes')+' · '+time;
  for(const check of snapshot.checks){
    const row=add(panel,'div',null,check.up?'ok':'failed');
    add(row,'b',check.service);
    add(row,'span',check.up?'Passed':'Failed');
    add(row,'small',check.observation);
  }
}
function renderMonitor(snapshot){
  serviceSummary(snapshot);
  const synthetic=snapshot.demo===true;
  select('.monitorMode').textContent=(synthetic?'Synthetic transactions':'HTTP health checks')+' · 15 s between rounds';
  select('#incidents>p').textContent=synthetic
    ? 'Controlled inputs test payment, inventory and catalog logic inside DevIntel. These checks measure transaction outcomes, not service uptime.'
    : 'Each configured endpoint must return HTTP 2xx. A failed request alone cannot establish the internal cause.';
  select('#recover').hidden=!synthetic||!snapshot.faults;
  select('#reproduce').hidden=!synthetic||snapshot.faults;
  select('#investigate').disabled=false;
  select('#analysisHeading').textContent=synthetic?'Failure analysis':'Observations and next steps';
  const checks=select('#checks');
  const findings=select('#findings');
  const time=value=>new Date(value).toLocaleString(undefined,{month:'short',day:'numeric',hour:'2-digit',minute:'2-digit',second:'2-digit'});
  const failed=snapshot.checks.filter(check=>!check.up);
  select('#checkTime').textContent=failed.length+' failed · '+(snapshot.checks.length-failed.length)+' passed · Checked '+time(snapshot.checkedAt);
  checks.replaceChildren();
  findings.replaceChildren();
  for(const check of snapshot.checks){
    const card=add(checks,'div',null,check.up?'passed':'failed');
    add(card,'small',check.up?'●  PASSED':'●  FAILED');
    add(card,'strong',check.service);
    add(card,'code',check.observation);
    if(!check.up){
      const report=add(findings,'div');
      add(report,'b',check.service);
      showFailureLine(report,check.source,synthetic);
      add(report,'p',check.cause);
      add(report,'small',synthetic?'Suggested fix':'Next step');
      add(report,'p',check.fix);
    }
  }
  if(!failed.length)add(findings,'p','All three checks passed. Earlier failures remain in the log.');
  const changed=logSnapshot?.demo!==snapshot.demo||JSON.stringify(logSnapshot?.history)!==JSON.stringify(snapshot.history);
  logSnapshot=snapshot;
  if(changed)renderLog();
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
    select('.monitorMode').textContent='Monitoring unavailable';
    select('#incidents>p').textContent='';
    select('#recover').hidden=select('#reproduce').hidden=true;
    select('#investigate').disabled=true;
    select('#checkTime').textContent='Status unavailable. '+error.message;
    serviceSummary(null);
    logSnapshot=null;
    renderLog();
    for(const id of ['#checks','#findings'])select(id).replaceChildren();
  }finally{
    buttons.forEach(button=>button.disabled=false);
    refreshing=false;
  }
}
select('#recover').onclick=()=>refreshMonitor('/recover');
select('#reproduce').onclick=()=>refreshMonitor('/reproduce');
select('#investigate').onclick=()=>fillPrompt('Which services failed? Show the RCA and recommended fixes.');
refreshMonitor();
setInterval(()=>{
  if(!document.hidden&&(!select('#incidents').hidden||!ask.hidden))refreshMonitor();
},5000);

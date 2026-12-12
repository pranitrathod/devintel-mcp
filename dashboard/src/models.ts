export interface Entry { id:number; time:string; service:string; kind:string; message:string }
export interface Hypothesis {cause:string; signalTypes:number; evidenceIds:number[]; nextCheck:string}
export interface Link {caller:string;target:string}
export interface Case {
 id:string; synthetic:boolean; severity:string; exposed:string[]; triggers:number[]; links:Link[];
 latency:{time:string;millis:number}[];
 investigation:{timeline:Entry[];hypotheses:Hypothesis[];observedServices:string[];assessment:string}
}
export interface View {incident:Case;related:string[];sensitivity:{omitted:string;severity:string;affected:number;lead:string}[]}
export interface Unit {name:string;path:string;dependencies:string[];methods:string[];routes:{mapping:string;method:string;line:number;calls:string[]}[]}
export interface Graph {repository:string;units:Unit[];skipped:string[]}

export function impact(units:Unit[],selected:Unit){
 const reached=new Set([selected.name]);
 for(let size=-1;size!==reached.size;){
   size=reached.size;
   for(const u of units)if(u.dependencies.some(n=>reached.has(n)))reached.add(u.name);
 }
 return units.filter(u=>u!==selected&&reached.has(u.name));
}

export function layout(c:Case){
 const names=[...new Set([...c.links.flatMap(e=>[e.caller,e.target]),...c.investigation.observedServices])];
 const columns=new Map<string,number>();
 for(const n of names)if(!c.links.some(e=>e.target===n))columns.set(n,0);
 for(let i=0;i<names.length;i++)for(const e of c.links)
   if(!columns.has(e.target)&&columns.has(e.caller))columns.set(e.target,columns.get(e.caller)!+1);
 const rows=new Map<number,number>();
 const nodes=names.map(name=>{
   const col=columns.get(name)??0;
   const row=rows.get(col)??0;rows.set(col,row+1);
   return {name,x:78+col*178,y:0,row,col};
 });
 const count=Math.max(...rows.values());
 for(const n of nodes)n.y=60+(count-rows.get(n.col)!)*47+n.row*94;
 const edges=c.links.map(e=>{
   const a=nodes.find(n=>n.name===e.caller)!,b=nodes.find(n=>n.name===e.target)!;
   const mid=(a.x+b.x)/2;
   return {d:'M'+a.x+' '+a.y+' C'+mid+' '+a.y+' '+mid+' '+b.y+' '+b.x+' '+b.y,hot:c.exposed.includes(a.name)&&c.exposed.includes(b.name)};
 });
 return {nodes,edges,width:156+178*Math.max(...rows.keys()),height:26+94*count};
}

export interface Fact {
  owner:string;method:string;path:string;line:number;calls:string[];invokes:string[];
  data:{operation:string;target:string;line:number}[]
}
export interface Graph {evidence:Fact[]}
export const key=(f:Fact)=>f.owner+'.'+f.method;
export function searchCode(graph:Graph,question:string){
  const q=question.toLowerCase().replace(/\.java\b/g,'');
  const tokens=q.match(/[a-z_$][\w$]*/g)||[];
  const routes=graph.units.flatMap(u=>u.routes.map(r=>({...r,owner:u.name,path:u.path})));
  const requested=q.match(/\/[a-z0-9_.{}/-]+/)?.[0]?.replace(/[./]+$/,'');
  const verb=q.match(/\b(get|put|post|patch|delete)\s+\//)?.[1];
  const matches=routes.filter(r=>{
    const [action,url]=r.mapping.toLowerCase().split(' ');
    return requested===url && (!verb||action===verb||action==='any');
  });
  if(requested&&!matches.length)return [];
  const exact=graph.units.filter(u=>tokens.some(t=>t===u.name.toLowerCase()));
  const targets=new Set(matches.map(r=>r.owner+'.'+r.method));
  const score=(f:Fact)=>{
    if(targets.size)return targets.has(key(f))?100:0;
    if(exact.length&&!exact.some(u=>u.path===f.path&&u.name===f.owner))return 0;
    if(q.includes(key(f).toLowerCase()))return 120;
    if(tokens.some(t=>t===f.method.toLowerCase()&&!['do','get','set','is','what'].includes(t)))return 85;
    if(exact.length)return 60;
    if(f.data.some(d=>tokens.some(t=>d.target.toLowerCase()===t)))return 55;
    const words=(f.owner+' '+f.method+' '+f.calls.join(' ')).replace(/([a-z])([A-Z])/g,'$1 $2').toLowerCase().split(/[^a-z0-9]+/);
    return tokens.filter(t=>t.length>3&&!['what','where','which','does','this','that','show','explain','table','tables','class','code','method','java','from','with','used','flow','belong','work'].includes(t)&&words.includes(t)).length;
  };
  const ranked=graph.evidence.map(f=>({f,s:score(f)})).filter(x=>x.s>0).sort((a,b)=>b.s-a.s);
  if(!ranked.length)return [];
  const roots=ranked.filter(x=>x.s===ranked[0].s).map(x=>x.f);
  const seen=new Set<Fact>();
  const walk=(f:Fact,depth:number):{fact:Fact;depth:number}[]=>{
    if(seen.has(f)||depth>8||seen.size>=60)return [];
    seen.add(f);
    return [{fact:f,depth},...f.invokes.flatMap(target=>graph.evidence.filter(x=>key(x)===target).flatMap(child=>walk(child,depth+1)))];
  };
  return roots.flatMap(f=>walk(f,0));
}

export function describe(f:Fact){
  const operations=f.data.map(d=>({
    MERGE:'upserts rows in',INSERT:'writes to',SELECT:'reads from',UPDATE:'updates',DELETE:'deletes from',CALL:'calls procedure',ENTITY:'maps to'
  } as Record<string,string>)[d.operation]+' '+d.target);
  const actions=operations.map((v,i)=>v.startsWith('undefined')?f.data[i].operation+' · '+f.data[i].target:v);
  if(f.invokes.length)actions.push('calls '+f.invokes.join(', '));
  if(!actions.length&&f.calls.length)actions.push('uses '+f.calls.slice(0,5).join(', '));
  return actions.join(' · ')||'No scoped calls or data access found in this declaration.';
}

export interface Reading {rps:number; errors:number; p95:number; pool:number}
export function condition(r:Reading){
  if(r.errors>=5||r.p95>=1000)return 'Failing';
  if(r.errors>=1||r.p95>=500||r.pool>=90)return 'Degraded';
  return 'Healthy';
}
export const hours=['10 PM','11 PM','12 AM','1 AM','2 AM','3 AM','4 AM','5 AM','6 AM','7 AM','8 AM','9 AM','9:09 AM','9:14 AM'];
// Synthetic snapshots in IST. Values represent independent observations, not production probes.
export const services=[
  ['orders',[80,62,44,30,18,16,21,38,95,175,325,510,960,260],[.1,.1,.1,.1,0,0,0,.1,.1,.2,.4,.7,8.4,.6],[94,90,86,71,65,68,66,72,89,91,106,85,1840,256],[24,20,16,14,10,8,11,13,26,45,72,87,100,55]],
  ['checkout',[98,70,51,38,24,20,27,46,102,185,360,590,1080,310],[.2,.1,.1,0,0,0,.1,.1,.1,.2,.3,.5,3.1,.4],[120,112,91,86,80,75,78,84,110,140,158,220,820,293],[27,19,14,13,11,10,12,15,25,37,49,66,78,51]],
  ['gateway',[250,160,117,83,61,55,76,120,304,525,920,1300,2450,820],[.1,.1,0,0,0,0,.1,0,.1,.1,.2,.3,1.6,.2],[93,82,73,64,60,60,62,70,82,88,91,105,540,173],[18,17,13,10,8,8,8,11,15,22,36,49,60,34]],
  ['catalog',[150,90,65,45,37,35,49,74,202,340,560,710,1370,510],[.1,0,.1,0,0,0,0,0,.1,.1,.1,.1,.2,.1],[62,49,41,39,34,32,37,41,48,55,73,91,124,82],[11,9,7,6,5,5,6,7,11,16,24,30,49,26]]
].map(([name,rates,errors,latencies,pools])=>({name:String(name),series:hours.map((time,i)=>({
  time,rps:Number(rates[i]),errors:Number(errors[i]),p95:Number(latencies[i]),pool:Number(pools[i])
}))}));

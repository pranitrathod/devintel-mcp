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

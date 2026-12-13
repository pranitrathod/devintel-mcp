// A small landscape drawn once per layer. Only the clouds and birds move.
(()=>{
  const canvas=select('#landscape'),ctx=canvas.getContext('2d'),button=select('#motion');
  const W=1400,H=300;
  const reduced=matchMedia('(prefers-reduced-motion: reduce)');
  let stopped=localStorage.getItem('pauseView')==='true'||reduced.matches;
  let front,sky,night,seed,tick=0,visible=false;
  function random(){
    seed=(Math.imul(seed,1664525)+1013904223)>>>0;
    return seed/4294967296;
  }
  function layer(){
    const c=document.createElement('canvas');
    c.width=W*2;c.height=H*2;
    const g=c.getContext('2d');
    g.scale(2,2);
    return g;
  }
  function polygon(g,points,color){
    g.fillStyle=color;g.beginPath();
    for(const [x,y] of points)g.lineTo(x,y);
    g.closePath();g.fill();
  }
  function circle(g,x,y,r,color){
    g.fillStyle=color;g.beginPath();g.arc(x,y,r,0,Math.PI*2);g.fill();
  }
  function pine(g,x,y,h,color){
    g.fillStyle=color;
    g.fillRect(x-h*.012,y-h,h*.024,h);
    for(let j=0;j<9;j++){
      const r=h*(.044+j*.016),base=y-h*(.78-j*.085);
      polygon(g,[[x,base-h*.22],[x-r*(.65+random()*.42),base+2],[x,base-r*.24],[x+r*(.65+random()*.42),base]],color);
    }
  }
  function ridge(g,points,color,trees=0){
    const shape=[];
    for(let i=1;i<points.length;i++){
      const [x,y]=points[i-1],[end,top]=points[i];
      for(let j=x;j<end;j+=2){
        const a=(j-x)/(end-x),k=y+(top-y)*a+Math.sin(j*.12)*1.4+random()*2;
        shape.push([j,k]);
        if(trees&&random()>.44)pine(g,j,k+5,trees*(.24+random()*.8),color);
      }
    }
    polygon(g,[...shape,[W,H+5],[0,H+5]],color);
  }
  function observatory(g,x,y){
    g.save();g.translate(x,y);
    const ink=night?'#121c30':'#253849',wall=night?'#65799a':'#ffe1af';
    g.fillStyle=ink;g.fillRect(-58,-32,113,34);
    g.fillStyle=wall;g.fillRect(-56,-29,42,27);g.fillRect(-26,-51,48,51);
    g.fillStyle=night?'#ffc968':ink;
    for(let k=0;k<5;k++)g.fillRect(-23+k*9,-41,5,10);
    for(let k=0;k<3;k++)g.fillRect(-51+9*k,-22,5,8);
    g.fillRect(-14,-19,11,19);
    g.fillStyle=ink;g.fillRect(-32,-55,70,6);g.fillRect(-62,-33,39,4);
    g.beginPath();g.arc(3,-56,31,Math.PI,2*Math.PI);g.fill();
    g.fillStyle=night?'#97abc7':'#f6ac6f';g.beginPath();g.ellipse(-5,-56,23,31,0,Math.PI,2*Math.PI);g.fill();
    polygon(g,[[-23,-56],[-15,-82],[-9,-85],[-14,-56]],ink);
    polygon(g,[[-18,-66],[-45,-83],[-40,-90],[-12,-72]],ink);
    g.fillRect(51,-62,2,32);g.fillRect(45,-54,14,1);circle(g,52,-63,2,'#ff7b45');
    g.fillStyle=night?'#ffdd89':'#efa469';g.fillRect(30,-24,18,4);
    g.restore();
  }
  function build(){
    seed=2026;night=!document.documentElement.classList.contains('light');
    sky=layer();front=layer();
    const bg=sky.createLinearGradient(0,0,0,H);
    bg.addColorStop(0,night?'#192942':'#a9cdd7');
    bg.addColorStop(.57,night?'#545574':'#ffe2b1');
    bg.addColorStop(1,night?'#a76867':'#f3ab76');
    sky.fillStyle=bg;sky.fillRect(0,0,W,H);
    if(night)for(let i=0;i<120;i++)circle(sky,random()*W,random()*180,random()+.3,'#fffad2aa');
    circle(sky,920,131,94,night?'#eef8ff14':'#fff4c449');
    circle(sky,920,131,71,night?'#e6ebfa':'#fff8d5');
    const colors=night?['#59617d','#484969','#373e5b','#24344f','#18283d','#0f1a2e']:['#e7ac87','#ce8971','#a9655f','#626077','#324e59','#183944'];
    ridge(front,[[0,226],[480,185],[585,137],[640,164],[712,130],[744,140],[796,115],[830,149],[868,160],[908,182],[1012,125],[1060,144],[1178,86],[1270,112],[1400,39]],colors[0]);
    ridge(front,[[0,260],[420,200],[536,167],[570,185],[671,122],[698,130],[727,102],[747,109],[762,96],[850,175],[920,201],[1014,166],[1100,186],[1310,103],[1400,80]],colors[1]);
    polygon(front,[[672,123],[720,134],[710,148],[762,97],[746,110],[726,103],[698,132]],night?'#8688a2':'#ffd7a0');
    ridge(front,[[0,267],[426,229],[520,178],[580,200],[642,171],[705,194],[734,179],[805,196],[895,225],[1110,193],[1310,120],[1340,132],[1400,91]],colors[2]);
    ridge(front,[[0,273],[535,236],[581,223],[774,256],[873,241],[1014,194],[1080,213],[1147,201],[1255,162],[1398,124],[1400,121]],colors[3],10);
    ridge(front,[[0,320],[310,263],[398,289],[567,212],[634,233],[787,273],[854,280],[958,255],[1096,232],[1214,222],[1400,181]],colors[4],19);
    observatory(front,1160,177);
    ridge(front,[[0,331],[800,340],[918,290],[995,270],[1068,220],[1107,178],[1175,168],[1233,181],[1280,209],[1356,175],[1400,156]],colors[5]);
    for(let i=0;i<180;i++){
      const x=1215+random()*200;
      pine(front,x,217-(x-1215)*.17,15+random()*(x-1180)*.47,colors[5]);
    }
    for(let i=0;i<50;i++){
      const x=960+random()*142;
      pine(front,x,290-(x-960)*.67,18+random()*32,colors[5]);
    }
    for(let i=0;i<50;i++)pine(front,440+random()*165,305,24+random()*54,colors[5]);
    for(let i=0;i<58000;i++){
      front.fillStyle=random()>.5?'#ffffff1a':'#31152012';
      front.fillRect(random()*W,random()*H,1,1);
    }
    resize();
  }
  function resize(){
    const {clientWidth:w,clientHeight:h}=canvas;
    if(!w||!h)return;
    canvas.width=w*2;canvas.height=h*2;
    const scale=Math.max(w/W,h/H);
    ctx.setTransform(scale*2,0,0,scale*2,(w-W*scale)*1.69,(h-H*scale)*1.35);
    paint();
  }
  function paint(){
    ctx.drawImage(sky.canvas,0,0,W,H);
    for(let i=0;i<7;i++){
      const x=480+i*145+35*Math.sin(i+tick*.09),y=43+(i*41)%81;
      ctx.fillStyle=night?'#c0d8f91a':'#fffae778';
      ctx.beginPath();ctx.ellipse(x,y,76,3.4,0,0,Math.PI*2);ctx.ellipse(x-17,y-3,32,5,0,0,Math.PI*2);ctx.fill();
    }
    ctx.drawImage(front.canvas,0,0,W,H);
    ctx.strokeStyle=night?'#fff0cc':'#393c46';ctx.lineWidth=1.8;
    for(let i=0;i<5;i++){
      const x=815+25*i+28*Math.sin(tick*.12),y=63+Math.sin(i+tick*.24)*13-i*3;
      const wing=3+2*Math.sin(tick*1.3+i);
      ctx.beginPath();ctx.moveTo(x-6,y-wing);ctx.lineTo(x,y);ctx.lineTo(x+6,y-wing);ctx.stroke();
    }
  }
  function label(){
    button.replaceChildren(icon(stopped?'play':'pause'));
    button.setAttribute('aria-label',stopped?'Animate landscape':'Pause landscape');
  }
  button.onclick=()=>{stopped=!stopped;localStorage.setItem('pauseView',String(stopped));label()};
  build();label();
  window.addEventListener('appearance',build);
  new ResizeObserver(resize).observe(canvas);
  new IntersectionObserver(entries=>visible=entries[0].isIntersecting).observe(canvas);
  setInterval(()=>{if(visible&&!document.hidden&&!stopped){tick+=.08;paint()}},80);
})();

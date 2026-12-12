// Orthographic projection of three beveled plates, drawn locally without a 3D dependency.
(()=>{
  const canvas=document.getElementById('stack');
  const ctx=canvas.getContext('2d');
  const motion=document.getElementById('motion');
  const reduced=matchMedia('(prefers-reduced-motion: reduce)');
  let paused=reduced.matches,visible=true,frame,last=0,time=0,aim=0,turn=0;
  const tau=Math.PI*2;
  let yaw,tilt;
  function project(x,z,y){
    return [x*Math.cos(yaw)-z*Math.sin(yaw),
      (x*Math.sin(yaw)+z*Math.cos(yaw))*Math.sin(tilt)-y*Math.cos(tilt)];
  }
  function line(points,color,width=1,fill=null,closed=false){
    ctx.beginPath();
    points.forEach(([x,y],n)=>n?ctx.lineTo(x,y):ctx.moveTo(x,y));
    if(closed)ctx.closePath();
    if(fill){ctx.fillStyle=fill;ctx.fill();}
    if(color){ctx.strokeStyle=color;ctx.lineWidth=width;ctx.stroke();}
  }
  function gradient(x,y,u,v,...colors){
    const g=ctx.createLinearGradient(x,y,u,v);
    colors.forEach((c,i)=>g.addColorStop(i/(colors.length-1),c));
    return g;
  }
  function glow(x,y,r,color){
    const g=ctx.createRadialGradient(x,y,0,x,y,r);
    g.addColorStop(0,color);g.addColorStop(1,'transparent');
    ctx.fillStyle=g;ctx.fillRect(x-r,y-r,r*2,r*2);
  }
  function dot(x,y,r,color){
    ctx.beginPath();ctx.arc(x,y,r,0,tau);ctx.fillStyle=color;ctx.fill();
  }
  function outline(size,height){
    const pts=[];
    const radius=9;
    for(let side=0;side<4;side++){
      const x=(side===0||side===3?1:-1)*(size-radius);
      const z=(side<2?1:-1)*(size-radius);
      for(let n=0;n<=8;n++){
        const a=(side+n/8)*tau/4;
        pts.push(project(x+radius*Math.cos(a),z+radius*Math.sin(a),height));
      }
    }
    return pts;
  }
  function plate(h,index){
    const top=outline(59,h),bottom=outline(59,h-13);
    const edge=index===2?'#98ffed':index===1?'#57d9ff':'#9886ff';
    const base=index===2?'#0e786e':index===1?'#134e88':'#443594';
    const shadow=index===2?'#062834':index===1?'#101a45':'#161134';
    ctx.shadowBlur=17;ctx.shadowColor=edge+'88';
    line(bottom,edge,1.5,base,true);
    ctx.shadowBlur=0;
    // Visible side faces meet along the rounded front edge.
    const face=gradient(-80,0,80,0,edge,base,shadow,base,edge,base,shadow,base,edge);
    line([...top,...bottom.slice().reverse()],null,0,face,true);
    const front=top.map((p,i)=>({p,i})).filter(({p})=>p[1]>-h*Math.cos(tilt)-7);
    for(const {p,i} of front){
      const j=(i+1)%top.length;
      line([p,top[j],bottom[j],bottom[i]],face,.6,face,true);
    }
    const surface=gradient(-15,-h-46,20,-h+46,edge,base+'ee',shadow+'ec',base,edge);
    line(top,edge,1.4,surface,true);
    line(outline(55,h+.3),edge+'87',.75,null,true);
    line(outline(49,h+.4),edge+'52',.6,null,true);
    for(let x=-40;x<=40;x+=10)for(let z=-40;z<=40;z+=10)
      dot(...project(x,z,h+1),.64,edge+'80');
    for(const s of [-1,1]){
      for(let n=0;n<5;n++){
        const v=18+n*5;
        line([project(s===1?v:59,s===1?59:v,h-5),project(s===1?v+1.5:59,s===1?59:v+1.5,h-8)],edge,1.4);
      }
    }
    if(index===2){
      // Etched code mark follows the plane of the top face.
      const glyph=(x,z)=>project((x+z)*.707,(z-x)*.707,h+2);
      ctx.shadowColor='#4fffd7';ctx.shadowBlur=12;
      for(const sign of [-1,1])line([glyph(18*sign,-16),glyph(34*sign,0),glyph(18*sign,16)],'#d3fff7',5);
      line([glyph(6,-21),glyph(-6,21)],'#d3fff7',4.5);
      ctx.shadowBlur=0;
    }
  }
  function draw(){
    ctx.setTransform(2,0,0,2,800,220);
    ctx.clearRect(-400,-110,800,220);
    ctx.lineCap='round';ctx.lineJoin='round';
    yaw=.78+Math.sin(time*.55)*.14+turn;
    tilt=.53+Math.cos(time*.8)*.035;
    const light=document.documentElement.classList.contains('light');
    const stroke=light?'#22887c':'#60d9cf';
    glow(0,0,146,light?'#67ede354':'#14e4c429');
    for(let x=-370;x<380;x+=15)for(let y=-90;y<=90;y+=15){
      const scale=1-(x/380)**2-(y/106)**2;
      if(scale>0){ctx.globalAlpha=.28*scale;dot(x,y,.85,stroke);}
    }
    ctx.globalAlpha=1;
    for(const side of [-1,1]){
      for(let n=0;n<4;n++){
        let y=[-60,-24,25,59][n],x=115+n*13;
        const path=[[side*44,y*.43],[side*x,y*.43],[side*(x+40),y],[side*(253+n*19),y]];
        line(path,gradient(side*48,0,side*325,0,stroke+'88',stroke+'45',stroke+'00'),.8);
        const px=side*(x+40+((time*16+n*52)%92));
        dot(px,y,1.6,stroke);glow(px,y,8,stroke+'70');
      }
    }
    ctx.save();
    ctx.translate(0,87);ctx.scale(1,.15);glow(0,0,105,'#7656ff66');ctx.restore();
    ctx.translate(0,-5+Math.sin(time*1.2)*4);
    for(let i=0;i<3;i++)plate((i-1)*(34+Math.sin(time)*2),i);
  }
  function animate(now){
    if(now-last>40){
      time+=Math.min(60,now-last)/1000;
      last=now;
      turn+=(aim-turn)*.09;
      draw();
    }
    frame=requestAnimationFrame(animate);
  }
  function update(){
    cancelAnimationFrame(frame);
    motion.lastChild.textContent=paused?'Play animation':'Pause animation';
    draw();
    if(visible&&!paused&&!document.hidden)frame=requestAnimationFrame(animate);
  }
  canvas.onpointermove=e=>{aim=(e.offsetX/canvas.clientWidth-.5)*.48};
  canvas.onpointerleave=()=>{aim=0};
  motion.onclick=()=>{paused=!paused;update()};
  reduced.onchange=()=>{paused=reduced.matches;update()};
  document.addEventListener('visibilitychange',update);
  window.addEventListener('appearance',update);
  new IntersectionObserver(([entry])=>{visible=entry.isIntersecting;update()}).observe(canvas);
  update();
})();

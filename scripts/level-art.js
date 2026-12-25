/* A web rendering of the four designs in LevelArtwork.kt. All sizes are CSS px. */
(() => {
  const canvas=document.querySelector('.scene canvas'), c=canvas.getContext('2d');
  if(!c)return;
  const tau=Math.PI*2, {sin,cos,min,max}=Math;
  const reduce=matchMedia('(prefers-reduced-motion:reduce)');
  let art=0, target=3, value=3, speed=0, last=0, frame=0, visible=false, time=0;
  function path(color,width){
    if(width){c.strokeStyle=color;c.lineWidth=width;c.stroke()}
    else {c.fillStyle=color;c.fill()}
  }
  function disk(x,y,r,color,width=0){
    c.beginPath();c.arc(x,y,r,0,tau);path(color,width);
  }
  function line(x,y,xx,yy,color,width=1){
    c.beginPath();c.moveTo(x,y);c.lineTo(xx,yy);path(color,width);
  }
  function glow(x,y,r,color){
    const g=c.createRadialGradient(x,y,0,x,y,r);
    g.addColorStop(0,color+'d6');g.addColorStop(.5,color+'30');g.addColorStop(1,color+'00');
    disk(x,y,r,g);
  }
  function gradient(x,y,xx,yy,a,b,d){
    const g=c.createLinearGradient(x,y,xx,yy);
    g.addColorStop(0,a);g.addColorStop(.5,b);g.addColorStop(1,d);return g;
  }
  function sparkle(x,y,r,ink,rot=0){
    c.save();c.translate(x,y);c.rotate(rot);c.beginPath();c.moveTo(r,0);
    for(let i=1;i<=4;i++){
      c.quadraticCurveTo(.13*r*(cos((i-1)*tau/4)+cos(i*tau/4)),.13*r*(sin((i-1)*tau/4)+sin(i*tau/4)),r*cos(i*tau/4),r*sin(i*tau/4));
    }
    path(ink);c.restore();
  }
  let w,h;
  function resize(){
    const ratio=min(devicePixelRatio||1,2.5);
    w=canvas.clientWidth;h=canvas.clientHeight;
    canvas.width=Math.round(w*ratio);canvas.height=Math.round(h*ratio);
    c.setTransform(ratio,0,0,ratio,0,0);
    c.lineCap=c.lineJoin='round';paint();
  }
  function paint(){
    if(w<1||h<1)return;
    const night=document.documentElement.dataset.theme==='dark';
    const step=w/6,at=n=>step*(.5+n),p=value/5,x=at(value);
    const r=min(h*.206,step*.363),y=art===0?h*.411:h*.5;
    const palette=night?
      [['#08162d','#133c5a','#226b7a'],['#27223b','#382d56','#27223b'],['#151331','#302354','#231f41'],['#100f13','#251d27','#18151b']]:
      [['#142c56','#285e7f','#57abab'],['#f2ecff','#eae2fc','#e5eafb'],['#26204f','#493975','#313365'],['#201d26','#35242a','#28222c']];
    c.fillStyle=gradient(0,0,w,h,...palette[art]);c.fillRect(0,0,w,h);
    const stars=(count,limit)=>{
      for(let i=1;i<count;i++){
        const sx=(i*.618034%1)*w,sy=(((i*13)%59+.5)/60)*h*limit;
        if(Math.abs(sx-x)<1.1*r&&Math.abs(sy-y)<1.1*r)continue;
        c.globalAlpha=.6+.3*sin(time*1.5+i);
        if(i%9===0)sparkle(sx,sy,3+2*cos(.88*time+i),'#fffdf0');
        else disk(sx,sy,.65+i%5*.18,'#e5ffff');
      }
      c.globalAlpha=1;
    };
    function track(ink){
      line(at(0),y,at(5),y,ink+'55',2);line(at(0),y,x,y,ink,3);
      for(let i=0;i<6;i++){
        disk(at(i),y,min(7,r*.18),i<value?ink:'#11344e');disk(at(i),y,min(7,r*.18),ink,1.4);
      }
    }
    if(art===0){
      stars(w*.071,.618);track('#b9f9ff');
      const base=h*(.76-p*.085);
      for(let i=0;i<4;i++){
        c.beginPath();c.moveTo(0,h);
        for(let sx=0;sx<=w+3;sx+=3)c.lineTo(sx,base+i*h*.05+h*.018*sin(sx/w*11+i*2+time*(i%2?1:-1))+h*.013*sin(sx/w*17-time+i));
        c.lineTo(w,h);c.closePath();
        path(['#83d8d8c4','#398ab1','#18567f','#0b365a'][i]);
      }
      c.fillStyle=gradient(x-2*r,0,x+2*r,0,'#def9ff00','#ffe8aa70','#eeffff00');c.fillRect(x-2*r,base,4*r,h-base);
      for(let i=0;i<12;i++){
        const sy=base+(i+.5)*(h-base)/12,l=(1.22-.085*i+.13*cos(time-i))*r,dx=x+r*.18*sin(time+i*1.8);
        line(dx-l,sy,dx+l,sy,'#fff0bfaf',1.55);
      }
      glow(x,y,2.85*r,'#a2ffed');disk(x,y,r,'#153553');
      const a=r*cos(tau*(.13+.37*p)),k=.55228475;
      c.beginPath();c.arc(x,y,r,-tau/4,tau/4);
      c.bezierCurveTo(x+a*k,y+r,x+a,y+r*k,x+a,y);
      c.bezierCurveTo(x+a,y-r*k,x+a*k,y-r,x,y-r);c.closePath();
      path(gradient(x-r,y-r,x+r,y+r,'#fffef4','#fff0c5','#ffc678'));disk(x,y,r,'#ffefcb',1.45);
    }else if(art===1){
      const strong=night?'#d8c7ff':'#5937ac',quiet=night?'#524870':'#d5c8ef';
      const hh=r*.94;
      for(let i=0;i<6;i++){
        c.beginPath();c.roundRect(step*i+4,y-hh*.5,step-8,hh,[i===0?hh/2:5,i===5?hh/2:5,i===5?hh/2:5,i===0?hh/2:5]);path(quiet);
        c.save();c.beginPath();c.rect(0,0,x,h);c.clip();c.beginPath();c.roundRect(step*i+4,y-hh*.5,step-8,hh,[i===0?hh/2:5,i===5?hh/2:5,i===5?hh/2:5,i===0?hh/2:5]);path(strong);c.restore();
        disk(at(i),y,r*.125,i<value?quiet:strong);
      }
      c.save();c.translate(x,y);c.rotate(p*2.3+.05*sin(time));c.beginPath();
      for(let i=0;i<=240;i++){
        const a=tau*i/240,rad=r*(1.08+.1*cos(10*a));c.lineTo(cos(a)*rad,sin(a)*rad);
      }
      c.closePath();path(night?'#473080':'#f7edff',9);path(strong);c.restore();
      line(x,y-r*.42,x,y+r*.42,night?'#3f236c':'white',r*.19);
    }else if(art===2){
      stars(w*.14,1);
      const orbital=sx=>y-h*.134*cos((sx/w-.52)*5.84);
      const arc=(a,b,ink,width)=>{
        c.beginPath();for(let q=a;q<=b;q+=2)c.lineTo(q,orbital(q));path(ink,width);
      };
      arc(0,w,'#dcc7ff87',2);arc(at(0),x,'#ffde95',3);
      for(let i=0;i<6;i++)disk(at(i),orbital(at(i)),r*.126,i<value?'#fff5c6':'#eacfff');
      const cy=orbital(x);glow(x,cy,r*2.9,'#efaaff');
      disk(x,cy,r*.92,gradient(x-r*.3,cy-r,x+r*.3,cy+r,'#fffbe0','#f6b0d2','#a27beb'));
      c.save();c.translate(x,cy);c.rotate(-.4+.09*sin(time));c.beginPath();c.ellipse(0,0,r*1.55,r*.35,0,-.45,Math.PI+.45);path('#ffedaf',2.5);
      sparkle(r*1.33,r*.17,r*.25,'white');c.restore();
    }else{
      for(let i=0;i<5;i++)disk(x,y,r*(1.62+.65*i),'#ffbd7626',1);
      track('#ffbd76');glow(x,y,r*(2.7+.25*cos(time)),'#ff722a');
      disk(x,y,r*1.05,'#ffaf52');disk(x,y,r,'#ffedb9');
      const a=2.54+p*2.6;
      c.save();c.beginPath();c.arc(x,y,r,0,tau);c.clip();
      disk(x-r*(.71-.68*p)*cos(a),y-r*(.71-.68*p)*sin(a),r*.94,'#17121e');c.restore();
      sparkle(x+cos(a)*r,y+sin(a)*r,r*.32,'#fff9db',a);
    }
  }
  function loop(now){
    frame=0;
    if(!visible||document.hidden||reduce.matches)return;
    const moving=Math.abs(target-value)+Math.abs(speed)>.001;
    if(now-last>(moving?6:41)){
      const dt=min(.032,(now-last)/1000);last=now;time+=dt*.95;
      if(moving){
        const d=value-target,j=speed+20*d,e=Math.exp(-20*dt);
        value=target+(d+j*dt)*e;speed=(speed-20*j*dt)*e;
      }else {value=target;speed=0}
      paint();
    }
    frame=requestAnimationFrame(loop);
  }
  function start(){
    if(!frame&&visible&&!document.hidden&&!reduce.matches)frame=requestAnimationFrame(loop);
  }
  window.drawTide=(a,n,animate)=>{
    target=n;art=a;
    if(!animate||reduce.matches||!visible){speed=0;value=n;paint()}
    start();
  };
  document.addEventListener('visibilitychange',start);
  reduce.addEventListener('change',()=>window.drawTide(art,target,false));
  new MutationObserver(paint).observe(document.documentElement,{attributes:true,attributeFilter:['data-theme']});
  if('ResizeObserver'in window)new ResizeObserver(resize).observe(canvas);
  else addEventListener('resize',resize);
  if('IntersectionObserver'in window)new IntersectionObserver(([entry])=>{visible=entry.isIntersecting;start()}).observe(canvas);
  else visible=true;
  resize();start();
})();

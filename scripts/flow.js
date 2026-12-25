/* The first pass uses the document's own scroll position. Stop intercepting
   gestures at the true bottom, even when the last FAQ has grown taller. */
window.createReadingFlow = function(options) {
  'use strict';
  const {header,reduced,markSection,toggleMenu}=options;
  const root=document.documentElement;
  const $=s=>document.querySelector(s);
  const top=$('#top'),cases=$('#scenarios'),more=$('.extras'),phone=$('#phone-use'),
        look=$('#capabilities'),notes=$('#notes'),footer=$('.footer'),brands=$('.providers');
  const compact=matchMedia('(max-width:980px)');
  const tour=new AbortController();
  const effects=new Set();
  let guided=!reduced.matches, frame=0, destination=null, settled=top, resizing=0;
  const pages=()=>[top,cases,...(guided&&compact.matches?[more]:[]),phone,look,notes];
  const offset=el=>el===top?0:Math.round(el.getBoundingClientRect().top+scrollY-header.offsetHeight);
  const limit=()=>Math.max(0,root.scrollHeight-innerHeight);
  const go=y=>scrollTo({top:y,behavior:'instant'});
  const atEnd=()=>limit()>0&&scrollY>=limit()-1;
  const current=()=>pages().filter(el=>offset(el)<=scrollY+innerHeight*.32).pop()||top;
  function measureFooter(){
    root.style.setProperty('--footer-height',footer.getBoundingClientRect().height+'px');
  }
  function arrange(){
    const parent=guided&&compact.matches?more:$('.opening');
    if(brands.parentElement!==parent)parent.append(brands);
    measureFooter();
  }
  function release(end){
    if(!guided)return;
    const anchor=current(), gap=scrollY-offset(anchor);
    guided=false;
    tour.abort();
    root.removeAttribute('data-flow');
    header.style.removeProperty('--progress');
    if(end&&!reduced.matches)header.classList.add('read-through');
    arrange();
    go(end?limit():Math.min(limit(),offset(anchor)+gap));
    markSection();
  }
  function track(){
    if(guided){
      header.style.setProperty('--progress',String(Math.min(1,scrollY/Math.max(1,limit()))));
      if(!frame&&!resizing&&atEnd())release(true);
    }
    if(!frame&&!resizing)settled=current();
  }
  function cancel(){
    cancelAnimationFrame(frame);
    frame=0;destination=null;
    for(const animation of effects)animation.cancel();
    effects.clear();
    veil.hidden=true;
  }
  function reflow(change){
    const target=destination||current(), gap=destination?0:scrollY-offset(target);
    cancel();
    change();arrange();
    go(offset(target)+gap);
    track();markSection();
  }

  // Long jumps pass through a softly coloured wash, instead of racing past
  // several screens. Leave the persistent header and native media untouched.
  const veil=document.createElement('div');
  veil.className='tide-fade';veil.hidden=true;
  veil.setAttribute('aria-hidden','true');
  document.body.append(veil);
  function parts(page){
    const selectors=new Map([
      [top,'.pitch > *, .hero-art'],
      [cases,'.section-title > *, .case-list button, .sample'+(guided&&compact.matches?'':', .features article')],
      [more,'h2, .features article, .providers'],
      [phone,'.movie-intro > *, .chapters'],
      [look,'.section-title > *, .styles, .scene, .levels, .level-caption, .gallery-link'],
      [notes,'.setup > div:first-child > *, .faq details']
    ]);
    return [...page.querySelectorAll(selectors.get(page))];
  }
  function ripple(page,enter,dir,delay=0){
    if(reduced.matches || !Element.prototype.animate)return;
    const group=parts(page);
    if(dir<0)group.reverse();
    group.forEach((el,i)=>{
      const start={opacity:1,filter:'blur(0)',translate:'0 0'};
      const fog={opacity:enter ? .06 : .22,filter:'blur('+(enter?9:6)+'px)',translate:'0 '+(-dir*(enter?26:12))+'px'};
      const anim=el.animate(enter?[fog,start]:[start,fog],{
        duration:enter?735:495,delay:delay+Math.min(i,5)*(enter?86:35),
        easing:enter?'cubic-bezier(.2,.66,.21,1)':'ease-in',fill:enter?'backwards':'forwards'
      });
      effects.add(anim);
      if(enter)anim.onfinish=()=>effects.delete(anim);
      anim.oncancel=()=>effects.delete(anim);
    });
  }
  function move(page,y){
    const source=current(), start=scrollY, end=Math.max(0,Math.min(y,limit()));
    const dist=end-start, dir=Math.sign(dist), far=Math.abs(dist)>1.45*innerHeight;
    cancel();
    if(reduced.matches||Math.abs(dist)<3){
      go(end);track();markSection();return;
    }
    destination=page;
    const same=page===source;
    const length=same?Math.min(800,360+Math.abs(dist)*.7):far?1120:1040;
    if(!same){
      ripple(source,false,dir);
      ripple(page,true,dir,far?375:220);
    }
    if(far){veil.style.opacity='0';veil.hidden=false}
    const begin=performance.now();
    let previous=start;
    function tick(now){
      if(Math.abs(scrollY-previous)>3){cancel();track();return}
      const t=Math.min(1,Math.max(0,(now-begin)/length));
      const ease=t*t*t*(10+t*(6*t-15));
      let y=start+dist*ease;
      if(far){
        const mix=Math.min(1,t/.34,(1-t)/.61);
        veil.style.opacity=String(mix*mix*(3-2*mix));
        const travel=innerHeight*.19*dir;
        y=t<.36?start+travel*(t/.36)**2:end-travel*((1-t)/.64)**3;
      }
      go(y);
      previous=scrollY;
      if(t<1){frame=requestAnimationFrame(tick);return}
      frame=0;destination=null;
      veil.hidden=true;
      for(const animation of effects)if(animation.effect.getTiming().fill==='forwards')animation.cancel();
      track();markSection();
    }
    frame=requestAnimationFrame(tick);
  }

  // Include the rest of an oversized chapter before proceeding. This also
  // covers larger fonts, landscape windows and expanded example content.
  function stops(){
    const result=[],list=pages(),bottom=limit(),height=innerHeight-header.offsetHeight;
    list.forEach((page,i)=>{
      const start=Math.min(offset(page),bottom);
      result.push({page,y:start});
      const tail=list[i+1]?Math.min(offset(list[i+1])-height,bottom):bottom;
      const count=Math.ceil((tail-start)/Math.max(100,height-32));
      if(tail-start>(list[i+1]?24:1)){
        for(let n=1;n<=count;n++)result.push({page,y:Math.round(start+(tail-start)*n/count)});
      }
    });
    return result;
  }
  function step(dir){
    const list=stops();
    if(dir<0)list.reverse();
    const next=list.find(({y})=>dir*(y-scrollY)>1);
    if(next)move(next.page,next.y);
    else track();
  }
  function anchor(target,watch){
    let y=offset(target);
    if(watch){
      const player=$('.screen');
      if(offset(player)-y+player.offsetHeight>innerHeight-header.offsetHeight-8)
        y=offset(player)-14;
    }
    move(target,y);
  }

  function gestures(){
    const active={passive:false,signal:tour.signal}, passive={passive:true,signal:tour.signal};
    const suspended=e=>e.defaultPrevented||e.ctrlKey||e.metaKey||e.altKey||
      document.fullscreenElement||$('dialog[open]')||header.classList.contains('open')||
      e.target.isContentEditable||window.visualViewport?.scale>1.01;
    let sum=0,last=0,coasting=false,swipe;
    addEventListener('wheel',e=>{
      if(suspended(e)||e.shiftKey||!e.deltaY||Math.abs(e.deltaX)>Math.abs(e.deltaY))return;
      if(e.cancelable)e.preventDefault();
      const time=performance.now();
      if(time-last>145||e.deltaY*sum<0){sum=0;coasting=false}
      last=time;
      if(frame||coasting)return;
      sum+=e.deltaY*(e.deltaMode===1?18:e.deltaMode===2?innerHeight:1);
      if(Math.abs(sum)>=16){coasting=true;step(Math.sign(sum))}
    },active);
    addEventListener('touchstart',e=>{
      swipe=null;
      if(e.touches.length!==1||suspended(e)||e.target.closest('input:not([type=range]),textarea,select'))return;
      const {clientX:x,clientY:y}=e.touches[0];
      swipe={x,y,used:!!frame};
    },passive);
    addEventListener('touchmove',e=>{
      if(!swipe||e.touches.length!==1||suspended(e))return;
      const dx=e.touches[0].clientX-swipe.x,dy=swipe.y-e.touches[0].clientY;
      if(!swipe.axis && Math.max(Math.abs(dx),Math.abs(dy))>4)
        swipe.axis=Math.abs(dx)>Math.abs(dy)?'x':'y';
      if(swipe.axis!=='y')return;
      if(e.cancelable)e.preventDefault();
      if(!swipe.used&&!frame&&Math.abs(dy)>36){
        swipe.used=true;step(Math.sign(dy));
      }
    },active);
    for(const key of ['touchend','touchcancel'])addEventListener(key,()=>{swipe=null},passive);
    addEventListener('keydown',e=>{
      if(suspended(e)||e.target.closest('input,textarea,select,video,[role="slider"]'))return;
      if(e.key===' '&&e.target.closest('button,summary'))return;
      const dir=({ArrowDown:1,PageDown:1,ArrowUp:-1,PageUp:-1,' ':e.shiftKey?-1:1})[e.key];
      if(!dir&&e.key!=='Home'&&e.key!=='End')return;
      e.preventDefault();
      if(e.key==='Home')move(top,0);
      else if(e.key==='End')move(notes,limit());
      else if(!frame&&!e.repeat)step(dir);
    },active);
    addEventListener('scroll',track,passive);
  }

  // Pixel offsets saved by the browser apply to the old layout. Recompute
  // destinations for address-bar links and history after changing layouts.
  function restoreLink(){
    const hash=location.hash.slice(1);
    const target=hash&&document.getElementById(hash);
    if(target&&target.closest('main')){
      cancelAnimationFrame(resizing);resizing=0;
      arrange();
      go(offset(target));
    }
    track();markSection();
  }
  function start(){
    if(guided){root.dataset.flow='';gestures()}
    arrange();
    if(window.ResizeObserver)new ResizeObserver(measureFooter).observe(footer);
    for(const a of document.querySelectorAll('nav a,.brand[href="#top"],.next-chapter,#watch,.footer a[href="#top"]')){
      a.addEventListener('click',e=>{
        if(e.metaKey||e.ctrlKey||e.shiftKey||e.altKey||e.button!==0)return;
        const target=document.getElementById(a.hash.slice(1));
        if(!target)return;
        e.preventDefault();toggleMenu(false);
        if(location.hash!==a.hash)try{history.pushState(null,'',a.hash)}catch{}
        target.tabIndex=-1;target.focus({preventScroll:true});
        anchor(target,a.id==='watch');
      });
    }
    for(const type of ['wheel','touchstart','keydown','pointerdown']){
      addEventListener(type,()=>{
        if(frame&&!guided)cancel();
      },{passive:true});
    }
    addEventListener('popstate',()=>{cancel();requestAnimationFrame(restoreLink)});
    addEventListener('hashchange',restoreLink);
    addEventListener('resize',()=>{
      if(!guided||document.fullscreenElement||window.visualViewport?.scale>1.01)return;
      cancelAnimationFrame(resizing);
      const target=destination||settled;
      cancel();
      resizing=requestAnimationFrame(()=>{
        arrange();
        go(offset(target===more&&!compact.matches?cases:target));
        resizing=0;
        track();markSection();
      });
    });
    reduced.addEventListener('change',()=>{
      if(reduced.matches){cancel();release(atEnd())}
    });
    if(location.hash){
      restoreLink();
      addEventListener('load',restoreLink,{once:true});
    }else{
      track();
      if(scrollY===0)ripple(top,true,1);
    }
  }
  return {start,current,reflow};
};

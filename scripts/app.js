(() => {
  'use strict';
  const $ = (s, el=document) => el.querySelector(s);
  const all = (s, el=document) => [...el.querySelectorAll(s)];
  const root = document.documentElement, config = window.MOONSWELL;
  const reduced = matchMedia('(prefers-reduced-motion:reduce)');
  const darkMode = matchMedia('(prefers-color-scheme:dark)');
  const get = key => { try { return localStorage.getItem(key) } catch {} };
  const set = (key,v) => { try { if(v==null) localStorage.removeItem(key);else localStorage.setItem(key,v) } catch {} };
  const url = new URL(location.href);
  const langParam = url.searchParams.get('lang');
  let en = (['zh-CN','en'].includes(langParam)?langParam:get('moonswell-lang')) === 'en';
  const t = (zh,english) => en ? english : zh;
  const icons={
    down:'M12 3v12m-5-5 5 5 5-5M4 15v4q0 2 2 2h12q2 0 2-2v-4',
    github:'M12 .7a11.5 11.5 0 0 0-3.64 22.41c.58.11.79-.24.79-.55v-2.1c-3.21.69-3.88-1.36-3.88-1.36-.53-1.34-1.28-1.69-1.28-1.69-1.05-.72.08-.7.08-.7 1.16.08 1.77 1.19 1.77 1.19 1.03 1.77 2.7 1.26 3.36.96.11-.75.4-1.26.73-1.55-2.56-.29-5.25-1.28-5.25-5.7 0-1.25.44-2.29 1.18-3.09-.12-.29-.51-1.47.11-3.05 0 0 .97-.31 3.17 1.18a11 11 0 0 1 5.78 0c2.21-1.49 3.17-1.18 3.17-1.18.63 1.58.23 2.76.12 3.05.74.8 1.18 1.84 1.18 3.09 0 4.43-2.7 5.4-5.27 5.68.42.36.78 1.06.78 2.15v3.12c0 .31.21.66.8.55A11.5 11.5 0 0 0 12 .7Z',
    translate:'M2 5h12M8 2v3M12 5C11 10 7 15 3 17m1-9q2 4 6 7m2 6 5-13 5 13m-8.5-4h7',
    moon:'M20.7 13.4A9 9 0 1 1 10.6 3.3a7.3 7.3 0 0 0 10.1 10.1Z',
    sun:'M17 12a5 5 0 1 1-10 0 5 5 0 1 1 10 0ZM12 1v2m0 18v2M1 12h2m18 0h2M4 4l1.5 1.5m13 13L20 20m0-16-1.5 1.5m-13 13L4 20',
    menu:'M3 6h18M3 12h18M3 18h18',close:'M5 5l14 14M5 19 19 5',arrowUp:'M5 19 19 5M6 5h13v13',up:'M12 21V3M5 10l7-7 7 7',
    playCircle:'M22 12a10 10 0 1 1-20 0 10 10 0 1 1 20 0ZM10 8.4v7.2l5.8-3.6z',
    play:'M6 4q0-1.8 1.8-.8l13 7.8q1.5 1 0 2l-13 7.8Q6 21.8 6 20Z',pause:'M5 4h5v16H5zm9 0h5v16h-5z',
    expand:'M3 9V4h5m8 0h5v5M3 15v5h5m8 0h5v-5',
    file:'M5 3q0-1 1-1h8l5 5v14q0 1-1 1H6q-1 0-1-1ZM14 2v6h5M9 13h6m-6 4h4',
    photo:'M6 3h12q3 0 3 3v12q0 3-3 3H6q-3 0-3-3V6q0-3 3-3ZM3 17l5-5 4 4 3-3 6 6M17 8a1.5 1.5 0 1 1-3 0 1.5 1.5 0 1 1 3 0Z',
    chart:'M3 4v14q0 2 2 2h16M6 14l5-5 4 3 6-7',chevron:'M6 9l6 6 6-6',left:'M15 5l-7 7 7 7',right:'M9 5l7 7-7 7',
    fork:'M9 5a3 3 0 1 1-6 0 3 3 0 1 1 6 0Zm0 14a3 3 0 1 1-6 0 3 3 0 1 1 6 0ZM21 5a3 3 0 1 1-6 0 3 3 0 1 1 6 0ZM6 8v8m12-8q0 5-5 5t-6 3',
    puzzle:'M4 14V5h5a3 3 0 1 1 6 0h5v5a3 3 0 1 1 0 6v5h-6a3 3 0 1 0-6 0H4v-3a2 2 0 1 0 0-4Z',
    dial:'M4 19a10 10 0 1 1 16 0H4ZM12 15l5-7M6 13h1m2-5L8 7m4-1v1',
    touch:'M9 13V6a2 2 0 1 1 4 0v5l2-1 5 2v5l-3 5H9l-6-7q1-3 3-1l3 2ZM5 9a6.5 6.5 0 1 1 12 0',
    flower:'M8 5C8 0 16 0 16 5c5-3 9 4 5 7 4 3 0 10-5 7 0 5-8 5-8 0-5 3-9-4-5-7C-1 9 3 2 8 5ZM15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
    orbit:'M16 12a4 4 0 1 1-8 0 4 4 0 1 1 8 0ZM4 11C6 4 15 2 20 4c6 5-12 18-17 15-2-1-1-4 4-8M11 20q8 0 9-7',
    eclipse:'M21 12a9 9 0 1 1-18 0 9 9 0 1 1 18 0ZM11 3q10 9 0 18',
    copy:'M9 8h10q2 0 2 2v10q0 2-2 2H9q-2 0-2-2V10q0-2 2-2ZM3 16V4q0-2 2-2h10',
  };
  all('[data-i]').forEach(el=>{
    el.setAttribute('aria-hidden','true');
    el.innerHTML='<svg viewBox="0 0 24 24"><path d="'+icons[el.dataset.i]+'"/></svg>';
  });
  const translations=[['en','textContent'],['label','aria-label'],['alt','alt']].flatMap(([key,attr])=>
    all('[data-'+key+']').map(el=>({el,attr,zh:attr==='textContent'?el.textContent:el.getAttribute(attr),english:el.dataset[key]})));
  const motion = (el, frames, duration=420, delay=0)=>{
    if(!el.animate || reduced.matches) return;
    return el.animate(frames,{duration,delay,easing:'cubic-bezier(.2,.64,.21,1)',fill:'backwards'});
  };
  function reveal(list) {
    list.forEach((el,i)=>motion(el,[{opacity:0,filter:'blur(8px)',translate:'0 9px'},{opacity:1,filter:'blur(0)',translate:'0 0'}],560,Math.min(4,i)*78));
  }
  // Cancel stale exits before replacing content on repeated taps.
  const transitions = new WeakMap();
  async function replace(el, change, parts) {
    transitions.get(el)?.cancel();
    el.getAnimations?.({subtree:false}).forEach(a=>{if(a instanceof Animation && !a.transitionProperty)a.cancel()});
    const fade=motion(el,[{opacity:1,filter:'blur(0)'},{opacity:.03,filter:'blur(6px)'}],185);
    if (fade) {
      transitions.set(el,fade);
      try { await fade.finished } catch {return}
      if(transitions.get(el)!==fade)return;
      transitions.delete(el);
    }
    change();
    reveal(parts ? parts() : [el]);
  }
  const header=$('.header'), menu=$('.menu');
  const toggleMenu = value => {
    header.classList.toggle('open',value);
    menu.setAttribute('aria-expanded',String(value));
    if(value) reveal(all('nav a'));
  };
  menu.onclick=()=>{
    const open=!header.classList.contains('open');
    toggleMenu(open);
    if(open) $('nav a').focus({preventScroll:true});
  };
  document.addEventListener('click',e=>{if(!menu.contains(e.target))toggleMenu(false)});
  document.addEventListener('focusin',e=>{if(!header.contains(e.target))toggleMenu(false)});
  document.addEventListener('keydown',e=>{if(e.key==='Escape'&&header.classList.contains('open')){toggleMenu(false);menu.focus()}});
  const links=all('nav a'), sections=links.map(a=>$(a.hash));
  let pending=false;
  function markSection(){
    pending=false;
    header.classList.toggle('pinned',scrollY>15);
    const pos=sections.filter(s=>s.getBoundingClientRect().top<innerHeight*.39).length-1;
    links.forEach((a,i)=>{if(pos===i)a.setAttribute('aria-current','location');else a.removeAttribute('aria-current')});
  }
  addEventListener('scroll',()=>{if(!pending){pending=true;requestAnimationFrame(markSection)}},{passive:true});
  addEventListener('resize',()=>{if(innerWidth>980)toggleMenu(false);markSection()});
  markSection();
  const flow=window.createReadingFlow({header, reduced, markSection, toggleMenu});
  const version='v'+config.versionName;
  all('[data-version]').forEach(el=>el.textContent=version);
  $('#checksum-link').href='https://github.com/Cyasll/Moonswell/releases/tag/'+version;
  $('.release').href=$('#checksum-link').href;
  $('#checksum-link').textContent=config.apk;
  $('.hash code').textContent=config.sha256;
  $('.copy').onclick=async()=>{
    const s=$('.faq small');
    try{await navigator.clipboard.writeText(config.sha256);s.textContent=t('已复制','Copied')}
    catch{const r=new Range();r.selectNodeContents($('.hash code'));getSelection().removeAllRanges();getSelection().addRange(r);s.textContent=t('已选中，请复制。','Selected. Copy the highlighted text.')}
  };
  const shots=[['hero','周末出行','Weekend plans'],['home','新对话','New chat'],['navigation','思考与导航','Thinking & navigation'],['phone','Phone Use','Phone Use'],['settings','设置','Settings']];
  const shotUrl = (i=0) => 'assets/screenshots/'+t('zh','en')+'-'+shots[i][0]+(i===0?(root.dataset.theme==='dark'?'-dark':'')+'.webp':'.png');
  function theme(v){
    root.dataset.theme=v;
    $('#theme').setAttribute('aria-label', v==='dark'?t('切换至浅色主题','Switch to light mode'):t('切换至深色主题','Switch to dark mode'));
    $('#preview img').src=shotUrl();
  }
  $('#theme').onclick=()=>{
    const v=root.dataset.theme==='dark'?'light':'dark';
    set('color-scheme',v===(darkMode.matches?'dark':'light')?null:v);
    theme(v);
    // The crescent and halo share a fixed centre. Do not animate their geometry.
    for(const el of [$('.sickle'),$('.halo'),$('#preview img')]){
      for(const a of el.getAnimations())a.cancel();
      motion(el,[{opacity:.6,filter:'brightness(1.14) blur(2px)'},{opacity:1,filter:'brightness(1) blur(0)'}],610);
    }
  };
  darkMode.addEventListener('change',()=>{if(!get('color-scheme'))theme(darkMode.matches?'dark':'light')});
  const gallery=$('#gallery');
  let shot=0;
  function loadShot(idx){
    shot=(idx+shots.length)%shots.length;
    const title=t(shots[shot][1],shots[shot][2]);
    $('#shot-title').textContent=title;
    const pic=$('.stage img');
    pic.src=shotUrl(shot);pic.alt=title;
    $('.gallery-count').textContent=(shot+1)+' / '+shots.length;
  }
  const goShot=d=>replace($('.stage img'),()=>loadShot(shot+d));
  function openGallery(i){loadShot(i);gallery.showModal();reveal([$('.stage')])}
  $('#gallery-open').onclick=()=>openGallery(2);
  $('#preview').onclick=()=>openGallery(0);
  $('.prev').onclick=()=>goShot(-1);
  $('.next').onclick=()=>goShot(1);
  $('.close').onclick=()=>gallery.close();
  gallery.onclick=e=>{if(e.target===gallery)gallery.close()};
  gallery.onkeydown=e=>{if(e.key==='ArrowLeft')goShot(-1);if(e.key==='ArrowRight')goShot(1)};
  let startX=0;
  gallery.ontouchstart=e=>startX=e.touches[0].clientX;
  gallery.ontouchend=e=>{const d=startX-e.changedTouches[0].clientX;if(Math.abs(d)>54)goShot(Math.sign(d))};

  // The examples stay in the browser. Nothing is uploaded.
  const select = (selector,active) => all(selector).forEach((el,i)=>el.setAttribute('aria-pressed',String(i===active)));
  let example=0,day=5;
  $('#context').onclick=ev=>{
    const b=ev.currentTarget;
    b.setAttribute('aria-expanded',String(b.getAttribute('aria-expanded')!=='true'));
  };
  const data=[[22,24,21,23,25,26,23],[16,18,15,17,18,19,17]];
  function chart(){
    const names=t('一二三四五六日'.split(''),['M','T','W','T','F','S','S']);
    const days=t(names.map(s=>'周'+s),['Monday','Tuesday','Wednesday','Thursday','Friday','Saturday','Sunday']);
    $('.result').innerHTML='<div class="chart-head"><span>'+t('厦门 · 七天气温','Xiamen · 7 days')+'</span><output></output></div><div class="chart"><svg aria-hidden="true"></svg><input type="range" min="0" max="6" value="'+day+'" aria-label="'+t('选择日期','Choose day')+'"></div>';
    const field=$('.chart input'), svg=$('.chart svg');
    function draw(){
      const width=Math.round(field.clientWidth)||380;
      const x=i=>Math.round((width-32)*i/6)+16;
      const y=v=> 102-(v-14)*7;
      let result=[20,58,96].map(v=>'<path stroke="var(--line)" d="M10 '+v+'H'+(width-10)+'"/>').join('');
      result+='<path stroke="var(--soft)" opacity=".7" stroke-dasharray="3 3" d="M'+x(day)+' 11v97"/>';
      data.forEach((line,k)=>{
        let path='M'+x(0)+' '+y(line[0]);
        line.slice(1).forEach((n,i)=>{
          const mid=(x(i)+x(i+1))/2;
          path+=' C'+mid+' '+y(line[i])+' '+mid+' '+y(n)+' '+x(i+1)+' '+y(n);
        });
        const cls=k?'low':'high';
        result+='<path d="'+path+'" class="'+cls+'" fill="none" stroke-width="2.9"/>';
        result+=line.map((n,i)=>'<circle class="'+cls+'" r="'+(i===day?5:3)+'" cx="'+x(i)+'" cy="'+y(n)+'"/>').join('');
      });
      svg.innerHTML=result+names.map((n,i)=>'<text x="'+x(i)+'" y="127" text-anchor="middle">'+n+'</text>').join('');
      const label=days[day]+'  '+data[1][day]+'–'+data[0][day]+'°C';
      $('.chart-head output').textContent=label;field.setAttribute('aria-valuetext',label);
    }
    field.oninput=()=>{day=Number(field.value);draw()};
    const follow=e=>{
      const box=field.getBoundingClientRect();
      day=Math.min(6,Math.max(0,Math.round(6*(e.clientX-box.left-16)/(box.width-32))));
      field.value=day;draw();
    };
    field.onpointermove=e=>{if(e.pointerType==='mouse'||e.buttons)follow(e)};
    field.onpointerdown=follow;
    draw();
    resizeChart=draw;
  }
  let resizeChart;
  if('ResizeObserver' in window)new ResizeObserver(()=>resizeChart?.()).observe($('.result'));
  function photos(){
    return ['#ef9469','#9878af'].map((sky,i)=>{
      const sun=i?80:210;
      return '<svg viewBox="0 0 300 184" preserveAspectRatio="xMidYMid slice" aria-hidden="true"><defs><linearGradient id="dusk'+i+'" x2="0" y2="1"><stop stop-color="'+sky+'"/><stop offset=".65" stop-color="#ffdaa6"/><stop offset="1" stop-color="#fe936f"/></linearGradient></defs><rect width="300" height="184" fill="url(#dusk'+i+')"/><circle cx="'+sun+'" cy="'+(91-i*17)+'" r="30" fill="#fff6c7"/><path fill="#346584" d="M0 109h300v75H0z"/><path fill="#5b98a7" d="M0 109h300v17Q150 155 0 122Z"/>'+
      Array.from({length:16},(_,j)=>'<path d="M'+(sun+Math.cos(j*4)*6-25+j)+' '+(111+j*3)+'h'+(46-j*2)+'" stroke="#ffd395" stroke-width="1.6"/>').join('')+
      (i?'<path d="M175 118l34-17 28-4 26-22 37-4v113H0v-6q176-26 246-56Z" fill="#293553"/>':'<path d="M0 78l46 3 35 18 42 2 29 15H0zM0 133Q32 151 156 184H0Z" fill="#303758"/>')+'</svg>';
    }).join('');
  }
  function exampleBody(){
    resizeChart=null;
    const samples=[
      [t('这周哪天适合去海边散步？','When should I go for a walk by the sea?'),t('推荐周六傍晚。厦门多云转晴，气温 19–26°C，海风轻柔。','Try Saturday evening. Clear skies and a light breeze, with a low of 19°C and a high of 26°C.'),[t('检索七天天气','Look up the forecast'),t('生成气温图','Plot daily temperatures')]],
      [t('从海滨指南.pdf 里找条一小时的路线。','Find a one-hour walk in Coast.pdf.'),t('从环岛路向海边走，沿途有三处适合看日落的地方。','Follow the trail from Huandao Road. These three stops have a view of the sunset.'),[t('读取指南前四页','Read the first four pages')]],
      [t('找找上次在海边拍的日落。','Find the sunset photos from my last beach trip.'),t('找到了两张。第一张拍到了夕阳的倒影，第二张能看到远处的山。','I found two. The first catches the reflection on the water. You can see the hills in the second.'),[t('搜索相册','Search gallery'),t('比对候选缩略图','Compare thumbnails')]]
    ];
    const [ask,answer,steps]=samples[example];
    $('.ask').textContent=ask;$('.answer').textContent=answer;
    $('.steps').open=false;
    $('.steps span').textContent=t(steps.length+' 次工具调用',steps.length+(steps.length===1?' tool call':' tool calls'));
    $('.steps ul').innerHTML=steps.map(s=>'<li>'+s+'</li>').join('');
    if(example===0)chart();
    else if(example===1) $('.result').innerHTML='<b>'+t('环岛路 · 海滨步道','Huandao Road · Coastal trail')+'</b><ol class="route">'+
      [t('木栈道入口','Boardwalk entrance'),t('礁石观景台','Rocky overlook'),t('沙滩长椅','Beach benches')].map((s,i)=>'<li><time>'+['17:30','18:00','18:30'][i]+'</time>'+s+'</li>').join('')+'</ol>';
    else $('.result').innerHTML='<b>'+t('海边日落 · 示例图','Sunset · Sample images')+'</b><div class="pictures">'+photos()+'</div>';
  }
  function chooseCase(i,animate=true){
    example=i;select('[data-case]',i);
    if(animate)replace($('.exchange'),exampleBody,()=>all('.exchange > *'));
    else exampleBody();
  }
  all('[data-case]').forEach((b,i)=>b.onclick=()=>chooseCase(i));
  if(location.hash==='#scenario-gallery')example=2;
  if(location.hash==='#privacy')$('#privacy').open=true;
  addEventListener('hashchange',()=>{
    if(location.hash==='#privacy')$('#privacy').open=true;
    if(location.hash==='#scenario-gallery')chooseCase(2);
    if(location.hash==='#scenario-weather')chooseCase(0);
  });
  const video=$('video'), screen=$('.screen'), seek=$('#seek');
  const chapters=all('#phone-use-timeline button'), times=[0,10,15];
  let chapter=-1, resumeAt=null, source='';
  video.controls=false;
  seek.max=22.9;
  const stamp=seconds=>'0:'+Math.floor(seconds).toString().padStart(2,'0');
  function caption(i,animate){
    const lines=[
      t('在对话里确认打开日历。这段演示使用一条已经填好的「海边散步」草稿。','Allow Moonswell to open the calendar. This demo starts with a draft for a seaside walk.'),
      t('顶部胶囊请求读取当前屏幕。这里选「本对话允许」，只在这段对话中授权同类读取。','The capsule asks to read the screen. Choose “Allow for this chat” to grant read access for this conversation.'),
      t('保存前，再确认这次点击。选择「本次允许」，光标随即点下「保存日程」。','Review the tap separately. Choose Allow once and the cursor taps Save event.')
    ];
    const write=()=>$('.caption').textContent=lines[i];
    if (animate) replace($('.caption'),write);
    else write();
    chapter=i;
    select('#phone-use-timeline button',i);
  }
  function sync(){
    const v=resumeAt??video.currentTime;
    seek.value=v; $('.clock').textContent=stamp(v);
    seek.setAttribute('aria-valuetext',stamp(v)+' / '+stamp(Math.round(Number(seek.max))));
    const i=v>=times[2]?2:v>=times[1]?1:0;
    if(i!==chapter)caption(i,true);
  }
  function position(n){
    if(video.readyState<1){resumeAt=n;if(video.networkState===0||video.preload==='none'){video.preload='metadata';video.load()}}
    else {resumeAt=null;video.currentTime=n}
    sync();
  }
  function state(){
    const playing=!video.paused&&!video.ended;
    screen.classList.toggle('playing',playing);
    $('.play').setAttribute('aria-label',playing?t('暂停','Pause'):t('播放','Play'));
  }
  function play(){
    const promise=video.play();
    if(promise)promise.catch(e=>{
      if(e.name==='AbortError')return;
      state();
      $('.caption').textContent=t('播放受限，可使用下方的 MP4 链接打开。','Playback unavailable. Open the MP4 link below.');
    });
  }
  function toggle(){
    if(video.paused||video.ended)play();
    else video.pause();
  }
  function frameInView(){
    const r=$('.player').getBoundingClientRect();
    if(r.top<header.offsetHeight||r.bottom>innerHeight-55){
      const offset=matchMedia('(max-width:760px),(max-height:680px)').matches?header.offsetHeight+13:Math.max(header.offsetHeight+10,(innerHeight-r.height)/2-8);
      scrollBy({top:r.top-offset});
    }
  }
  chapters.forEach((button,i)=>{
    $('time',button).textContent=stamp(times[i]);
    button.onclick=()=>{frameInView();position(times[i]);play()};
  });
  seek.oninput=()=>position(+seek.value);
  video.onloadedmetadata=()=>{
    if (Number.isFinite(video.duration))seek.max=video.duration;
    if(resumeAt!=null)position(resumeAt);
    sync();
  };
  video.ontimeupdate=sync;video.onseeking=sync;
  video.onplay=video.onpause=video.onended=state;
  video.onclick=()=>{if(!video.controls)toggle()};
  $('.big-play').onclick=$('.play').onclick=toggle;
  $('#watch').onclick=e=>{if(!e.ctrlKey&&!e.metaKey&&!e.shiftKey&&!e.altKey){position(0);play()}};
  $('.fullscreen').onclick=async()=>{
    try {
      if(video.requestFullscreen) await video.requestFullscreen();
      else if(video.webkitEnterFullscreen) {play();video.webkitEnterFullscreen()}
      else throw Error();
    } catch {window.open(video.currentSrc||$('.raw').href,'_blank','noopener')}
  };
  document.addEventListener('fullscreenchange',()=>{
    video.controls=document.fullscreenElement===video;
    const track=video.textTracks[en?1:0];
    if(track&&location.protocol!=='file:')track.mode=video.controls?'showing':'disabled';
  });
  document.addEventListener('visibilitychange',()=>{if(document.hidden)video.pause()});
  if('IntersectionObserver' in window){
    let seen=false;
    new IntersectionObserver(([entry])=>{
      if(seen&&!entry.isIntersecting && !document.fullscreenElement)video.pause();
      seen=entry.isIntersecting;
    }).observe(video);
  }
  function movie(){
    const lang=t('zh','en');
    if(source===lang)return;
    const first=!source;source=lang;
    const target=first?null:video.currentTime;
    const running=!video.paused;
    if(!first)video.pause();
    $('.raw').href='assets/video/'+lang+'-walk.mp4';
    video.poster='assets/video/'+lang+'-cover.webp';
    if(!first||en){
      video.preload=target?'metadata':'none';
      video.src=$('.raw').href;
      resumeAt=target;
      if(running)play();
    }
    if(location.protocol!=='file:')all('track').forEach(el=>{el.src=el.dataset.src});
    caption(Math.max(0,chapter),false);state();
  }
  const approval=$('#approval'), capsule=$('.capsule'), choice=$('.choice'), decision=$('.decision');
  function resetDemo(){
    decision.hidden=true;choice.hidden=false;
    $('.cap-title span').textContent=t('等待授权','Review needed');
    motion(capsule,[{clipPath:'inset(0 24% 70% 24% round 40px)',transform:'translateY(-12px) scale(.9)'},{clipPath:'inset(0 round 32px)',transform:'translateY(0) scale(1)'}],380);
    reveal([...choice.children]);
  }
  $('#simulation').onclick=()=>{
    video.pause();approval.showModal();resetDemo();
  };
  $('.leave').onclick=()=>approval.close();
  approval.onclick=e=>{if(e.target===approval)approval.close()};
  all('.choice button').forEach((button,i)=>button.onclick=()=>{
    const responses=[
      t('只允许这次点击。下次保存时还会询问。','Only this tap is allowed. The next save will need approval.'),
      t('本对话里，同一范围的保存操作已获准。其他对话仍需审批。','Matching saves are allowed for this chat. Other chats still need approval.'),
      t('已取消这次点击，日程仍是草稿。','The tap was declined. The event remains a draft.')
    ];
    choice.hidden=true;decision.hidden=false;
    $('.cap-title span').textContent=[t('已允许本次','Allowed once'),t('本对话已允许','Allowed for this chat'),t('已拒绝','Denied')][i];
    $('.decision p').textContent=responses[i];
    reveal([...decision.children]);
    $('.decision button').focus({preventScroll:true});
  });
  $('.decision button').onclick=()=>{resetDemo();$('.choice button').focus({preventScroll:true})};
  // Customize the preview without writing to the device.
  const range=$('#thinking-range'),styleButtons=all('[data-style]');
  let style=0;
  function level(to,animate){
    const names=t(['关闭','自动','轻度','均衡','深度','极限'],['Off','Auto','Light','Balanced','Deep','Max']);
    const info=t(['直接作答，适合简单问答。','由模型决定需要多少思考。','轻量推理，适合查找和整理。','兼顾回答速度和思考深度。','为复杂问题和多步任务留出更多时间。','使用这个模型的最高思考档位。'],['Answer directly for simple questions.','Let the model decide how much to reason.','Light reasoning for lookups and sorting.','Balance response time and reasoning depth.','Allow more time for complex tasks.','Use this model’s highest available level.']);
    range.value=to; range.setAttribute('aria-valuetext',names[to]);
    all('.levels button').forEach((el,i)=>el.textContent=names[i]);
    select('.levels button',to);
    $('.level-caption').textContent=info[to];
    window.drawTide?.(style,to,animate);
  }
  for(let i=0;i<6;i++){
    const b=document.createElement('button');b.onclick=()=>level(i,true);
    $('.levels').appendChild(b);
  }
  styleButtons.forEach((b,i)=>b.onclick=()=>{
    style=i;select('[data-style]',style);
    replace($('.scene canvas'),()=>{$('.scene').dataset.art=b.dataset.style;level(+range.value,false)});
  });
  range.oninput=()=>level(+range.value,true);
  function language(){
    root.lang=t('zh-CN','en');
    translations.forEach(({el,attr,zh,english})=>{
      const value=t(zh,english);
      if(attr==='textContent')el.textContent=value;else el.setAttribute(attr,value);
    });
    document.title=t('Moonswell 月涌 · Android 多模型 AI 助手','Moonswell · Open-source AI assistant for Android');
    $('meta[name="description"]').content=t('自带 API Key 的开源 Android AI 助手。在对话里读文件、看图表、找照片，用 Phone Use 操作手机。','An open-source Android assistant. Connect your models, read files, plot charts, find photos and use other apps with Phone Use.');
    $('#instructions').href='https://github.com/Cyasll/Moonswell'+t('#readme','/blob/main/README.en.md');
    theme(root.dataset.theme);
    chooseCase(example,false);movie();level(+range.value,false);
    $('.faq small').textContent='';
  }
  $('#language').onclick=()=>{
    en=!en;
    const lang=t('zh-CN','en');
    set('moonswell-lang',lang);const url=new URL(location.href);
    if(en)url.searchParams.set('lang','en');else url.searchParams.delete('lang');
    try{history.replaceState(null,'',url)}catch{}
    const inView=flow.current();
    flow.reflow(language);
    reveal(inView?.id==='top'?all('.pitch > *'):all('h2,p,li',inView||document).filter(n=>{const r=n.getBoundingClientRect();return r.bottom>0&&r.top<innerHeight}).slice(0,7));
  };
  language();
  flow.start();
})();

/* The coastline is drawn in normalized coordinates. The sky and moon follow
   the screen, independently of the scalable waves. No animation loop. */
(() => {
  const el = document.getElementById("vista");
  let seed = 789;
  const rand = () => (seed = 48271 * seed % 2147483647) / 2147483647;
  const repeat = (n, fn) => Array.from({length:n}, (_,i) => fn(i)).join("");
  const f = Math.floor;
  const gradient = (name, colors, x=0) => '<linearGradient id="'+name+'" x2="'+x+'" y2="1">'+ colors.map((c,i)=>'<stop offset="'+ i/(colors.length-1) +'" stop-color="'+c+'"/>').join("")+'</linearGradient>';
  const cliff = (d,paint) => '<path d="'+d+' V560 H0 Z" fill="'+paint+'"/>';
  const line = (d,c,w=1,a=1)=>'<path d="'+d+'" fill="none" stroke="'+c+'" stroke-width="'+w+'" opacity="'+a+'" stroke-linecap="round"/>';
  const bird = (x,y,s) => '<path d="M-23 0 Q-9 -3 0 8 Q9 -5 26 -6 Q9 -2 1 13 Q-9 3 -23 0" transform="translate('+x+' '+y+') scale('+s+')" fill="var(--bird)"/>';
  const wave = (d,fill,accent,stripe,n) => {
    const ribbons=repeat(n,i=>line(d,stripe,i%4===1?2:1,(.32-i*.009).toFixed(2)).replace('<path','<path transform="translate(0 '+(7+i*5)+')"'));
    return cliff(d,'url(#'+fill+')') +ribbons+line(d,accent,3);
  };
  el.innerHTML = '<div class="halo"></div><div class="sky-stars">'+repeat(65,i=>{
    const size = i%11===0?f(6+rand()*10):f(1+rand()*2);
    return '<b style="left:'+f(44+rand()*56)+'%;top:'+f(6+rand()*52)+'%;width:'+size+'px;animation-delay:-'+f(rand()*8)+'s"></b>'
  })+'</div><div class="sickle"></div>'+
  '<svg class="ocean" viewBox="0 0 1600 560" width="1600" height="560" preserveAspectRatio="none"><defs>'+
  gradient("far",["#68bec4","#99d5d1","#3da5b3"],.4)+gradient("back",["#56bcc1","#59c1bf","#258d9b"],.55)+
  gradient("teal",["#8cdbd1","#40b5b0","#067f88"],.34)+gradient("breaker",["#3bb6b7","#038394","#026477"],.55)+
  gradient("near",["#0a929a","#036777","#064959"],.6)+gradient("front",["#007785","#074558","#0a3447"],.7)+
  '<linearGradient id="haze"><stop offset=".24" stop-color="white" stop-opacity="0"/><stop offset=".8" stop-color="white"/><stop offset="1" stop-color="white"/></linearGradient><mask id="veil"><rect width="1600" height="560" fill="url(#haze)"/></mask></defs>'+
  '<g mask="url(#veil)"><g opacity=".8">'+repeat(12,i=>{
    let x=f(650+rand()*1050),y=f(rand()*158+94),l=f(rand()*167+55);
    return '<path d="M'+x+' '+y+'q'+l*.34+' -3 '+l*.48+' -6 q'+l*.22+' -6 '+l*.28+' 0 L'+(x+l)+' '+y+'z" opacity=".65" fill="#fffce6"/>';
  })+'</g>'+bird(848,113,.7)+bird(897,90,.39)+bird(799,136,.34)+
  cliff('M0 376L642 322Q715 311 747 292L800 277L837 284L882 269L1050 260L1200 251Q1280 243 1304 224L1322 223L1370 205L1388 207L1423 187L1476 187L1502 202L1600 167','var(--hill1)')+
  cliff('M0 393L672 329L800 312L873 283L1160 310Q1265 292 1311 277L1341 256L1366 258L1418 232L1464 236Q1504 220 1547 212L1600 184','var(--hill2)')+
  cliff('M0 571L620 354Q910 337 1000 302L1210 254L1600 254','url(#far)')+
  repeat(77,i=>{
    const x=f(1160+rand()*443),y=f(254+rand()*68),w=f(rand()*47+2);
    return line('M'+x+' '+y+'h'+w,'#fffaeb',rand()*2+.5,'.68');
  })+
  '<g fill="var(--isle)" transform="translate(1482 205)"><path d="M-123 82L-98 75L-88 62L-51 55L-37 32L-21 24L6 25L35 34L59 30L73 17L102 16L130 1V142L-160 130Z"/><path d="M-10 28L-6 -29H5L9 29" fill="#fff7d6"/><path d="M3 -27L9 29L0 27Z" opacity=".54"/><path d="M-8 -28V-43L0 -51L9 -43V-28H13V-24H-13V-28Z"/><path d="M-4 -40H4V-30H-4Z" fill="#ffee9a"/><path d="M-36 32V15L-27 9L-9 14V27Z" fill="#e9eaca"/><path d="M-40 16L-27 6L-7 12L-6 16L-27 12Z"/><circle cx="0" cy="-36" r="15" fill="#fff399" opacity=".23"/></g></g>'+
  wave('M-20 454C337 532 550 493 796 397S1210 379 1402 308Q1508 261 1620 281','back','#e0f7ed','#cef5e8',9)+
  wave('M-20 438C209 385 386 547 735 439S1117 315 1303 337S1515 350 1620 309','teal','#c1efe0','#d9f9e9',8)+
  wave('M-20 513C296 415 450 543 742 445S1163 557 1620 298','breaker','#a1e4db','#b8eee5',15)+
  wave('M-20 453C226 360 374 596 742 485S1170 566 1620 350','near','#61cabb','#90e4d5',17)+
  wave('M-20 459C182 443 426 641 724 523S1188 647 1620 402','front','#37a6af','#57c7bf',13)+
  repeat(58,i=>{let x=f(rand()*1600),y=f(rand()*97+462);return line('M'+x+' '+y+'h'+f(3+rand()*29),'#a3e3dc',1,'.29')})+
  '</svg><div class="texture"></div>';
})();

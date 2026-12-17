(function(){
  var STAMP=/^\d{1,2}(:\d{2}){1,2}$/;
  function txt(e){return (e&&(e.innerText||e.textContent)||'').replace(/[ \t ]+/g,' ').trim();}
  var title=txt(document.querySelector('h1, .slim-video-metadata-title, .slim-video-information-title'))||document.title||'';
  // 1) مقاطع لوحة «عرض النص» بأسمائها المعروفة
  var q='ytm-transcript-segment-renderer,ytd-transcript-segment-renderer,transcript-segment-view-model,[class*="transcript-segment"]';
  var seg=document.querySelectorAll(q),out=[],seen={};
  for(var i=0;i<seg.length;i++){var t=txt(seg[i]);if(t&&!seen[t]){seen[t]=1;out.push(t);}}
  if(out.length>2) return JSON.stringify({n:out.length,text:out.join('\n'),title:title,how:'seg'});
  // 2) أي لوحة جانبية فيها أسطر توقيت كثيرة (إذا غيّر يوتيوب أسماء العناصر)
  var panels=document.querySelectorAll('ytm-engagement-panel-section-list-renderer,ytd-engagement-panel-section-list-renderer,[class*="engagement-panel"],[class*="transcript"]');
  var best=null,bestN=0;
  for(var p=0;p<panels.length;p++){
    var lines=txt(panels[p]).split('\n'),n=0;
    for(var k=0;k<lines.length;k++) if(STAMP.test(lines[k].trim())) n++;
    if(n>bestN){bestN=n;best=lines;}
  }
  if(best&&bestN>2){
    var res=[],started=false;
    for(var k2=0;k2<best.length;k2++){var L=best[k2].trim();if(!L)continue;if(STAMP.test(L))started=true;if(started)res.push(L);}
    return JSON.stringify({n:bestN,text:res.join('\n'),title:title,how:'panel'});
  }
  // 3) لم تُفتح اللوحة بعد: نضغط «عرض النص»، وإلا «المزيد» في الوصف
  function clickBy(re){
    var els=document.querySelectorAll('button,a,[role="button"],ytm-button-renderer,yt-button-shape,tp-yt-paper-button,span');
    for(var j=0;j<els.length;j++){
      var e=els[j],s=(txt(e)+' '+(e.getAttribute('aria-label')||'')).trim();
      if(s.length<40&&re.test(s)){ (e.closest('button,a,[role="button"]')||e).click(); return true; }
    }
    return false;
  }
  if(clickBy(/(عرض النص|إظهار النص|النص المكتوب|Show transcript|Transcript)/i)) return JSON.stringify({n:0,clicked:'transcript',title:title});
  if(clickBy(/^(\.\.\.\s*)?(المزيد|عرض المزيد|\.\.\.more|more)$/i)) return JSON.stringify({n:0,clicked:'more',title:title});
  return JSON.stringify({n:0,clicked:'',title:title});
})()

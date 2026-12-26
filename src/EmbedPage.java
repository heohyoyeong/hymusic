package kr.moonwave.music;

/** User-initiated selection only. Keep the real YouTube controls and app origin. */
final class EmbedPage {
 static String build(String id){
  VideoLink.watch(id);
  return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
   +"<meta name='referrer' content='strict-origin-when-cross-origin'>"
   +"<style>html,body,#player{background:black;margin:0;width:100%;height:100%;border:0;overflow:hidden}</style></head>"
   +"<body><div id='player'></div><script>"
   +"var player,hold=false;function pauseHy(){hold=true;if(player&&player.pauseVideo)player.pauseVideo();}"
   +"function emit(s){document.title='HY_'+s;}"
   +"function onYouTubeIframeAPIReady(){player=new YT.Player('player',{width:'100%',height:'100%',videoId:'"+id+"',"
   +"playerVars:{playsinline:1,autoplay:hold?0:1,controls:1,fs:0,origin:location.origin},events:{"
   +"onReady:function(){if(hold)pauseHy();emit('READY');},"
   +"onAutoplayBlocked:function(){emit('BLOCKED');},"
   +"onStateChange:function(e){if(hold&&e.data===1)pauseHy();emit('STATE_'+e.data);},"
   +"onError:function(e){emit('ERROR_'+e.data);}"
   +"}});}document.addEventListener('visibilitychange',function(){if(document.hidden)pauseHy();});"
   +"</script><script src='https://www.youtube.com/iframe_api'></script></body></html>";
 }
 static String error(int code){
  switch(code){
   case 2:return "영상 ID를 확인하세요";
   case 5:return "기기에서 재생할 수 없는 형식입니다";
   case 100:return "삭제되었거나 비공개인 영상입니다";
   case 101:case 150:return "이 영상은 외부 앱에 삽입할 수 없습니다";
   case 153:return "YouTube에서 앱을 식별하지 못했습니다";
   default:return "YouTube 재생 오류 ("+code+")";
  }
 }
 static boolean event(String title){
  return title!=null&&title.matches("HY_(READY|BLOCKED|STATE_(-1|[0-35])|ERROR_[0-9]{1,4})");
 }
}

package kr.moonwave.music;

final class EmbedPage {
 static String build(String id){return build(id,false);}
 static String build(String id,boolean autoplay){
  VideoLink.watch(id); // Require an 11-character video ID before creating markup.
  return "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
    +"<meta name='referrer' content='strict-origin-when-cross-origin'>"
    +"<style>html,body,#player{background:black;margin:0;width:100%;height:100%;border:0}</style></head>"
    +"<body><div id='player'></div><script>"
    +"function onYouTubeIframeAPIReady(){new YT.Player('player',{width:'100%',height:'100%',videoId:'"+id+"',"
    +"playerVars:{playsinline:1,autoplay:"+(autoplay?1:0)+",origin:location.origin},events:{"
    +"onReady:function(){document.title='HY_READY'},"
    +"onAutoplayBlocked:function(){document.title='HY_BLOCKED'},"
    +"onStateChange:function(e){document.title='HY_STATE_'+e.data},"
    +"onError:function(e){document.title='HY_ERROR_'+e.data}"
    +"}});}</script><script src='https://www.youtube.com/iframe_api'></script></body></html>";
 }
}

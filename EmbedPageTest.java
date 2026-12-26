package kr.moonwave.music;
public class EmbedPageTest {
 static int count;
 static void ok(boolean value){if(!value)throw new AssertionError("check "+count);count++;}
 public static void main(String[] args){
  String id="abcdefgh_01",page=EmbedPage.build(id);
  ok(page.contains("https://www.youtube.com/iframe_api"));
  ok(page.contains("origin:location.origin")&&page.contains("strict-origin-when-cross-origin"));
  ok(page.contains("videoId:'"+id+"'")&&page.contains("controls:1"));
  ok(page.contains("pauseVideo")&&!page.contains("access_token"));
  try{EmbedPage.build("';alert(1);");throw new AssertionError();}catch(IllegalArgumentException expected){}
  for(String s:new String[]{"HY_STATE_-1","HY_STATE_0","HY_STATE_1","HY_STATE_2","HY_STATE_3","HY_STATE_5","HY_READY","HY_ERROR_153","HY_BLOCKED"})ok(EmbedPage.event(s));
  for(String s:new String[]{null,"HY_STATE_4","HY_ERROR_15_1","HY_ERROR_9999999","HY_SCRIPT","HY_STATE_x","HY_ERROR_"})ok(!EmbedPage.event(s));
  ok(EmbedPage.error(101).equals(EmbedPage.error(150)));
  ok(!EmbedPage.error(153).equals(EmbedPage.error(150)));
  ok(PlaybackRoute.choose(false,true,0)==PlaybackRoute.ACCOUNT);
  ok(PlaybackRoute.choose(false,false,0)==PlaybackRoute.EMBED);
  ok(PlaybackRoute.choose(false,true,99)==PlaybackRoute.ACCOUNT);
  for(int selected=1;selected<=3;selected++){
   ok(PlaybackRoute.choose(true,true,selected)==PlaybackRoute.LOCAL);
   ok(PlaybackRoute.choose(false,false,selected)==selected);
  }
  ok(PlaybackRoute.canSave(id)&&!PlaybackRoute.canSave(id+"&x")&&!PlaybackRoute.canSave(null));
  System.out.println(count+" official player and route checks passed");
 }
}

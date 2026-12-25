package kr.moonwave.music;
import java.io.IOException;
public final class VideoStateTest {
 static int count;
 static void check(boolean ok){if(!ok)throw new AssertionError("Video state check "+(count+1));count++;}
 public static void main(String[] args)throws Exception{
  VideoState state=new VideoState();
  String a="abcdefgh_-1",b="abcdefgh_-2";
  Object net=new Object(),other=new Object();
  StreamInfo.Catalog info=new StreamInfo.Catalog("video");
  info.video("https://example.org/media",360,true);
  AccessCheck.Result formats=AccessCheck.formats(info);
  AccessCheck.Result blocked=AccessCheck.failed(new IOException("Sign in to confirm you're not a bot"));
  check("HUMAN".equals(blocked.error));
  state.playback(a,net,0,blocked);
  check(state.downloadError(a,net,1)==null);
  check(state.recentFormats(a,net,1)==null);
  state.playback(a,net,10,formats);
  check(state.recentFormats(a,net,11)==formats);
  check(state.recentFormats(b,net,12)==null);
  check(state.recentFormats(a,other,13)==null);
  check(state.recentFormats(a,net,14)==null);
  state.playback(a,net,20,formats);
  check(state.recentFormats(a,net,20+VideoState.TTL_MS)==null);
  state.playback(a,net,30,formats);
  state.playback(a,net,31,blocked);
  check(state.recentFormats(a,net,32)==null);
  state.downloadStarted();
  state.downloadFailed(a,net,40,"HUMAN");
  check(state.downloadError(b,net,41)==null);
  state.playback(a,net,42,formats);
  check("HUMAN".equals(state.downloadError(a,net,43)));
  state.playback(b,net,44,blocked);
  check("HUMAN".equals(state.downloadError(a,net,45)));
  check(state.downloadError(a,other,46)==null);
  check(state.downloadError(a,net,47)==null);
  state.downloadFailed(a,net,50,"LOGIN");
  check(state.downloadError(a,net,50+VideoState.TTL_MS)==null);
  state.downloadFailed(a,net,100,"HUMAN");
  state.downloadStarted();
  check(state.downloadError(a,net,101)==null);
  state.downloadFailed(a,net,102,"not a valid code");
  check(state.downloadError(a,net,103)==null);
  state.downloadFailed(a,null,110,"HUMAN");
  check(state.downloadError(a,null,111)==null);
  System.out.println(count+" separate playback, save error and metadata lifetime checks passed");
 }
}

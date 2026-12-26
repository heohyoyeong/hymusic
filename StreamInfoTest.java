package kr.moonwave.music;
public final class StreamInfoTest {
 static int cases;
 static void check(boolean b){if(!b)throw new AssertionError("stream test "+(cases+1));cases++;}
 public static void main(String[] args)throws Exception{
  StreamInfo.Catalog info=new StreamInfo.Catalog("sample");
  info.video("http://example.org/v",360,true);
  info.video("file:///video.mp4",480,true);
  info.video("https://user@example.org/v",360,true);
  info.video("https://example.org/v\nbad",360,true);
  info.video("https://example.org/too-large",1080,true);
  check(info.select(true).length==0);
  info.video("https://example.org/720",720,false);
  try{info.require(false);throw new AssertionError();}
  catch(VideoSearch.Failure ok){check("FORMAT".equals(ok.reason));}
  info.audio("https://example.org/dub",192,false);
  check(info.require(false).length==2);
  info.audio("https://example.org/original",128,true);
  info.audio("https://example.org/other",200,false);
  check(info.require(true)[1].url.endsWith("/original"));
  info.video("https://example.org/360",360,true);
  check(info.require(false).length==1);
  check(info.require(true)[0].url.endsWith("/720"));
  info.video("https://example.org/480",480,false);
  check(info.require(false)[0].url.endsWith("/480"));
  info.video("https://example.org/muxed",480,true);
  check(info.require(false).length==1&&info.require(false)[0].url.endsWith("/muxed"));
  check(info.require(false)[0].headers.isEmpty());
  info.video("https://example.org/combined",720,true);
  check(info.require(true).length==1&&info.require(true)[0].url.endsWith("/combined"));
  check(java.util.Arrays.equals(info.playbackHeights(),new int[]{720,480,360}));
  check(info.forHeight(0)[0]==info.select(false)[0]);
  check(info.forHeight(720)[0].height()==720&&info.forHeight(720).length==1);
  check(info.forHeight(480)[0].url.endsWith("/muxed"));
  check(info.forHeight(-1).length==0&&info.forHeight(240).length==0);
  check(info.alternate(info.forHeight(720))[0].height()==480);
  check(info.alternate(info.forHeight(360))[0].url.endsWith("/muxed"));
  check(info.alternate(null).length==0&&info.alternate(new StreamInfo[0]).length==0);

  StreamInfo.Catalog fallback=new StreamInfo.Catalog("fallback");
  fallback.video("https://example.org/only",720,true);
  fallback.video("https://example.org/only",360,true);
  fallback.video("https://example.org/split",480,false);
  StreamInfo[] failed=fallback.forHeight(720);
  check(java.util.Arrays.equals(fallback.playbackHeights(),new int[]{720,360}));
  check(fallback.forHeight(480).length==0&&fallback.alternate(failed).length==0);
  fallback.audio("https://example.org/original",96,true);
  StreamInfo[] lower=fallback.alternate(failed);
  check(lower.length==2&&lower[0].height()==480&&lower[1].url.endsWith("/original"));
  check(fallback.forHeight(480)[1]==lower[1]);
  fallback.video("https://example.org/144",144,true);
  fallback.video("https://example.org/240",240,true);
  check(fallback.alternate(failed).length==1&&fallback.alternate(failed)[0].height()==240);
  check(fallback.select(true)[0]==failed[0]&&fallback.select(false)[0]==lower[0]);

  StreamInfo.Catalog same=new StreamInfo.Catalog("same height");
  same.video("https://example.org/a",480,true);
  same.video("https://example.org/b",480,true);
  check(same.alternate(same.forHeight(480))[0].url.endsWith("/b"));
  check(java.util.Arrays.equals(same.playbackHeights(),new int[]{480}));
  System.out.println(cases+" stream selection and URL checks passed");
 }
}

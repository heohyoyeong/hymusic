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
  System.out.println(cases+" stream selection and URL checks passed");
 }
}

package kr.moonwave.music;

import java.io.IOException;
import java.net.SocketTimeoutException;

public class NativePolicyTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 static void failure(String message,String expected,int attempts)throws Exception{
  Trace.clear();
  Trace log=new Trace(Trace.Job.NATIVE);
  int[] count={0};
  try{
   NativePolicy.resolve(()->{count[0]++;throw new IOException(message+" token=secret");},log);
   throw new AssertionError();
  }catch(IOException e){
   check(expected.equals(Trace.reason(e)));
   log.fail(e);
  }
  check(count[0]==attempts);
  check(!Trace.report().contains("secret"));
  check(Trace.report().contains("RESOLVE FAIL "+expected));
  check(Trace.report().contains("RETRY")== (attempts==2));
 }
 public static void main(String[] args)throws Exception{
  failure("ERROR: Sign in to confirm you’re not a bot","HUMAN",1);
  failure("ERROR: Sign in to confirm your age","AGE",1);
  failure("ERROR: Private video. Sign in","PRIVATE",1);
  failure("Join this channel to get access","MEMBERS",1);
  failure("Video not available in your country","REGION",1);
  failure("WARNING: connection timed out\nERROR: Login required","LOGIN",1);
  failure("WARNING: Sign in\nERROR: HTTP Error 429: Too many requests","HTTP_429",1);
  failure("ERROR: HTTP Error 403: Forbidden","HTTP_403",1);
  failure("ERROR: connection reset","NET",2);
  failure("ERROR: Video unavailable","UNAVAILABLE",1);
  int[] count={0};
  Trace.clear();
  String result=NativePolicy.resolve(()->{
   if(++count[0]==1)throw new SocketTimeoutException();
   return "ok";
  },new Trace(Trace.Job.NATIVE));
  check(count[0]==2&&result.equals("ok")&&Trace.report().contains("RETRY"));
  Thread.currentThread().interrupt();
  try{
   NativePolicy.resolve(()->{throw new AssertionError();},new Trace(Trace.Job.NATIVE));
   throw new AssertionError();
  }catch(InterruptedException ok){Thread.interrupted();}
  String id="abcdefgh_-1",title="sample ["+id+"].mp4";
  check(NativePolicy.localMatch(title,"file:///tmp/video.mp4",id));
  check(NativePolicy.localMatch(title,"content://example/test",id));
  check(!NativePolicy.localMatch(title,"https://example/test",id));
  check(!NativePolicy.localMatch(title,"content://example/test","abcdefgh_-2"));
  check(!NativePolicy.localMatch(title+".bak","content://example/test",id));
  check(!NativePolicy.localMatch(null,null,id));
  check(NativePolicy.savedVideo("여행 CLIP.MP4","file:///video"," clip "));
  check(NativePolicy.savedVideo("영상.mkv","content://folder/document","영상"));
  check(!NativePolicy.savedVideo("영상.mkv","content://folder/document","사진"));
  check(!NativePolicy.savedVideo("영상.mp4","https://example.com/file",""));
  check(!NativePolicy.savedVideo("영상.mp4.mp3","file:///test",""));
  check(!NativePolicy.savedVideo(null,null,""));
  for(int flags=0;flags<16;flags++){
   check(NativePolicy.shouldSwitch((flags&1)!=0,(flags&2)!=0,(flags&4)!=0,(flags&8)!=0)==(flags==7));
  }
  check(EmbedPage.build(id).contains("autoplay:0"));
  check(EmbedPage.build(id,true).contains("autoplay:1"));
  check(EmbedPage.build(id,true).contains("onAutoplayBlocked"));
  try{EmbedPage.build("bad-id",true);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("Offline library, fallback conditions, embedded playback options passed");
  System.out.println("Native retry, cancellation, access classification, redaction and local file matching passed");
 }
}

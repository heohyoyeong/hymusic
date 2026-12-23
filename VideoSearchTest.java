package kr.moonwave.music;
import java.util.*;
import java.net.*;
import java.nio.file.*;
public class VideoSearchTest {
 static void require(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  List<VideoSearch.Item> results=Collections.singletonList(new VideoSearch.Item("abcdefghijk","음악","채널"));
  VideoSearch.Source ok=()->results,timeout=()->{throw new SocketTimeoutException();};
  require(VideoSearch.lookup(ok,()->{throw new AssertionError();})==results);
  require(VideoSearch.lookup(timeout,ok)==results);
  require(VideoSearch.lookup(Collections::emptyList,ok)==results);
  require(VideoSearch.lookup(Collections::emptyList,Collections::emptyList).isEmpty());
  try{VideoSearch.lookup(()->{throw new UnknownHostException();},timeout);throw new AssertionError();}
  catch(VideoSearch.Failure e){require(e.reason.equals("DNS/TIME"));}
  try{VideoSearch.parse("<html>unexpected</html>");throw new AssertionError();}
  catch(VideoSearch.Failure e){require(e.reason.equals("DATA"));}
  require(VideoSearch.reason(new Exception("HTTP Error 429")).equals("429"));
  require(VideoSearch.decode("bad").isEmpty());
  require(VideoSearch.decode(VideoSearch.encode(results)).get(0).title.equals("음악"));
  System.out.println("9 search checks passed");
  java.util.concurrent.CountDownLatch stopped=new java.util.concurrent.CountDownLatch(1);
  VideoSearch.Source stuck=()->{
   try{Thread.sleep(6000);return results;}finally{stopped.countDown();}
  };
  long start=System.nanoTime();
  require(VideoSearch.lookup(stuck,ok,60,1500)==results);
  require((System.nanoTime()-start)/1000000<1400);
  require(stopped.await(1,java.util.concurrent.TimeUnit.SECONDS));
  start=System.nanoTime();
  try{VideoSearch.lookup(stuck,stuck,40,200);throw new AssertionError();}
  catch(VideoSearch.Failure e){require("TIME/TIME".equals(e.reason));}
  long ms=(System.nanoTime()-start)/1000000;
  require(ms>=175&&ms<1200);
  require(VideoSearch.lookup(()->{Thread.sleep(120);return results;},timeout,20,1000)==results);
  try{VideoSearch.lookup(timeout,stuck,40,180);throw new AssertionError();}
  catch(VideoSearch.Failure e){require("TIME/TIME".equals(e.reason));}
  System.out.println("7 deadline and cancellation checks passed");
  if(args.length>0&&args[0].equals("--live")){
   List<VideoSearch.Item> hits=VideoSearch.lookup(timeout,()->VideoSearch.page("인기 음악 뮤직비디오"));
   require(!hits.isEmpty()); System.out.println("HTTP fallback results: "+hits.size());
  }else if(args.length>0){
   List<VideoSearch.Item> parsed=VideoSearch.parse(Files.readString(Paths.get(args[0])));
   require(!parsed.isEmpty());
   Set<String> keys=new HashSet<>();
   for(VideoSearch.Item it:parsed)require(keys.add(it.id)&&!it.title.isEmpty());
   System.out.println("Live page sample: "+parsed.size()+" unique items");
  }
 }
}

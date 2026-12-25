package kr.moonwave.music;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.util.*;
import java.io.*;

public class RangeReaderTest {
 static byte[] data=new byte[RangeReader.PAGE*2+317];
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void verify(String url,int position,int length)throws Exception{
  int size=Math.min(data.length-position,length<0?data.length:length);
  try(RangeReader r=new RangeReader(url,Collections.emptyMap())){
   check(r.open(position,length)==size);
   byte[] result=new byte[size], buf=new byte[67329];
   int n,total=0;
   while((n=r.read(buf,0,buf.length))!=-1){
    check(n>0);System.arraycopy(buf,0,result,total,n);total+=n;
   }
   check(total==size&&Arrays.equals(result,Arrays.copyOfRange(data,position,position+size)));
   check(r.read(buf,0,0)==0);
  }
 }
 public static void main(String[] args)throws Exception{
  new Random(220).nextBytes(data);
  HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/",ex->{
   try{
    String path=ex.getRequestURI().getPath();
    String[] span=ex.getRequestHeaders().getFirst("Range").substring(6).split("-");
    int start=Integer.parseInt(span[0]),last=Math.min(data.length-1,Integer.parseInt(span[1]));
    if(last-start+1>RangeReader.PAGE)throw new AssertionError();
    if(path.equals("/denied")){ex.sendResponseHeaders(403,-1);return;}
    if(path.equals("/ignore")){ex.sendResponseHeaders(200,data.length);ex.getResponseBody().write(data);return;}
    if(start>=data.length){
     ex.getResponseHeaders().set("Content-Range","bytes */"+data.length);
     ex.sendResponseHeaders(416,-1);return;
    }
    if(path.equals("/short"))last=Math.min(last,start+220000);
    ex.getResponseHeaders().set("Content-Range","bytes "+(path.equals("/bad")?start+1:start)+"-"+last+"/"+data.length);
    ex.sendResponseHeaders(206,last-start+1);
    ex.getResponseBody().write(data,start,last-start+1);
   }finally{ex.close();}
  });
  server.start();
  try{
   String url="http://127.0.0.1:"+server.getAddress().getPort();
   verify(url+"/",0,-1);verify(url+"/",31,RangeReader.PAGE+49);
   verify(url+"/short",100001,-1);verify(url+"/",data.length-3,15);
   verify(url+"/",data.length,-1);verify(url+"/ignore",101,14000);
   for(String path:new String[]{"/denied","/bad"}){
    try(RangeReader r=new RangeReader(url+path,Collections.emptyMap())){
     r.open(0,-1);throw new AssertionError();
    }catch(IOException expected){check(path.equals("/bad")||((RangeReader.Status)expected).code==403);}
   }
   java.nio.file.Path output=java.nio.file.Files.createTempFile("hy-check",".bin");
   try{
    RangeReader.copy(url+"/short",Collections.emptyMap(),output.toFile());
    check(Arrays.equals(data,java.nio.file.Files.readAllBytes(output)));
    try{RangeReader.copy(url+"/denied",Collections.emptyMap(),output.toFile());throw new AssertionError();}
    catch(RangeReader.Status expected){check(expected.code==403);}
    Thread.currentThread().interrupt();
    try{RangeReader.copy(url+"/",Collections.emptyMap(),output.toFile());throw new AssertionError();}
    catch(InterruptedIOException ok){Thread.interrupted();}
   }finally{java.nio.file.Files.deleteIfExists(output);}
   System.out.println("11 HTTP range, transfer, refusal and cancellation checks passed");
  }finally{server.stop(0);}
 }
}

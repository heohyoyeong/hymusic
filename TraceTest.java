package kr.moonwave.music;
import java.io.*;
import java.net.*;
public class TraceTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Trace.clear();
  Trace d=new Trace(Trace.Job.DOWNLOAD);
  String secret="https://example.com/private?token=secret /files/private 192.0.2.20 검색어";
  d.mark(Trace.Step.FETCH);
  check(d.failure(new IOException("HTTP Error 403: "+secret)).equals("FETCH / HTTP_403"));
  d.fail(new IllegalStateException(secret));
  d.fail(new VideoSearch.Failure(secret));
  String log=Trace.report();
  for(String word: new String[]{"https","secret","token","검색어","private","192.0."})check(!log.contains(word));
  check(log.contains("DOWNLOAD FETCH FAIL HTTP_403"));
  check(Trace.reason(new IOException("Requested format is not available")).equals("FORMAT"));
  check(Trace.reason(new IOException("No space left on device")).equals("NO_SPACE"));
  check(Trace.reason(new SecurityException(secret)).equals("PERMISSION"));
  check(Trace.reason(new IOException(new SocketTimeoutException())).equals("TIME"));
  check(Trace.reason(new RangeReader.Status(429)).equals("HTTP_429"));
  check(Trace.reason(new UnknownHostException(secret)).equals("DNS"));
  Trace.clear();d.mark(Trace.Step.DONE);check(Trace.report().isEmpty());
  Trace p=new Trace(Trace.Job.NATIVE);
  Thread[] workers=new Thread[4];
  for(int i=0;i<4;i++){
   workers[i]=new Thread(()->{for(int j=0;j<100;j++)p.value(Trace.Step.BYTES,j);});
   workers[i].start();
  }
  for(Thread w:workers)w.join();
  check(Trace.report().split("\n").length==120);
  Trace.clear();check(Trace.report().isEmpty());
  System.out.println("Trace redaction, classification, concurrency, 120-line limit and clear passed");
 }
}

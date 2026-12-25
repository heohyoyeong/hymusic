package kr.moonwave.music;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.schabi.newpipe.extractor.downloader.*;

/** Transport for public metadata only. No WebView cookie store, account, or credentials. */
final class PipeHttp extends Downloader {
 static void checkCancelled()throws InterruptedIOException{
  if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
 }
 @Override public Response execute(Request request)throws IOException{
  checkCancelled();
  URL url=new URL(request.url());
  if(!"https".equals(url.getProtocol())||url.getUserInfo()!=null)throw new IOException("Invalid metadata URL");
  HttpURLConnection c=(HttpURLConnection)url.openConnection();
  try{
   c.setConnectTimeout(8000);c.setReadTimeout(12000);
   c.setRequestMethod(request.httpMethod());
   for(Map.Entry<String,List<String>> entry:request.headers().entrySet()){
    String key=entry.getKey();
    if("Cookie".equalsIgnoreCase(key)||"Authorization".equalsIgnoreCase(key))continue;
    for(String value:entry.getValue())c.addRequestProperty(key,value);
   }
   c.setRequestProperty("Accept-Encoding","identity");
   byte[] body=request.dataToSend();
   if(body!=null){
    c.setDoOutput(true);
    try(OutputStream out=c.getOutputStream()){out.write(body);}
   }
   checkCancelled();
   int status=c.getResponseCode();
   if(status==429||status==403)throw new RangeReader.Status(status);
   String data="";
   if(!"HEAD".equals(request.httpMethod())){
    InputStream source=status>=400?c.getErrorStream():c.getInputStream();
    if(source!=null)try(InputStream raw=source;
      InputStream in="gzip".equalsIgnoreCase(c.getContentEncoding())?new GZIPInputStream(raw):raw){
     ByteArrayOutputStream buf=new ByteArrayOutputStream();
     byte[] block=new byte[16384];
     for(int n;(n=in.read(block))!=-1;){
      checkCancelled();
      if(buf.size()+n>16*1024*1024)throw new IOException("Metadata too large");
      buf.write(block,0,n);
     }
     data=buf.toString(StandardCharsets.UTF_8.name());
    }
   }
   return new Response(status,c.getResponseMessage(),c.getHeaderFields(),data,c.getURL().toString());
  }finally{c.disconnect();}
 }
}

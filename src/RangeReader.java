package kr.moonwave.music;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/** Seekable HTTP reader for progressive media. All offsets are file-relative. */
final class RangeReader implements Closeable {
 static final int PAGE=1024*1024;
 static final Pattern CONTENT=Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)",Pattern.CASE_INSENSITIVE);
 static final class Status extends IOException {
  final int code;
  Status(int code){super("HTTP "+code);this.code=code;}
 }
 private final URL url;
 private final Map<String,String> headers;
 private HttpURLConnection connection;
 private InputStream in;
 private long position,limit,end;
 private boolean singleResponse;
 int responseCode;
 RangeReader(String address,Map<String,String> headers)throws IOException{
  url=new URL(address);this.headers=headers;
 }
 long open(long start,long length)throws IOException{
  if(start<0||length< -1)throw new IOException("Invalid range");
  position=start;
  limit=length<0?Long.MAX_VALUE:Math.addExact(start,length);
  if(length!=0)next();
  return limit==Long.MAX_VALUE?-1:limit-position;
 }
 private void next()throws IOException{
  close();
  if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
  long stop=position+Math.min(PAGE,limit-position);
  HttpURLConnection c=(HttpURLConnection)url.openConnection();
  connection=c;
  c.setConnectTimeout(7000);c.setReadTimeout(8500);
  for(Map.Entry<String,String> h:headers.entrySet())c.setRequestProperty(h.getKey(),h.getValue());
  c.setRequestProperty("Accept-Encoding","identity");
  c.setRequestProperty("Range","bytes="+position+"-"+(stop-1));
  try{
   int status=c.getResponseCode();responseCode=status;
   String range=c.getHeaderField("Content-Range");
   if(status==416&&("bytes */"+position).equals(range)){
    limit=end=position;close();return;
   }
   singleResponse=status==200;
   if(status==206){
    Matcher match=CONTENT.matcher(range==null?"":range);
    if(!match.matches()||Long.parseLong(match.group(1))!=position)
     throw new IOException("Invalid Content-Range");
    end=Long.parseLong(match.group(2))+1;
    limit=Math.min(limit,Long.parseLong(match.group(3)));
    if(end<=position||end>stop||end>limit)throw new IOException("Invalid range length");
   }else if(singleResponse){
    long size=c.getContentLengthLong();
    if(size>=0)limit=Math.min(limit,size);
    if(position>limit)throw new EOFException();
    end=limit;
   }else throw new Status(status);
   in=c.getInputStream();
   if(singleResponse){
    long remaining=position;
    while(remaining>0){
     long skipped=in.skip(remaining);
     if(skipped==0){if(in.read()<0)throw new EOFException();skipped=1;}
     remaining-=skipped;
    }
   }
  }catch(NumberFormatException bad){close();throw new IOException("Invalid range",bad);}
   catch(IOException error){close();throw error;}
 }
 int read(byte[] buffer,int offset,int count)throws IOException{
  if(count==0)return 0;
  if(position==limit)return -1;
  if(position==end)next();
  if(position==limit)return -1;
  int n=in.read(buffer,offset,(int)Math.min(end-position,count));
  if(n<0){
   if(singleResponse&&limit==Long.MAX_VALUE){limit=position;return -1;}
   throw new EOFException("Incomplete media response");
  }
  position+=n;
  return n;
 }
 static void copy(String url,Map<String,String> headers,File file)throws IOException{
  try(RangeReader reader=new RangeReader(url,headers)){
   long expected=reader.open(0,-1),total=0;
   byte[] block=new byte[65536];
   try(OutputStream out=new BufferedOutputStream(new FileOutputStream(file))){
    while(true){
     if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
     int n=reader.read(block,0,block.length);
     if(n<0)break;
     out.write(block,0,n);
     total+=n;
    }
   }
   if(total==0||(expected>=0&&total!=expected))throw new EOFException();
  }
 }
 public void close(){
  if(in!=null){try{in.close();}catch(IOException ignored){}in=null;}
  if(connection!=null){connection.disconnect();connection=null;}
 }
}

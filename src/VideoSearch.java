package kr.moonwave.music;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.net.ssl.SSLException;
import org.json.*;

// Public search results only. No account cookies or third-party search servers.
final class VideoSearch {
 static final class Item {
  final String id,title,author;
  Item(String id,String title,String author){this.id=id;this.title=title;this.author=author;}
 }
 interface Source { List<Item> run() throws Exception; }
 static final class Failure extends IOException {
  final String reason;
  Failure(String reason){super(reason);this.reason=reason;}
 }
 static String reason(Throwable error){
  StringBuilder all=new StringBuilder();
  for(Throwable e=error;e!=null;e=e.getCause()){
   if(e instanceof Failure)return ((Failure)e).reason;
   if(e instanceof UnknownHostException)return "DNS";
   if(e instanceof SocketTimeoutException)return "TIME";
   if(e instanceof SSLException)return "TLS";
   if(e instanceof SocketException)return "NET";
   if(e instanceof JSONException)return "DATA";
   all.append(e.toString().toLowerCase(Locale.ROOT));
  }
  String msg=all.toString();
  if(msg.contains("429"))return "429";
  if(msg.contains("403"))return "403";
  if(msg.contains("timed out")||msg.contains("timeout"))return "TIME";
  if(msg.contains("certificate")||msg.contains("ssl"))return "TLS";
  if(msg.contains("name resolution")||msg.contains("getaddrinfo"))return "DNS";
  if(msg.contains("connection")||msg.contains("network is unreachable"))return "NET";
  if(msg.contains("sign in")||msg.contains("captcha"))return "CHECK";
  return "ERR";
 }
 static final int SECOND_MS=2000, LIMIT_MS=15000;
 static List<Item> lookup(Source primary,Source alternate)throws Failure{
  return lookup(primary,alternate,SECOND_MS,LIMIT_MS);
 }
 // Only the coordinator waits. An unresponsive provider cannot block the deadline.
 static List<Item> lookup(Source primary,Source alternate,long delay,long limit)throws Failure{
  long start=System.nanoTime();
  long deadline=start+TimeUnit.MILLISECONDS.toNanos(limit);
  ExecutorService pool=Executors.newFixedThreadPool(2);
  CompletionService<List<Item>> finished=new ExecutorCompletionService<>(pool);
  Future<List<Item>> first=finished.submit(primary::run),second=null;
  String[] errors={"TIME","TIME"};
  try{
   int completed=0;
   while(completed<2){
    long now=System.nanoTime();
    if(now>=deadline)break;
    long next=second==null?Math.min(deadline,start+TimeUnit.MILLISECONDS.toNanos(delay)):deadline;
    Future<List<Item>> ready=finished.poll(Math.max(0,next-now),TimeUnit.NANOSECONDS);
    if(ready!=null){
     int index=ready==first?0:1;
     completed++;
     try{
      List<Item> result=ready.get();
      if(!result.isEmpty())return result;
      errors[index]="EMPTY";
     }catch(ExecutionException e){errors[index]=reason(e.getCause());}
    }
    if(second==null)second=finished.submit(alternate::run);
   }
   if("EMPTY".equals(errors[0])&&"EMPTY".equals(errors[1]))return Collections.emptyList();
   throw new Failure(errors[0]+"/"+errors[1]);
  }catch(InterruptedException e){
   Thread.currentThread().interrupt();
   throw new Failure("CANCEL");
  }finally{
   first.cancel(true);
   if(second!=null)second.cancel(true);
   pool.shutdownNow();
  }
 }

 static List<Item> page(String query)throws Exception{return page(query,false);}
 static List<Item> page(String query,boolean mobile)throws Exception{
  URL url=new URL("https://"+(mobile?"m":"www")+".youtube.com/results?search_query="+URLEncoder.encode(query,"UTF-8"));
  HttpURLConnection c=(HttpURLConnection)url.openConnection();
  c.setConnectTimeout(6500);c.setReadTimeout(9000);
  c.setInstanceFollowRedirects(false);
  c.setRequestProperty("User-Agent",mobile?"Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36":"Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36");
  try{
   int code=c.getResponseCode();
   if(code!=200)throw new Failure(code>=300&&code<400?"REDIR":Integer.toString(code));
   try(Reader reader=new InputStreamReader(c.getInputStream(),"UTF-8")){
    StringBuilder html=new StringBuilder();
    char[] buf=new char[16384];
    for(int n;(n=reader.read(buf))!=-1;){
     if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
     html.append(buf,0,n);
     if(html.length()>6000000)throw new Failure("SIZE");
    }
    return parse(html.toString());
   }
  }finally{c.disconnect();}
 }
 static String label(JSONObject value){
  if(value==null)return "";
  JSONArray runs=value.optJSONArray("runs");
  if(runs==null)return value.optString("simpleText","");
  StringBuilder s=new StringBuilder();
  for(int i=0;i<runs.length();i++){
   JSONObject run=runs.optJSONObject(i);
   if(run!=null)s.append(run.optString("text",""));
  }
  return s.toString().trim();
 }
 static List<Item> parse(String html)throws Exception{
  Matcher m=Pattern.compile("var\\s+ytInitialData\\s*=\\s*").matcher(html);
  if(!m.find())throw new Failure(html.contains("captcha")?"CHECK":"DATA");
  String source=html.substring(m.end());
  if(source.startsWith("'")){
   // Mobile pages wrap the JSON in a quoted string. Decode escapes as data only.
   StringBuilder decoded=new StringBuilder();
   for(int i=1;i<source.length();i++){
    char ch=source.charAt(i);
    if(ch=='\'')break;
    if(ch=='\\'&&i+1<source.length()){
     ch=source.charAt(++i);
     if(ch=='x'&&i+2<source.length()){
      decoded.append((char)Integer.parseInt(source.substring(i+1,i+3),16));
      i+=2;continue;
     }
     if(ch!='\\'&&ch!='\''&&ch!='/')decoded.append('\\');
    }
    decoded.append(ch);
   }
   source=decoded.toString();
  }
  Object data=new JSONTokener(source).nextValue();
  if(!(data instanceof JSONObject))throw new Failure("DATA");
  JSONObject contents=((JSONObject)data).getJSONObject("contents");
  if(contents.has("twoColumnSearchResultsRenderer"))
   contents=contents.getJSONObject("twoColumnSearchResultsRenderer").getJSONObject("primaryContents");
  JSONArray sections=contents.getJSONObject("sectionListRenderer").getJSONArray("contents");
  LinkedHashMap<String,Item> items=new LinkedHashMap<>();
  boolean empty=false;
  for(int i=0;i<sections.length();i++){
   JSONObject section=sections.optJSONObject(i);
   JSONObject group=section==null?null:section.optJSONObject("itemSectionRenderer");
   JSONArray rows=group==null?null:group.optJSONArray("contents");
   if(rows==null)continue;
   for(int j=0;j<rows.length();j++){
    JSONObject row=rows.optJSONObject(j);
    if(row==null)continue;
    if(row.has("messageRenderer"))empty=true;
    boolean mobile=row.has("videoWithContextRenderer"); JSONObject video=row.optJSONObject(mobile?"videoWithContextRenderer":"videoRenderer");
    if(video==null||video.has("upcomingEventData"))continue;
    String id=video.optString("videoId","");
    String name=label(video.optJSONObject(mobile?"headline":"title"));
    String duration=label(video.optJSONObject("lengthText"));
    if(!id.matches("[a-zA-Z0-9_-]{11}")||name.isEmpty()||duration.isEmpty())continue;
    items.put(id,new Item(id,name,label(video.optJSONObject(mobile?"shortBylineText":"ownerText"))+"   "+duration));
    if(items.size()==15)return new ArrayList<>(items.values());
   }
  }
  if(items.isEmpty()&&!empty)throw new Failure("DATA");
  return new ArrayList<>(items.values());
 }
 static String encode(List<Item> items){
  JSONArray rows=new JSONArray();
  for(Item item:items)rows.put(new JSONArray().put(item.id).put(item.title).put(item.author));
  return rows.toString();
 }
 static List<Item> decode(String data){
  List<Item> items=new ArrayList<>();
  try{
   JSONArray rows=new JSONArray(data);
   for(int i=0;i<rows.length()&&i<15;i++){
    JSONArray row=rows.getJSONArray(i);
    if(row.getString(0).matches("[a-zA-Z0-9_-]{11}"))items.add(new Item(row.getString(0),row.getString(1),row.getString(2)));
   }
  }catch(JSONException ignored){items.clear();}
  return items;
 }
}

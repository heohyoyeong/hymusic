package kr.moonwave.music;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;
import javax.net.ssl.SSLException;
import org.schabi.newpipe.extractor.exceptions.*;

/** In-memory, bounded event log. No free-form text from media, servers or exceptions. */
final class Trace {
 enum Job { YOUTUBE, SEARCH, NATIVE, DOWNLOAD, IMPORT, PROBE }
 enum Step {
  WEB_READY, WEB_ERROR, WEB_STATE, WEB_BLOCKED, WEB_NETWORK, HANDOFF, SELECTED, REFERENCE, PLAY_FORMAT, SAVE_FORMAT, NETWORK_CHANGED,
  START, CACHE, SEARCH_WEB, SEARCH_MOBILE, SEARCH_ENGINE, RESULTS, CANCEL, TIMEOUT,
  LOCAL, LOCAL_UNAVAILABLE, RETRY, ELAPSED_MS, ENGINE_INIT, RESOLVE, PARSE, TRACK_COUNT, QUALITY, DECODER_FALLBACK, PREPARE, BUFFERING, READY, PLAYING,
  PAUSED, FIRST_FRAME, ENDED, PLAYER_ERROR, RELEASE,
  VIDEO, AUDIO, COMBINED, HTTP, FIRST_BYTES, BYTES,
  TEMP, FETCH, VIDEO_BYTES, AUDIO_BYTES, MERGE, VERIFY, SAVE, DONE, DUPLICATE
 }
 private static final int MAX=120;
 private static final ArrayDeque<String> entries=new ArrayDeque<>();
 private static int sequence,epoch;
 private static long origin=System.nanoTime();
 private final int id,generation;
 private final Job job;
 private volatile Step stage=Step.START;
 private static final Pattern STATUS=Pattern.compile("\\bhttp(?: error| status| status code)?[ :]+([45][0-9]{2})\\b");
 private static final Pattern CODE=Pattern.compile("(?:DNS|TIME|TLS|NET|CHECK|DATA|REDIR|ERR|FORMAT|URL|CANCEL|SIZE|EMPTY|[345][0-9]{2})(?:/(?:DNS|TIME|TLS|NET|CHECK|DATA|REDIR|ERR|FORMAT|URL|CANCEL|SIZE|EMPTY|[345][0-9]{2})){0,2}");
 Trace(Job job){
  this.job=job;
  synchronized(entries){id=++sequence;generation=epoch;mark(Step.START);}
 }
 static void clear(){
  synchronized(entries){entries.clear();origin=System.nanoTime();epoch++;}
 }
 static String report(){
  synchronized(entries){return String.join("\n",entries);}
 }
 private void record(Step step,String fields){
  synchronized(entries){
   if(generation!=epoch)return;
   if(entries.size()>=MAX)entries.removeFirst();
   entries.addLast("+"+((System.nanoTime()-origin)/1000000)+"ms #"+id+" "+job+" "+step+fields);
  }
 }
 void mark(Step step){stage=step;record(step,"");}
 void value(Step step,long n){record(step," "+n);}
 void track(Step kind,Step event,long n){record(kind," "+event+" "+n);}
 void trackError(Step kind,Throwable error){record(kind," FAIL "+reason(error));}
 void fail(Throwable error){record(stage," FAIL "+reason(error));}
 void failAt(Step at,Throwable error){record(at," FAIL "+reason(error));}
 String failure(Throwable error){
  String code=reason(error);
  record(stage," FAIL "+code);
  return stage+" / "+code;
 }
 static String reason(Throwable error){
  String other="UNKNOWN";
  for(int i=0;error!=null&&i<10;i++,error=error.getCause()){
   if(error instanceof SignInConfirmNotBotException||error instanceof ReCaptchaException)return "HUMAN";
   if(error instanceof AgeRestrictedContentException)return "AGE";
   if(error instanceof PrivateContentException)return "PRIVATE";
   if(error instanceof GeographicRestrictionException||error instanceof UnsupportedContentInCountryException)return "REGION";
   if(error instanceof PaidContentException)return "PAID";
   if(error instanceof RangeReader.Status)return "HTTP_"+((RangeReader.Status)error).code;
   if(error instanceof VideoSearch.Failure){
    String code=((VideoSearch.Failure)error).reason;
    return code!=null&&CODE.matcher(code).matches()?code:"UNKNOWN";
   }
   if(error instanceof UnknownHostException)return "DNS";
   if(error instanceof SocketTimeoutException)return "TIME";
   if(error instanceof SSLException)return "TLS";
   if(error instanceof InterruptedException||error instanceof InterruptedIOException)return "CANCEL";
   if(error instanceof SecurityException)return "PERMISSION";
   if(error instanceof EOFException)return "SHORT_READ";
   if(error instanceof org.json.JSONException)return "DATA";
   String msg=error.getMessage();
   if(msg==null)msg="";
   msg=msg.toLowerCase(Locale.ROOT);
   int finalError=msg.lastIndexOf("\nerror:");
   if(finalError>=0)msg=msg.substring(finalError+7);
   String access=NativePolicy.access(msg);
   if(access!=null)return access;
   Matcher m=STATUS.matcher(msg);
   if(m.find())return "HTTP_"+m.group(1);
   if(msg.contains("no space left")||msg.contains("enospc"))return "NO_SPACE";
   if(msg.contains("permission denied")||msg.contains("eacces"))return "PERMISSION";
   if(msg.contains("requested format")||msg.contains("no video formats"))return "FORMAT";
   if(msg.contains("missing track"))return "MISSING_TRACK";
   if(msg.contains("confirm your identity"))return "CHECK";
   if(msg.contains("private video")||msg.contains("video unavailable"))return "UNAVAILABLE";
   if(msg.contains("timed out")||msg.contains("timeout"))return "TIME";
   if(msg.contains("certificate")||msg.contains("ssl"))return "TLS";
   if(msg.contains("getaddrinfo")||msg.contains("name resolution"))return "DNS";
   if(error instanceof SocketException||msg.contains("connection")||msg.contains("network is unreachable"))return "NET";
   if(msg.contains("failed to initialize")||msg.contains("cannot run program"))return "INIT";
   if(error instanceof IOException)other="IO";
   else if(error instanceof IllegalStateException)other="STATE";
   else if(error instanceof IllegalArgumentException)other="ARG";
  }
  return other;
 }
}

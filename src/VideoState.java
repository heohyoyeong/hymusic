package kr.moonwave.music;

/** Main-thread state. Never retain media URLs, browser data or server response text. */
final class VideoState {
 static final long TTL_MS=120000L;
 private String formatId,failedId,failedCode;
 private Object formatNetwork,failedNetwork;
 private long formatTime,failedTime;
 private AccessCheck.Result formats;

 void playback(String id,Object network,long now,AccessCheck.Result result){
  if(result==null||result.error!=null||network==null){
   if(id.equals(formatId))forgetFormats();
   return;
  }
  formatId=id;formatNetwork=network;formatTime=now;formats=result;
 }
 private void forgetFormats(){
  formatId=null;formatNetwork=null;formats=null;
 }
 AccessCheck.Result recentFormats(String id,Object network,long now){
  if(formats!=null&&(!formatNetwork.equals(network)||expired(formatTime,now)))forgetFormats();
  return id.equals(formatId)?formats:null;
 }
 boolean hasFailure(String id){return id.equals(failedId);}
 void downloadStarted(){
  failedId=null;failedNetwork=null;failedCode=null;
 }
 void downloadFailed(String id,Object network,long now,String code){
  downloadStarted();
  if(id.equals(formatId))forgetFormats();
  if(network==null||NativePolicy.explanation(code)==null)return;
  failedId=id;failedNetwork=network;failedTime=now;failedCode=code;
 }
 String downloadError(String id,Object network,long now){
  if(failedId!=null&&(!failedNetwork.equals(network)||expired(failedTime,now)))downloadStarted();
  return id.equals(failedId)?failedCode:null;
 }
 private boolean expired(long start,long now){return now<start||now-start>=TTL_MS;}
}

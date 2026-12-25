package kr.moonwave.music;

final class NativePolicy {
 static final int WAIT_SECONDS=60;
 interface Resolver<T> { T run() throws Exception; }
 static <T> T resolve(Resolver<T> request,Trace log)throws Exception{
  long start=System.nanoTime();
  for(int attempt=0;;attempt++){
   if(Thread.currentThread().isInterrupted())throw new InterruptedException();
   log.mark(Trace.Step.RESOLVE);
   try{
    return request.run();
   }catch(Exception error){
    String reason=Trace.reason(error);
    boolean transientError="TIME".equals(reason)||"NET".equals(reason)||"DNS".equals(reason);
    if(!transientError||attempt>0||System.nanoTime()-start>25000000000L)throw error;
    log.failAt(Trace.Step.RESOLVE,error);
    log.mark(Trace.Step.RETRY);
    Thread.sleep(800);
   }finally{
    log.value(Trace.Step.ELAPSED_MS,(System.nanoTime()-start)/1000000);
   }
  }
 }
 static String access(String msg){
  if(msg.contains("not a bot")||msg.contains("captcha")||msg.contains("confirm you’re human")||msg.contains("confirm you're human"))return "HUMAN";
  if(msg.contains("members-only")||msg.contains("members only")||msg.contains("join this channel"))return "MEMBERS";
  if(msg.contains("private video")||msg.contains("video is private"))return "PRIVATE";
  if(msg.contains("not available in your country")||msg.contains("not available in your region"))return "REGION";
  if(msg.contains("confirm your age")||msg.contains("age-restricted"))return "AGE";
  if(msg.contains("sign in")||msg.contains("login required"))return "LOGIN";
  return null;
 }
 static String explanation(String code){
  switch(code){
   case "PAID":return "구매 또는 구독이 필요한 영상입니다";
   case "HUMAN":return "YouTube에서 사람인지 확인을 요청했습니다";
   case "LOGIN":return "YouTube에서 로그인을 요청했습니다";
   case "AGE":return "YouTube에서 연령 확인을 요청했습니다";
   case "MEMBERS":return "멤버십이 필요한 영상입니다";
   case "PRIVATE":return "비공개 영상입니다";
   case "REGION":return "현재 지역에서 제공되지 않는 영상입니다";
   case "HTTP_429":return "요청이 너무 많습니다. 잠시 후 다시 시도하세요";
   default:return null;
  }
 }
 static boolean shouldSwitch(boolean enabled,boolean visible,boolean resumed,boolean local){
  return enabled&&visible&&resumed&&!local;
 }
 static boolean savedVideo(String name,String uri,String query){
  if(name==null||uri==null||!(uri.startsWith("file://")||uri.startsWith("content://")))return false;
  String title=name.toLowerCase(java.util.Locale.ROOT);
  return title.matches("(?s).+\\.(mp4|mkv|webm|3gp|m4v|mov|avi)")&&
   title.contains(query.trim().toLowerCase(java.util.Locale.ROOT));
 }
 static boolean localMatch(String title,String uri,String id){
  return title!=null&&uri!=null&&id!=null&&id.matches("[A-Za-z0-9_-]{11}")&&
   (uri.startsWith("file://")||uri.startsWith("content://"))&&title.endsWith("["+id+"].mp4");
 }
}

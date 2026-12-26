package kr.moonwave.music;
class VideoLinkTest {
 public static void main(String[] args){
  String id="aqz-KE-bpKQ";
  for(String url:new String[]{"https://youtu.be/"+id+"?t=42","https://www.youtube.com/watch?list=abc&v="+id,"https://music.youtube.com/watch?v="+id,"https://youtube.com/shorts/"+id,"https://youtube.com/live/"+id,"video https://youtu.be/"+id}){
   if(!id.equals(VideoLink.id(url)))throw new AssertionError(url);
  }
  for(String url:new String[]{"https://notyoutube.com/watch?v="+id,"https://youtube.com.fake.io/watch?v="+id,"--help","https://youtu.be/invalid","file:///etc/x","https://youtube.com/playlist?list="+id}){
   if(VideoLink.id(url)!=null)throw new AssertionError(url);
  }
  if(VideoLink.filename("../한글/테스트",id).contains("/"))throw new AssertionError();
  if(!VideoLink.filename("긴제목".repeat(50),id).endsWith("["+id+"].mp4"))throw new AssertionError();
  try{VideoLink.filename("test","/bad");throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("15 input cases passed");
 }
}

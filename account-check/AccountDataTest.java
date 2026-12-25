package kr.moonwave.music;

public final class AccountDataTest {
 static final String id="abcdefgh_-1";
 static int cases;
 static void check(boolean ok){
  if(!ok)throw new AssertionError("Account check "+(cases+1));
  cases++;
 }
 static String video(String player)throws Exception{
  return AccountData.describe(id,200,"{\"items\":[{\"id\":\""+id+"\",\"player\":"+player+"}]}");
 }
 public static void main(String[] args)throws Exception{
  check(AccountData.endpoint(id).equals("https://youtube.googleapis.com/youtube/v3/videos?part=player&id="+id));
  for(String bad:new String[]{"","https://example.com",id+"&key=private",null}){
   try{AccountData.endpoint(bad);throw new AssertionError();}catch(IllegalArgumentException expected){cases++;}
  }
  for(int status:new int[]{302,401,403,429,500}){
   String error=AccountData.describe(id,status,"private");
   check(error.contains(Integer.toString(status))&&!error.contains("private"));
  }
  check(AccountData.describe(id,200,"{\"items\":[]}").contains("조회되지"));
  check(AccountData.describe(id,200,"{\"items\":[{\"id\":\"other\"}]}").contains("일치하지"));
  check(video("{}").contains("정보가 없습니다"));
  String embed=video("{\"embedHtml\":\"<iframe>private</iframe>\",\"embedWidth\":720}");
  check(embed.contains("웹 삽입")&&!embed.contains("private"));
  check(video("{\"newField\":\"private\"}").contains("추가 확인"));
  System.out.println(cases+" Google API offline response and destination checks passed");
 }
}

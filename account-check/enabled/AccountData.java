package kr.moonwave.music;

import java.io.*;
import java.net.*;
import org.json.*;
import javax.net.ssl.HttpsURLConnection;

/** Test variant only. Never follow a redirect with the credential or render HTML. */
final class AccountData {
 static String endpoint(String id){
  if(id==null||!id.matches("[A-Za-z0-9_-]{11}"))throw new IllegalArgumentException();
  return "https://youtube.googleapis.com/youtube/v3/videos?part=player&id="+id;
 }
 static String query(String id,String token)throws Exception{
  HttpsURLConnection c=(HttpsURLConnection)new URL(endpoint(id)).openConnection();
  try{
   c.setInstanceFollowRedirects(false);
   c.setUseCaches(false);
   c.setConnectTimeout(8000);c.setReadTimeout(10000);
   c.setRequestProperty("Authorization","Bearer "+token);
   int status=c.getResponseCode();
   if(status!=200)return describe(id,status,null);
   try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] buf=new byte[4096];
    for(int n;(n=in.read(buf))!=-1;){
     if(out.size()+n>131072)throw new IOException();
     out.write(buf,0,n);
    }
    return describe(id,status,out.toString("UTF-8"));
   }
  }finally{c.disconnect();}
 }
 static String describe(String id,int status,String body)throws JSONException{
  if(status==401)return "YouTube가 계정 승인을 거절했습니다 (401).";
  if(status==403)return "API 접근이 거절됐습니다 (403). API 사용 설정, 권한, 할당량을 확인하세요.";
  if(status!=200)return "YouTube API 조회 실패 (HTTP "+status+")";
  JSONArray items=new JSONObject(body).getJSONArray("items");
  if(items.length()==0)return "계정 승인은 받았지만 해당 영상이 조회되지 않았습니다.";
  JSONObject item=items.getJSONObject(0);
  if(!id.equals(item.optString("id")))return "응답의 영상 ID가 일치하지 않습니다.";
  JSONObject player=item.optJSONObject("player");
  if(player==null||player.length()==0)return "계정으로 영상 조회 성공. 플레이어 정보가 없습니다.";
  java.util.Iterator<?> keys=player.keys();
  while(keys.hasNext()){
   String key=String.valueOf(keys.next());
   if(!key.equals("embedHtml")&&!key.equals("embedWidth")&&!key.equals("embedHeight"))
    return "계정으로 영상 조회 성공. 새 플레이어 필드가 있어 추가 확인이 필요합니다.";
  }
  return player.optString("embedHtml","").isEmpty()?"계정으로 영상 조회 성공. 자체 재생 주소가 없습니다.":
   "계정으로 영상 조회 성공. 웹 삽입 정보만 받았습니다. 자체 재생 주소는 없습니다.";
 }
}

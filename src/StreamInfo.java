package kr.moonwave.music;
import java.util.*;
import org.json.*;

final class StreamInfo {
 static final String FORMAT="bv[protocol=https][ext=mp4][vcodec^=avc][height<=480]+ba[protocol=https][ext=m4a]/b[protocol=https][ext=mp4]/bv[protocol=https][ext=mp4][height<=720]+ba[protocol=https][ext=m4a]";
 final String url;
 final Map<String,String> headers=new HashMap<>();
 StreamInfo(JSONObject track)throws Exception{
  url=track.getString("url");
  if(!url.startsWith("https://"))throw new VideoSearch.Failure("URL");
  JSONObject h=track.optJSONObject("http_headers");
  if(h!=null)for(String name:new String[]{"User-Agent","Accept","Accept-Language","Referer","Origin"}){
   String value=h.optString(name,"");
   if(!value.isEmpty()&&!value.contains("\r")&&!value.contains("\n"))headers.put(name,value);
  }
 }
 static StreamInfo[] parse(String output)throws Exception{
  JSONObject data=new JSONObject(output.trim());
  JSONArray tracks=data.optJSONArray("requested_formats");
  if(tracks==null)return new StreamInfo[]{new StreamInfo(data)};
  if(tracks.length()!=2)throw new VideoSearch.Failure("FORMAT");
  return new StreamInfo[]{new StreamInfo(tracks.getJSONObject(0)),new StreamInfo(tracks.getJSONObject(1))};
 }
}

package kr.moonwave.music;
import org.json.*;
public class StreamInfoTest {
 static void check(boolean b){if(!b)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  JSONObject video=new JSONObject().put("url","https://example.org/v").put("http_headers",new JSONObject().put("User-Agent","client").put("Cookie","x").put("Origin","bad\nheader"));
  JSONObject audio=new JSONObject().put("url","https://example.org/a");
  StreamInfo[] one=StreamInfo.parse(video.toString());
  check(one.length==1);
  check("client".equals(one[0].headers.get("User-Agent")));
  check(one[0].headers.size()==1);
  JSONObject pair=new JSONObject().put("requested_formats",new JSONArray().put(video).put(audio));
  StreamInfo[] both=StreamInfo.parse(pair.toString());
  check(both.length==2&&both[1].url.endsWith("/a"));
  try{StreamInfo.parse(new JSONObject().put("url","file:///no").toString());throw new AssertionError();}
  catch(VideoSearch.Failure ok){check(ok.reason.equals("URL"));}
  System.out.println("5 stream checks passed");
 }
}

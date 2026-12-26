package kr.moonwave.music;

import java.net.URLEncoder;
import java.util.*;
import org.json.*;

/** Only metadata. Playlist IDs and page tokens go to the fixed Data API origin. */
final class YouTubeLibrary {
 static final String LISTS="", LIKES="@likes";
 private static final String VIDEOS="videos?part=snippet,status&fields=nextPageToken,prevPageToken,items(id,snippet(title,channelTitle),status(privacyStatus))";
 interface Reader{String read(String path)throws Exception;}
 static final class Row {
  final String id,title,subtitle;
  Row(String id,String title,String subtitle){this.id=id;this.title=title;this.subtitle=subtitle;}
 }
 static final class Page {
  final List<Row> items=new ArrayList<>();
  final String prev,next;
  int omitted;
  Page(JSONObject data){
   prev=data.optString("prevPageToken","");next=data.optString("nextPageToken","");
  }
 }
 static Page load(String list,String page,Reader reader)throws Exception{
  if(list==null||page==null||page.length()>2048)throw new IllegalArgumentException();
  String paging="&maxResults=25"+(page.isEmpty()?"":"&pageToken="+URLEncoder.encode(page,"UTF-8"));
  if(LISTS.equals(list)){
   JSONObject json=new JSONObject(reader.read("playlists?part=snippet,contentDetails&mine=true&fields=nextPageToken,prevPageToken,items(id,snippet(title),contentDetails(itemCount))"+paging));
   Page result=new Page(json);
   JSONArray items=json.getJSONArray("items");
   for(int i=0;i<items.length();i++){
    JSONObject entry=items.getJSONObject(i);
    String id=entry.optString("id","");
    if(!playlistId(id))continue;
    String title=entry.getJSONObject("snippet").optString("title","재생목록");
    int count=entry.getJSONObject("contentDetails").optInt("itemCount",-1);
    result.items.add(new Row(id,title,count>=0?"동영상 "+count+"개":"YouTube"));
   }
   return result;
  }
  if(LIKES.equals(list)){
   JSONObject json=new JSONObject(reader.read(VIDEOS+"&myRating=like"+paging));
   Page result=new Page(json);
   JSONArray items=json.getJSONArray("items");
   for(int i=0;i<items.length();i++)add(result,publicVideo(items.getJSONObject(i)));
   return result;
  }
  if(!playlistId(list))throw new IllegalArgumentException();
  JSONObject json=new JSONObject(reader.read("playlistItems?part=contentDetails&playlistId="+list+"&fields=nextPageToken,prevPageToken,items(contentDetails(videoId))"+paging));
  Page result=new Page(json);
  JSONArray items=json.getJSONArray("items");
  List<String> order=new ArrayList<>();
  for(int i=0;i<items.length();i++){
   JSONObject details=items.getJSONObject(i).optJSONObject("contentDetails");
   String id=details==null?"":details.optString("videoId","");
   if(id.matches("[A-Za-z0-9_-]{11}"))order.add(id);
   else result.omitted++;
  }
  if(order.isEmpty())return result;
  // A playlist's privacy does not describe each video. Verify each independently.
  JSONArray videos=new JSONObject(reader.read(VIDEOS+"&id="+String.join(",",new LinkedHashSet<>(order)))).getJSONArray("items");
  Map<String,Row> eligible=new HashMap<>();
  for(int i=0;i<videos.length();i++){
   Row row=publicVideo(videos.getJSONObject(i));
   if(row!=null)eligible.put(row.id,row);
  }
  for(String id:order)add(result,eligible.get(id));
  return result;
 }
 private static void add(Page result,Row row){if(row==null)result.omitted++;else result.items.add(row);}
 private static boolean playlistId(String id){return id.matches("[A-Za-z0-9_-]{1,150}");}
 private static Row publicVideo(JSONObject obj){
  String id=obj.optString("id","");
  JSONObject status=obj.optJSONObject("status"),snippet=obj.optJSONObject("snippet");
  if(!id.matches("[A-Za-z0-9_-]{11}")||status==null||snippet==null||
     !"public".equals(status.optString("privacyStatus","")))return null;
  return new Row(id,snippet.optString("title","YouTube"),snippet.optString("channelTitle",""));
 }
}

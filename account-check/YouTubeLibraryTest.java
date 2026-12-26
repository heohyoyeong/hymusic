package kr.moonwave.music;

import java.io.IOException;
import java.util.*;
import org.json.JSONException;
import static kr.moonwave.music.YouTubeLibrary.*;

/** Fake Data API responses only. No account, network, or Android runtime needed. */
public final class YouTubeLibraryTest {
 static final String list="PL_ab-CD12", a="abcdefgh_-1", b="abcdefgh_-2",
  hidden="abcdefgh_-3", deleted="abcdefgh_-4", extra="abcdefgh_-5";
 static int cases;
 static void check(boolean ok,String label){
  if(!ok)throw new AssertionError(label);
  cases++;
 }
 static String items(String... rows){
  return "{\"nextPageToken\":\"N+/=&x\",\"prevPageToken\":\"P\",\"items\":["+String.join(",",rows)+"]}";
 }
 static String video(String id,String privacy){
  return "{\"id\":\""+id+"\",\"snippet\":{\"title\":\"영상 "+id+"\",\"channelTitle\":\"채널\"},"
   +"\"status\":{\"privacyStatus\":\""+privacy+"\"}}";
 }
 static String entry(String id){return "{\"contentDetails\":{\"videoId\":\""+id+"\"}}";}
 static boolean param(String path,String value){
  return Arrays.asList(path.substring(path.indexOf('?')+1).split("&")).contains(value);
 }
 static void invalid(String id,String token)throws Exception{
  try{
   load(id,token,path->{throw new AssertionError("Invalid input reached reader");});
   throw new AssertionError("Invalid input accepted");
  }catch(IllegalArgumentException expected){cases++;}
 }
 public static void main(String[] args)throws Exception{
  Page lists=load(LISTS,"",path->{
   check(path.startsWith("playlists?")&&param(path,"mine=true"),"Own playlists");
   check(!path.contains("pageToken=")&&param(path,"maxResults=25"),"First page");
   return items("{\"id\":\""+list+"\",\"snippet\":{\"title\":\"내 목록\"},\"contentDetails\":{\"itemCount\":8}}",
    "{\"id\":\"invalid&id=x\"}");
  });
  check(lists.items.size()==1&&lists.items.get(0).id.equals(list),"Playlist ID filter");
  Row row=lists.items.get(0);
  check(row.title.equals("내 목록")&&row.subtitle.contains("8"),"Playlist title and count");
  check(lists.next.equals("N+/=&x")&&lists.prev.equals("P"),"Playlist paging");

  Page likes=load(LIKES,lists.next,path->{
   check(path.startsWith("videos?")&&param(path,"myRating=like"),"Liked videos");
   check(param(path,"pageToken=N%2B%2F%3D%26x"),"Opaque page token encoding");
   return items(video(a,"public"),video(hidden,"private"),video(b,"unlisted"),
    video("bad&id","public"),"{\"id\":\""+extra+"\",\"snippet\":{}}");
  });
  check(likes.items.size()==1&&likes.omitted==4,"Likes require valid public videos");
  Row liked=likes.items.get(0);
  check(liked.id.equals(a)&&liked.title.equals("영상 "+a)&&liked.subtitle.equals("채널"),"Liked video metadata");

  List<String> calls=new ArrayList<>();
  Page videos=load(list,"P",path->{
   calls.add(path);
   if(calls.size()==1){
    check(path.startsWith("playlistItems?")&&param(path,"playlistId="+list)&&param(path,"pageToken=P"),"Playlist page");
    return items(entry(a),entry(hidden),entry(b),entry(deleted),entry(a),entry("bad&id"),"{}");
   }
   check(path.startsWith("videos?")&&param(path,"id="+String.join(",",a,hidden,b,deleted)),"Unique valid IDs in one request");
   check(!path.contains("pageToken="),"Lookup independent of playlist page");
   // A deleted video is absent from the lookup. An unrelated result must be ignored.
   return "{\"items\":["+String.join(",",video(extra,"public"),video(b,"public"),video(hidden,"private"),video(a,"public"))+"]}";
  });
  check(calls.size()==2&&videos.items.size()==3&&videos.omitted==4,"Private, deleted and malformed entries omitted");
  check(videos.items.get(0).id.equals(a)&&videos.items.get(1).id.equals(b)&&videos.items.get(2).id.equals(a),
   "Playlist order and duplicates");
  check(videos.next.equals("N+/=&x")&&videos.prev.equals("P"),"Keep playlist page tokens");
  Page empty=load(list,"",path->{
   check(path.startsWith("playlistItems?"),"No lookup without IDs");
   return "{\"items\":[{}]}";
  });
  check(empty.items.isEmpty()&&empty.omitted==1&&empty.next.isEmpty()&&empty.prev.isEmpty(),"Empty filtered page");

  for(String id:new String[]{null,"@other","a/b","a&mine=true","a?b","x".repeat(151)})invalid(id,"");
  invalid(list,null);
  invalid(LIKES,"x".repeat(2049));
  try{
   load(LISTS,"",path->"{}");
   throw new AssertionError("Missing items accepted");
  }catch(JSONException expected){cases++;}
  IOException failure=new IOException("mock");
  try{
   load(list,"",path->{
    if(path.startsWith("playlistItems?"))return items(entry(a));
    throw failure;
   });
   throw new AssertionError("Failed video lookup treated as deleted videos");
  }catch(IOException expected){check(expected==failure,"Reader failure propagated");}
  System.out.println(cases+" YouTube library offline checks passed");
 }
}

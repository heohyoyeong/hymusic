package kr.moonwave.music;

import java.net.URI;
import java.util.*;

/** A validated, temporary, progressive HTTPS media source. Never persist or log these URLs. */
final class StreamInfo {
 final String url;
 final Map<String,String> headers=Collections.emptyMap();
 private final int height;
 private final boolean combined;
 private StreamInfo(String url,int height,boolean combined){
  this.url=url;this.height=height;this.combined=combined;
 }
 int height(){return height;}
 static boolean valid(String url){
  if(url==null)return false;
  try{
   URI u=URI.create(url);
   return "https".equalsIgnoreCase(u.getScheme())&&u.getRawUserInfo()==null&&u.getHost()!=null;
  }catch(IllegalArgumentException bad){return false;}
 }

 /** The same selection logic powers diagnostics, playback and file import. */
 static final class Catalog {
  final String title;
  private final List<StreamInfo> videos=new ArrayList<>();
  private StreamInfo audio;
  private int bitrate;
  private boolean original;
  Catalog(String name){title=name;}
  void video(String url,int height,boolean combined){
   if(valid(url)&&height>0&&height<=720)videos.add(new StreamInfo(url,height,combined));
  }
  void audio(String url,int rate,boolean sourceLanguage){
   if(!valid(url))return;
   if(audio!=null&&(original!=sourceLanguage?original:bitrate>=rate))return;
   audio=new StreamInfo(url,0,false);bitrate=rate;original=sourceLanguage;
  }
  private boolean eligible(StreamInfo v){return v.combined||audio!=null;}
  private StreamInfo[] tracks(StreamInfo video){
   if(video==null||!eligible(video))return new StreamInfo[0];
   return video.combined?new StreamInfo[]{video}:new StreamInfo[]{video,audio};
  }
  int[] playbackHeights(){
   Set<Integer> heights=new TreeSet<>(Collections.reverseOrder());
   for(StreamInfo v:videos)if(eligible(v))heights.add(v.height);
   int[] result=new int[heights.size()];
   int i=0;
   for(int height:heights)result[i++]=height;
   return result;
  }
  StreamInfo[] forHeight(int height){
   if(height==0)return select(false);
   StreamInfo split=null;
   for(StreamInfo v:videos){
    if(v.height!=height||!eligible(v))continue;
    if(v.combined)return tracks(v);
    if(split==null)split=v;
   }
   return tracks(split);
  }
  /** Choose one different source without mutating the user's quality or the save selection. */
  StreamInfo[] alternate(StreamInfo[] failed){
   if(failed==null||failed.length==0||failed[0]==null||failed[0].height<=0)return new StreamInfo[0];
   StreamInfo previous=failed[0],lowerCombined=null,lowerSplit=null,other=null;
   for(StreamInfo v:videos){
    if(!eligible(v)||v.url.equals(previous.url))continue;
    if(v.height<previous.height){
     if(v.combined){
      if(lowerCombined==null||v.height>lowerCombined.height)lowerCombined=v;
     }else if(lowerSplit==null||v.height>lowerSplit.height)lowerSplit=v;
    }else if(other==null||v.height<other.height||
             (v.height==other.height&&v.combined&&!other.combined)){
     other=v;
    }
   }
   if(lowerCombined!=null)return tracks(lowerCombined);
   return tracks(lowerSplit!=null?lowerSplit:other);
  }
  StreamInfo[] select(boolean save){
   StreamInfo best=null;
   int bestScore=-1;
   for(StreamInfo v:videos){
    if(!eligible(v))continue;
    int score=(save||v.height<=480?1000+v.height:1000-v.height)*2+(v.combined?1:0);
    if(score>bestScore){best=v;bestScore=score;}
   }
   return tracks(best);
  }
  StreamInfo[] require(boolean save)throws VideoSearch.Failure{
   StreamInfo[] chosen=select(save);
   if(chosen.length==0)throw new VideoSearch.Failure("FORMAT");
   return chosen;
  }
 }
}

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
  StreamInfo[] select(boolean save){
   StreamInfo best=null;
   int bestScore=-1;
   for(StreamInfo v:videos){
    if(!v.combined&&audio==null)continue;
    int score=(save||v.height<=480?1000+v.height:1000-v.height)*2+(v.combined?1:0);
    if(score>bestScore){best=v;bestScore=score;}
   }
   if(best==null)return new StreamInfo[0];
   return best.combined?new StreamInfo[]{best}:new StreamInfo[]{best,audio};
  }
  StreamInfo[] require(boolean save)throws VideoSearch.Failure{
   StreamInfo[] chosen=select(save);
   if(chosen.length==0)throw new VideoSearch.Failure("FORMAT");
   return chosen;
  }
 }
}

package kr.moonwave.music;

import java.util.*;
import org.schabi.newpipe.extractor.*;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.*;

final class PipeEngine {
 private static boolean ready;
 private static final java.util.concurrent.atomic.AtomicBoolean warming=new java.util.concurrent.atomic.AtomicBoolean();
 // Load the bundled engine once. Only explicit user actions may request clip information.
 static void warmUp(){
  if(!warming.compareAndSet(false,true))return;
  new Thread(()->{
   try{init();ServiceList.YouTube.getServiceId();}
   catch(RuntimeException|LinkageError e){warming.set(false);}
  },"video-init").start();
 }
 static synchronized void init(){
  if(!ready){NewPipe.init(new PipeHttp());ready=true;}
 }
 static List<VideoSearch.Item> search(String query)throws Exception{
  init();
  SearchExtractor search=ServiceList.YouTube.getSearchExtractor(query);
  search.fetchPage();
  List<VideoSearch.Item> items=new ArrayList<>();
  for(InfoItem item:search.getInitialPage().getItems()){
   if(!(item instanceof StreamInfoItem))continue;
   StreamInfoItem clip=(StreamInfoItem)item;
   if(clip.getStreamType()!=StreamType.VIDEO_STREAM)continue;
   String id=VideoLink.id(clip.getUrl());
   if(id==null)continue;
   long seconds=clip.getDuration();
   String label=clip.getUploaderName();
   if(label==null)label="";
   if(seconds>0)label+=String.format(Locale.ROOT,"   %d:%02d",seconds/60,seconds%60);
   items.add(new VideoSearch.Item(id,clip.getName(),label));
   if(items.size()>=15)break;
  }
  return items;
 }
 private static boolean supported(Stream s,MediaFormat format){
  return s.isUrl()&&s.getDeliveryMethod()==DeliveryMethod.PROGRESSIVE_HTTP&&s.getFormat()==format;
 }
 private static void videos(StreamInfo.Catalog out,List<VideoStream> items){
  for(VideoStream v:items){
   if(!supported(v,MediaFormat.MPEG_4))continue;
   String codec=v.getCodec();
   if(codec!=null&&!codec.isEmpty()&&!codec.startsWith("avc"))continue;
   int height=v.getHeight();
   if(height<=0&&v.getResolution()!=null){
    String n=v.getResolution().split("p",2)[0];
    if(n.matches("[0-9]{2,4}"))height=Integer.parseInt(n);
   }
   out.video(v.getContent(),height,!v.isVideoOnly());
  }
 }
 static StreamInfo.Catalog lookup(String id)throws Exception{
  init();
  PipeHttp.checkCancelled();
  StreamExtractor extractor=ServiceList.YouTube.getStreamExtractor(VideoLink.watch(id));
  extractor.fetchPage();
  PipeHttp.checkCancelled();
  if(extractor.getStreamType()!=StreamType.VIDEO_STREAM)throw new VideoSearch.Failure("FORMAT");
  StreamInfo.Catalog out=new StreamInfo.Catalog(extractor.getName());
  videos(out,extractor.getVideoStreams());
  videos(out,extractor.getVideoOnlyStreams());
  for(AudioStream a:extractor.getAudioStreams()){
   if(supported(a,MediaFormat.M4A))
    out.audio(a.getContent(),a.getAverageBitrate(),a.getAudioTrackType()==AudioTrackType.ORIGINAL);
  }
  return out;
 }
}

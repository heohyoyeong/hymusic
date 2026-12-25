package kr.moonwave.music;

import android.media.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

final class Tube {
 static final class Clip {
  final String id,title,author,localUri;
  Clip(String i,String t,String a){id=i;title=t;author=a;localUri=null;}
  Clip(Player.Song file){id="";title=file.title;author="저장 영상";localUri=file.uri;}
 }
 static AccessCheck.Result probe(String id)throws Exception{
  return AccessCheck.formats(PipeEngine.lookup(id));
 }
 static List<Clip> search(String query)throws Exception{
  String id=VideoLink.id(query);
  if(id==null&&query.contains("://"))throw new IllegalArgumentException();
  if(id!=null)return Collections.singletonList(new Clip(id,"YouTube · "+id,""));
  return Modes.convert(PipeEngine.search(query));
 }
 static Player.Song download(Player p,Clip clip,String folder,Trace log)throws Exception{
  log.mark(Trace.Step.TEMP);
  File dir=java.nio.file.Files.createTempDirectory(p.getCacheDir().toPath(),"video-").toFile();
  try{
   log.mark(Trace.Step.ENGINE_INIT);
   PipeEngine.init();
   log.mark(Trace.Step.RESOLVE);
   File video=new File(dir,"source.mp4"),audio=new File(dir,"source.m4a");
   String title;
   boolean separate;
   DownloadWatch watch=new DownloadWatch(dir,log,text->p.progress=text);
   p.fetch=watch;
   try(DownloadWatch active=watch){
    StreamInfo.Catalog info=PipeEngine.lookup(clip.id);
    StreamInfo[] tracks=info.require(true);
    log.value(Trace.Step.TRACK_COUNT,tracks.length);
    separate=tracks.length==2;
    title=info.title==null||info.title.isEmpty()?clip.title:info.title;
    log.mark(Trace.Step.FETCH);
    RangeReader.copy(tracks[0].url,tracks[0].headers,video);
    log.value(Trace.Step.VIDEO_BYTES,video.length());
    if(separate){
     RangeReader.copy(tracks[1].url,tracks[1].headers,audio);
     log.value(Trace.Step.AUDIO_BYTES,audio.length());
    }
   }catch(Exception error){
    if(watch.cancelled())throw new InterruptedException();
    throw error;
   }finally{p.fetch=null;}
   if(watch.cancelled())throw new InterruptedException();
   File mp4=video;
   if(separate){
    p.progress="영상과 소리 합치는 중…";
    mp4=new File(dir,"ready.mp4");
    log.mark(Trace.Step.MERGE);merge(video,audio,mp4);
   }
   log.mark(Trace.Step.VERIFY);check(mp4);
   p.progress="선택한 폴더에 저장 중…";
   log.mark(Trace.Step.SAVE);
   return Importer.write(p,folder,VideoLink.filename(title,clip.id),"video/mp4",mp4.length(),new FileInputStream(mp4));
  }finally{
   File[] parts=dir.listFiles();
   if(parts!=null)for(File part:parts)part.delete();
   dir.delete();
  }
 }
 static int track(MediaExtractor e,String prefix)throws IOException{
  for(int i=0;i<e.getTrackCount();i++){
   String mime=e.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
   if(mime!=null&&mime.startsWith(prefix))return i;
  }
  throw new IOException("missing "+prefix);
 }
 static void check(File file)throws IOException{
  MediaExtractor e=new MediaExtractor();
  try{
   e.setDataSource(file.getPath());
   track(e,"video/");track(e,"audio/");
  }finally{e.release();}
 }
 static void merge(File video,File audio,File output)throws IOException{
  MediaExtractor v=new MediaExtractor(),a=new MediaExtractor();
  MediaMuxer mux=null;
  try{
   v.setDataSource(video.getPath());a.setDataSource(audio.getPath());
   int vi=track(v,"video/"),ai=track(a,"audio/");
   v.selectTrack(vi);a.selectTrack(ai);
   mux=new MediaMuxer(output.getPath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
   int vo=mux.addTrack(v.getTrackFormat(vi)),ao=mux.addTrack(a.getTrackFormat(ai));
   mux.start();
   ByteBuffer buf=ByteBuffer.allocateDirect(8*1024*1024);
   MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
   int frames=0,samples=0;
   while(v.getSampleTime()>=0||a.getSampleTime()>=0){
    boolean useV=a.getSampleTime()<0||(v.getSampleTime()>=0&&v.getSampleTime()<=a.getSampleTime());
    MediaExtractor src=useV?v:a;
    buf.clear();
    int n=src.readSampleData(buf,0);
    if(n<0)throw new IOException("incomplete media");
    int flags=(src.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0;
    info.set(0,n,src.getSampleTime(),flags);
    mux.writeSampleData(useV?vo:ao,buf,info);
    if(useV)frames++;else samples++;
    src.advance();
   }
   if(frames==0||samples==0)throw new IOException("empty track");
   mux.stop();
  }finally{
   v.release();a.release();if(mux!=null)mux.release();
  }
 }
}

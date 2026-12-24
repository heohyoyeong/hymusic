package kr.moonwave.music;

import android.content.Context;
import android.media.*;
import com.yausername.youtubedl_android.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import org.json.JSONObject;

final class Tube {
 static final class Clip {
  final String id,title,author;
  Clip(String i,String t,String a){id=i;title=t;author=a;}
 }
 static YoutubeDLRequest request(Context ctx,String target)throws Exception{
  return request(ctx,target,false);
 }
 static YoutubeDLRequest request(Context ctx,String target,boolean playback)throws Exception{
  YoutubeDL.getInstance().init(ctx.getApplicationContext());
  boolean search=target.startsWith("ytsearch");
  YoutubeDLRequest req=new YoutubeDLRequest(target).addOption("--ignore-config")
   .addOption("--socket-timeout",playback?NativePolicy.SOCKET_SECONDS:(search?7:15))
   .addOption("--retries",search||playback?0:2)
   .addOption("--extractor-retries",search||playback?0:1).addOption("--no-playlist");
  if(!search){
   File cache=new File(ctx.getCacheDir(),"video-engine");
   if(cache.isDirectory()||cache.mkdirs())req.addOption("--cache-dir",cache.getAbsolutePath());
  }
  return req;
 }
 static List<Clip> search(Context ctx,String query)throws Exception{
  String id=VideoLink.id(query);
  if(id==null&&query.contains("://"))throw new IllegalArgumentException();
  if(id!=null)return Collections.singletonList(new Clip(id,"YouTube · "+id,""));
  YoutubeDLRequest r=request(ctx,"ytsearch15:"+query);
  r.addOption("--flat-playlist").addOption("--dump-json").addOption("--skip-download");
  String result=YoutubeDL.getInstance().execute(r,null,null).getOut();
  List<Clip> clips=new ArrayList<>();
  for(String line:result.split("\\r?\\n")){
   if(!line.trim().startsWith("{"))continue;
   JSONObject video=new JSONObject(line);
   String key=video.optString("id");
   if(!key.matches("[a-zA-Z0-9_-]{11}")||video.optBoolean("is_live"))continue;
   String author=video.optString("channel",video.optString("uploader",""));
   int duration=video.optInt("duration",0);
   if(duration>0)author+=String.format(Locale.ROOT,"   %d:%02d",duration/60,duration%60);
   clips.add(new Clip(key,video.optString("title",key),author));
  }
  return clips;
 }
 static Player.Song download(Player p,Clip clip,String folder,Trace log)throws Exception{
  log.mark(Trace.Step.TEMP);
  File dir=java.nio.file.Files.createTempDirectory(p.getCacheDir().toPath(),"video-").toFile();
  try{
   log.mark(Trace.Step.ENGINE_INIT);
   YoutubeDLRequest r=request(p,VideoLink.watch(clip.id));
   r.addOption("-f","bv[ext=mp4][vcodec^=avc][height<=720],ba[ext=m4a]")
    .addOption("--match-filter","!is_live & !is_upcoming")
    .addOption("--no-simulate").addOption("--print","before_dl:title")
    .addOption("--no-progress").addOption("--abort-on-unavailable-fragments")
    .addOption("-o",new File(dir,"source.%(ext)s").getAbsolutePath());
   log.mark(Trace.Step.FETCH);
   String out=YoutubeDL.getInstance().execute(r,"video",null).getOut().trim();
   String title=out.isEmpty()?clip.title:out.split("\\r?\\n")[0];
   File video=new File(dir,"source.mp4"),audio=new File(dir,"source.m4a");
   log.value(Trace.Step.VIDEO_BYTES,video.length());log.value(Trace.Step.AUDIO_BYTES,audio.length());
   if(!video.isFile()||!audio.isFile())throw new IOException("missing track");
   p.progress="영상과 소리 합치는 중…";
   File mp4=new File(dir,"ready.mp4");
   log.mark(Trace.Step.MERGE);merge(video,audio,mp4);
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

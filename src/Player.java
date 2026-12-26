package kr.moonwave.music;
import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.util.*;

public class Player extends Service {
 static class Song {
  String title,uri;
  Song(String t,String u){title=t;uri=u;}
 }
 ArrayList<Song> list=new ArrayList<>();
 final Order order=new Order();
 volatile String progress="";
 volatile DownloadWatch fetch;
 final VideoState videoState=new VideoState();
 android.net.Network network(){
  return getSystemService(android.net.ConnectivityManager.class).getActiveNetwork();
 }
 String downloadError(String id){
  return videoState.hasFailure(id)?videoState.downloadError(id,network(),SystemClock.elapsedRealtime()):null;
 }
 int revision;
 boolean scanning;
 android.view.SurfaceHolder screen;
 void display(android.view.SurfaceHolder holder){
  screen=holder;
  if(mp!=null)mp.setDisplay(holder);
 }
 void scan(String folder,Runnable done){
  if(folder.isEmpty()||scanning||!progress.isEmpty()){done.run();return;}
  scanning=true;
  Handler main=new Handler(Looper.getMainLooper());
  new Thread(()->{
   try{
    List<Song> found=Importer.scan(this,folder);
    main.post(()->{
     scanning=false;
     if(progress.isEmpty()&&folder.equals(getSharedPreferences("songs",0).getString("dest",""))){
      Set<String> known=new HashSet<>(getSharedPreferences("songs",0).getStringSet("hidden",Collections.emptySet()));
      for(Song s:list)known.add(s.uri);
      int old=list.size();
      for(Song s:found)if(known.add(s.uri))list.add(s);
      if(old!=list.size())save();
     }
     done.run();
    });
   }catch(Exception e){main.post(()->{
    scanning=false;
    android.widget.Toast.makeText(this,"폴더를 읽을 수 없습니다. 저장 위치를 다시 선택하세요.",1).show();
    done.run();
   });}
  },"folder-scan").start();
 }
 void hide(Song song){
  if(!song.uri.startsWith("content:"))return;
  SharedPreferences prefs=getSharedPreferences("songs",0);
  Set<String> hidden=new HashSet<>(prefs.getStringSet("hidden",Collections.emptySet()));
  hidden.add(song.uri);
  prefs.edit().putStringSet("hidden",hidden).apply();
 }
 Thread ownedCopy;
 void importOwnedVideo(Tube.Clip clip,Uri source,String folder,java.util.function.Consumer<Song> done){
  if(!progress.isEmpty())return;
  for(Song song:list)if(NativePolicy.localMatch(song.title,song.uri,clip.id)){
   android.widget.Toast.makeText(this,"이미 저장된 영상입니다",0).show();done.accept(song);return;
  }
  startService(new Intent(this,Player.class));
  Trace log=new Trace(Trace.Job.IMPORT);
  progress="내 MP4 확인 및 복사 중…";showTransfer();
  Handler main=new Handler(Looper.getMainLooper());
  ownedCopy=new Thread(()->{
   try{
    Song saved=OwnedVideo.copy(this,source,folder,clip);
    main.post(()->{
     ownedCopy=null;list.add(saved);save();log.mark(Trace.Step.DONE);
     transferComplete("MP4를 저장하고 영상에 연결했습니다");done.accept(saved);
    });
   }catch(Exception error){
    boolean cancelled=Thread.currentThread().isInterrupted()||error instanceof java.io.InterruptedIOException;
    if(cancelled)log.mark(Trace.Step.CANCEL);else log.failAt(Trace.Step.SAVE,error);
    main.post(()->{
     ownedCopy=null;
     transferComplete(cancelled?"파일 복사를 취소했습니다":"저장 실패 · MP4 형식, 폴더 권한과 여유 공간을 확인하세요");
    });
   }
  },"owned-video");
  ownedCopy.start();
 }
 void downloadVideo(Tube.Clip clip,String folder){
  if(!progress.isEmpty())return;
  Trace log=new Trace(Trace.Job.DOWNLOAD);
  for(Song song:list)if(song.title!=null&&song.title.endsWith("["+clip.id+"].mp4")){
   log.mark(Trace.Step.DUPLICATE);
   android.widget.Toast.makeText(this,"이미 기본 목록에 있는 영상입니다",0).show();return;
  }
  startService(new Intent(this,Player.class));
  videoState.downloadStarted();
  android.net.Network startedOn=network();
  progress="다운로드 준비 중…";
  showTransfer();
  Handler main=new Handler(Looper.getMainLooper());
  new Thread(()->{
   try{
    Song video=Tube.download(this,clip,folder,log);
    main.post(()->{
     list.add(video);save();log.mark(Trace.Step.DONE);transferComplete("MP4 저장 완료 · 기본 목록에 추가했습니다");
    });
   }catch(Exception error){
    if(error instanceof InterruptedException){
     log.mark(Trace.Step.CANCEL);
     main.post(()->transferComplete("다운로드를 취소했습니다"));return;
    }
    String step=progress;
    String detail=log.failure(error);
    String code=Trace.reason(error);
    String access=NativePolicy.explanation(code);
    if(access!=null){main.post(()->{
     if(startedOn!=null&&startedOn.equals(network()))
      videoState.downloadFailed(clip.id,startedOn,SystemClock.elapsedRealtime(),code);
     transferComplete("MP4 저장 실패 · "+access);
    });return;}
    main.post(()->transferComplete(step.startsWith("선택")?"저장 실패 · "+detail:
     step.startsWith("영상과")?"영상 병합 실패 · "+detail:"다운로드 실패 · "+detail+" · 진단 로그 확인"));
   }
  },"video-download").start();
 }
 void showTransfer(){
  Notification note=new Notification.Builder(this,"music").setSmallIcon(android.R.drawable.stat_sys_download)
    .setContentTitle("HyMusic · MP4 저장").setContentText(progress).setOngoing(true)
    .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE)).build();
  if(mp==null){
   if(Build.VERSION.SDK_INT>=29)startForeground(2,note,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
   else startForeground(2,note);
  }else update();
 }
 void transferComplete(String message){
  progress="";
  android.widget.Toast.makeText(this,message,1).show();
  if(mp==null){status=message;stopForeground(true);stopSelf();}
  else update();
 }
 void importFiles(ArrayList<Uri> files,String folder){
  if(!progress.isEmpty()||files.isEmpty())return;
  startService(new Intent(this,Player.class));
  Trace log=new Trace(Trace.Job.IMPORT);
  progress="복사 준비 중";
  Handler main=new Handler(Looper.getMainLooper());
  new Thread(()->{
   int copied=0,number=0;
   for(Uri uri:files){
    progress="복사 중  "+(++number)+" / "+files.size();
    try{
     boolean web="https".equals(uri.getScheme());
     if(web)progress="파일 다운로드 중…";
     Song song=web?Importer.download(this,uri,folder):Importer.copy(this,uri,folder);
     copied++;
     main.post(()->{for(Song old:list)if(old.uri.equals(song.uri))return;list.add(song);save();});
    }catch(Exception e){log.failAt(Trace.Step.SAVE,e);}
   }
   int success=copied;log.value(Trace.Step.DONE,success);
   main.post(()->{
    progress="";
    String result=success+"곡 복사 완료";
    if(success<files.size())result+=" · "+(files.size()-success)+"곡 실패 (직접 파일 주소·폴더 권한·용량 확인)";
    android.widget.Toast.makeText(this,result,android.widget.Toast.LENGTH_LONG).show();
    if(mp==null){status=result;stopSelf();}
   });
  },"music-import").start();
 }
 int index=-1;
 MediaPlayer mp;
 boolean ready,playing,resume;
 String status="음악을 추가해 주세요";
 MediaSession session;
 AudioManager audio;
 AudioFocusRequest focus;
 class Local extends Binder {Player get(){return Player.this;}}
 public IBinder onBind(Intent i){return new Local();}
 public void onCreate(){
  try{
   JSONArray a=new JSONArray(getSharedPreferences("songs",0).getString("list","[]"));
   for(int i=0;i<a.length();i++){
    JSONArray row=a.getJSONArray(i);
    list.add(new Song(row.getString(0),row.getString(1)));
   }
  }catch(JSONException ignored){}
  if(!list.isEmpty())status="재생할 곡을 선택하세요";
  order.shuffle=getSharedPreferences("songs",0).getBoolean("shuffle",false);
  order.reset(list.size(),index);
  audio=getSystemService(AudioManager.class);
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(v->{
   if(v==AudioManager.AUDIOFOCUS_GAIN){if(resume)play();}
   else {boolean again=playing && v==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;pause();resume=again;}
  }).build();
  getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("music","음악 재생",NotificationManager.IMPORTANCE_LOW));
  session=new MediaSession(this,"Moonwave");
  session.setCallback(new MediaSession.Callback(){
   public void onPlay(){play();}
   public void onPause(){pause();}
   public void onSkipToNext(){step(1);}
   public void onSkipToPrevious(){step(-1);}
   public void onStop(){finishSong("재생 종료");}
  });
  registerReceiver(noisy,new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),RECEIVER_NOT_EXPORTED);
 }
 BroadcastReceiver noisy=new BroadcastReceiver(){public void onReceive(Context c,Intent i){pause();}};
 void save(){
  revision++;
  order.reset(list.size(),index);
  JSONArray a=new JSONArray();
  for(Song s:list)a.put(new JSONArray().put(s.title).put(s.uri));
  getSharedPreferences("songs",0).edit().putString("list",a.toString()).apply();
 }
 void shuffle(){
  order.shuffle=!order.shuffle;
  order.reset(list.size(),index);
  getSharedPreferences("songs",0).edit().putBoolean("shuffle",order.shuffle).apply();
 }
 void step(int n){load(order.move(index,n,true));}
 void select(int i){
  if(i<0||i>=list.size())return;
  order.reset(list.size(),i);
  load(i);
 }
 void load(int i){
  if(i<0||i>=list.size())return;
  release();index=i;status="불러오는 중…";
  startService(new Intent(this,Player.class));
  mp=new MediaPlayer();
  if(screen!=null)mp.setDisplay(screen);
  mp.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
  update();
  mp.setOnErrorListener((p,w,e)->{if(mp==p)fail();return true;});
  mp.setOnPreparedListener(p->{if(mp==p){ready=true;play();}});
  mp.setOnCompletionListener(p->{if(mp==p){int next=order.move(index,1,false);if(next>=0)load(next);else{finishSong("재생 완료");index=-1;order.reset(list.size(),-1);}}});
  try{
   mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
   mp.setDataSource(this,Uri.parse(list.get(i).uri));mp.prepareAsync();
  }catch(Exception e){fail();}
 }
 void fail(){finishSong("재생 실패 · 파일이나 주소를 확인하세요");}
 void play(){
  if(mp==null){if(index<0)step(1);else select(index);return;}
  if(!ready||playing)return;
  resume=false;
  if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){finishSong("다른 앱의 재생을 확인하세요");return;}
  try{mp.start();playing=true;status="재생 중";update();}catch(IllegalStateException e){fail();}
 }
 void pause(){
  resume=false;
  if(mp!=null&&!ready){finishSong("불러오기 취소");return;}
  if(playing){mp.pause();playing=false;status="일시정지";update();}
 }
 void release(){
  if(mp!=null){mp.release();mp=null;}
  audio.abandonAudioFocusRequest(focus);
  ready=playing=resume=false;
 }
 void finishSong(String s){
  release();status=s;session.setActive(false);if(progress.isEmpty()){stopForeground(true);stopSelf();}else showTransfer();
 }
 PendingIntent action(String s){return PendingIntent.getService(this,0,new Intent(this,Player.class).setAction(s),PendingIntent.FLAG_IMMUTABLE);}
 public int onStartCommand(Intent i,int flags,int id){
  String a=i==null?null:i.getAction();
  if("toggle".equals(a)){if(playing||!ready)pause();else play();}
  if("next".equals(a))step(1);
  if("prev".equals(a))step(-1);
  if("stop".equals(a))finishSong("재생 종료");
  return START_NOT_STICKY;
 }
 void update(){
  String t=list.get(index).title;
  session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,t).build());
  session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_STOP)
   .setState(!ready?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,ready?mp.getCurrentPosition():0,playing?1:0).build());
  session.setActive(true);
  Notification playbackNote=new Notification.Builder(this,"music").setSmallIcon(android.R.drawable.ic_media_play)
   .setContentTitle(t).setContentText(status).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE))
   .addAction(android.R.drawable.ic_media_previous,"이전",action("prev"))
   .addAction(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,playing?"정지":"재생",action("toggle"))
   .addAction(android.R.drawable.ic_media_next,"다음",action("next"))
   .addAction(android.R.drawable.ic_menu_close_clear_cancel,"종료",action("stop"))
   .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();
  if(Build.VERSION.SDK_INT>=29)startForeground(1,playbackNote,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK|(progress.isEmpty()?0:android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC));
  else startForeground(1,playbackNote);
 }
 public void onDestroy(){release();unregisterReceiver(noisy);session.release();super.onDestroy();}
}

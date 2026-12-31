package kr.moonwave.music;
import android.app.*;
import android.content.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.util.*;
import androidx.preference.PreferenceManager;
import org.schabi.newpipe.R;

public class Player extends Service {
 private static final int PLAYBACK_NOTIFICATION=7021;
 private static final int IMPORT_NOTIFICATION=7022;
 static class Song {
  String title,uri;
  Song(String t,String u){title=t;uri=u;}
 }
 ArrayList<Song> list=new ArrayList<>();
 final Order order=new Order();
 // Store values rather than translated text so an active transfer can switch language.
 private volatile int copyNumber;
 private int copyTotal,copied,failed;
 boolean isCopying(){return copyNumber!=0;}
 String progressText(Context ctx){
  int number=copyNumber;
  return number>0?ctx.getString(R.string.hy_local_copying,number,copyTotal)
   :ctx.getString(R.string.hy_local_preparing);
 }
 String statusText(Context ctx){
  if(status==R.string.hy_local_copied)return ctx.getString(status,copied);
  if(status==R.string.hy_local_copy_failed)return ctx.getString(status,copied,failed);
  return ctx.getString(status);
 }
 private final SharedPreferences.OnSharedPreferenceChangeListener languageListener=(prefs,key)->{
  if(getString(R.string.app_language_key).equals(key)){
   registerChannel();
   if(isCopying())showTransfer();
   else if(this.mp!=null&&this.index>=0&&this.index<list.size())update();
  }
 };
 private void registerChannel(){
  String label=HyLanguage.localized(this).getString(R.string.hy_local_channel);
  getSystemService(NotificationManager.class).createNotificationChannel(
   new NotificationChannel("music",label,NotificationManager.IMPORTANCE_LOW));
 }
 int revision;
 boolean scanning;
 android.view.SurfaceHolder screen;
 void display(android.view.SurfaceHolder holder){
  screen=holder;
  if(mp!=null)mp.setDisplay(holder);
 }
 void scan(String folder,Runnable done){
  if(folder.isEmpty()||scanning||isCopying()){done.run();return;}
  scanning=true;
  Handler main=new Handler(Looper.getMainLooper());
  new Thread(()->{
   try{
    List<Song> found=Importer.scan(this,folder);
    main.post(()->{
     scanning=false;
     if(!isCopying()&&folder.equals(getSharedPreferences("songs",0).getString("dest",""))){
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
    android.widget.Toast.makeText(this,HyLanguage.localized(this).getString(R.string.hy_local_folder_unreadable),1).show();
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
 void showTransfer(){
  Context localized=HyLanguage.localized(this);
  Notification note=new Notification.Builder(this,"music").setSmallIcon(android.R.drawable.stat_sys_download)
    .setContentTitle(localized.getString(R.string.hy_local_import_title)).setContentText(progressText(localized)).setOngoing(true)
    .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),PendingIntent.FLAG_IMMUTABLE)).build();
  if(mp==null){
    if(Build.VERSION.SDK_INT>=29)startForeground(IMPORT_NOTIFICATION,note,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
    else startForeground(IMPORT_NOTIFICATION,note);
  }else update();
 }
 void transferComplete(int success,int total){
  copyNumber=0;
  copied=success;
  failed=total-success;
  Context localized=HyLanguage.localized(this);
  int result=failed==0?R.string.hy_local_copied:R.string.hy_local_copy_failed;
  android.widget.Toast.makeText(this,localized.getString(result,copied,failed),1).show();
  if(mp==null){status=result;stopForeground(true);stopSelf();}
  else update();
 }
 void importFiles(ArrayList<Uri> files,String folder){
  if(isCopying()||files.isEmpty())return;
  startService(new Intent(this,Player.class));
  copyTotal=files.size();
  copyNumber=-1;
  showTransfer();
  Handler main=new Handler(Looper.getMainLooper());
  new Thread(()->{
   int copied=0,number=0;
   for(Uri uri:files){
    copyNumber=++number;
    try{
     Song song=Importer.copy(this,uri,folder);
     copied++;
     main.post(()->{for(Song old:list)if(old.uri.equals(song.uri))return;list.add(song);save();});
    }catch(Exception failed){/* Report the number of failed files after processing the batch. */}
   }
   int success=copied;
   main.post(()->transferComplete(success,files.size()));
  },"music-import").start();
 }
 int index=-1;
 MediaPlayer mp;
 boolean ready,playing,resume;
 private int status=R.string.hy_local_add_music;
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
  if(!list.isEmpty())status=R.string.hy_local_choose_track;
  order.shuffle=getSharedPreferences("songs",0).getBoolean("shuffle",false);
  order.reset(list.size(),index);
  audio=getSystemService(AudioManager.class);
  focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(v->{
   if(v==AudioManager.AUDIOFOCUS_GAIN){if(resume)play();}
   else {boolean again=playing && v==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT;pause();resume=again;}
  }).build();
  registerChannel();
  PreferenceManager.getDefaultSharedPreferences(this).registerOnSharedPreferenceChangeListener(languageListener);
  session=new MediaSession(this,"Moonwave");
  session.setCallback(new MediaSession.Callback(){
   public void onPlay(){play();}
   public void onPause(){pause();}
   public void onSkipToNext(){step(1);}
   public void onSkipToPrevious(){step(-1);}
   public void onStop(){finishSong(R.string.hy_local_stopped);}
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
  release();index=i;status=R.string.hy_local_loading;
  startService(new Intent(this,Player.class));
  mp=new MediaPlayer();
  if(screen!=null)mp.setDisplay(screen);
  mp.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK);
  update();
  mp.setOnErrorListener((p,w,e)->{if(mp==p)fail();return true;});
  mp.setOnPreparedListener(p->{if(mp==p){ready=true;play();}});
  mp.setOnCompletionListener(p->{if(mp==p){int next=order.move(index,1,false);if(next>=0)load(next);else{finishSong(R.string.hy_local_finished);index=-1;order.reset(list.size(),-1);}}});
  try{
   mp.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
   mp.setDataSource(this,Uri.parse(list.get(i).uri));mp.prepareAsync();
  }catch(Exception e){fail();}
 }
 void fail(){finishSong(R.string.hy_local_playback_failed);}
 void play(){
  if(mp==null){if(index<0)step(1);else select(index);return;}
  if(!ready||playing)return;
  resume=false;
  if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){finishSong(R.string.hy_local_audio_busy);return;}
  try{mp.start();playing=true;status=R.string.hy_local_playing;update();}catch(IllegalStateException e){fail();}
 }
 void pause(){
  resume=false;
  if(mp!=null&&!ready){finishSong(R.string.hy_local_load_canceled);return;}
  if(playing){mp.pause();playing=false;status=R.string.hy_local_paused;update();}
 }
 void release(){
  if(mp!=null){mp.release();mp=null;}
  audio.abandonAudioFocusRequest(focus);
  ready=playing=resume=false;
 }
 void finishSong(int s){
  release();status=s;session.setActive(false);if(!isCopying()){stopForeground(true);stopSelf();}else showTransfer();
 }
 PendingIntent action(String s){return PendingIntent.getService(this,0,new Intent(this,Player.class).setAction(s),PendingIntent.FLAG_IMMUTABLE);}
 public int onStartCommand(Intent i,int flags,int id){
  String a=i==null?null:i.getAction();
  if("toggle".equals(a)){if(playing||!ready)pause();else play();}
  if("next".equals(a))step(1);
  if("prev".equals(a))step(-1);
  if("stop".equals(a))finishSong(R.string.hy_local_stopped);
  return START_NOT_STICKY;
 }
 void update(){
  Context localized=HyLanguage.localized(this);
  String t=list.get(index).title;
  session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,t).build());
  session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_STOP)
   .setState(!ready?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED,ready?mp.getCurrentPosition():0,playing?1:0).build());
  session.setActive(true);
  Notification playbackNote=new Notification.Builder(this,"music").setSmallIcon(android.R.drawable.ic_media_play)
   .setContentTitle(t).setContentText(statusText(localized)).setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),PendingIntent.FLAG_IMMUTABLE))
   .addAction(android.R.drawable.ic_media_previous,localized.getString(R.string.hy_local_previous_action),action("prev"))
   .addAction(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,localized.getString(playing?R.string.hy_local_pause:R.string.hy_local_play),action("toggle"))
   .addAction(android.R.drawable.ic_media_next,localized.getString(R.string.hy_local_next_action),action("next"))
   .addAction(android.R.drawable.ic_menu_close_clear_cancel,localized.getString(R.string.hy_local_stop_action),action("stop"))
   .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2)).build();
  if(Build.VERSION.SDK_INT>=29)startForeground(PLAYBACK_NOTIFICATION,playbackNote,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK|(!isCopying()?0:android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC));
  else startForeground(PLAYBACK_NOTIFICATION,playbackNote);
 }
 public void onDestroy(){
  PreferenceManager.getDefaultSharedPreferences(this).unregisterOnSharedPreferenceChangeListener(languageListener);
  release();unregisterReceiver(noisy);session.release();super.onDestroy();}
}

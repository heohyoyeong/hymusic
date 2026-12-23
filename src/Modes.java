package kr.moonwave.music;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.net.Uri;
import androidx.media3.common.*;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.*;
import androidx.media3.datasource.*;
import androidx.media3.ui.PlayerView;
import com.yausername.youtubedl_android.*;
import java.util.*;
import java.util.concurrent.*;

final class Modes {
 final Main a;
 final ScrollView music;
 final LinearLayout video,tabs,tools;
 final TextView left,right,download,status;
 EditText input;
 final ListView list;
 final PlayerView screen;
 final ExecutorService images=Executors.newFixedThreadPool(3);
 final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<>(30);
 ExoPlayer player;
 Tube.Clip clip;
 boolean showing,full,started;
 volatile int searchId; int playId;
 String term="";
 Modes(Main a,ScrollView music){
  this.a=a;this.music=music;
  LinearLayout frame=new LinearLayout(a);
  frame.setOrientation(1);frame.setBackgroundColor(a.bg);a.setContentView(frame);
  tabs=a.line(frame,false);tabs.setPadding(a.d(12),a.d(6),a.d(12),a.d(6));
  left=a.label(tabs,"음악",16,a.mint,44,true);
  right=a.label(tabs,"영상",16,a.mint,44,true);
  left.setOnClickListener(v->select(false));
  right.setOnClickListener(v->{if(showing){close();input.setText("");search("");}else select(true);});
  frame.addView(music,new LinearLayout.LayoutParams(-1,0,1));
  video=new LinearLayout(a);video.setOrientation(1);
  frame.addView(video,new LinearLayout.LayoutParams(-1,0,1));
  tools=a.line(video,false);tools.setPadding(a.d(12),0,a.d(12),0);
  input=new EditText(a);input.setHint("YouTube 검색");input.setSingleLine();
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  tools.addView(input,new LinearLayout.LayoutParams(0,a.d(50),1));
  TextView go=a.label(tools,"  검색  ",16,a.mint,48,false);
  go.setOnClickListener(v->{close();search(input.getText().toString().trim());});
  input.setOnEditorActionListener((t,i,e)->go.performClick());
  screen=new PlayerView(a);screen.setVisibility(View.GONE);video.addView(screen,-1,a.d(210));
  screen.setFullscreenButtonClickListener(b->expand(b));
  LinearLayout info=a.line(video,false);
  status=a.label(info,"",13,a.mint,44,true);status.setSingleLine(false);status.setMaxLines(2);status.setPadding(a.d(12),0,a.d(8),0);
  list=new ListView(a);list.setDividerHeight(0);
  video.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bottom=a.line(video,false);bottom.setPadding(a.d(12),a.d(4),a.d(12),a.d(8));
  download=a.label(bottom,"",15,a.bg,46,true);
  download.setGravity(Gravity.CENTER);download.setBackground(a.shape(a.mint,16));
  download.setOnClickListener(v->{if(clip!=null&&a.p!=null&&a.p.progress.isEmpty()){a.p.downloadVideo(clip,a.folder());update();}});
  select(false);
 }
 void expand(boolean b){
  full=b;
  for(View v:new View[]{tabs,tools,list})v.setVisibility(b?View.GONE:View.VISIBLE);
  screen.setLayoutParams(new LinearLayout.LayoutParams(-1,b?0:a.d(210),b?1:0));
 }
 void style(TextView t,boolean active){
  t.setGravity(Gravity.CENTER);t.setTextColor(active?a.bg:a.mint);
  t.setBackground(a.shape(active?a.mint:a.bg,16));t.setSelected(active);
 }
 void select(boolean open){
  showing=open;style(left,!open);style(right,open);
  music.setVisibility(open?View.GONE:View.VISIBLE);video.setVisibility(open?View.VISIBLE:View.GONE);
  if(open){
   a.launchPending=false;if(a.p!=null)a.p.pause();
   if(!started)search("");update();
  }else pause();
 }
 void message(String text,Runnable action){
  status.setText(text);status.setOnClickListener(action==null?null:v->action.run());
 }
 void retryMessage(String query,String code,boolean cached){
  String tip;
  if(code.contains("DNS"))tip="서버 주소 확인 실패";
  else if(code.contains("TLS"))tip="보안 연결 실패";
  else if(code.contains("429"))tip="요청 한도 초과";
  else if(code.contains("403"))tip="접근 거부";
  else if(code.contains("TIME"))tip="응답 시간 초과";
  else if(code.contains("NET"))tip="연결 끊김";
  else if(code.contains("DATA"))tip="응답 형식 오류";
  else if(code.contains("CHECK"))tip="추가 확인 필요";
  else if(code.contains("REDIR"))tip="페이지 이동 요청";
  else tip="검색 실패";
  message(tip+" ["+code+"]"+(cached?" · 이전 홈":"")+" · 재시도",()->search(query));
 }
 Thread feed;
 final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
 Runnable countdown;
 void cancelFeed(){
  searchId++;
  if(countdown!=null)ui.removeCallbacks(countdown);
  countdown=null;
  if(feed!=null)feed.interrupt();
  feed=null;
 }
 void search(String query){
  cancelFeed();
  term=query;started=true;int key=searchId;
  a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
  String direct=VideoLink.id(query);
  if(query.length()>500||(query.contains("://")&&direct==null)){
   message("검색어나 YouTube 영상 주소를 확인하세요",null);return;
  }
  list.setAdapter(null);
  if(direct!=null){
   rows(Collections.singletonList(new Tube.Clip(direct,"YouTube · "+direct,"")));
   message("영상을 선택하세요",null);return;
  }
  List<Tube.Clip> saved=query.isEmpty()?convert(VideoSearch.decode(a.prefs().getString("lastVideoHome","[]"))):Collections.emptyList();
  boolean cached=!saved.isEmpty();
  if(cached)rows(saved);
  String keywords=query.isEmpty()?"인기 음악 뮤직비디오":query;
  long start=android.os.SystemClock.elapsedRealtime();
  countdown=new Runnable(){
   public void run(){
    if(key!=searchId)return;
    long elapsed=android.os.SystemClock.elapsedRealtime()-start;
    if(elapsed>=VideoSearch.LIMIT_MS){
     cancelFeed();
     retryMessage(query,"TIME",cached);return;
    }
    String phase=elapsed<VideoSearch.SECOND_MS?"검색 중":"검색 응답 대기 중";
    message((cached?"이전 홈 · ":"")+phase+" "+((VideoSearch.LIMIT_MS-elapsed+999)/1000)+"초 · 취소",()->{
     cancelFeed();message("검색 취소됨 · 다시 검색",()->search(query));
    });
    ui.postDelayed(this,Math.min(1000,VideoSearch.LIMIT_MS-elapsed));
   }
  };
  countdown.run();
  android.content.Context ctx=a.getApplicationContext();
  feed=new Thread(()->{
   try{
    List<VideoSearch.Item> items=VideoSearch.lookup(()->VideoSearch.page(keywords),()->{
     List<VideoSearch.Item> hits=new ArrayList<>();
     for(Tube.Clip c:Tube.search(ctx,keywords))hits.add(new VideoSearch.Item(c.id,c.title,c.author));
     return hits;
    });
    List<Tube.Clip> found=convert(items);
    String home=query.isEmpty()&&!found.isEmpty()?VideoSearch.encode(items):null;
    ui.post(()->{
     if(key!=searchId)return;
     cancelFeed();
     if(home!=null)a.prefs().edit().putString("lastVideoHome",home).apply();
     rows(found);
     message(found.isEmpty()?"검색 결과 없음":query.isEmpty()?"음악 홈  ·  뮤직비디오":"검색 결과  "+found.size(),null);
    });
   }catch(Exception e){
    String error=VideoSearch.reason(e);
    ui.post(()->{
     if(key!=searchId)return;
     cancelFeed();retryMessage(query,error,cached);
    });
   }
  },"feed");
  feed.start();
 }
 static List<Tube.Clip> convert(List<VideoSearch.Item> items){
  List<Tube.Clip> found=new ArrayList<>();
  for(VideoSearch.Item hit:items)found.add(new Tube.Clip(hit.id,hit.title,hit.author));
  return found;
 }
 void rows(List<Tube.Clip> found){

     list.setAdapter(new BaseAdapter(){
      public int getCount(){return found.size();}
      public Object getItem(int i){return found.get(i);}
      public long getItemId(int i){return i;}
      public View getView(int i,View old,ViewGroup group){
       Tube.Clip c=found.get(i);
       LinearLayout row=new LinearLayout(a);row.setGravity(Gravity.CENTER_VERTICAL);
       row.setPadding(a.d(12),a.d(8),a.d(12),a.d(8));
       ImageView thumb=new ImageView(a);thumb.setBackgroundColor(a.card);
       thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);row.addView(thumb,a.d(132),a.d(76));
       thumbnail(c.id,thumb);
       LinearLayout lines=a.line(row,true);lines.setPadding(a.d(10),0,0,0);
       TextView name=a.label(lines,c.title,14,Color.WHITE,56,false);
       name.setSingleLine(false);name.setMaxLines(3);
       a.label(lines,c.author,12,a.gray,22,false);
       return row;
      }
     });
     list.setOnItemClickListener((parent,row,i,id)->play(found.get(i)));
 }
 void thumbnail(String id,ImageView view){
  Bitmap hit=cache.get(id);if(hit!=null){view.setImageBitmap(hit);return;}
  if(images.isShutdown())return;
  images.execute(()->{
   try{
    java.net.URLConnection c=new java.net.URL("https://i.ytimg.com/vi/"+id+"/mqdefault.jpg").openConnection();
    c.setConnectTimeout(5000);c.setReadTimeout(6000);
    try(java.io.InputStream in=c.getInputStream()){
     Bitmap bitmap=BitmapFactory.decodeStream(in);
     if(bitmap!=null){cache.put(id,bitmap);a.runOnUiThread(()->view.setImageBitmap(bitmap));}
    }
   }catch(Exception ignored){}
  });
 }
 void play(Tube.Clip c){
  release();clip=c;int key=playId;cancelFeed();
  if(a.p!=null)a.p.pause();
  screen.setVisibility(View.VISIBLE);message("영상 연결 중…",null);update();
  new Thread(()->{
   try{
    YoutubeDLRequest r=Tube.request(a.getApplicationContext(),VideoLink.watch(c.id));
    r.addOption("-f","bv[protocol=https][ext=mp4][vcodec^=avc][height<=720]+ba[protocol=https][ext=m4a]/b[protocol=https][ext=mp4]").addOption("-g");
    String[] urls=YoutubeDL.getInstance().execute(r,null,null).getOut().trim().split("\\r?\\n");
    if(urls.length>2)throw new IllegalArgumentException();
    for(String u:urls)if(!u.startsWith("https://"))throw new IllegalArgumentException();
    a.runOnUiThread(()->{
     if(key!=playId)return;
     player=new ExoPlayer.Builder(a).build();
     player.setAudioAttributes(AudioAttributes.DEFAULT,true);
     screen.setPlayer(player);
     player.addListener(new androidx.media3.common.Player.Listener(){
      public void onPlayerError(PlaybackException e){failed(key,c);}
      public void onPlaybackStateChanged(int state){
       if(key==playId&&state==androidx.media3.common.Player.STATE_READY)message(c.title,null);
      }
     });
     ProgressiveMediaSource.Factory f=new ProgressiveMediaSource.Factory(new DefaultHttpDataSource.Factory().setConnectTimeoutMs(12000).setReadTimeoutMs(20000));
     MediaSource source=f.createMediaSource(MediaItem.fromUri(urls[0]));
     if(urls.length==2)source=new MergingMediaSource(source,f.createMediaSource(MediaItem.fromUri(urls[1])));
     player.setMediaSource(source);player.prepare();
     if(showing&&a.isResumedForPlayback)player.play();
    });
   }catch(Exception e){a.runOnUiThread(()->failed(key,c));}
  },"playback").start();
 }
 void failed(int key,Tube.Clip c){
  if(key==playId)message("영상 연결 실패  ·  눌러서 다시 시도",()->play(c));
 }
 void update(){
  if(!showing)return;
  String busy=a.p==null?"연결 중…":a.p.progress;
  download.setEnabled(clip!=null&&busy.isEmpty());download.setAlpha(download.isEnabled()?1f:.6f);
  download.setText(!busy.isEmpty()?busy:clip==null?"영상을 선택하세요":"현재 영상 다운로드  ·  MP4");
 }
 void release(){playId++;screen.setPlayer(null);if(player!=null){player.release();player=null;}}
 void close(){release();clip=null;expand(false);screen.setVisibility(View.GONE);message(term.isEmpty()?"음악 홈":"검색 결과",null);update();}
 boolean back(){
  if(!showing)return false;
  if(full)expand(false);else if(clip!=null)close();else if(!term.isEmpty()){input.setText("");search("");}else select(false);
  return true;
 }
 void pause(){if(player!=null)player.pause();}
 void destroy(){cancelFeed();release();images.shutdownNow();}
}

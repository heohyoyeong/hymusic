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
import java.util.*;
import java.util.concurrent.*;

final class Modes {
 final Main a;
 final ScrollView music;
 final LinearLayout video,tabs,tools;
 final TextView left,right,download,status,library;
 boolean savedOnly,autoSwitch;
 final TextView switching;
 int savedRevision=-1;
 String savedQuery="";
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
  right.setOnClickListener(v->{if(showing){term="";browse(false);}else select(true);});
  frame.addView(music,new LinearLayout.LayoutParams(-1,0,1));
  video=new LinearLayout(a);video.setOrientation(1);
  frame.addView(video,new LinearLayout.LayoutParams(-1,0,1));
  tools=a.line(video,false);tools.setPadding(a.d(12),0,a.d(12),0);
  input=new EditText(a);input.setHint("YouTube 검색");input.setSingleLine();
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  tools.addView(input,new LinearLayout.LayoutParams(0,a.d(50),1));
  TextView go=a.label(tools,"  검색  ",16,a.mint,48,false);
  library=a.label(tools,"  저장 영상  ",14,a.mint,48,false);
  library.setOnClickListener(v->browse(!savedOnly));
  go.setOnClickListener(v->{
   close();
   String q=input.getText().toString().trim();
   if(savedOnly){
    savedQuery=q;
    a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
    savedRows();
   }else search(q);
  });
  input.setOnEditorActionListener((t,i,e)->go.performClick());
  screen=new PlayerView(a);screen.setVisibility(View.GONE);video.addView(screen,-1,a.d(210));
  screen.setFullscreenButtonClickListener(b->expand(b));
  LinearLayout info=a.line(video,false);
  status=a.label(info,"",13,a.mint,44,true);status.setSingleLine(false);status.setMaxLines(2);status.setPadding(a.d(12),0,a.d(8),0);
  alternate=a.label(info,"YouTube 재생",14,a.mint,46,false);
  alternate.setPadding(a.d(8),0,a.d(12),0);
  alternate.setVisibility(View.GONE);
  alternate.setOnClickListener(v->{if(clip!=null){if(embedded==null)useEmbed(clip);else play(clip,true,false);}});
  list=new ListView(a);list.setDividerHeight(0);
  video.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bottom=a.line(video,false);bottom.setPadding(a.d(12),a.d(4),a.d(12),a.d(8));
  TextView logs=a.label(bottom,"진단 로그",14,a.mint,48,false);
  logs.setPadding(a.d(6),0,a.d(14),0);logs.setOnClickListener(v->TraceDialog.show(a));
  switching=a.label(bottom,"",13,a.mint,48,false);
  switching.setPadding(0,0,a.d(12),0);
  switching.setOnClickListener(v->new android.app.AlertDialog.Builder(a)
    .setTitle("온라인 영상 재생")
    .setMessage("자동 전환을 켜면 기본 재생을 먼저 시도합니다. 15초 안에 주소를 받지 못하거나 재생 시작에 실패하면 앱 안에서 YouTube 재생을 시도합니다. 다음 영상 선택부터 적용됩니다.")
    .setPositiveButton("자동 전환 켜기",(d,w)->switchMode(true))
    .setNegativeButton("기본 재생 유지",(d,w)->switchMode(false)).show());
  download=a.label(bottom,"",14,a.bg,46,true);
  download.setGravity(Gravity.CENTER);download.setBackground(a.shape(a.mint,16));
  download.setSingleLine(false);download.setMaxLines(2);
  download.setOnClickListener(v->requestDownload());
  switchLabel();select(false);
 }
 boolean automatic(){return a.prefs().getBoolean("automaticVideoFallback",false);}
 void switchLabel(){
  switching.setText(automatic()?"자동 전환 켬":"자동 전환 끔");
 }
 void switchMode(boolean enabled){
  a.prefs().edit().putBoolean("automaticVideoFallback",enabled).apply();
  switchLabel();
 }
 void requestDownload(){
  Player service=a.p;
  if(service==null)return;
  DownloadWatch active=service.fetch;
  if(active!=null){
   new android.app.AlertDialog.Builder(a).setTitle("다운로드를 취소할까요?")
    .setMessage("진행 중인 임시 파일만 삭제됩니다.")
    .setPositiveButton("다운로드 취소",(d,w)->active.cancel())
    .setNegativeButton("계속 받기",null).show();return;
  }
  Tube.Clip target=clip;
  if(target==null||target.localUri!=null||!service.progress.isEmpty()||resolving!=null)return;
  String reason=service.accessFor(target.id);
  if(reason==null){service.downloadVideo(target,a.folder());update();return;}
  new android.app.AlertDialog.Builder(a).setTitle("MP4 저장 안내")
   .setMessage(reason+".\n\n기본 재생과 MP4 저장은 같은 엔진을 사용합니다. YouTube 플레이어에서 시청해도 저장 권한이 전달되지는 않습니다.")
   .setNegativeButton("닫기",null)
   .setNeutralButton("연결 확인",(d,w)->AccessDialog.show(a,target.id))
   .setPositiveButton("저장 재시도",(d,w)->{
    if(a.p==service&&clip==target&&resolving==null&&service.progress.isEmpty()){
     service.downloadVideo(target,a.folder());update();
    }
   }).show();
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
   if(!started)browse(a.prefs().getBoolean("savedVideosOnly",false));update();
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
  message(tip+" ["+code+"]"+(cached?" · 이전 목록":"")+" · 재시도",()->search(query));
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
 void browse(boolean saved){
  cancelFeed();close();savedOnly=saved;started=true;
  a.prefs().edit().putBoolean("savedVideosOnly",saved).apply();
  library.setText(saved?"  온라인  ":"  저장 영상  ");
  input.setHint(saved?"저장 영상 검색":"YouTube 검색");
  input.setText(saved?"":term);
  input.setSelection(input.length());
  if(saved){
   a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
   savedQuery="";savedRows();
  }else search(term);
 }
 void savedRows(){
  List<Tube.Clip> files=new ArrayList<>();
  savedRevision=a.p==null?-1:a.p.revision;
  if(a.p!=null)for(Player.Song song:a.p.list){
   if(NativePolicy.savedVideo(song.title,song.uri,savedQuery))files.add(new Tube.Clip(song));
  }
  rows(files);
  if(clip==null)message(a.p==null?"목록 연결 중…":!files.isEmpty()?"저장 영상  "+files.size()+"개":
   savedQuery.isEmpty()?"음악 탭에서 영상 파일을 가져오세요":"일치하는 저장 영상이 없습니다",null);
 }
 void search(String query){
  cancelFeed();
  Trace searchLog=new Trace(Trace.Job.SEARCH);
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
  List<Tube.Clip> saved=query.isEmpty()?convert(VideoSearch.decode(a.prefs().getString("lastVideoHome","[]"))):convert(recent.getOrDefault(query,Collections.emptyList()));
  boolean cached=!saved.isEmpty();
  if(cached){searchLog.value(Trace.Step.CACHE,saved.size());rows(saved);}
  String keywords=query.isEmpty()?"인기 음악 뮤직비디오":query;
  long start=android.os.SystemClock.elapsedRealtime();
  countdown=new Runnable(){
   public void run(){
    if(key!=searchId)return;
    long elapsed=android.os.SystemClock.elapsedRealtime()-start;
    if(elapsed>=VideoSearch.LIMIT_MS){
     cancelFeed();
     searchLog.mark(Trace.Step.TIMEOUT);retryMessage(query,"TIME",cached);return;
    }
    String phase=elapsed<VideoSearch.SECOND_MS?"검색 중":"검색 응답 대기 중";
    message((cached?"이전 목록 · ":"")+phase+" "+((VideoSearch.LIMIT_MS-elapsed+999)/1000)+"초 · 취소",()->{
     searchLog.mark(Trace.Step.CANCEL);cancelFeed();message("검색 취소됨 · 다시 검색",()->search(query));
    });
    ui.postDelayed(this,Math.min(1000,VideoSearch.LIMIT_MS-elapsed));
   }
  };
  countdown.run();
  feed=new Thread(()->{
   try{
    List<VideoSearch.Item> items=VideoSearch.lookup(
      ()->loggedPage(searchLog,keywords,false),
      ()->VideoSearch.lookup(()->loggedPage(searchLog,keywords,true),()->{
     searchLog.mark(Trace.Step.SEARCH_ENGINE);
     return PipeEngine.search(keywords);
    },1500,12000));
    List<Tube.Clip> found=convert(items);
    String home=query.isEmpty()&&!found.isEmpty()?VideoSearch.encode(items):null;
    ui.post(()->{
     if(key!=searchId)return;
     cancelFeed();
     searchLog.value(Trace.Step.RESULTS,items.size());remember(query,items);if(home!=null)a.prefs().edit().putString("lastVideoHome",home).apply();
     rows(found);
     message(found.isEmpty()?"검색 결과 없음":query.isEmpty()?"음악 홈  ·  뮤직비디오":"검색 결과  "+found.size(),null);
    });
   }catch(Exception e){
    String error=VideoSearch.reason(e);
    ui.post(()->{
     if(key!=searchId)return;
     searchLog.failAt(Trace.Step.RESULTS,e);cancelFeed();retryMessage(query,error,cached);
    });
   }
  },"feed");
  feed.start();
 }
 static List<VideoSearch.Item> loggedPage(Trace log,String q,boolean mobile)throws Exception{
  Trace.Step step=mobile?Trace.Step.SEARCH_MOBILE:Trace.Step.SEARCH_WEB;
  log.mark(step);
  try{
   List<VideoSearch.Item> items=VideoSearch.page(q,mobile);
   log.value(step,items.size());return items;
  }catch(Exception e){if(!Thread.currentThread().isInterrupted())log.failAt(step,e);throw e;}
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
       if(c.localUri==null)thumbnail(c.id,thumb);
       else{
        thumb.setLayoutParams(new LinearLayout.LayoutParams(a.d(56),a.d(56)));
        thumb.setScaleType(ImageView.ScaleType.CENTER);
        thumb.setImageResource(android.R.drawable.ic_media_play);thumb.setColorFilter(a.mint);
       }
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
 Trace playback;
 Thread resolving;
 Runnable timer;
 android.webkit.WebView embedded;
 TextView alternate;
 final LinkedHashMap<String,List<VideoSearch.Item>> recent=new LinkedHashMap<>();
 void remember(String query,List<VideoSearch.Item> items){
  if(query.isEmpty()||items.isEmpty())return;
  recent.remove(query);recent.put(query,items);
  if(recent.size()>12)recent.remove(recent.keySet().iterator().next());
 }
 void stopTimer(){
  if(timer!=null)ui.removeCallbacks(timer);
  timer=null;
 }
 void watch(int key,Tube.Clip c,String phase,int seconds){
  stopTimer();
  long end=android.os.SystemClock.elapsedRealtime()+seconds*1000L;
  timer=new Runnable(){
   public void run(){
    if(key!=playId)return;
    long left=end-android.os.SystemClock.elapsedRealtime();
    if(left<=0){if(playback!=null)playback.mark(Trace.Step.TIMEOUT);failed(key,c,phase+" TIME");return;}
    String detail=phase;
    if(phase.equals("주소 확인")&&left<45000)detail="기본 재생 응답 대기";
    message(detail+" · "+((left+999)/1000)+"초 · 취소",()->{
     if(playback!=null)playback.mark(Trace.Step.CANCEL);
     close();
    });
    ui.postDelayed(this,Math.min(1000,left));
   }
  };
  timer.run();
 }
 void play(Tube.Clip c){play(c,true,automatic());}
 void play(Tube.Clip c,boolean trySaved,boolean allowSwitch){
  release();clip=c;int key=playId;cancelFeed();
  autoSwitch=allowSwitch&&c.localUri==null;
  if(a.p!=null)a.p.pause();
  screen.setVisibility(View.VISIBLE);alternate.setVisibility(c.localUri==null?View.VISIBLE:View.GONE);update();
  Trace log=playback=new Trace(Trace.Job.NATIVE);
  if(c.localUri!=null){
   log.mark(Trace.Step.LOCAL);
   try{prepare(key,c,null,Uri.parse(c.localUri));}
   catch(RuntimeException e){log.failAt(Trace.Step.LOCAL,e);failed(key,c,"저장 파일 열기 실패");}
   return;
  }
  if(trySaved&&a.p!=null){
   for(Player.Song song:a.p.list){
    if(NativePolicy.localMatch(song.title,song.uri,c.id)){
     log.mark(Trace.Step.LOCAL);
     try{prepare(key,c,null,Uri.parse(song.uri));}
     catch(RuntimeException e){log.failAt(Trace.Step.LOCAL,e);ui.post(()->{if(key==playId)play(c,false,autoSwitch);});}
     return;
    }
   }
  }
  watch(key,c,"주소 확인",autoSwitch?15:NativePolicy.WAIT_SECONDS);
  resolving=new Thread(()->{
   try{
    log.mark(Trace.Step.ENGINE_INIT);
    PipeEngine.init();
    StreamInfo.Catalog info=NativePolicy.resolve(()->PipeEngine.lookup(c.id),log);
    if(Thread.currentThread().isInterrupted())return;
    log.mark(Trace.Step.PARSE);
    StreamInfo[] tracks=info.require(false);
    log.value(Trace.Step.TRACK_COUNT,tracks.length);
    ui.post(()->{
     if(key!=playId)return;
     resolving=null;
     if(a.p!=null)a.p.clearPlaybackRestriction(c.id);
     update();
     try{prepare(key,c,tracks,null);}catch(RuntimeException e){log.failAt(Trace.Step.PREPARE,e);failed(key,c,"플레이어 INIT");}
    });
   }catch(Exception e){ui.post(()->{
    if(key!=playId)return;
    log.fail(e);
    String code=Trace.reason(e);
    String explanation=NativePolicy.explanation(code);
    if(explanation==null){failed(key,c,"주소 "+code);return;}
    if(a.p!=null)a.p.rememberAccess(c.id,explanation,false);
    if(switchIfNeeded(c))return;
    release();screen.setVisibility(View.GONE);
    if(full)expand(false);
    message(explanation+" · 상세",()->accessInfo(c,explanation));
   });}
  },"playback");
  resolving.start();update();
 }
 void accessInfo(Tube.Clip c,String reason){
  new android.app.AlertDialog.Builder(a).setTitle("기본 재생 안내")
   .setMessage(reason+".\n\nYouTube 앱의 로그인은 HyMusic 기본 플레이어에 전달되지 않습니다. 연결 확인에서 브라우저와 기본 엔진을 비교하세요.")
   .setNeutralButton("연결 확인",(d,w)->AccessDialog.show(a,c.id))
   .setNegativeButton("닫기",null)
   .setPositiveButton("기본 재생 재시도",(d,w)->play(c)).show();
 }
 MediaSource source(StreamInfo track,Trace log,Trace.Step type){
  return new ProgressiveMediaSource.Factory(()->new MediaRanges(track,log,type)).createMediaSource(MediaItem.fromUri(track.url));
 }
 void prepare(int key,Tube.Clip c,StreamInfo[] tracks,Uri local){
  Trace log=playback;log.mark(Trace.Step.PREPARE);
  watch(key,c,"재생 준비",20);
  androidx.media3.exoplayer.DefaultLoadControl load=new androidx.media3.exoplayer.DefaultLoadControl.Builder()
    .setBufferDurationsMs(12000,30000,1000,2000).build();
  player=new ExoPlayer.Builder(a).setLoadControl(load).build();
  player.setAudioAttributes(AudioAttributes.DEFAULT,true);
  screen.setPlayer(player);
  player.addListener(new androidx.media3.common.Player.Listener(){
   public void onRenderedFirstFrame(){if(key==playId)log.mark(Trace.Step.FIRST_FRAME);}
   public void onIsPlayingChanged(boolean playing){if(key==playId&&playing){autoSwitch=false;log.mark(Trace.Step.PLAYING);}}
   public void onPlayerError(PlaybackException e){
    if(key!=playId)return;
    log.value(Trace.Step.PLAYER_ERROR,e.errorCode);log.failAt(Trace.Step.PLAYER_ERROR,e);
    String code=Integer.toString(e.errorCode);
    for(Throwable t=e;t!=null;t=t.getCause()){
     if(t instanceof RangeReader.Status){code="HTTP "+((RangeReader.Status)t).code;break;}
     if(t instanceof java.net.SocketTimeoutException){code="TIME";break;}
     if(t instanceof java.net.UnknownHostException){code="DNS";break;}
     if(t instanceof HttpDataSource.InvalidResponseCodeException){
      code="HTTP "+((HttpDataSource.InvalidResponseCodeException)t).responseCode;break;
     }
    }
    if(local!=null){
     log.mark(Trace.Step.LOCAL_UNAVAILABLE);
     if(c.localUri!=null){failed(key,c,"저장 파일·폴더 권한 확인");return;}
     ui.post(()->{if(key==playId)play(c,false,autoSwitch);});
     return;
    }
    failed(key,c,"재생 "+code);
   }
   public void onPlaybackStateChanged(int state){
    if(key!=playId)return;
    if(state==androidx.media3.common.Player.STATE_BUFFERING)log.mark(Trace.Step.BUFFERING);
    if(state==androidx.media3.common.Player.STATE_READY)log.mark(Trace.Step.READY);
    if(state==androidx.media3.common.Player.STATE_ENDED)log.mark(Trace.Step.ENDED);
    if(state==androidx.media3.common.Player.STATE_READY||state==androidx.media3.common.Player.STATE_ENDED){
     stopTimer();message(local==null?c.title:"기기 파일 · "+c.title,null);
    }else if(state==androidx.media3.common.Player.STATE_BUFFERING&&timer==null)watch(key,c,"버퍼링",20);
   }
  });
  if(local!=null){
   player.setMediaItem(MediaItem.fromUri(local));
  }else{
   MediaSource media=source(tracks[0],log,tracks.length==2?Trace.Step.VIDEO:Trace.Step.COMBINED);
   if(tracks.length==2)media=new MergingMediaSource(media,source(tracks[1],log,Trace.Step.AUDIO));
   player.setMediaSource(media);
  }
  player.prepare();
  if(showing&&a.isResumedForPlayback)player.play();
 }
 boolean switchIfNeeded(Tube.Clip c){
  if(!NativePolicy.shouldSwitch(autoSwitch,showing,a.isResumedForPlayback,c.localUri!=null)||playback==null)return false;
  playback.mark(Trace.Step.FALLBACK);
  useEmbed(c,true);
  return true;
 }
 void failed(int key,Tube.Clip c,String code){
  if(key!=playId||switchIfNeeded(c))return;
  release();
  screen.setVisibility(View.GONE);
  if(full)expand(false);
  if(code.startsWith("YouTube"))message(code+" · 원본 열기",()->external(c));else message(code+" · 다시 시도",()->play(c));
 }
 void useEmbed(Tube.Clip c){useEmbed(c,false);}
 void useEmbed(Tube.Clip c,boolean autoplay){
  if(c==null||c.localUri!=null)return;
  release();int key=playId;
  Trace log=playback=new Trace(Trace.Job.YOUTUBE);
  expand(false);screen.setVisibility(View.GONE);
  if(a.p!=null)a.p.pause();
  try{
   android.webkit.WebView w=new android.webkit.WebView(a);
   embedded=w;
   video.addView(w,video.indexOfChild(screen),new LinearLayout.LayoutParams(-1,a.d(220)));
   android.webkit.WebSettings settings=w.getSettings();
   if(autoplay)settings.setMediaPlaybackRequiresUserGesture(false);
   settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
   settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
   settings.setMixedContentMode(android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW);
   w.setWebChromeClient(new android.webkit.WebChromeClient(){
    public void onReceivedTitle(android.webkit.WebView view,String title){
     if(key!=playId||view!=embedded||title==null)return;
     if(title.matches("HY_ERROR_[0-9]{1,4}")){
      log.value(Trace.Step.WEB_ERROR,Integer.parseInt(title.substring(9)));
      stopTimer();message("YouTube 오류 "+title.substring(9)+" · 원본 열기",()->external(c));
     }else if(title.equals("HY_READY")||title.equals("HY_BLOCKED")||title.equals("HY_STATE_5")||title.equals("HY_STATE_2")){
      log.mark(title.equals("HY_STATE_2")?Trace.Step.PAUSED:Trace.Step.WEB_READY);
      stopTimer();message("YouTube · ▶ 누르기 / 원본 열기",()->external(c));
     }else if(title.equals("HY_STATE_3")){
      log.mark(Trace.Step.WEB_BUFFERING);if(timer==null)watch(key,c,"YouTube 버퍼링",20);
     }else if(title.equals("HY_STATE_1")||title.equals("HY_STATE_0")){
      log.mark(title.equals("HY_STATE_1")?Trace.Step.PLAYING:Trace.Step.ENDED);stopTimer();message("YouTube · "+c.title,()->external(c));
     }
    }
   });
   w.setWebViewClient(new android.webkit.WebViewClient(){
    public boolean shouldOverrideUrlLoading(android.webkit.WebView v,android.webkit.WebResourceRequest req){
     if(!req.isForMainFrame())return false;
     if(req.hasGesture())external(c);
     return true;
    }
    public void onReceivedError(android.webkit.WebView v,android.webkit.WebResourceRequest req,android.webkit.WebResourceError e){
     if(key==playId&&req.isForMainFrame()){log.value(Trace.Step.WEB_NETWORK,e.getErrorCode());failed(key,c,"YouTube "+e.getErrorCode());}
    }
   });
   alternate.setText("기본 재생");
   watch(key,c,autoplay?"YouTube 전환":"YouTube 연결",20);
   w.loadDataWithBaseURL("https://"+a.getPackageName()+"/",EmbedPage.build(c.id,autoplay),"text/html","UTF-8",null);
  }catch(RuntimeException e){log.fail(e);failed(key,c,"YouTube 연결 실패");}
 }
 void external(Tube.Clip c){
  try{a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,Uri.parse(VideoLink.watch(c.id))));}
  catch(android.content.ActivityNotFoundException e){message("연결할 앱이 없습니다",null);}
 }
 void release(){
  autoSwitch=false;playId++;stopTimer();if(playback!=null){playback.mark(Trace.Step.RELEASE);playback=null;}
  if(resolving!=null){resolving.interrupt();resolving=null;}
  screen.setPlayer(null);if(player!=null){player.release();player=null;}
  if(embedded!=null){
   android.webkit.WebView w=embedded;embedded=null;
   video.removeView(w);w.stopLoading();w.destroy();
  }
  if(alternate!=null)alternate.setText("YouTube 재생");
 }

 void update(){
  if(!showing)return;
  if(savedOnly&&a.p!=null&&savedRevision!=a.p.revision)savedRows();
  boolean fetching=a.p!=null&&a.p.fetch!=null;
  switching.setVisibility(savedOnly||fetching?View.GONE:View.VISIBLE);
  download.setVisibility(savedOnly&&!fetching?View.GONE:View.VISIBLE);
  String busy=a.p==null?"연결 중…":a.p.progress;
  boolean selected=clip!=null&&clip.localUri==null;
  String access=selected&&a.p!=null?a.p.accessFor(clip.id):null;
  download.setEnabled(fetching||(selected&&busy.isEmpty()&&resolving==null));
  download.setAlpha(download.isEnabled()?1f:.6f);
  download.setText(fetching?busy+" · 취소":!busy.isEmpty()?busy:!selected?"영상을 선택하세요":
    resolving!=null?"주소 확인 중…":access!=null?"저장 제한 · 상세":"MP4 다운로드");
 }
 void close(){release();alternate.setVisibility(View.GONE);clip=null;expand(false);screen.setVisibility(View.GONE);if(savedOnly)savedRows();else message(term.isEmpty()?"음악 홈":"검색 결과",null);update();}
 boolean back(){
  if(!showing)return false;
  if(full)expand(false);else if(clip!=null)close();else if(savedOnly){if(!savedQuery.isEmpty())browse(true);else select(false);}else if(!term.isEmpty()){input.setText("");search("");}else select(false);
  return true;
 }
 void pause(){autoSwitch=false;if(player!=null)player.pause();if(embedded!=null){release();message("YouTube 다시 열기",()->useEmbed(clip));}}
 void destroy(){cancelFeed();release();images.shutdownNow();}
}

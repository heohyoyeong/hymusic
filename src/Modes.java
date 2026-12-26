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
 final TextView login;
 final View accountPanel;
 boolean inAccount,returnVideo;
 final LinearLayout video,tabs,tools,routes,bottom;
 final TextView inApp,accountApp,classic,enlarge;
 Tube.Clip accountVideo;
 OfficialPlayer official;
 int activeRoute;
 final TextView left,right,download,status,library,quality;
 StreamInfo.Catalog playbackCatalog;
 StreamInfo[] currentTracks;
 boolean switched,manual;
 boolean savedOnly;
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
  accountPanel=a.accountCheck.panel(a);
  login=accountPanel==null?null:a.label(tabs,"로그인",16,a.mint,44,true);
  if(login!=null){
   frame.addView(accountPanel,new LinearLayout.LayoutParams(-1,0,1));
   login.setOnClickListener(v->openAccount());
  }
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
  routes=a.line(video,false);routes.setPadding(a.d(12),a.d(3),a.d(12),a.d(5));
  inApp=routeButton("앱 내 재생",PlaybackRoute.EMBED);
  accountApp=routeButton("YouTube 앱",PlaybackRoute.ACCOUNT);
  classic=routeButton("기존 방식",PlaybackRoute.LEGACY);
  screen=new PlayerView(a);screen.setVisibility(View.GONE);video.addView(screen,-1,a.d(210));
  screen.setFullscreenButtonClickListener(b->expand(b));
  LinearLayout info=a.line(video,false);
  status=a.label(info,"",13,a.mint,44,true);status.setSingleLine(false);status.setMaxLines(2);status.setPadding(a.d(12),0,a.d(8),0);
  quality=a.label(info,"화질",13,a.mint,48,false);
  quality.setPadding(a.d(8),0,a.d(14),0);quality.setVisibility(View.GONE);
  quality.setOnClickListener(v->chooseQuality());
  enlarge=a.label(info,"확대",14,a.mint,48,false);
  enlarge.setPadding(a.d(10),0,a.d(14),0);enlarge.setVisibility(View.GONE);
  enlarge.setOnClickListener(v->expand(!full));
  list=new ListView(a);list.setDividerHeight(0);
  video.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  bottom=a.line(video,false);bottom.setPadding(a.d(12),a.d(4),a.d(12),a.d(8));
  TextView logs=a.label(bottom,"진단 로그",14,a.mint,48,false);
  logs.setPadding(a.d(6),0,a.d(14),0);logs.setOnClickListener(v->TraceDialog.show(a));
  download=a.label(bottom,"",14,a.bg,46,true);
  download.setGravity(Gravity.CENTER);download.setBackground(a.shape(a.mint,16));
  download.setSingleLine(false);download.setMaxLines(2);
  download.setOnClickListener(v->requestDownload());
  select(false);
 }
 void requestDownload(){
  Player service=a.p;
  if(service==null)return;
  if(service.ownedCopy!=null){
   Thread copy=service.ownedCopy;
   new android.app.AlertDialog.Builder(a).setTitle("파일 복사를 취소할까요?")
    .setMessage("원본은 유지됩니다.").setNegativeButton("계속 복사",null)
    .setPositiveButton("복사 취소",(d,w)->copy.interrupt()).show();return;
  }
  DownloadWatch active=service.fetch;
  if(active!=null){
   new android.app.AlertDialog.Builder(a).setTitle("다운로드를 취소할까요?")
    .setMessage("진행 중인 임시 파일만 삭제됩니다.")
    .setPositiveButton("다운로드 취소",(d,w)->active.cancel())
    .setNegativeButton("계속 받기",null).show();return;
  }
  Tube.Clip target=clip;
  if(target==null||target.localUri!=null||!service.progress.isEmpty()||resolving!=null)return;
  saveOptions(target);
 }
 void saveOptions(Tube.Clip target){
  if(target==null||target.localUri!=null||!PlaybackRoute.canSave(target.id))return;
  Player.Song saved=localCopy(target.id);
  if(saved!=null){
   new android.app.AlertDialog.Builder(a).setTitle("이미 저장된 영상입니다")
    .setMessage(saved.title).setNegativeButton("닫기",null)
    .setPositiveButton("파일 재생",(dialog,w)->{if(!showing)select(true);play(new Tube.Clip(saved));}).show();
   return;
  }
  String dest=a.folder();
  String folder=dest.isEmpty()?"앱 기본 폴더":Uri.parse(dest).getLastPathSegment();
  String[] options={"내 MP4 선택  ·  "+folder,"내가 올린 영상 받기  ·  YouTube Studio","YouTube에서 오프라인 저장 확인","기존 방식으로 저장"};
  new android.app.AlertDialog.Builder(a).setTitle("영상 저장")
   .setItems(options,(dialog,index)->{
    if(index==0){a.pickOwnedVideo(target);return;}
    if(index==1){
     android.app.AlertDialog help=new android.app.AlertDialog.Builder(a).setTitle("내가 올린 영상 받기")
      .setMessage("YouTube Studio에서 콘텐츠 → 동영상 또는 Shorts → ⋮ → 기기에 저장을 선택하세요. 이 화면으로 돌아온 뒤 ‘내 MP4 선택’을 누르면 파일을 복사해 연결합니다.\n\n"+target.title)
      .setPositiveButton("내 MP4 선택",(d,n)->a.pickOwnedVideo(target))
      .setNeutralButton("Studio 열기",null).setNegativeButton("닫기",null).show();
     help.getButton(android.content.DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->{
      if(!YouTubeActions.studio(a))Toast.makeText(a,"Studio 또는 브라우저를 열 수 없습니다",1).show();
     });
     return;
    }
    if(index==2){
     new android.app.AlertDialog.Builder(a).setTitle("YouTube 오프라인 저장")
      .setMessage("계정, 지역, 영상에 따라 저장 버튼이 없을 수 있습니다. 이 방식으로 저장하면 YouTube 앱에서만 볼 수 있습니다.")
      .setNegativeButton("닫기",null).setPositiveButton("YouTube 열기",(d,n)->{
       if(!YouTubeActions.watch(a,target.id))Toast.makeText(a,"YouTube 또는 브라우저를 열 수 없습니다",1).show();
      }).show();
     return;
    }
    new android.app.AlertDialog.Builder(a).setTitle("기존 엔진으로 저장")
     .setMessage("저장 권한이 있는 영상만 진행하세요. 기존 엔진은 로그인 없이 요청하므로 사람 확인이 필요하면 중단됩니다.")
     .setNegativeButton("취소",null)
     .setPositiveButton("저장",(d,n)->legacySave(target)).show();
   }).setNegativeButton("취소",null).show();
 }
 void legacySave(Tube.Clip target){
  Player service=a.p;
  if(service==null||!service.progress.isEmpty()||resolving!=null)return;
  String code=service.downloadError(target.id);
  if(code==null){service.downloadVideo(target,a.folder());update();return;}
  new android.app.AlertDialog.Builder(a).setTitle("직전 MP4 저장 실패")
   .setMessage(NativePolicy.explanation(code)+".\n\n"+("HUMAN".equals(code)?
    "파일을 받기 전에 요청이 거절됐습니다. HyMusic에서 이 확인을 진행할 수 없습니다.":
    "연결 확인에서 선택 영상과 기준 영상의 결과를 비교할 수 있습니다."))
   .setNegativeButton("닫기",null)
   .setNeutralButton("연결 확인",(d,w)->AccessDialog.show(a,target.id))
   .setPositiveButton("저장 재시도",(d,w)->{
    if(a.p==service&&resolving==null&&service.progress.isEmpty()){
     service.downloadVideo(target,a.folder());update();
    }
   }).show();
 }
 void expand(boolean b){
  full=b;
  for(View v:new View[]{tabs,tools,list,bottom})v.setVisibility(b?View.GONE:View.VISIBLE);
  screen.setLayoutParams(new LinearLayout.LayoutParams(-1,b?0:a.d(210),b?1:0));
  if(official!=null)official.view().setLayoutParams(new LinearLayout.LayoutParams(-1,b?0:a.d(220),b?1:0));
  refreshRoutes();
 }
 void style(TextView t,boolean active){
  t.setGravity(Gravity.CENTER);t.setTextColor(active?a.bg:a.mint);
  t.setBackground(a.shape(active?a.mint:a.bg,16));t.setSelected(active);
 }
 void playAccountVideo(Tube.Clip selected){
  cancelFeed();close();started=true;savedOnly=false;term="";
  library.setText("  저장 영상  ");input.setHint("YouTube 검색");input.setText("");
  accountVideo=selected;select(true);rows(Collections.singletonList(selected));play(selected);
 }
 void openAccount(){
  if(login==null||inAccount)return;
  returnVideo=showing;inAccount=true;showing=false;a.launchPending=false;
  pause();
  a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
  music.setVisibility(View.GONE);video.setVisibility(View.GONE);
  style(left,false);style(right,false);style(login,true);
  a.accountCheck.opened(a);
  accountPanel.setVisibility(View.VISIBLE);
 }
 void select(boolean open){
  inAccount=false;
  if(login!=null){style(login,false);accountPanel.setVisibility(View.GONE);}
  showing=open;style(left,!open);style(right,open);
  music.setVisibility(open?View.GONE:View.VISIBLE);video.setVisibility(open?View.VISIBLE:View.GONE);
  if(open){
   a.launchPending=false;if(a.p!=null)a.p.pause();
   if(!started)browse(a.prefs().getBoolean("savedVideosOnly",false));refreshRoutes();resume();update();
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
  message(tip+" ["+code+"]"+(cached?" · 이전 목록":"")+" · 다시 시도 또는 YouTube 열기",()->
   new android.app.AlertDialog.Builder(a).setTitle("검색 연결 실패")
    .setMessage(query.isEmpty()?"YouTube 홈을 직접 열 수 있습니다.":"YouTube로 검색어를 보내 검색할 수 있습니다.\n\n"+query)
    .setNegativeButton("닫기",null)
    .setNeutralButton("다시 시도",(d,w)->search(query))
    .setPositiveButton("YouTube 열기",(d,w)->{
     if(!YouTubeActions.search(a,query))Toast.makeText(a,"YouTube 또는 브라우저를 열 수 없습니다",1).show();
    }).show());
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
  cancelFeed();close();accountVideo=null;savedOnly=saved;started=true;refreshRoutes();
  a.prefs().edit().putBoolean("savedVideosOnly",saved).apply();
  library.setText(saved?"  온라인  ":"  저장 영상  ");
  input.setHint(saved?"저장 영상 검색":"YouTube 검색");
  input.setText(saved?"":term);
  input.setSelection(input.length());
  if(saved){
   a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
   savedQuery="";savedRows();
  }else {PipeEngine.warmUp();search(term);}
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
 Player.Song localCopy(String id){
  if(a.p!=null)for(Player.Song song:a.p.list){
   if(NativePolicy.localMatch(song.title,song.uri,id))return song;
  }
  return null;
 }
 void handoff(int key,Tube.Clip c){
  if(key!=playId||!showing||!a.isResumedForPlayback)return;
  if(YouTubeActions.watch(a,c.id)){
   playback.mark(Trace.Step.HANDOFF);
   message("YouTube 앱 또는 브라우저로 보냈습니다 · 다시 열기",()->playRoute(c,false,PlaybackRoute.ACCOUNT));
  }else{
   message("YouTube를 열 수 없습니다 · 앱 내 재생",()->playRoute(c,false,PlaybackRoute.EMBED));
  }
 }
 void startOfficial(int key,Tube.Clip c){
  if(!showing||!a.isResumedForPlayback){
   message("앱 내 재생 시작",()->playRoute(c,false,PlaybackRoute.EMBED));return;
  }
  try{
   official=new OfficialPlayer(a,(name,code)->officialEvent(key,c,name,code));
   video.addView(official.view(),video.indexOfChild(screen),new LinearLayout.LayoutParams(-1,a.d(220)));
   refreshRoutes();
   message("YouTube 공식 플레이어 연결 중…",null);
   officialTimeout(key,c,18000);
   official.load(c.id);
  }catch(RuntimeException|LinkageError ex){
   playback.mark(Trace.Step.WEB_ERROR);
   offerAccount(key,c,"기기에서 공식 플레이어를 열지 못했습니다");
  }
 }
 void officialTimeout(int key,Tube.Clip c,int delay){
  stopTimer();
  timer=()->{
   if(key!=playId||official==null)return;
   timer=null;playback.mark(Trace.Step.TIMEOUT);
   message("응답이 늦습니다 · YouTube 앱에서 보기",()->playRoute(c,false,PlaybackRoute.ACCOUNT));
  };
  ui.postDelayed(timer,delay);
 }
 void offerAccount(int key,Tube.Clip c,String error){
  if(key!=playId)return;
  release();if(full)expand(false);
  refreshRoutes();message(error+" · YouTube 앱에서 보기",()->playRoute(c,false,PlaybackRoute.ACCOUNT));
 }
 void officialEvent(int key,Tube.Clip c,String name,int code){
  if(key!=playId||official==null||playback==null)return;
  switch(name){
   case "EXTERNAL":
    if(showing&&a.isResumedForPlayback)playRoute(c,false,PlaybackRoute.ACCOUNT);
    break;
   case "NETWORK":
   case "ERROR":
    boolean net=name.equals("NETWORK");
    playback.value(net?Trace.Step.WEB_NETWORK:Trace.Step.WEB_ERROR,code);
    offerAccount(key,c,net?"YouTube 연결 실패":EmbedPage.error(code));break;
   case "BLOCKED":
   case "READY":
    stopTimer();
    playback.mark(name.equals("READY")?Trace.Step.WEB_READY:Trace.Step.WEB_BLOCKED);
    message("공식 플레이어 · 화면의 ▶를 눌러 재생하세요",null);break;
   case "STATE":
    playback.value(Trace.Step.WEB_STATE,code);
    if(code==3){
     message("YouTube 버퍼링 중…",null);
     if(timer==null&&showing&&a.isResumedForPlayback)officialTimeout(key,c,15000);
    }else if(code==1){
     stopTimer();playback.mark(Trace.Step.PLAYING);message("YouTube · "+c.title,null);
    }else if(code==2||code==0){
     stopTimer();playback.mark(code==2?Trace.Step.PAUSED:Trace.Step.ENDED);
     message(code==2?"일시정지 · 화면에서 계속 재생":"재생이 끝났습니다",null);
    }else if(code==5||code==-1){
     message("공식 플레이어 · 화면의 ▶를 눌러 재생하세요",null);
    }
  }
 }
 void resume(){
  if(official!=null&&a.isResumedForPlayback&&showing){
   official.resume();message("공식 플레이어 · 화면에서 계속 재생",null);
  }
 }
 TextView routeButton(String name,int value){
  TextView button=a.label(routes,name,13,a.mint,44,true);
  button.setGravity(Gravity.CENTER);
  button.setOnClickListener(v->chooseRoute(value));
  return button;
 }
 int preference(Tube.Clip item){
  boolean libraryItem=item!=null&&item==accountVideo;
  int saved=a.prefs().getInt(libraryItem?"libraryPlayback":"videoPlayback",0);
  return PlaybackRoute.choose(false,libraryItem,saved);
 }
 void refreshRoutes(){
  boolean online=clip!=null&&clip.localUri==null;
  routes.setVisibility(full||savedOnly||clip!=null&&!online?View.GONE:View.VISIBLE);
  classic.setVisibility(online?View.VISIBLE:View.GONE);
  int route=online?activeRoute:preference(null);
  style(inApp,route==PlaybackRoute.EMBED);
  style(accountApp,route==PlaybackRoute.ACCOUNT);
  style(classic,route==PlaybackRoute.LEGACY);
  enlarge.setVisibility(official!=null?View.VISIBLE:View.GONE);
  enlarge.setText(full?"축소":"확대");
 }
 void chooseRoute(int value){
  if(value==PlaybackRoute.LEGACY){
   Tube.Clip chosen=clip;
   if(chosen==null||chosen.localUri!=null)return;
   new android.app.AlertDialog.Builder(a).setTitle("기존 플레이어")
    .setMessage("이 영상만 로그인 없이 기존 엔진으로 요청합니다. 사람 확인이 필요한 영상은 YouTube 앱에서 재생하세요.")
    .setNegativeButton("취소",null)
    .setPositiveButton("재생",(d,n)->{if(showing&&clip==chosen)playRoute(chosen,false,value);}).show();
   return;
  }
  a.prefs().edit().putInt(clip!=null&&clip==accountVideo?"libraryPlayback":"videoPlayback",value).apply();
  refreshRoutes();
  if(clip!=null&&clip.localUri==null)playRoute(clip,false,value);
  else if(clip==null)Toast.makeText(a,value==PlaybackRoute.ACCOUNT?"선택한 영상을 YouTube 앱 또는 브라우저에서 엽니다":"공식 플레이어로 앱 안에서 재생합니다",0).show();
 }
 void play(Tube.Clip c){play(c,true);}
 void play(Tube.Clip c,boolean trySaved){playRoute(c,trySaved,preference(c));}
 void playRoute(Tube.Clip c,boolean trySaved,int desired){
  release();clip=c;int key=playId;cancelFeed();
  if(full)expand(false);
  if(a.p!=null)a.p.pause();
  Player.Song saved=c.localUri==null&&trySaved?localCopy(c.id):null;
  activeRoute=PlaybackRoute.choose(c.localUri!=null||saved!=null,c==accountVideo,desired);
  screen.setVisibility(View.GONE);
  refreshRoutes();update();
  if(activeRoute==PlaybackRoute.ACCOUNT||activeRoute==PlaybackRoute.EMBED){
   if(!PlaybackRoute.canSave(c.id)){message("영상 주소를 확인하세요",null);return;}
   playback=new Trace(Trace.Job.YOUTUBE);
   if(activeRoute==PlaybackRoute.ACCOUNT){handoff(key,c);return;}
   startOfficial(key,c);return;
  }
  screen.setVisibility(View.VISIBLE);
  Trace log=playback=new Trace(Trace.Job.NATIVE);
  if(c.localUri!=null){
   log.mark(Trace.Step.LOCAL);
   try{prepare(key,c,null,Uri.parse(c.localUri));}
   catch(RuntimeException e){log.failAt(Trace.Step.LOCAL,e);failed(key,c,"저장 파일 열기 실패");}
   return;
  }
  if(saved!=null){
   log.mark(Trace.Step.LOCAL);
   try{prepare(key,c,null,Uri.parse(saved.uri));}
   catch(RuntimeException e){log.failAt(Trace.Step.LOCAL,e);ui.post(()->{if(key==playId)play(c,false);});}
   return;
  }
  android.net.Network route=a.p==null?null:a.p.network();
  watch(key,c,"주소 확인",NativePolicy.WAIT_SECONDS);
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
     if(a.p!=null)a.p.videoState.playback(c.id,route!=null&&route.equals(a.p.network())?route:null,
       android.os.SystemClock.elapsedRealtime(),AccessCheck.formats(info));
     update();
     playbackCatalog=info;
     try{prepare(key,c,tracks,null);}catch(RuntimeException e){log.failAt(Trace.Step.PREPARE,e);failed(key,c,"플레이어 INIT");}
    });
   }catch(Exception e){ui.post(()->{
    if(key!=playId)return;
    log.fail(e);
    String code=Trace.reason(e);
    String explanation=NativePolicy.explanation(code);
    if(a.p!=null)a.p.videoState.playback(c.id,null,android.os.SystemClock.elapsedRealtime(),null);
    if(explanation==null){failed(key,c,"주소 "+code);return;}
    release();screen.setVisibility(View.GONE);
    if(full)expand(false);
    message(explanation+" · 상세",()->accessInfo(c,explanation));
   });}
  },"playback");
  resolving.start();update();
 }
 void accessInfo(Tube.Clip c,String reason){
  new android.app.AlertDialog.Builder(a).setTitle("기존 플레이어 안내")
   .setMessage(reason+".\n\n재생에 필요한 영상 정보를 받지 못했습니다. 연결 확인에서 선택 영상과 기준 영상의 결과를 비교할 수 있습니다.")
   .setNeutralButton("연결 확인",(d,w)->AccessDialog.show(a,c.id))
   .setNegativeButton("닫기",null)
   .setPositiveButton("YouTube 앱에서 보기",(d,w)->playRoute(c,false,PlaybackRoute.ACCOUNT)).show();
 }
 MediaSource source(StreamInfo track,Trace log,Trace.Step type){
  return new ProgressiveMediaSource.Factory(()->new MediaRanges(track,log,type)).createMediaSource(MediaItem.fromUri(track.url));
 }
 void refreshQuality(){
  boolean available=playbackCatalog!=null&&currentTracks!=null&&playbackCatalog.playbackHeights().length>1;
  quality.setVisibility(available?View.VISIBLE:View.GONE);
  if(available)quality.setText((manual?"":"자동 · ")+currentTracks[0].height()+"p ▾");
 }
 void chooseQuality(){
  if(playbackCatalog==null||player==null)return;
  final int key=playId;
  final int[] heights=playbackCatalog.playbackHeights();
  String[] options=new String[heights.length+1];options[0]="자동 선택";
  int checked=0;
  for(int i=0;i<heights.length;i++){
   options[i+1]=heights[i]+"p";
   if(manual&&heights[i]==currentTracks[0].height())checked=i+1;
  }
  new android.app.AlertDialog.Builder(a).setTitle("재생 화질")
   .setSingleChoiceItems(options,checked,(dialog,index)->{
    dialog.dismiss();
    if(key!=playId||!showing||player==null||playbackCatalog==null)return;
    StreamInfo[] chosen=playbackCatalog.forHeight(index==0?0:heights[index-1]);
    if(chosen.length==0)return;
    manual=index!=0;
    if(chosen[0]==currentTracks[0]){refreshQuality();return;}
    replaceTracks(key,chosen,false);
   }).setNegativeButton("취소",null).show();
 }
 void replaceTracks(int key,StreamInfo[] tracks,boolean retry){
  if(key!=playId||player==null||playbackCatalog==null||tracks.length==0)return;
  long position=Math.max(0,player.getCurrentPosition());
  boolean resume=player.getPlayWhenReady();
  ++playId;stopTimer();screen.setPlayer(null);player.release();player=null;
  switched=retry;
  if(retry){manual=false;playback.value(Trace.Step.DECODER_FALLBACK,tracks[0].height());}
  try{prepare(playId,clip,tracks,null,position,resume);}
  catch(RuntimeException e){playback.failAt(Trace.Step.PREPARE,e);failed(playId,clip,"플레이어 INIT");}
 }
 boolean decoderFailure(int code){
  switch(code){
   case PlaybackException.ERROR_CODE_DECODING_FAILED:
   case PlaybackException.ERROR_CODE_DECODER_INIT_FAILED:
   case PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED:
   case PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES:
   case PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED:return true;
   default:return false;
  }
 }
 void prepare(int key,Tube.Clip c,StreamInfo[] tracks,Uri local){
  prepare(key,c,tracks,local,0,true);
 }
 void prepare(int key,Tube.Clip c,StreamInfo[] tracks,Uri local,long position,boolean resume){
  currentTracks=tracks;refreshQuality();
  if(tracks!=null)playback.value(Trace.Step.QUALITY,tracks[0].height());
  Trace log=playback;log.mark(Trace.Step.PREPARE);
  watch(key,c,"재생 준비",20);
  androidx.media3.exoplayer.DefaultLoadControl load=new androidx.media3.exoplayer.DefaultLoadControl.Builder()
    .setBufferDurationsMs(12000,30000,1000,2000).build();
  androidx.media3.exoplayer.DefaultRenderersFactory renderers=new androidx.media3.exoplayer.DefaultRenderersFactory(a);
  renderers.setEnableDecoderFallback(true);
  player=new ExoPlayer.Builder(a,renderers).setLoadControl(load).build();
  player.setAudioAttributes(AudioAttributes.DEFAULT,true);
  screen.setPlayer(player);
  player.addListener(new androidx.media3.common.Player.Listener(){
   public void onRenderedFirstFrame(){if(key==playId)log.mark(Trace.Step.FIRST_FRAME);}
   public void onIsPlayingChanged(boolean playing){if(key==playId&&playing)log.mark(Trace.Step.PLAYING);}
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
     ui.post(()->{if(key==playId)play(c,false);});
     return;
    }
    if(!switched&&playbackCatalog!=null&&decoderFailure(e.errorCode)&&code.equals(Integer.toString(e.errorCode))){
     StreamInfo[] alternate=playbackCatalog.alternate(tracks);
     if(alternate.length>0){
      switched=true;
      ui.post(()->replaceTracks(key,alternate,true));return;
     }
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
   if(tracks.length==2)media=new MergingMediaSource(true,media,source(tracks[1],log,Trace.Step.AUDIO));
   player.setMediaSource(media,position);
  }
  player.prepare();
  if(resume&&showing&&a.isResumedForPlayback)player.play();
 }
 void failed(int key,Tube.Clip c,String code){
  if(key!=playId)return;
  release();
  screen.setVisibility(View.GONE);
  if(full)expand(false);
  message(code+" · 다시 시도",()->play(c));
 }
 void release(){
  if(official!=null){OfficialPlayer old=official;official=null;old.destroy();}
  enlarge.setVisibility(View.GONE);
  playbackCatalog=null;currentTracks=null;switched=false;manual=false;refreshQuality();
  playId++;stopTimer();if(playback!=null){playback.mark(Trace.Step.RELEASE);playback=null;}
  if(resolving!=null){resolving.interrupt();resolving=null;}
  screen.setPlayer(null);if(player!=null){player.release();player=null;}
 }

 void update(){
  if(!showing)return;
  if(savedOnly&&a.p!=null&&savedRevision!=a.p.revision)savedRows();
  boolean fetching=a.p!=null&&(a.p.fetch!=null||a.p.ownedCopy!=null);
  download.setVisibility(savedOnly&&!fetching?View.GONE:View.VISIBLE);
  String busy=a.p==null?"연결 중…":a.p.progress;
  boolean selected=clip!=null&&clip.localUri==null;
  boolean stored=selected&&localCopy(clip.id)!=null;
  download.setEnabled(fetching||(selected&&busy.isEmpty()&&resolving==null));
  download.setAlpha(download.isEnabled()?1f:.6f);
  download.setText(fetching?busy+" · 취소":!busy.isEmpty()?busy:!selected?"영상을 선택하세요":
    resolving!=null?"주소 확인 중…":stored?"저장된 영상 열기":"영상 저장");
 }
 void close(){release();clip=null;expand(false);screen.setVisibility(View.GONE);if(savedOnly)savedRows();else message(term.isEmpty()?"음악 홈":"검색 결과",null);update();}
 boolean back(){
  if(inAccount){select(returnVideo);return true;}
  if(!showing)return false;
  if(full)expand(false);else if(clip!=null)close();else if(savedOnly){if(!savedQuery.isEmpty())browse(true);else select(false);}else if(!term.isEmpty()){input.setText("");search("");}else select(false);
  return true;
 }
 void pause(){
  if(player!=null)player.pause();
  if(official!=null){stopTimer();official.pause();}
 }
 void destroy(){cancelFeed();release();images.shutdownNow();}
}

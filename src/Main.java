package kr.moonwave.music;
import android.app.*;
import android.os.*;
import android.content.*;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import java.util.*;

public class Main extends Activity implements ServiceConnection {
 Player p; Modes modes;
 AccessDialog accessDialog;
 final AccountCheck accountCheck=new AccountCheck();
 int mint=0xffa4f5ce,bg=0xff101818,card=0xff1c2929,gray=0xffa5baba;
 LinearLayout root,rows;
 TextView title,state,time,count,shuffle,folderLabel;
 int revision=-1;
 ImageButton toggle;
 SeekBar bar;
 boolean dragging;
 int last=-2;
 int d(int x){return Math.round(getResources().getDisplayMetrics().density*x);}
 GradientDrawable shape(int color,int r){
  GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(d(r));return b;
 }
 LinearLayout line(LinearLayout parent,boolean vertical){
  LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(Gravity.CENTER_VERTICAL);parent.addView(l,-1,-2);return l;
 }
 TextView label(LinearLayout l,String s,int size,int color,int h,boolean flex){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);t.setGravity(Gravity.CENTER_VERTICAL);
  l.addView(t,new LinearLayout.LayoutParams(flex?0:-2,d(h),flex?1:0));return t;
 }
 ImageButton button(LinearLayout l,int icon,String desc,int size,Runnable f){
  ImageButton b=new ImageButton(this);b.setImageResource(icon);b.setContentDescription(desc);b.setColorFilter(size==64?bg:mint);b.setBackground(shape(size==64?mint:0,40));b.setOnClickListener(v->{if(p!=null)f.run();});l.addView(b,d(size),d(size));return b;
 }
 public void onCreate(Bundle b){
  super.onCreate(b);launchPending=b==null&&Intent.ACTION_MAIN.equals(getIntent().getAction());getWindow().setStatusBarColor(bg);getWindow().setNavigationBarColor(bg);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(bg);modes=new Modes(this,scroll);
  if(b!=null&&b.containsKey("linkVideo")){
   String id=b.getString("linkVideo","");
   if(id.matches("[A-Za-z0-9_-]{11}")){
    linking=new Tube.Clip(id,b.getString("linkTitle","Video"),"");
    if(b.containsKey("linkFile"))pickedFile=Uri.parse(b.getString("linkFile"));
   }
  }
  root=new LinearLayout(this);root.setOrientation(1);root.setPadding(d(20),d(10),d(20),d(24));scroll.addView(root,-1,-2);
  LinearLayout head=line(root,false);
  label(head,"HyMusic",27,mint,62,true).setTypeface(Typeface.DEFAULT_BOLD);
  label(head,"  진단 로그  ",14,mint,48,false).setOnClickListener(v->TraceDialog.show(this));
  button(head,android.R.drawable.ic_menu_close_clear_cancel,"재생 종료",48,()->p.finishSong("재생 종료"));
  LinearLayout panel=line(root,true);panel.setBackground(shape(card,26));panel.setPadding(d(18),d(18),d(18),d(18));
  View wave=new View(this){
   protected void onDraw(Canvas c){
    Paint pen=new Paint(1);float w=getWidth()/57f,h=getHeight()/2f;pen.setStrokeWidth(w*.54f);pen.setStrokeCap(Paint.Cap.ROUND);
    for(int i=1;i<57;i++){
     float a=(float)(h*(.09+.78*Math.sin(Math.PI*i/57)*Math.abs(Math.cos(i*.23)*Math.sin(i*1.12))));
     pen.setColor(i<34?mint:0xff597c72);c.drawLine(w*i,h-a,w*i,h+a,pen);
    }
   }
  };panel.addView(wave,-1,d(94));
  SurfaceView video=new SurfaceView(this);
  video.setVisibility(View.GONE);
  panel.addView(video,-1,d(180));
  video.getHolder().addCallback(new SurfaceHolder.Callback(){
   public void surfaceCreated(SurfaceHolder h){if(p!=null)p.display(h);}
   public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
   public void surfaceDestroyed(SurfaceHolder h){if(p!=null&&p.screen==h)p.display(null);}
  });
  TextView mode=label(panel,"영상 보기",15,mint,48,false);
  mode.setOnClickListener(v->{
   boolean show=video.getVisibility()!=View.VISIBLE;
   video.setVisibility(show?View.VISIBLE:View.GONE);
   wave.setVisibility(show?View.GONE:View.VISIBLE);
   mode.setText(show?"음악 모드로 전환":"영상 보기");
  });
  state=label(panel,"",13,mint,28,false);
  title=label(panel,"",22,Color.WHITE,38,false);title.setTypeface(Typeface.DEFAULT_BOLD);
  bar=new SeekBar(this);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(mint));bar.setThumbTintList(android.content.res.ColorStateList.valueOf(mint));panel.addView(bar,-1,d(38));
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){dragging=true;}
   public void onProgressChanged(SeekBar b,int n,boolean user){}
   public void onStopTrackingTouch(SeekBar b){dragging=false;if(p!=null&&p.ready)p.mp.seekTo(b.getProgress());}
  });
  time=label(panel,"",12,gray,22,false);
  LinearLayout controls=line(panel,false);controls.setGravity(Gravity.CENTER);
  button(controls,android.R.drawable.ic_media_previous,"이전 곡",58,()->p.step(-1));
  toggle=button(controls,android.R.drawable.ic_media_play,"재생",64,()->{if(p.list.isEmpty())pick();else if(p.playing||p.mp!=null&&!p.ready)p.pause();else p.play();});
  button(controls,android.R.drawable.ic_media_next,"다음 곡",58,()->p.step(1));
  LinearLayout add=line(root,false);add.setPadding(0,d(18),0,0);
  for(String s:new String[]{"+  파일 가져오기","+  링크 저장"}){
   boolean local=add.getChildCount()==0;
   TextView t=label(add,s,15,local?bg:mint,50,true);t.setGravity(Gravity.CENTER);t.setBackground(shape(local?mint:card,16));
   t.setOnClickListener(v->{if(p!=null){if(local)pick();else url();}});
   if(local)add.addView(new View(this),d(10),1);
  }
  folderLabel=label(root,"",14,gray,48,false);
  folderLabel.setOnClickListener(v->chooseFolder());
  LinearLayout modes=line(root,false);
  TextView random=label(modes,"랜덤 한 곡",15,mint,48,true);
  random.setGravity(Gravity.CENTER);random.setBackground(shape(card,16));
  random.setOnClickListener(v->{if(p!=null){if(p.list.isEmpty())pick();else p.select(p.order.random(p.index));}});
  modes.addView(new View(this),d(10),1);
  shuffle=label(modes,"셔플 꺼짐",15,mint,48,true);
  shuffle.setGravity(Gravity.CENTER);
  shuffle.setOnClickListener(v->{if(p!=null){p.shuffle();render();}});
  count=label(root,"재생목록",18,Color.WHITE,62,false);rows=line(root,true);
  bindService(new Intent(this,Player.class),this,BIND_AUTO_CREATE);
  if(b!=null&&b.getBoolean("accountTab")){
   this.modes.openAccount();this.modes.returnVideo=b.getBoolean("returnVideo");
   accountCheck.restore(b);
  }
  if(b==null)receiveLink(getIntent());
 }
 SharedPreferences prefs(){return getSharedPreferences("songs",0);}
 String folder(){return prefs().getString("dest","");}
 void chooseFolder(){
  new AlertDialog.Builder(this).setTitle("저장 및 자동 검색 폴더").setMessage("선택한 폴더의 음악과 영상을 기본 목록에 자동으로 추가합니다. 앱 기본 폴더의 복사본은 앱을 삭제하면 함께 지워집니다.")
   .setPositiveButton("폴더 직접 선택",(a,b)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(67),6))
   .setNeutralButton("앱 기본 폴더",(a,b)->prefs().edit().remove("dest").apply()).setNegativeButton("취소",null).show();
 }
 void pick(){
  if(p==null||!p.progress.isEmpty())return;
  startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"}).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),5);}
 private static final int PICK_MP4=7;
 private Tube.Clip linking;
 private Uri pickedFile;
 private int linkedPlayId=-1;
 void pickOwnedVideo(Tube.Clip target){
  if(p==null||!p.progress.isEmpty()){Toast.makeText(this,"진행 중인 작업이 끝나면 다시 선택하세요",0).show();return;}
  if(target==null||target.localUri!=null||!target.id.matches("[A-Za-z0-9_-]{11}"))return;
  linking=target;linkedPlayId=modes.playId;
  try{
   startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/mp4")
     .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),PICK_MP4);
  }catch(ActivityNotFoundException e){linking=null;Toast.makeText(this,"파일 선택기를 열 수 없습니다",1).show();}
 }
 void importPicked(){
  if(p==null||pickedFile==null||linking==null||!isResumedForPlayback)return;
  Tube.Clip target=linking;Uri source=pickedFile;int key=linkedPlayId;
  linking=null;pickedFile=null;
  if(!p.progress.isEmpty()){Toast.makeText(this,"진행 중인 작업이 끝나면 다시 선택하세요",1).show();return;}
  p.importOwnedVideo(target,source,folder(),song->{
   if(!isDestroyed()&&!isFinishing()&&isResumedForPlayback&&modes.showing&&modes.clip==target&&modes.playId==key)
    modes.play(new Tube.Clip(song));
  });
 }
 protected void onSaveInstanceState(Bundle b){
  super.onSaveInstanceState(b);
  b.putBoolean("accountTab",modes.inAccount);
  b.putBoolean("returnVideo",modes.returnVideo);
  accountCheck.save(b);
  if(linking!=null){
   b.putString("linkVideo",linking.id);b.putString("linkTitle",linking.title);
   if(pickedFile!=null)b.putString("linkFile",pickedFile.toString());
  }
 }
 protected void onActivityResult(int req,int result,Intent data){
  super.onActivityResult(req,result,data);
  if(accountCheck.result(this,req,result,data))return;
  if(req==PICK_MP4){
   Uri file=result==RESULT_OK&&data!=null?data.getData():null;
   if(file==null||!"content".equals(file.getScheme())){linking=null;pickedFile=null;return;}
   pickedFile=file;importPicked();return;
  }
  if(result!=RESULT_OK||data==null||p==null)return;
  if(req==6){
   Uri tree=data.getData();
   if(tree==null)return;
   try{
    getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    prefs().edit().putString("dest",tree.toString()).apply();refresh();
   }catch(SecurityException e){Toast.makeText(this,"폴더에 접근할 수 없습니다",Toast.LENGTH_LONG).show();}
   return;
  }
  if(req!=5)return;
  ClipData clip=data.getClipData();
  ArrayList<Uri> files=new ArrayList<>();
  for(int i=0;i<(clip==null?1:clip.getItemCount());i++){
   Uri u=clip==null?data.getData():clip.getItemAt(i).getUri();
   if(u!=null&&!files.contains(u))files.add(u);
  }
  p.importFiles(files,folder());
 }
 void added(int i){p.save();last=-2;if(p.mp==null)p.select(i);render();}
 void youtube(String initial){
  LinearLayout box=new LinearLayout(this);
  box.setOrientation(1);box.setPadding(d(18),d(8),d(18),d(6));
  EditText input=new EditText(this);
  input.setSingleLine();input.setHint("검색어 또는 YouTube 링크");input.setText(initial);
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
  box.addView(input,-1,-2);
  Button find=new Button(this);find.setText("검색");box.addView(find,-1,-2);
  TextView hint=label(box,"저장 권한이 있는 영상만 선택하세요.",13,gray,36,false);
  ListView results=new ListView(this);
  box.addView(results,-1,Math.min(d(340),getResources().getDisplayMetrics().heightPixels/2));
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("YouTube").setView(box).setNegativeButton("닫기",null).show();
  find.setOnClickListener(v->{
   String query=input.getText().toString().trim();
   if(query.isEmpty()||query.length()>500){input.setError("검색어나 영상 주소를 확인하세요");return;}
   getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
   find.setEnabled(false);hint.setText("검색 중…");results.setAdapter(null);
   new Thread(()->{
    try{
     List<Tube.Clip> clips=Tube.search(query);
     runOnUiThread(()->{
      if(isDestroyed()||!dialog.isShowing())return;
      find.setEnabled(true);hint.setText(clips.isEmpty()?"검색 결과가 없습니다":"저장할 영상을 선택하세요");
      ArrayList<String> titles=new ArrayList<>();
      for(Tube.Clip clip:clips)titles.add(clip.title+"\n"+clip.author);
      results.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,titles){
       public View getView(int i,View old,ViewGroup group){
        TextView t=(TextView)super.getView(i,old,group);
        t.setSingleLine(false);t.setMaxLines(4);t.setTextSize(15);t.setPadding(d(8),d(12),d(8),d(12));return t;
       }
      });
      results.setOnItemClickListener((parent,row,index,id)->saveVideo(clips.get(index),dialog));
      if(VideoLink.id(query)!=null&&!clips.isEmpty()&&isResumedForPlayback)saveVideo(clips.get(0),dialog);
     });
    }catch(Exception error){
     runOnUiThread(()->{find.setEnabled(true);hint.setText(error instanceof IllegalArgumentException?"YouTube 영상 링크를 확인하세요":"검색 실패 · 인터넷 연결을 확인하세요");});
    }
   },"youtube-search").start();
  });
  input.setOnEditorActionListener((t,action,event)->{if(find.isEnabled())find.performClick();return true;});
  if(!initial.isEmpty())find.performClick();
 }
 void saveVideo(Tube.Clip clip,AlertDialog dialog){
  dialog.dismiss();modes.saveOptions(clip);
 }
 void url(){
  LinearLayout form=new LinearLayout(this);form.setOrientation(1);form.setPadding(d(22),d(12),d(22),0);
  EditText link=new EditText(this),name=new EditText(this);link.setHint("https://…/music.mp3");link.setSingleLine();name.setHint("곡 또는 방송 이름 (선택)");name.setSingleLine();form.addView(link);form.addView(name);
  AlertDialog a=new AlertDialog.Builder(this).setTitle("다운로드 및 스트리밍").setMessage("저장 권한이 있는 MP4·MP3·M4A 직접 주소를 입력하세요. YouTube 링크는 내 MP4 파일과 연결할 수 있습니다. 곡 이름은 스트리밍에만 적용됩니다.").setView(form).setNegativeButton("취소",null).setNeutralButton("스트리밍",null).setPositiveButton("저장",null).show();
  a.getButton(-3).setOnClickListener(v->{
   String s=link.getText().toString().trim(),t=name.getText().toString().trim();Uri u=Uri.parse(s);
   if(VideoLink.id(s)!=null){a.dismiss();youtube(s);return;}if(!validLink(u)){link.setError("직접 재생 주소를 확인하세요");return;}
   if(p!=null){p.list.add(new Player.Song(t.isEmpty()?u.getHost():t,s));added(p.list.size()-1);}a.dismiss();
  });
  a.getButton(-1).setOnClickListener(v->{
   String s=link.getText().toString().trim(),t=name.getText().toString().trim();Uri u=Uri.parse(s);
   if(VideoLink.id(s)!=null){a.dismiss();youtube(s);return;}if(!validLink(u)){link.setError("HTTPS 파일 주소가 필요합니다");return;}
   if(p==null||!p.progress.isEmpty()){link.setError("진행 중인 복사가 끝나면 다시 시도하세요");return;}
   p.importFiles(new ArrayList<>(Collections.singletonList(u)),folder());a.dismiss();
  });
 }
 boolean validLink(Uri u){
  String host=u.getHost();
  return "https".equals(u.getScheme())&&!TextUtils.isEmpty(host)&&!u.toString().contains(" ")&&!host.matches("(?i)(.*[.])?(youtube[.]com|youtu[.]be|youtube-nocookie[.]com)");
 }
 void drawList(){
  rows.removeAllViews();last=p.index;count.setText("기본 재생목록   "+p.list.size());
  if(p.list.isEmpty())label(rows,"음악을 가져온 뒤 재생 버튼을 눌러 주세요.",14,gray,42,false);
  for(int n=0;n<p.list.size();n++){
   int i=n;Player.Song s=p.list.get(i);
   LinearLayout row=line(rows,false);
   label(row,i==last?"♫   ":String.format("%02d   ",i+1),14,mint,60,false);
   TextView t=label(row,s.title,16,i==last?mint:Color.WHITE,60,true);t.setOnClickListener(v->{if(p!=null)p.select(i);});
   label(row,s.uri.startsWith("https:")?"온라인":"파일",12,gray,60,false);
   button(row,android.R.drawable.ic_menu_delete,"목록에서 삭제",48,()->{
    if(p.index==i){p.finishSong("재생할 곡을 선택하세요");p.index=-1;}else if(p.index>i)p.index--;
    p.hide(s);p.list.remove(i);p.save();last=-2;render();
   });
  }
 }
 String clock(int n){return String.format("%d:%02d",n/60000,n/1000%60);}
 public void onBackPressed(){if(!modes.back())super.onBackPressed();} void render(){modes.update();
  if(p==null)return;
  if(last!=p.index||revision!=p.revision){drawList();revision=p.revision;}
  String dest=folder();
  folderLabel.setText(p.progress.isEmpty()?"저장 위치 변경  ›  "+(dest.isEmpty()?"앱 기본 폴더 · Music":Uri.parse(dest).getLastPathSegment()):p.progress);
  boolean on=p.order.shuffle;
  shuffle.setText(on?"셔플 켜짐":"셔플 꺼짐");
  shuffle.setBackground(shape(on?mint:card,16));shuffle.setTextColor(on?bg:mint);
  state.setText(p.list.isEmpty()?"HYMUSIC   /   PLAYER":p.status);
  title.setText(p.index<0?"오늘의 음악":p.list.get(p.index).title);
  boolean loading=p.mp!=null&&!p.ready;
  toggle.setImageResource(loading?android.R.drawable.ic_delete:p.playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play);
  toggle.setContentDescription(loading?"취소":p.playing?"일시정지":"재생");
  int len=p.ready?p.mp.getDuration():0,pos=p.ready?p.mp.getCurrentPosition():0;
  bar.setEnabled(len>0);if(!dragging){bar.setMax(Math.max(1,len));bar.setProgress(pos);}
  time.setText(clock(pos)+"   /   "+(len>0?clock(len):"–:––"));
 }
 Runnable tick=new Runnable(){public void run(){render();root.postDelayed(this,500);}};
 protected void onStart(){super.onStart();root.post(tick);}
 protected void onStop(){root.removeCallbacks(tick);super.onStop();}
 void receiveLink(Intent intent){
  if(!Intent.ACTION_SEND.equals(intent.getAction()))return;
  String value=intent.getStringExtra(Intent.EXTRA_TEXT);
  String key=value==null||value.length()>4096?null:VideoLink.id(value);
  if(key==null){Toast.makeText(this,"YouTube 영상 주소를 공유해 주세요",0).show();return;}
  launchPending=false;
  root.post(()->{if(!isDestroyed()&&!isFinishing())youtube(VideoLink.watch(key));});
 }
 boolean launchPending;
 protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);receiveLink(intent);
  if(Intent.ACTION_MAIN.equals(intent.getAction()))launchPending=true;
 }
 protected void onResume(){
  super.onResume();isResumedForPlayback=true;
  modes.resume();accountCheck.resume(this);importPicked();
  refresh();
 }
 void refresh(){
  if(p!=null&&isResumedForPlayback)p.scan(folder(),()->{if(!isDestroyed())startIfIdle();});
 }
 void startIfIdle(){
  if(modes.showing||modes.inAccount||!launchPending||p==null||!isResumedForPlayback)return;
  launchPending=false;
  if(p.mp==null&&!p.list.isEmpty()&&p.progress.isEmpty()){
   p.load(p.order.startShuffled(p.list.size()));
  }
 }
 boolean isResumedForPlayback;
 protected void onPause(){if(accessDialog!=null)accessDialog.cancel();modes.pause();isResumedForPlayback=false;super.onPause();}
 public void onServiceConnected(ComponentName n,IBinder b){
  p=((Player.Local)b).get();if(modes.showing)p.pause();
  last=-2;
  importPicked();refresh();
  render();
 }
 public void onServiceDisconnected(ComponentName n){p=null;}
 protected void onDestroy(){accountCheck.destroy();if(accessDialog!=null)accessDialog.destroy();modes.destroy();if(p!=null)p.display(null);unbindService(this);super.onDestroy();}
}

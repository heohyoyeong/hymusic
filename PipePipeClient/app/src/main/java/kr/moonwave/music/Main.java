package kr.moonwave.music;
import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.text.TextUtils;
import java.util.*;
import org.schabi.newpipe.settings.SettingsActivity;
import org.schabi.newpipe.extractor.ServiceList;

public class Main extends Activity implements ServiceConnection {
 Player p;
 SurfaceView video;
 final ArrayList<Uri> pendingImport=new ArrayList<>();
 boolean launchPending,isResumedForPlayback;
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
  super.onCreate(b);
  launchPending=b==null&&Intent.ACTION_MAIN.equals(getIntent().getAction());
  LinearLayout frame=new LinearLayout(this);
  frame.setOrientation(LinearLayout.VERTICAL);
  frame.setBackgroundColor(bg);
  if(Build.VERSION.SDK_INT>=30){
   frame.setOnApplyWindowInsetsListener((v,insets)->{
    Insets pad=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    v.setPadding(pad.left,pad.top,pad.right,pad.bottom);
    return insets;
   });
  }else frame.setFitsSystemWindows(true);
  setContentView(frame);
  LinearLayout tabs=line(frame,false);
  tabs.setPadding(d(12),d(6),d(12),d(6));
  TextView musicTab=label(tabs,"음악",16,bg,48,true);
  musicTab.setGravity(Gravity.CENTER);musicTab.setSelected(true);musicTab.setBackground(shape(mint,18));
  TextView videoTab=label(tabs,"영상",16,mint,48,true);
  videoTab.setGravity(Gravity.CENTER);videoTab.setFocusable(true);
  videoTab.setOnClickListener(v->openVideo());
  TextView accountTab=label(tabs,"로그인",16,mint,48,true);
  accountTab.setGravity(Gravity.CENTER);accountTab.setFocusable(true);
  accountTab.setOnClickListener(v->openAccount());
  ScrollView scroll=new ScrollView(this);
  frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  musicTab.setOnClickListener(v->scroll.smoothScrollTo(0,0));
  root=new LinearLayout(this);root.setOrientation(1);root.setPadding(d(20),d(10),d(20),d(24));scroll.addView(root,-1,-2);
  LinearLayout head=line(root,false);
  label(head,"HyMusic",27,mint,62,true).setTypeface(Typeface.DEFAULT_BOLD);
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
  video=new SurfaceView(this);
  video.setVisibility(View.GONE);
  panel.addView(video,-1,d(180));
  video.getHolder().addCallback(new SurfaceHolder.Callback(){
   public void surfaceCreated(SurfaceHolder h){if(p!=null)p.display(h);}
   public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
   public void surfaceDestroyed(SurfaceHolder h){if(p!=null&&p.screen==h)p.display(null);}
  });
  TextView mode=label(panel,"저장한 영상 보기",15,mint,48,false);
  mode.setOnClickListener(v->{
   boolean show=video.getVisibility()!=View.VISIBLE;
   video.setVisibility(show?View.VISIBLE:View.GONE);
   wave.setVisibility(show?View.GONE:View.VISIBLE);
   mode.setText(show?"음악 모드로 전환":"저장한 영상 보기");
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
  TextView files=label(add,"+  파일 가져오기",16,bg,50,true);
  files.setGravity(Gravity.CENTER);files.setBackground(shape(mint,16));
  files.setOnClickListener(v->pick());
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
 }
 // Hand off to the stock PipePipe settings screen. No session data crosses this boundary.
 void openAccount(){
  startActivity(new Intent(this,SettingsActivity.class)
   .putExtra(SettingsActivity.EXTRA_ACCOUNT_SERVICE_ID,ServiceList.YouTube.getServiceId()));
 }
 // Seed PipePipe only when Android still grants access to the folder selected in HyMusic.
 // Never change a folder the user has already chosen under video settings.
 void offerVideoFolder(){
  String dest=folder();
  if(dest==null||dest.isEmpty()||!org.schabi.newpipe.settings.NewPipeSettings.useStorageAccessFramework(this))return;
  SharedPreferences videoSettings=androidx.preference.PreferenceManager.getDefaultSharedPreferences(this);
  String key=getString(org.schabi.newpipe.R.string.download_path_video_key);
  if(!TextUtils.isEmpty(videoSettings.getString(key,null)))return;
  Uri uri=Uri.parse(dest);
  if(!"content".equals(uri.getScheme())||!android.provider.DocumentsContract.isTreeUri(uri))return;
  for(UriPermission grant:getContentResolver().getPersistedUriPermissions()){
   if(uri.equals(grant.getUri())&&grant.isReadPermission()&&grant.isWritePermission()){
    videoSettings.edit().putString(key,dest).apply();
    return;
   }
  }
 }
 void openVideo(){
  offerVideoFolder();
  launchPending=false;
  if(p!=null)p.pause();
  startActivity(new Intent(this,org.schabi.newpipe.MainActivity.class)
   .putExtra("hymusic.open.video",true).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT));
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
  startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
   .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"})
   .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),5);
 }
 protected void onActivityResult(int req,int result,Intent data){
  super.onActivityResult(req,result,data);
  if(result!=RESULT_OK||data==null)return;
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
  pendingImport.clear();
  for(int i=0;i<(clip==null?1:clip.getItemCount());i++){
   Uri u=clip==null?data.getData():clip.getItemAt(i).getUri();
   if(u!=null&&"content".equals(u.getScheme())&&!pendingImport.contains(u))pendingImport.add(u);
  }
  importPending();
 }
 void importPending(){
  if(p==null||pendingImport.isEmpty())return;
  p.importFiles(new ArrayList<>(pendingImport),folder());
  pendingImport.clear();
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
 void render(){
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
 protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);
  setIntent(intent);
  launchPending=Intent.ACTION_MAIN.equals(intent.getAction());
 }
 protected void onResume(){
  super.onResume();isResumedForPlayback=true;
  refresh();
 }
 void refresh(){
  if(p!=null&&isResumedForPlayback)p.scan(folder(),()->{if(!isDestroyed())startIfIdle();});
 }
 void startIfIdle(){
  if(!launchPending||p==null||!isResumedForPlayback)return;
  launchPending=false;
  if(p.mp==null&&!p.list.isEmpty()&&p.progress.isEmpty()){
   p.load(p.order.startShuffled(p.list.size()));
  }
 }
 protected void onPause(){isResumedForPlayback=false;super.onPause();}
 public void onServiceConnected(ComponentName n,IBinder b){
  p=((Player.Local)b).get();
  SurfaceHolder holder=video.getHolder();
  Surface surface=holder.getSurface();
  if(surface!=null&&surface.isValid())p.display(holder);
  last=-2;
  importPending();refresh();
  render();
 }
 public void onServiceDisconnected(ComponentName n){p=null;}
 protected void onDestroy(){
  if(p!=null&&p.screen==video.getHolder())p.display(null);
  unbindService(this);
  super.onDestroy();
 }
}

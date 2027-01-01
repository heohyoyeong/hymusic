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
import org.schabi.newpipe.R;

public class Main extends Activity implements ServiceConnection {
 Player p;
 SurfaceView video;
 final ArrayList<Uri> pendingImport=new ArrayList<>();
 boolean launchPending,isResumedForPlayback;
 int mint=0xffa4f5ce,bg=0xff101818,card=0xff1c2929,gray=0xffa5baba;
 LinearLayout root,rows;
 TextView title,state,time,count,shuffle,folderLabel,mode;
 LinearLayout panel;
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
 void wrapLabel(TextView text,int maxLines){
  text.setSingleLine(false);
  text.setMaxLines(maxLines);
  text.setMinHeight(text.getLayoutParams().height);
  text.getLayoutParams().height=ViewGroup.LayoutParams.WRAP_CONTENT;
 }
 ImageButton button(LinearLayout l,int icon,String desc,int size,Runnable f){
  ImageButton b=new ImageButton(this);b.setImageResource(icon);b.setContentDescription(desc);b.setColorFilter(size==64?bg:mint);b.setBackground(shape(size==64?mint:0,40));b.setOnClickListener(v->{if(p!=null)f.run();});l.addView(b,d(size),d(size));return b;
 }
 private String screenLanguage;
 @Override protected void attachBaseContext(Context base){
  super.attachBaseContext(HyLanguage.localized(base));
 }
 public void onCreate(Bundle b){
  super.onCreate(b);
  screenLanguage=HyLanguage.code(this);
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
  ModeTabs tabs=new ModeTabs(this,null);
  frame.addView(tabs,-1,-2);
  ScrollView scroll=new ScrollView(this);
  frame.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  tabs.bind(false,()->scroll.smoothScrollTo(0,0),this::openVideo);
  root=new LinearLayout(this);root.setOrientation(1);root.setPadding(d(16),d(8),d(16),d(20));scroll.addView(root,-1,-2);
  panel=line(root,true);panel.setVisibility(View.GONE);panel.setBackground(shape(card,20));panel.setPadding(d(16),d(4),d(16),d(12));
  LinearLayout info=line(panel,false);
  state=label(info,"",14,mint,48,true);
  wrapLabel(state,3);
  mode=label(info,getString(R.string.hy_local_show_video),14,mint,48,false);
  mode.setPadding(d(10),0,d(10),0);
  mode.setVisibility(View.GONE);
  button(info,android.R.drawable.ic_menu_close_clear_cancel,getString(R.string.hy_local_stop),48,()->p.finishSong(R.string.hy_local_stopped));
  video=new SurfaceView(this);
  video.setVisibility(View.GONE);
  panel.addView(video,-1,d(180));
  video.getHolder().addCallback(new SurfaceHolder.Callback(){
   public void surfaceCreated(SurfaceHolder h){if(p!=null)p.display(h);}
   public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
   public void surfaceDestroyed(SurfaceHolder h){if(p!=null&&p.screen==h)p.display(null);}
  });
  mode.setOnClickListener(v->{
   boolean show=video.getVisibility()!=View.VISIBLE;
   video.setVisibility(show?View.VISIBLE:View.GONE);
   mode.setText(show?R.string.hy_local_hide_video:R.string.hy_local_show_video);
  });
  title=label(panel,"",21,Color.WHITE,34,false);title.setTypeface(Typeface.DEFAULT_BOLD);
  bar=new SeekBar(this);bar.setProgressTintList(android.content.res.ColorStateList.valueOf(mint));bar.setThumbTintList(android.content.res.ColorStateList.valueOf(mint));panel.addView(bar,-1,d(38));
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){dragging=true;}
   public void onProgressChanged(SeekBar b,int n,boolean user){}
   public void onStopTrackingTouch(SeekBar b){dragging=false;if(p!=null&&p.ready)p.mp.seekTo(b.getProgress());}
  });
  time=label(panel,"",12,gray,22,false);
  LinearLayout controls=line(panel,false);controls.setGravity(Gravity.CENTER);
  button(controls,android.R.drawable.ic_media_previous,getString(R.string.hy_local_previous),58,()->p.step(-1));
  toggle=button(controls,android.R.drawable.ic_media_play,getString(R.string.hy_local_play),64,()->{if(p.list.isEmpty())pick();else if(p.playing||p.mp!=null&&!p.ready)p.pause();else p.play();});
  button(controls,android.R.drawable.ic_media_next,getString(R.string.hy_local_next),58,()->p.step(1));
  LinearLayout modes=line(root,false);modes.setPadding(0,d(12),0,0);
  TextView files=label(modes,getString(R.string.hy_local_import_files),14,bg,48,true);
  files.setGravity(Gravity.CENTER);files.setBackground(shape(mint,14));
  files.setOnClickListener(v->pick());
  modes.addView(new View(this),d(8),1);
  TextView random=label(modes,getString(R.string.hy_local_random),14,mint,48,true);
  random.setGravity(Gravity.CENTER);random.setBackground(shape(card,16));
  random.setOnClickListener(v->{if(p!=null){if(p.list.isEmpty())pick();else p.select(p.order.random(p.index));}});
  modes.addView(new View(this),d(8),1);
  shuffle=label(modes,getString(R.string.hy_local_shuffle_off),14,mint,48,true);
  shuffle.setGravity(Gravity.CENTER);
  for(TextView control:new TextView[]{files,random,shuffle})wrapLabel(control,2);
  shuffle.setOnClickListener(v->{if(p!=null){p.shuffle();render();}});
  folderLabel=label(root,"",14,gray,48,false);
  wrapLabel(folderLabel,2);
  folderLabel.setOnClickListener(v->chooseFolder());
  count=label(root,getString(R.string.hy_local_playlist),18,Color.WHITE,42,false);rows=line(root,true);
  bindService(new Intent(this,Player.class),this,BIND_AUTO_CREATE);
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
  new AlertDialog.Builder(this).setTitle(R.string.hy_local_folder_title).setMessage(R.string.hy_local_folder_message)
   .setPositiveButton(R.string.hy_local_choose_folder,(a,b)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(67),6))
   .setNeutralButton(R.string.hy_local_app_folder,(a,b)->prefs().edit().remove("dest").apply()).setNegativeButton(R.string.hy_local_cancel,null).show();
 }
 void pick(){
  if(p==null||p.isCopying())return;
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
   }catch(SecurityException e){Toast.makeText(this,R.string.hy_local_folder_access,Toast.LENGTH_LONG).show();}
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
  rows.removeAllViews();last=p.index;count.setText(getString(R.string.hy_local_playlist_count,p.list.size()));
  if(p.list.isEmpty())wrapLabel(label(rows,getString(R.string.hy_local_import_hint),14,gray,42,false),3);
  for(int n=0;n<p.list.size();n++){
   int i=n;Player.Song s=p.list.get(i);
   LinearLayout row=line(rows,false);
   label(row,i==last?"♫   ":String.format("%02d   ",i+1),14,mint,52,false);
   TextView t=label(row,s.title,16,i==last?mint:Color.WHITE,52,true);t.setOnClickListener(v->{if(p!=null)p.select(i);});
   button(row,android.R.drawable.ic_menu_delete,getString(R.string.hy_local_remove),48,()->{
    if(p.index==i){p.finishSong(R.string.hy_local_choose_track);p.index=-1;}else if(p.index>i)p.index--;
    p.hide(s);p.list.remove(i);p.save();last=-2;render();
   });
  }
 }
 String clock(int n){return String.format("%d:%02d",n/60000,n/1000%60);}
 void render(){
  if(p==null)return;
  if(last!=p.index||revision!=p.revision){drawList();revision=p.revision;}
  String dest=folder();
  String location=dest.isEmpty()?getString(R.string.hy_local_default_location):Uri.parse(dest).getLastPathSegment();
  folderLabel.setText(p.isCopying()?p.progressText(this):getString(R.string.hy_local_location,location));
  boolean on=p.order.shuffle;
  shuffle.setText(on?R.string.hy_local_shuffle_on:R.string.hy_local_shuffle_off);
  shuffle.setBackground(shape(on?mint:card,16));shuffle.setTextColor(on?bg:mint);
  panel.setVisibility(p.list.isEmpty()?View.GONE:View.VISIBLE);
  state.setText(p.statusText(this));
  title.setText(p.index<0?getString(R.string.hy_local_my_music):p.list.get(p.index).title);
  boolean hasVideo=p.index>=0&&(p.list.get(p.index).title.toLowerCase(Locale.ROOT)
   .matches(".*[.](mp4|webm|mkv|3gp|m4v)$")||p.ready&&p.mp!=null&&p.mp.getVideoHeight()>0);
  mode.setVisibility(hasVideo?View.VISIBLE:View.GONE);
  if(!hasVideo&&video.getVisibility()==View.VISIBLE){
   video.setVisibility(View.GONE);
   mode.setText(R.string.hy_local_show_video);
  }
  boolean loading=p.mp!=null&&!p.ready;
  toggle.setImageResource(loading?android.R.drawable.ic_delete:p.playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play);
  toggle.setContentDescription(getString(loading?R.string.hy_local_cancel:p.playing?R.string.hy_local_pause:R.string.hy_local_play));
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
  super.onResume();
  org.schabi.newpipe.local.subscription.GoogleSubscriptionSync.onLaunch(this);
  if(!HyLanguage.code(this).equals(screenLanguage)){
   recreate();
   return;
  }
  isResumedForPlayback=true;
  refresh();
 }
 void refresh(){
  if(p!=null&&isResumedForPlayback)p.scan(folder(),()->{if(!isDestroyed())startIfIdle();});
 }
 void startIfIdle(){
  if(!launchPending||p==null||!isResumedForPlayback)return;
  launchPending=false;
  if(p.mp==null&&!p.list.isEmpty()&&!p.isCopying()){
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

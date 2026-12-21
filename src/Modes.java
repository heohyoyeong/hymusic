package kr.moonwave.music;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.webkit.*;
import android.net.Uri;

final class Modes {
 final Main a;
 final ScrollView music;
 final LinearLayout video;
 final TextView left,right,download;
 WebView web;
 View full;
 WebChromeClient.CustomViewCallback callback;
 boolean showing;
 Modes(Main a,ScrollView music){
  this.a=a;this.music=music;
  LinearLayout frame=new LinearLayout(a);
  frame.setOrientation(LinearLayout.VERTICAL);frame.setBackgroundColor(a.bg);
  a.setContentView(frame);
  LinearLayout tabs=a.line(frame,false);
  tabs.setPadding(a.d(14),a.d(8),a.d(14),a.d(8));
  left=a.label(tabs,"음악",16,a.mint,46,true);
  right=a.label(tabs,"영상",16,a.mint,46,true);
  left.setOnClickListener(v->select(false));
  right.setOnClickListener(v->{if(showing)web.loadUrl("https://m.youtube.com/");else select(true);});
  frame.addView(music,new LinearLayout.LayoutParams(-1,0,1));
  video=new LinearLayout(a);video.setOrientation(LinearLayout.VERTICAL);
  frame.addView(video,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bottom=a.line(video,false);
  bottom.setPadding(a.d(12),a.d(8),a.d(12),a.d(8));
  download=a.label(bottom,"영상을 선택하세요",15,a.bg,50,true);
  download.setGravity(Gravity.CENTER);download.setBackground(a.shape(a.mint,16));
  download.setOnClickListener(v->{
   String id=current();
   if(id==null||a.p==null||!a.p.progress.isEmpty())return;
   a.p.downloadVideo(new Tube.Clip(id,id,""),a.folder());
   update();
  });
  select(false);
 }
 void style(TextView t,boolean active){
  t.setGravity(Gravity.CENTER);t.setTextColor(active?a.bg:a.mint);
  t.setBackground(a.shape(active?a.mint:a.bg,16));t.setSelected(active);
 }
 void select(boolean open){
  showing=open;
  style(left,!open);style(right,open);
  music.setVisibility(open?View.GONE:View.VISIBLE);
  video.setVisibility(open?View.VISIBLE:View.GONE);
  if(open){
   a.launchPending=false;
   if(a.p!=null)a.p.pause();
   if(web==null)init();
   web.onResume();update();
  }else pause();
 }
 void init(){
  web=new WebView(a);
  web.setBackgroundColor(a.bg);
  video.addView(web,0,new LinearLayout.LayoutParams(-1,0,1));
  WebSettings settings=web.getSettings();
  settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
  settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
  settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  web.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest req){
    if(!req.isForMainFrame())return false;
    Uri u=req.getUrl();
    if(!"https".equals(u.getScheme()))return true;
    String host=u.getHost();
    if(host!=null&&(host.equals("youtube.com")||host.endsWith(".youtube.com")||host.equals("youtu.be")||host.equals("consent.google.com")))return false;
    if(req.hasGesture())try{a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,u));}catch(android.content.ActivityNotFoundException ignored){}
    return true;
   }
   public void doUpdateVisitedHistory(WebView w,String url,boolean reload){update();}
  });
  web.setWebChromeClient(new WebChromeClient(){
   public void onShowCustomView(View view,CustomViewCallback cb){
    if(full!=null){cb.onCustomViewHidden();return;}
    full=view;callback=cb;
    a.addContentView(full,new ViewGroup.LayoutParams(-1,-1));
   }
   public void onHideCustomView(){exitFull();}
  });
  web.loadUrl("https://m.youtube.com/");
 }
 String current(){return web==null||web.getUrl()==null?null:VideoLink.id(web.getUrl());}
 void update(){
  if(!showing||web==null)return;
  String id=current();
  String progress=a.p==null?"연결 중…":a.p.progress;
  boolean enabled=id!=null&&progress.isEmpty();
  download.setEnabled(enabled);download.setAlpha(enabled?1f:.65f);
  download.setText(!progress.isEmpty()?progress:id==null?"영상을 선택하면 다운로드할 수 있어요":"현재 영상 다운로드  ·  MP4");
 }
 void exitFull(){
  if(full==null)return;
  View old=full;full=null;
  if(old.getParent()!=null)((ViewGroup)old.getParent()).removeView(old);
  callback.onCustomViewHidden();
 }
 boolean back(){
  if(!showing)return false;
  if(full!=null)exitFull();
  else if(web.canGoBack())web.goBack();else select(false);
  return true;
 }
 void pause(){
  if(web==null)return;
  web.evaluateJavascript("document.querySelectorAll('video,audio').forEach(e=>e.pause())",null);
  web.onPause();
 }
 void destroy(){
  exitFull();
  if(web!=null){video.removeView(web);web.destroy();}
 }
}

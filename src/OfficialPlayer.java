package kr.moonwave.music;

import android.view.*;
import android.webkit.*;

/** Isolated embedded player. No token, cookie access or JavaScript interface. */
final class OfficialPlayer {
 interface Listener{void event(String name,int code);}
 private final WebView web;
 private final Main a;
 private final Listener listener;
 private boolean dead,paused,gone;
 private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
 OfficialPlayer(Main a,Listener listener){
  this.a=a;this.listener=listener;
  web=new WebView(a);
  web.setBackgroundColor(android.graphics.Color.BLACK);
  WebSettings settings=web.getSettings();
  settings.setAllowContentAccess(false);
  settings.setAllowFileAccess(false);
  settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  settings.setDomStorageEnabled(true);
  settings.setMediaPlaybackRequiresUserGesture(false);
  settings.setJavaScriptCanOpenWindowsAutomatically(false);
  settings.setSupportMultipleWindows(true);
  settings.setJavaScriptEnabled(true);
  web.setDownloadListener((url,userAgent,disposition,type,size)->{});
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onCreateWindow(WebView view,boolean dialog,boolean gesture,android.os.Message result){
    return false;
   }
   public void onReceivedTitle(WebView v,String title){
    if(dead||!EmbedPage.event(title))return;
    String[] parts=title.split("_");
    send(parts[1],parts.length==3?Integer.parseInt(parts[2]):0);
   }
  });
  web.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest request){
    // Keep the player document in place, including when the installed YouTube app handles links.
    return request.isForMainFrame()||!"https".equalsIgnoreCase(request.getUrl().getScheme());
   }
   public void onReceivedError(WebView v,WebResourceRequest request,WebResourceError error){
    if(request.isForMainFrame())send("NETWORK",error.getErrorCode());
   }
   public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){
    gone=true;send("NETWORK",-1);return true;
   }
  });
 }
 void send(String name,int code){
  ui.post(()->{
   if(dead)return;
   if(paused&&name.equals("STATE")&&code==1){pause();return;}
   listener.event(name,code);
  });
 }
 WebView view(){return web;}
 void load(String id){
  web.loadDataWithBaseURL("https://"+a.getPackageName()+"/",EmbedPage.build(id),"text/html","UTF-8",null);
 }
 void pause(){
  if(dead||gone)return;
  paused=true;
  web.evaluateJavascript("if(window.pauseHy)pauseHy()",null);
  web.onPause();
 }
 void resume(){
  if(dead||gone||!paused)return;
  paused=false;web.onResume();
  web.evaluateJavascript("if(window.pauseHy){pauseHy();hold=false;}",null);
 }
 void destroy(){
  if(dead)return;
  dead=true;
  if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
  web.destroy();
 }
}

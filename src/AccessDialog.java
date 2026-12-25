package kr.moonwave.music;

import android.app.AlertDialog;
import android.content.*;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.browser.customtabs.CustomTabsClient;
import androidx.browser.customtabs.CustomTabsIntent;
import java.util.Collections;

/** User-initiated, read-only comparison. Authentication stays with the browser. */
final class AccessDialog {
 private final Main a;
 private final String target;
 private final boolean compare;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final TextView network,result;
 private final AlertDialog box;
 private final Button start,browser,original;
 private final ConnectivityManager connectivity;
 private Thread worker;
 private Trace log;
 private AccessCheck.Result first;
 private Network initial;
 private Runnable timeout;
 private int generation;

 static void show(Main a,String selected){
  if(a.isFinishing()||a.isDestroyed())return;
  if(a.accessDialog!=null)return;
  a.accessDialog=new AccessDialog(a,AccessCheck.target(selected));
 }
 private AccessDialog(Main a,String id){
  this.a=a;target=id;compare=!AccessCheck.SAMPLE.equals(id);
  connectivity=a.getSystemService(ConnectivityManager.class);
  ScrollView scroll=new ScrollView(a);
  LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
  body.setPadding(a.d(22),a.d(8),a.d(22),a.d(8));
  scroll.addView(body,-1,-2);
  network=line(body,"",a.mint);
  line(body,compare?"선택 영상과 공개 기준 영상(Big Buck Bunny)의 형식만 차례로 조회합니다.":"공개 기준 영상(Big Buck Bunny)의 형식만 조회합니다.",a.gray);
  result=line(body,"재생하거나 파일을 저장하지 않습니다.",0xffffffff);
  line(body,"브라우저에서 같은 영상을 열고 필요하면 YouTube에 직접 로그인하세요. 로그인 정보는 HyMusic에 전달되지 않습니다.",a.gray);
  original=new Button(a);
  original.setText("원본 열기");
  original.setOnClickListener(v->a.modes.external(new Tube.Clip(target,"","")));
  body.addView(original,-1,-2);
  box=new AlertDialog.Builder(a).setTitle("YouTube 연결 확인 · NewPipe").setView(scroll)
    .setPositiveButton("조회 시작",null).setNegativeButton("닫기",null)
    .setNeutralButton("브라우저 열기",null).show();
  start=box.getButton(AlertDialog.BUTTON_POSITIVE);
  browser=box.getButton(AlertDialog.BUTTON_NEUTRAL);
  start.setOnClickListener(v->{if(worker!=null)cancel();else run();});
  browser.setOnClickListener(v->openBrowser());
  box.setOnDismissListener(d->{cancel();if(a.accessDialog==this)a.accessDialog=null;});
  showNetwork();
 }
 private TextView line(LinearLayout body,String value,int color){
  TextView text=new TextView(a);text.setText(value);text.setTextColor(color);
  text.setTextSize(14);text.setPadding(0,a.d(6),0,a.d(6));body.addView(text,-1,-2);return text;
 }
 private Network showNetwork(){
  Network active=connectivity.getActiveNetwork();
  NetworkCapabilities caps=active==null?null:connectivity.getNetworkCapabilities(active);
  if(caps==null)network.setText("활성 네트워크 확인 불가");
  else{
   String route=caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?"VPN 감지":
    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)?"Wi-Fi":
    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)?"모바일 데이터":"기타 연결";
   network.setText(route+" · "+(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)?
    "인터넷 연결 확인됨":"인터넷 연결 미확인"));
  }
  return active;
 }
 private void openBrowser(){
  CustomTabsIntent tab=new CustomTabsIntent.Builder().setShowTitle(true).build();
  String pkg;
  try{pkg=CustomTabsClient.getPackageName(a,Collections.emptyList());}
  catch(SecurityException e){pkg=null;}
  if(pkg==null){
   Toast.makeText(a,"기본 브라우저에서 맞춤 탭을 사용할 수 없습니다. 원본 열기를 이용하세요.",Toast.LENGTH_LONG).show();
   return;
  }
  tab.intent.setPackage(pkg);
  try{tab.launchUrl(a,Uri.parse(VideoLink.watch(target)));}
  catch(ActivityNotFoundException|SecurityException e){
   Toast.makeText(a,"브라우저를 열 수 없습니다",Toast.LENGTH_SHORT).show();
  }
 }
 private void run(){
  if(a.modes.resolving!=null||a.modes.feed!=null||(a.p!=null&&!a.p.progress.isEmpty())){
   result.setText("진행 중인 검색·영상 연결·저장 작업이 끝난 후 다시 눌러 주세요.");return;
  }
  initial=showNetwork();
  if(initial==null){result.setText("네트워크에 연결한 후 다시 눌러 주세요.");return;}
  start.setText("조회 취소");browser.setEnabled(false);original.setEnabled(false);
  first=null;log=new Trace(Trace.Job.PROBE);
  check(target,!compare);
 }
 private void check(String id,boolean sample){
  final int key=++generation;
  Trace.Step phase=sample?Trace.Step.REFERENCE:Trace.Step.SELECTED;
  log.mark(phase);
  result.setText((first==null?"":"선택 영상\n"+first.description()+"\n\n")+
   (sample?"기준 영상":"선택 영상")+" 조회 중…");
  worker=new Thread(()->{
   try{
    AccessCheck.Result value=Tube.probe(id);
    ui.post(()->complete(key,phase,value,null));
   }catch(Exception e){ui.post(()->complete(key,phase,AccessCheck.failed(e),e));}
  },"access-check");
  timeout=()->{
   if(generation!=key)return;
   worker.interrupt();
   log.mark(Trace.Step.TIMEOUT);
   finish("조회 시간이 30초를 넘었습니다. 잠시 후 다시 확인하세요.");
  };
  ui.postDelayed(timeout,30000);
  worker.start();
 }
 private void complete(int key,Trace.Step phase,AccessCheck.Result value,Exception failure){
  if(key!=generation||!box.isShowing())return;
  ui.removeCallbacks(timeout);
  if(!initial.equals(showNetwork())){
   log.mark(Trace.Step.NETWORK_CHANGED);finish("확인 도중 네트워크가 바뀌었습니다. 다시 조회하세요.");return;
  }
  if(failure!=null)log.failAt(phase,failure);
  else{
   log.track(phase,Trace.Step.PLAY_FORMAT,value.playable?1:0);
   log.track(phase,Trace.Step.SAVE_FORMAT,value.savable?1:0);
  }
  if("HTTP_429".equals(value.error)){
   finish((phase==Trace.Step.SELECTED?"선택 영상":"기준 영상")+" · "+value.description());return;
  }
  if(phase==Trace.Step.SELECTED){first=value;check(AccessCheck.SAMPLE,true);return;}
  log.mark(Trace.Step.DONE);
  String report=(first==null?"":"선택 영상\n"+first.description()+"\n\n")+"기준 영상\n"+value.description();
  finish(report+"\n\n"+(first==null?AccessCheck.compare(value,null):AccessCheck.compare(first,value)));
 }
 private void finish(String text){
  generation++;
  if(timeout!=null)ui.removeCallbacks(timeout);
  worker=null;start.setText("다시 조회");browser.setEnabled(true);original.setEnabled(true);result.setText(text);
 }
 void cancel(){
  if(worker==null)return;
  log.mark(Trace.Step.CANCEL);worker.interrupt();finish("조회를 취소했습니다.");
 }
 void destroy(){cancel();box.dismiss();}
}

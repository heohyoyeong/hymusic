package kr.moonwave.music;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.Collections;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.*;

/** Google authorization is scoped to the Data API. Never persist or forward a token. */
final class AccountCheck {
 private static final int REQUEST=4173;
 private static final String READ="https://www.googleapis.com/auth/youtube.readonly";
 private static final String PREVIOUS="youtubePermissionGrantedBefore";
 private String pending;
 private boolean awaitingGoogle,approved;
 private PendingIntent deferred;
 private TextView state,target,detail;
 private Button connect,check,lists;
 private LibraryDialog library;
 void destroy(){if(library!=null)library.dismiss();}
 private ProgressBar progress;

 private TextView text(Main a,LinearLayout parent,String value,int size,int color,int bottom){
  TextView v=new TextView(a);
  v.setText(value);v.setTextColor(color);v.setTextSize(size);
  v.setLineSpacing(a.d(3),1);v.setPadding(0,0,0,a.d(bottom));
  parent.addView(v,-1,-2);return v;
 }
 private Button action(Main a,LinearLayout parent,String label,boolean primary){
  Button b=new Button(a);b.setAllCaps(false);b.setText(label);b.setTextSize(16);
  b.setTextColor(primary?Color.BLACK:a.mint);
  b.setBackground(a.shape(primary?Color.WHITE:a.bg,24));
  b.setMinHeight(a.d(50));b.setPadding(a.d(12),a.d(10),a.d(12),a.d(10));
  parent.addView(b,-1,-2);return b;
 }
 private LinearLayout card(Main a,LinearLayout root){
  LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
  panel.setBackground(a.shape(a.card,20));panel.setPadding(a.d(18),a.d(18),a.d(18),a.d(18));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
  lp.bottomMargin=a.d(16);root.addView(panel,lp);return panel;
 }
 View panel(Main a){
  ScrollView scroll=new ScrollView(a);
  LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
  body.setPadding(a.d(20),a.d(22),a.d(20),a.d(30));scroll.addView(body,-1,-2);
  text(a,body,"Google 계정",26,Color.WHITE,18).setTypeface(Typeface.DEFAULT_BOLD);
  LinearLayout auth=card(a,body);
  state=text(a,auth,a.prefs().getBoolean(PREVIOUS,false)?"이전 연결 있음 · 권한 확인 필요":"연결 전",17,a.mint,8);
  state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  text(a,auth,"YouTube 읽기 권한으로 내 재생목록과 좋아요 표시한 영상, 선택한 영상의 정보를 조회합니다.",14,a.gray,16);
  progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);
  progress.setIndeterminate(true);progress.setVisibility(View.GONE);auth.addView(progress,-1,a.d(12));
  connect=action(a,auth,"Google 계정으로 계속",true);
  connect.setOnClickListener(v->start(a,""));
  lists=action(a,auth,"내 YouTube 재생목록",false);
  ((LinearLayout.LayoutParams)lists.getLayoutParams()).topMargin=a.d(10);
  lists.setOnClickListener(v->start(a,":library"));
  LinearLayout info=card(a,body);
  TextView diagnostics=text(a,info,"영상 정보 진단  ▾",16,a.mint,0);
  diagnostics.setGravity(Gravity.CENTER_VERTICAL);diagnostics.setMinHeight(a.d(32));
  LinearLayout details=new LinearLayout(a);details.setOrientation(LinearLayout.VERTICAL);
  info.addView(details,-1,-2);details.setVisibility(View.GONE);
  diagnostics.setOnClickListener(v->{
   boolean show=details.getVisibility()!=View.VISIBLE;
   details.setVisibility(show?View.VISIBLE:View.GONE);
   diagnostics.setText(show?"영상 정보 진단  ▴":"영상 정보 진단  ▾");
  });
  target=text(a,details,"",14,a.gray,12);target.setMaxLines(3);target.setEllipsize(android.text.TextUtils.TruncateAt.END);
  check=action(a,details,"계정으로 조회",false);
  check.setOnClickListener(v->start(a,selected(a)));
  detail=text(a,details,"",14,a.mint,0);detail.setPadding(0,a.d(12),0,0);
  detail.setVisibility(View.GONE);detail.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  text(a,body,"영상을 선택하면 이 앱에서 재생합니다. Google 계정은 목록과 영상 정보를 읽는 데 쓰입니다. 재생과 MP4 저장에 필요한 별도 인증은 처리하지 않습니다.",14,a.gray,12);
  text(a,body,"접근 토큰은 앱에 저장하지 않습니다. 권한은 Google 계정의 서드 파티 연결에서 해제할 수 있습니다.",13,a.gray,0);
  busy(false);
  return scroll;
 }
 private String selected(Main a){
  Tube.Clip c=a.modes.clip;
  return AccessCheck.target(c!=null&&c.localUri==null?c.id:null);
 }
 private String displayed;
 void opened(Main a){
  Tube.Clip c=a.modes.clip;
  String id=selected(a);
  if(!id.equals(displayed))detail.setVisibility(View.GONE);
  displayed=id;
  target.setText(c!=null&&c.localUri==null?"선택 영상 · "+c.title:"기준 영상 · Big Buck Bunny");
 }
 void save(Bundle b){if(awaitingGoogle)b.putString("awaitGoogle",pending);}
 void restore(Bundle b){
  if(b==null||!b.containsKey("awaitGoogle"))return;
  pending=b.getString("awaitGoogle");awaitingGoogle=true;
  state.setText("Google 승인 대기 중");busy(true);
 }
 private void busy(boolean value){
  progress.setVisibility(value?View.VISIBLE:View.GONE);
  connect.setEnabled(!value);connect.setAlpha(value?.65f:1f);
  lists.setEnabled(!value);lists.setAlpha(value?.65f:1f);
  check.setEnabled(!value&&approved);check.setAlpha(check.isEnabled()?1f:.5f);
 }
 private void start(Main a,String id){
  if(pending!=null)return;
  pending=id;busy(true);state.setText("Google 계정 확인 중…");detail.setVisibility(View.GONE);
  try{
   AuthorizationRequest request=AuthorizationRequest.builder().setRequestedScopes(Collections.singletonList(new Scope(READ))).build();
   Identity.getAuthorizationClient(a).authorize(request)
    .addOnSuccessListener(r->{
     if(a.isDestroyed()||a.isFinishing())return;
     if(!a.modes.inAccount){stop("탭을 이동하여 승인을 중단했습니다.");return;}
     if(!r.hasResolution()){use(a,r);return;}
     deferred=r.getPendingIntent();
     if(deferred==null){stop("Google 승인 창 정보를 받지 못했습니다 (NO_PROMPT).");return;}
     resume(a);
    }).addOnFailureListener(this::failed).addOnCanceledListener(this::cancel);
  }catch(RuntimeException e){failed(e);}
 }
 void resume(Main a){
  if(deferred==null||!a.isResumedForPlayback)return;
  if(!a.modes.inAccount){stop("탭을 이동하여 승인을 중단했습니다.");return;}
  PendingIntent prompt=deferred;deferred=null;
  try{
   awaitingGoogle=true;
   state.setText("Google 승인 대기 중…");
   a.startIntentSenderForResult(prompt.getIntentSender(),REQUEST,null,0,0,0);
  }catch(IntentSender.SendIntentException|RuntimeException e){
   stop("Google 승인 창을 열지 못했습니다 (PROMPT). 다시 시도하세요.");
  }
 }
 boolean result(Main a,int req,int code,Intent data){
  if(req!=REQUEST)return false;
  awaitingGoogle=false;
  if(pending==null){stop("연결 요청이 만료됐습니다 (STATE). 다시 시도하세요.");return true;}
  try{
   AuthorizationResult r=AccountData.readResult(code,Activity.RESULT_OK,
     data==null?null:()->Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data));
   if(r==null)stop(AccountData.noResult(code,data!=null));
   else use(a,r);
  }catch(Exception e){stop(AccountData.failure("승인 응답",status(e)));}
  return true;
 }
 private void use(Main a,AuthorizationResult r){
  String token=r.getAccessToken(),id=pending;
  if(id==null||token==null||token.isEmpty()||!r.getGrantedScopes().contains(READ)){
   stop("YouTube 읽기 권한을 받지 못했습니다.");return;
  }
  approved=true;state.setText("연결됨 · YouTube 읽기 권한 승인");
  connect.setText("연결 다시 확인");
  a.prefs().edit().putBoolean(PREVIOUS,true).apply();
  if(id.isEmpty()){pending=null;busy(false);return;}
  if(":library".equals(id)){
   pending=null;busy(false);
   if(a.isDestroyed()||a.isFinishing()||!a.modes.inAccount)return;
   library=new LibraryDialog(a,token,()->stop("Google 계정 승인을 다시 확인하세요 (401)."),()->library=null);
   library.show();return;
  }
  detail.setVisibility(View.VISIBLE);detail.setText("영상 정보 조회 중…");
  new Thread(()->{
   String message;
   try{message=AccountData.query(id,token);}
   catch(Exception e){message="영상 정보를 가져오지 못했습니다. 연결을 확인하세요.";}
   String result=message;
   a.runOnUiThread(()->{
    if(a.isDestroyed()||a.isFinishing())return;
    if(result.contains("(401)")){stop("Google 계정 승인을 다시 확인하세요.");return;}
    pending=null;busy(false);
    if(id.equals(displayed)){detail.setText(result);detail.setVisibility(View.VISIBLE);}
   });
  },"google-check").start();
 }
 private int status(Exception e){return e instanceof ApiException?((ApiException)e).getStatusCode():-1;}
 private void failed(Exception e){stop(AccountData.failure("승인 요청",status(e)));}
 private void cancel(){stop("Google 승인 요청이 완료되기 전에 종료됐습니다 (TASK).");}
 private void stop(String message){
  deferred=null;pending=null;awaitingGoogle=false;approved=false;
  state.setText(message);connect.setText("Google 계정으로 계속");busy(false);
 }
}

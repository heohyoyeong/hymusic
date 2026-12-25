package kr.moonwave.music;

import android.app.*;
import android.content.*;
import android.widget.*;
import java.util.Collections;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.*;

/** Deliberately scoped to the account test variant. */
final class AccountCheck {
 private static final int REQUEST=4173;
 private static final String READ="https://www.googleapis.com/auth/youtube.readonly";
 private String pending;
 void add(Main a,LinearLayout layout){
  Button check=new Button(a);check.setText("Google 계정으로 영상 정보 확인");
  layout.addView(check,-1,-2);
  check.setOnClickListener(v->{
   if(pending!=null){Toast.makeText(a,"이미 확인 중입니다",Toast.LENGTH_SHORT).show();return;}
   Tube.Clip clip=a.modes.clip;
   boolean selected=clip!=null&&clip.localUri==null;
   String id=AccessCheck.target(selected?clip.id:null);
   new AlertDialog.Builder(a).setTitle("Google 계정 연결 테스트")
    .setMessage((selected?"선택한 영상":"공개 기준 영상 Big Buck Bunny")+"의 플레이어 정보를 확인합니다. Google에서 YouTube 계정 읽기 권한을 요청합니다.\n\n토큰은 Google API에만 전송하고 앱에 저장하지 않습니다. 동의한 권한은 Google 계정에서 해제할 수 있습니다.\n\n이 테스트는 영상을 재생하거나 저장하지 않으며 사람 인증을 완료하지 않습니다.")
    .setPositiveButton("계정 선택 및 확인",(d,w)->start(a,id)).setNegativeButton("취소",null).show();
  });
 }
 private void start(Main a,String id){
  if(pending!=null)return;
  pending=id;
  try{
   AuthorizationRequest request=AuthorizationRequest.builder().setRequestedScopes(Collections.singletonList(new Scope(READ))).build();
   Identity.getAuthorizationClient(a).authorize(request)
    .addOnSuccessListener(r->{
     if(a.isDestroyed()||a.isFinishing())return;
     if(!a.isResumedForPlayback){pending=null;return;}
     if(!r.hasResolution()){use(a,r);return;}
     try{
      a.startIntentSenderForResult(r.getPendingIntent().getIntentSender(),REQUEST,null,0,0,0);
     }catch(Exception e){failed(a,e);}
    }).addOnFailureListener(e->failed(a,e)).addOnCanceledListener(()->pending=null);
  }catch(RuntimeException e){failed(a,e);}
 }
 boolean result(Main a,int req,int code,Intent data){
  if(req!=REQUEST)return false;
  if(pending==null||code!=Activity.RESULT_OK||data==null){pending=null;return true;}
  try{use(a,Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data));}
  catch(Exception e){failed(a,e);}
  return true;
 }
 private void use(Main a,AuthorizationResult r){
  String token=r.getAccessToken(),id=pending;
  if(id==null||token==null||token.isEmpty()||!r.getGrantedScopes().contains(READ)){
   done(a,"YouTube 읽기 권한을 받지 못했습니다.");return;
  }
  Toast.makeText(a,"Google 승인 완료 · 영상 정보 확인 중",Toast.LENGTH_SHORT).show();
  new Thread(()->{
   try{String message=AccountData.query(id,token);a.runOnUiThread(()->done(a,message));}
   catch(Exception e){a.runOnUiThread(()->done(a,"Google 승인 후 YouTube API 응답을 확인하지 못했습니다."));}
  },"google-check").start();
 }
 private void failed(Main a,Exception e){
  int status=e instanceof ApiException?((ApiException)e).getStatusCode():-1;
  done(a,status==10?"Google Cloud의 Android 앱 등록과 서명 지문을 확인하세요 (10).":"Google 계정 승인 실패 ("+status+")");
 }
 private void done(Main a,String message){
  pending=null;
  if(!a.isFinishing()&&!a.isDestroyed())new AlertDialog.Builder(a).setTitle("계정 테스트 결과").setMessage(message).setPositiveButton("닫기",null).show();
 }
}

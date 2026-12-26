package kr.moonwave.music;

import android.app.Dialog;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** The dialog owns a short-lived authorization. Only public video metadata goes to the in-app video list. */
final class LibraryDialog {
 private final Main a;
 private final Dialog dialog;
 private final Runnable expired,closed;
 private final TextView title,info,back,prev,next,retry;
 private final ListView list;
 private final List<YouTubeLibrary.Row> entries=new ArrayList<>();
 private Thread worker;
 private String token,section="",heading="내 YouTube 재생목록",page="",parentPage="";
 private int generation;
 private boolean loading;

 LibraryDialog(Main a,String token,Runnable expired,Runnable closed){
  this.a=a;this.token=token;this.expired=expired;this.closed=closed;
  LinearLayout root=new LinearLayout(a);
  root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(a.bg);
  root.setPadding(a.d(14),a.d(12),a.d(14),a.d(6));
  LinearLayout bar=a.line(root,false);
  back=action(bar,"‹ 목록",false);back.setOnClickListener(v->up());
  title=a.label(bar,heading,18,Color.WHITE,52,true);title.setTypeface(Typeface.DEFAULT_BOLD);
  info=new TextView(a);info.setTextColor(a.gray);info.setTextSize(14);
  info.setPadding(a.d(4),0,a.d(4),a.d(8));info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  root.addView(info,-1,-2);
  list=new ListView(a);list.setDividerHeight(a.d(1));
  root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
  list.setOnItemClickListener((p,v,i,id)->select(i));
  LinearLayout nav=a.line(root,false);
  prev=action(nav,"이전",true);next=action(nav,"다음",true);retry=action(nav,"재시도",true);
  retry.setOnClickListener(v->load(page));
  TextView close=action(nav,"닫기",true);close.setOnClickListener(v->dismiss());
  dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setContentView(root);
  dialog.setOnKeyListener((d,key,event)->{
   if(key!=KeyEvent.KEYCODE_BACK||section.isEmpty())return false;
   if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled())up();
   return true;
  });
  dialog.setOnDismissListener(d->{clear();closed.run();});
 }
 private TextView action(LinearLayout parent,String text,boolean flex){
  TextView t=a.label(parent,text,15,a.mint,50,flex);t.setGravity(Gravity.CENTER);
  t.setPadding(a.d(6),0,a.d(6),0);t.setMinWidth(a.d(52));
  return t;
 }
 void show(){
  dialog.show();
  Window window=dialog.getWindow();
  if(window!=null)window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,(int)(a.getResources().getDisplayMetrics().heightPixels*.82f));
  load("");
 }
 private void clear(){
  generation++;token=null;entries.clear();
  if(worker!=null){worker.interrupt();worker=null;}
 }
 void dismiss(){clear();dialog.dismiss();}
 private void up(){section="";heading="내 YouTube 재생목록";load(parentPage);}
 private void select(int i){
  if(loading||i<0||i>=entries.size()||token==null)return;
  YouTubeLibrary.Row item=entries.get(i);
  if(section.isEmpty()){
   parentPage=page;section=item.id;heading=item.title;load("");return;
  }
  List<Tube.Clip> clips=new ArrayList<>(entries.size());
  for(YouTubeLibrary.Row row:entries)clips.add(new Tube.Clip(row.id,row.title,row.subtitle));
  dismiss();
  a.modes.playAccountQueue(clips,i);
 }
 private void load(String cursor){
  if(token==null)return;
  final int key=++generation;
  if(worker!=null)worker.interrupt();
  final String target=section,access=token;
  page=cursor;loading=true;entries.clear();list.setAdapter(null);
  title.setText(heading);back.setVisibility(target.isEmpty()?View.GONE:View.VISIBLE);
  info.setText("계정에서 목록을 불러오는 중…");
  prev.setVisibility(View.GONE);next.setVisibility(View.GONE);retry.setVisibility(View.GONE);
  worker=new Thread(()->{
   try{
    YouTubeLibrary.Page result=AccountData.library(target,cursor,access);
    a.runOnUiThread(()->{if(current(key))display(result);});
   }catch(Exception error){
    int status=error instanceof AccountData.HttpError?((AccountData.HttpError)error).code:0;
    a.runOnUiThread(()->{if(current(key))failed(status);});
   }
  },"account-list");
  worker.start();
 }
 private boolean current(int key){
  return key==generation&&token!=null&&dialog.isShowing()&&!a.isDestroyed()&&!a.isFinishing();
 }
 private void failed(int status){
  worker=null;loading=false;
  if(status==401){dismiss();expired.run();return;}
  info.setText(status==403?"YouTube가 목록 접근을 거절했습니다 (403). 권한과 API 할당량을 확인하세요.":
   status==404?"재생목록이나 YouTube 채널을 찾을 수 없습니다 (404).":
   status==0?"목록을 가져올 수 없습니다. 인터넷 연결을 확인하세요.":"YouTube 목록 요청 실패 (HTTP "+status+")");
  retry.setVisibility(View.VISIBLE);
  if(section.isEmpty()&&page.isEmpty()){addLikes();render();}
 }
 private void addLikes(){entries.add(new YouTubeLibrary.Row(YouTubeLibrary.LIKES,"좋아요 표시한 영상","내가 좋아요를 누른 공개 영상"));}
 private void display(YouTubeLibrary.Page result){
  worker=null;loading=false;
  if(section.isEmpty()&&page.isEmpty())addLikes();
  entries.addAll(result.items);
  String text=section.isEmpty()?"재생목록을 선택하세요":entries.isEmpty()?"이 페이지에 공개 영상이 없습니다":"영상을 누르면 HyMusic에서 재생합니다";
  if(result.omitted>0)text+=" · 비공개 등 "+result.omitted+"개 제외";
  info.setText(text);
  if(!result.prev.isEmpty()){prev.setVisibility(View.VISIBLE);prev.setOnClickListener(v->load(result.prev));}
  if(!result.next.isEmpty()){next.setVisibility(View.VISIBLE);next.setOnClickListener(v->load(result.next));}
  render();
 }
 private void render(){
  final List<YouTubeLibrary.Row> rows=new ArrayList<>(entries);
  final boolean videos=!section.isEmpty();
  list.setAdapter(new BaseAdapter(){
   public int getCount(){return rows.size();}
   public Object getItem(int i){return rows.get(i);}
   public long getItemId(int i){return i;}
   public View getView(int i,View recycled,ViewGroup parent){
    YouTubeLibrary.Row item=rows.get(i);
    LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.VERTICAL);
    row.setPadding(a.d(10),a.d(12),a.d(10),a.d(12));
    boolean likes=YouTubeLibrary.LIKES.equals(item.id);
    if(likes)row.setBackground(a.shape(a.card,14));
    TextView name=new TextView(a);name.setText(item.title);name.setTextSize(16);
    name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);
    name.setTextColor(likes?a.mint:Color.WHITE);row.addView(name,-1,-2);
    boolean local=videos&&a.modes.localCopy(item.id)!=null;
    if(local||!item.subtitle.isEmpty()){
     String caption=local?"기기 저장 · "+item.subtitle:item.subtitle;
     TextView sub=a.label(row,caption,13,local?a.mint:a.gray,23,false);
     sub.setGravity(Gravity.BOTTOM);
    }
    return row;
   }
  });
 }
}

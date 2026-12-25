package kr.moonwave.music;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;

final class TraceDialog {
 static void show(Main a){
  LinearLayout layout=new LinearLayout(a);
  layout.setOrientation(LinearLayout.VERTICAL);
  layout.setPadding(a.d(16),a.d(8),a.d(16),0);
  TextView note=new TextView(a);
  note.setText("최근 120줄 · 기기에만 표시\n오류 직후 복사해 주세요. 검색어와 주소는 기록하지 않습니다.");
  note.setTextSize(13);note.setTextColor(a.gray);
  layout.addView(note,-1,-2);
  Button check=new Button(a);
  check.setText("YouTube 연결 확인");
  check.setOnClickListener(v->{
   Tube.Clip clip=a.modes.clip;
   AccessDialog.show(a,clip!=null&&clip.localUri==null?clip.id:null);
  });
  layout.addView(check,-1,-2);
  a.accountCheck.add(a,layout);
  ScrollView scroll=new ScrollView(a);
  scroll.setBackground(a.shape(a.bg,12));
  TextView text=new TextView(a);
  text.setTextColor(a.mint);text.setTypeface(Typeface.MONOSPACE);text.setTextSize(12);
  text.setPadding(a.d(10),a.d(10),a.d(10),a.d(10));
  scroll.addView(text,-1,-2);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,Math.min(a.d(380),a.getResources().getDisplayMetrics().heightPixels*42/100));
  lp.topMargin=a.d(12);layout.addView(scroll,lp);
  String version="?";
  try{version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}catch(Exception ignored){}
  String header="HyMusic "+version+" | NewPipe | Android API "+android.os.Build.VERSION.SDK_INT+"\n";
  Runnable refresh=()->{
   String log=Trace.report();
   text.setText(header+(log.isEmpty()?"기록이 없습니다.":log));
   scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
  };
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("진단 로그").setView(layout)
   .setPositiveButton("복사",null).setNegativeButton("닫기",null).setNeutralButton("지우기",null).show();
  Runnable poll=new Runnable(){
   String last=null;
   public void run(){
    if(!dialog.isShowing())return;
    String log=Trace.report();
    if(!log.equals(last)){last=log;refresh.run();}
    text.postDelayed(this,1000);
   }
  };
  dialog.setOnDismissListener(d->text.removeCallbacks(poll));
  dialog.getButton(-1).setOnClickListener(v->{
   String log=Trace.report();
   if(log.isEmpty()){Toast.makeText(a,"복사할 기록이 없습니다",0).show();return;}
   a.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("HyMusic",header+log));
   Toast.makeText(a,"진단 로그를 복사했습니다",0).show();
  });
  dialog.getButton(-3).setOnClickListener(v->{Trace.clear();refresh.run();});
  poll.run();
 }
}

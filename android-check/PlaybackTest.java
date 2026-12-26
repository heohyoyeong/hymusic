package kr.moonwave.music;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.Looper;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Local WebView events, fake video IDs and an inert picker. Never load media or a real account. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlaybackTest {
 private ActivityController<Main> controller;
 private Main a;
 private Modes modes;
 private final Tube.Clip c=new Tube.Clip("abcdefgh_01","Sample","locally generated test");
 private final Tube.Clip next=new Tube.Clip("abcdefgh_02","Second","Title");
 @Before public void open(){
  android.app.Application app=RuntimeEnvironment.getApplication();
  Player service=Robolectric.buildService(Player.class).create().get();
  shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,Player.class),service.onBind(new Intent()));
  controller=Robolectric.buildActivity(Main.class).setup();
  a=controller.get();modes=a.modes;
  modes.images.shutdownNow();modes.started=true;
  modes.select(true);
 }
 @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
 private void staysHere(){
  assertNull("Unexpected external activity",shadowOf(a).getNextStartedActivity());
  assertNull("Unexpected extractor request",modes.resolving);
 }
 private WebView embedded(Tube.Clip expected){
  staysHere();assertNotNull(modes.official);
  WebView web=modes.official.view();
  assertTrue(shadowOf(web).getLastLoadDataWithBaseURL().data.contains("videoId:'"+expected.id+"'"));
  return web;
 }
 private void event(WebView web,String title){
  web.getWebChromeClient().onReceivedTitle(web,title);
  shadowOf(Looper.getMainLooper()).idle();
  staysHere();
 }
 @Test public void embeddedPlayerAndTabPause(){
  modes.play(c);
  WebView web=embedded(c);
  assertTrue(web.getSettings().getJavaScriptEnabled());
  assertFalse(web.getSettings().getAllowFileAccess());
  assertFalse(web.getSettings().getAllowContentAccess());
  assertEquals("https://kr.moonwave.music/",shadowOf(web).getLastLoadDataWithBaseURL().baseUrl);
  event(web,"HY_READY");
  assertTrue(modes.status.getText().toString().contains("▶"));
  event(web,"HY_STATE_1");
  assertTrue(modes.status.getText().toString().contains("Sample"));
  modes.select(false);
  assertTrue(shadowOf(web).getLastEvaluatedJavascript().contains("pauseHy"));
  modes.select(true);modes.close();
  assertNull(modes.official);assertNull(web.getParent());staysHere();
 }
 @Test public void activityPauseResumeDoesNotSendVideoElsewhere(){
  modes.play(c);
  WebView web=embedded(c);
  event(web,"HY_STATE_1");
  controller.pause();
  assertTrue(shadowOf(web).getLastEvaluatedJavascript().contains("pauseHy"));
  controller.resume();
  assertSame(web,embedded(c));
  assertFalse(shadowOf(web).getLastEvaluatedJavascript().contains("playVideo("));
 }
 @Test public void oldExternalSearchPreferenceIsIgnored(){
  a.prefs().edit().putInt("videoPlayback",2).apply();
  modes.play(c);embedded(c);
 }
 @Test public void oldExternalLibraryPreferenceIsIgnored(){
  a.prefs().edit().putInt("libraryPlayback",2).apply();
  modes.playAccountVideo(c);embedded(c);
 }
 @Test public void accountPageKeepsAllClipsAndSelection(){
  modes.playAccountQueue(Arrays.asList(c,next),1);
  WebView previous=embedded(next);
  assertEquals(2,modes.list.getCount());
  modes.list.performItemClick(new android.view.View(a),0,0);
  assertNotSame(previous,embedded(c));
  assertNull(previous.getParent());assertEquals(2,modes.list.getCount());
 }
 @Test public void accountSelectionLeavesSavedOnlyMode(){
  modes.browse(true);
  modes.playAccountVideo(c);
  assertFalse(modes.savedOnly);assertTrue(modes.showing);
  assertEquals(1,modes.list.getCount());embedded(c);
 }
 @Test public void rejectedEmbedRetriesOnlyInsideApp(){
  modes.play(c);
  WebView first=embedded(c);
  event(first,"HY_ERROR_150");
  assertNull(first.getParent());
  assertTrue(modes.status.performClick());
  assertNotSame(first,embedded(c));
 }
 @Test public void networkFailureRetriesOnlyInsideApp(){
  modes.playAccountVideo(c);
  WebView first=embedded(c);
  modes.officialEvent(modes.playId,c,"NETWORK",-2);
  staysHere();
  assertTrue(modes.status.performClick());
  assertNotSame(first,embedded(c));
 }
 @Test public void staleEventAndTimeout(){
  modes.play(c);int first=modes.playId;
  modes.play(next);WebView second=embedded(next);
  modes.officialEvent(first,c,"ERROR",153);
  assertSame(second,embedded(next));
  shadowOf(Looper.getMainLooper()).idleFor(20,TimeUnit.SECONDS);
  staysHere();assertTrue(modes.status.performClick());embedded(next);
 }
 @Test public void fullscreenBackStaysOnTheSameVideo(){
  modes.play(c);WebView web=embedded(c);
  modes.expand(true);assertTrue(modes.full);
  assertTrue(modes.back());assertFalse(modes.full);
  assertSame(web,embedded(c));
 }
 @Test public void searchRetryUsesOnlyInAppResults(){
  // An exact watch URL exercises search's synchronous ID path. Thumbnails are disabled.
  modes.retryMessage(VideoLink.watch(c.id),"TIME",false);
  assertTrue(modes.status.performClick());
  staysHere();
  assertEquals(1,modes.list.getCount());
  modes.list.performItemClick(new android.view.View(a),0,0);
  embedded(c);
 }
 private boolean blocked(WebView web,boolean main,String url){
  WebResourceRequest req=new WebResourceRequest(){
   public Uri getUrl(){return Uri.parse(url);}
   public boolean isForMainFrame(){return main;}
   public boolean isRedirect(){return false;}
   public boolean hasGesture(){return true;}
   public String getMethod(){return "GET";}
   public Map<String,String> getRequestHeaders(){return Collections.emptyMap();}
  };
  boolean handled=web.getWebViewClient().shouldOverrideUrlLoading(web,req);
  shadowOf(Looper.getMainLooper()).idle();
  staysHere();
  return handled;
 }
 @Test public void topLevelLinksAndIntentSchemesStayBlocked(){
  modes.play(c);WebView web=embedded(c);
  assertTrue(blocked(web,true,VideoLink.watch(next.id)));
  assertTrue(blocked(web,true,"https://example.invalid/"));
  for(String url:new String[]{"intent://watch#Intent;scheme=https;end","market://details?id=test","vnd.youtube:abcdefgh_01"}){
   assertTrue(blocked(web,true,url));
   assertTrue(blocked(web,false,url));
  }
  assertFalse(blocked(web,false,"https://www.youtube.com/embed/"+c.id));
  assertSame(web,embedded(c));
 }
 @Test public void saveOnlyShowsConfirmation(){
  modes.playAccountVideo(c);modes.saveOptions(c);
  AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(dialog);assertTrue(dialog.isShowing());
  assertEquals("MP4 저장",shadowOf(dialog).getTitle().toString());
  assertNull(a.p.fetch);assertNull(a.p.ownedCopy);
  dialog.cancel();staysHere();
 }
 @Test public void pickOwnFileDoesNotRequestMediaOnCancel(){
  modes.play(c);a.pickOwnedVideo(c);
  org.robolectric.shadows.ShadowActivity.IntentForResult launch=shadowOf(a).getNextStartedActivityForResult();
  assertEquals(Intent.ACTION_OPEN_DOCUMENT,launch.intent.getAction());
  assertEquals("video/mp4",launch.intent.getType());
  a.onActivityResult(launch.requestCode,android.app.Activity.RESULT_CANCELED,null);
  assertNull(a.p.ownedCopy);assertNull(modes.resolving);assertTrue(a.p.list.isEmpty());
 }
 @Test public void storedCopyMatchesOnlySelectedVideo(){
  Player.Song song=new Player.Song(VideoLink.filename(c.title,c.id),"content://test/video1");
  a.p.list.add(song);
  assertSame(song,modes.localCopy(c.id));assertNull(modes.localCopy(next.id));
  staysHere();
 }
 @Test public void popupAndStorageOptionsNeverOpenBrowser(){
  modes.play(c);WebView web=embedded(c);
  assertFalse(web.getSettings().getJavaScriptCanOpenWindowsAutomatically());
  assertFalse(web.getWebChromeClient().onCreateWindow(web,false,true,android.os.Message.obtain()));
  modes.options.performClick();
  AlertDialog menu=ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(menu);assertTrue(menu.isShowing());
  assertEquals(3,menu.getListView().getCount());
  for(int i=0;i<3;i++){
   String label=menu.getListView().getItemAtPosition(i).toString();
   assertFalse(label.contains("YouTube 앱")||label.contains("브라우저")||label.contains("Studio"));
  }
  menu.dismiss();assertSame(web,embedded(c));
 }
 @Test public void timeoutAfterLeavingTabRearmsOnReturn(){
  modes.play(c);WebView web=embedded(c);
  event(web,"HY_STATE_3");
  modes.select(false);assertNull(modes.timer);
  modes.select(true);assertNotNull(modes.timer);
  shadowOf(Looper.getMainLooper()).idleFor(16,TimeUnit.SECONDS);
  assertTrue(modes.status.getText().toString().contains("다시 시도"));
  assertTrue(modes.status.performClick());
  assertNotSame(web,embedded(c));
 }
 @Test public void incomingShareOnlyPlaysAfterUserChoosesPlay(){
  Intent share=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,VideoLink.watch(c.id));
  a.receiveLink(share);
  shadowOf(Looper.getMainLooper()).idle();
  AlertDialog prompt=ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(prompt);assertTrue(prompt.isShowing());assertNull(modes.official);staysHere();
  prompt.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  shadowOf(Looper.getMainLooper()).idle();
  embedded(c);
 }
 @Test public void saveSharedLinkOffersOnlyConfirmation(){
  a.openVideoLink(c.id,true);
  AlertDialog prompt=ShadowAlertDialog.getLatestAlertDialog();
  assertEquals("MP4 저장",shadowOf(prompt).getTitle().toString());
  assertEquals("저장",prompt.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
  assertFalse(prompt.getButton(AlertDialog.BUTTON_NEUTRAL).isShown());
  prompt.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
  shadowOf(Looper.getMainLooper()).idle();
  assertNull(a.p.ownedCopy);assertNull(a.p.fetch);staysHere();
 }
}

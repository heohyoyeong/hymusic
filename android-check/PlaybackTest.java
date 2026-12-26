package kr.moonwave.music;

import android.content.*;
import android.os.Looper;
import android.webkit.WebView;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Synthetic IDs, WebView and activity intents only. No video or account traffic. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
@LooperMode(LooperMode.Mode.PAUSED)
public class PlaybackTest {
 public static class Host extends Main {
  boolean appMissing,browserMissing;
  @Override public void startActivity(Intent intent,android.os.Bundle extras){
   if(appMissing&&"com.google.android.youtube".equals(intent.getPackage()))throw new ActivityNotFoundException();
   if(browserMissing&&intent.getPackage()==null&&Intent.ACTION_VIEW.equals(intent.getAction()))throw new ActivityNotFoundException();
   super.startActivity(intent,extras);
  }
 }
 private ActivityController<Host> controller;
 private Main a;
 private Modes modes;
 private final Tube.Clip c=new Tube.Clip("abcdefgh_01","Sample","locally generated test");
 @Before public void open(){
  android.app.Application app=RuntimeEnvironment.getApplication();
  Player service=Robolectric.buildService(Player.class).create().get();
  shadowOf(app).setComponentNameAndServiceForBindService(new ComponentName(app,Player.class),service.onBind(new Intent()));
  controller=Robolectric.buildActivity(Host.class).setup();
  a=controller.get();modes=a.modes;
  modes.images.shutdownNow();modes.started=true;
  modes.select(true);
 }
 @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
 @Test public void embeddedPlayerAndTabPause(){
  modes.play(c);
  assertNotNull(modes.official);
  assertNull(modes.resolving);
  WebView web=modes.official.view();
  assertTrue(web.getSettings().getJavaScriptEnabled());
  assertFalse(web.getSettings().getAllowFileAccess());
  assertFalse(web.getSettings().getAllowContentAccess());
  assertEquals("https://kr.moonwave.music/",shadowOf(web).getLastLoadDataWithBaseURL().baseUrl);
  assertTrue(shadowOf(web).getLastLoadDataWithBaseURL().data.contains("videoId:'abcdefgh_01'"));
  web.getWebChromeClient().onReceivedTitle(web,"HY_READY");
  shadowOf(Looper.getMainLooper()).idle();
  assertTrue(modes.status.getText().toString().contains("▶"));
  web.getWebChromeClient().onReceivedTitle(web,"HY_STATE_1");
  shadowOf(Looper.getMainLooper()).idle();
  assertTrue(modes.status.getText().toString().contains("Sample"));
  modes.select(false);
  assertTrue(shadowOf(web).getLastEvaluatedJavascript().contains("pauseHy"));
  modes.select(true);modes.close();
  assertNull(modes.official);assertNull(web.getParent());
 }
 @Test public void officialAccountWithoutExtractor(){
  modes.playAccountVideo(c);
  Intent opened=shadowOf(a).getNextStartedActivity();
  assertNotNull(opened);
  assertEquals(Intent.ACTION_VIEW,opened.getAction());
  assertEquals("com.google.android.youtube",opened.getPackage());
  assertEquals("https://www.youtube.com/watch?v=abcdefgh_01",opened.getDataString());
  assertNull(modes.resolving);assertNull(modes.official);assertNull(modes.player);
 }
 @Test public void rejectedEmbedKeepsAccountChoice(){
  modes.play(c);
  WebView web=modes.official.view();
  web.getWebChromeClient().onReceivedTitle(web,"HY_ERROR_150");
  shadowOf(Looper.getMainLooper()).idle();
  assertNull(modes.official);assertNull(modes.resolving);
  assertTrue(modes.status.getText().toString().contains("YouTube 앱"));
  modes.status.performClick();
  assertEquals(VideoLink.watch(c.id),shadowOf(a).getNextStartedActivity().getDataString());
 }
 @Test public void switchWithoutAnonymousRetry(){
  modes.play(c);modes.accountApp.performClick();
  assertNull(modes.official);assertNull(modes.resolving);
  assertEquals(VideoLink.watch(c.id),shadowOf(a).getNextStartedActivity().getDataString());
  modes.inApp.performClick();assertNotNull(modes.official);
  assertEquals(PlaybackRoute.EMBED,modes.preference(null));
  modes.expand(true);assertTrue(modes.full);modes.back();assertFalse(modes.full);
 }
 @Test public void searchUsesFixedDestination(){
  assertTrue(YouTubeActions.search(a,"one & second?x=y"));
  android.net.Uri uri=shadowOf(a).getNextStartedActivity().getData();
  assertEquals("www.youtube.com",uri.getHost());assertEquals("/results",uri.getPath());
  assertEquals("one & second?x=y",uri.getQueryParameter("search_query"));
 }
 @Test public void staleEventAndTimeout(){
  modes.play(c);int first=modes.playId;
  Tube.Clip next=new Tube.Clip("abcdefgh_02","Second","Title");
  modes.play(next);
  modes.officialEvent(first,c,"ERROR",153);
  assertNotNull(modes.official);
  shadowOf(Looper.getMainLooper()).idleFor(19,TimeUnit.SECONDS);
  assertTrue(modes.status.getText().toString().contains("YouTube 앱"));
  modes.status.performClick();
  assertEquals(VideoLink.watch(next.id),shadowOf(a).getNextStartedActivity().getDataString());
 }
 @Test public void missingAppOpensBrowserOnlyWithWatchUrl(){
  controller.get().appMissing=true;
  modes.playAccountVideo(c);
  Intent next=shadowOf(a).getNextStartedActivity();
  assertNotNull(next);assertNull(next.getPackage());
  assertEquals(VideoLink.watch(c.id),next.getDataString());
  assertTrue(next.hasExtra("android.support.customtabs.extra.SESSION"));
  assertFalse(next.hasExtra("Authorization"));assertFalse(next.hasExtra("Cookie"));
  assertNull(modes.resolving);
 }
 @Test public void noExternalActivityOffersOfficialRetry(){
  controller.get().appMissing=true;controller.get().browserMissing=true;
  modes.playAccountVideo(c);
  assertNull(modes.resolving);assertNull(modes.official);
  assertTrue(modes.status.getText().toString().contains("앱 내 재생"));
  modes.status.performClick();
  assertNotNull(modes.official);
 }
 @Test public void pickOwnFileDoesNotRequestMediaOnCancel(){
  modes.play(c);a.pickOwnedVideo(c);
  org.robolectric.shadows.ShadowActivity.IntentForResult launch=shadowOf(a).getNextStartedActivityForResult();
  assertEquals(Intent.ACTION_OPEN_DOCUMENT,launch.intent.getAction());
  assertEquals("video/mp4",launch.intent.getType());
  a.onActivityResult(launch.requestCode,android.app.Activity.RESULT_CANCELED,null);
  assertNull(a.p.ownedCopy);assertNull(modes.resolving);assertTrue(a.p.list.isEmpty());
 }
 @Test public void storedCopyWinsOverNetwork(){
  Player.Song song=new Player.Song(VideoLink.filename(c.title,c.id),"content://test/video1");
  a.p.list.add(song);
  assertSame(song,modes.localCopy(c.id));
  assertNull(modes.localCopy("abcdefgh_22"));
  assertEquals(PlaybackRoute.LOCAL,PlaybackRoute.choose(modes.localCopy(c.id)!=null,true,PlaybackRoute.ACCOUNT));
 }
}

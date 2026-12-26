package kr.moonwave.music;

import android.content.Intent;
import android.net.Uri;
import androidx.browser.customtabs.CustomTabsIntent;

/** Only explicit user actions open canonical YouTube destinations. Each destination uses its own login. */
final class YouTubeActions {
 private static final String APP="com.google.android.youtube", STUDIO="com.google.android.apps.youtube.creator";
 static boolean watch(Main a,String id){
  return youtube(a,Uri.parse(VideoLink.watch(id)));
 }
 static boolean search(Main a,String query){
  Uri uri=Uri.parse("https://www.youtube.com/");
  if(!query.isEmpty())uri=uri.buildUpon().appendPath("results").appendQueryParameter("search_query",query).build();
  return youtube(a,uri);
 }
 private static boolean youtube(Main a,Uri uri){
  try{
   a.startActivity(new Intent(Intent.ACTION_VIEW,uri).setPackage(APP));
   return true;
  }catch(android.content.ActivityNotFoundException|SecurityException unavailable){
   return browser(a,uri);
  }
 }
 static boolean studio(Main a){
  try{
   Intent intent=a.getPackageManager().getLaunchIntentForPackage(STUDIO);
   if(intent!=null){a.startActivity(intent);return true;}
  }catch(android.content.ActivityNotFoundException|SecurityException unavailable){}
  return browser(a,Uri.parse("https://studio.youtube.com/"));
 }
 private static boolean browser(Main a,Uri uri){
  try{
   CustomTabsIntent tab=new CustomTabsIntent.Builder().setShowTitle(true).build();
   tab.intent.putExtra(Intent.EXTRA_REFERRER,Uri.parse("android-app://"+a.getPackageName()));
   tab.launchUrl(a,uri);
   return true;
  }catch(android.content.ActivityNotFoundException|SecurityException unavailable){
   return false;
  }
 }
}

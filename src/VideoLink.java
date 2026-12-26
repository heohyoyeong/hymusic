package kr.moonwave.music;
import java.net.URI;
import java.util.Locale;
import java.util.regex.*;

final class VideoLink {
 static String id(String input) {
  Matcher m=Pattern.compile("https?://[^\\s]+",Pattern.CASE_INSENSITIVE).matcher(input);
  if(!m.find())return null;
  try{
   URI url=URI.create(m.group());
   String host=url.getHost().toLowerCase(Locale.ROOT);
   String path=url.getPath();
   String id=null;
   if(host.equals("youtu.be"))id=path.substring(1).split("/")[0];
   else if(host.equals("youtube.com")||host.endsWith(".youtube.com")){
    if(path.equals("/watch")){
     for(String part:url.getQuery().split("&"))if(part.startsWith("v="))id=part.substring(2);
    }else if(path.matches("/(shorts|live|embed)/.*"))id=path.split("/")[2];
   }
   return id!=null&&id.matches("[a-zA-Z0-9_-]{11}")?id:null;
  }catch(RuntimeException e){return null;}
 }
 static String watch(String id){
  if(!id.matches("[a-zA-Z0-9_-]{11}"))throw new IllegalArgumentException();
  return "https://www.youtube.com/watch?v="+id;
 }
 static String filename(String name,String id){
  watch(id);
  String safe=name.replaceAll("[^\\p{L}\\p{N} ._-]","_").replaceFirst("^[. ]+","").trim();
  if(safe.codePointCount(0,safe.length())>56)safe=safe.substring(0,safe.offsetByCodePoints(0,56));
  return (safe.isEmpty()?"Video":safe)+" ["+id+"].mp4";
 }
}

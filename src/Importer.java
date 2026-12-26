package kr.moonwave.music;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.*;
import java.io.*;

final class Importer {
 static Player.Song copy(Context context,Uri source,String folder)throws Exception {
  ContentResolver resolver=context.getContentResolver();
  String name=source.getLastPathSegment();
  long size=-1;
  try(Cursor c=resolver.query(source,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
   if(c!=null&&c.moveToFirst()){
    if(!c.isNull(0))name=c.getString(0);
    if(!c.isNull(1))size=c.getLong(1);
   }
  }
  if(name==null||name.isEmpty())name="Audio";
  name=name.replace('/','_').replace((char)92,'_');
  String type=resolver.getType(source);
  if(type==null)type="audio/mpeg";
  return write(context,folder,name,type,size,resolver.openInputStream(source));
 }
 static Player.Song download(Context context,Uri source,String folder)throws Exception {
  java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL(source.toString()).openConnection();
  c.setConnectTimeout(15000);c.setReadTimeout(30000);
  try{
   if(c.getResponseCode()!=200||!"https".equals(c.getURL().getProtocol()))throw new IOException();
   String type=c.getContentType();
   if(type==null)type="";
   type=type.split(";")[0].trim().toLowerCase(java.util.Locale.ROOT);
   String name=source.getLastPathSegment();
   if(name==null||name.isEmpty())name="HyMusic";
   name=name.replaceAll("[^\\p{L}\\p{N}._ -]","_");
   if(name.length()>65)name=name.substring(name.length()-65);
   if(type.equals("application/octet-stream")){
    if(name.toLowerCase().endsWith(".mp4"))type="video/mp4";
    if(name.toLowerCase().endsWith(".mp3"))type="audio/mpeg";
   }
   String ext=type.equals("video/mp4")?".mp4":type.equals("audio/mpeg")?".mp3":type.equals("audio/mp4")?".m4a":null;
   if(ext==null)throw new IOException();
   if(!name.toLowerCase().endsWith(ext))name+=ext;
   return write(context,folder,name,type,c.getContentLengthLong(),c.getInputStream());
  }finally{c.disconnect();}
 }
 static Player.Song write(Context context,String folder,String name,String type,long size,InputStream input)throws Exception{
  ContentResolver resolver=context.getContentResolver();
  Uri out=null;
  File file=null;
  try(InputStream in=input){
   if(in==null)throw new IOException();
   if(folder.isEmpty()){
    File dir=new File(context.getFilesDir(),"Music");
    if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
    file=File.createTempFile("track_",type.startsWith("video/")?".mp4":".audio",dir);
    out=Uri.fromFile(file);
   }else{
    Uri tree=Uri.parse(folder);
    Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
    out=DocumentsContract.createDocument(resolver,parent,type,name);
    if(out==null)throw new IOException();
   }
   long total=0;
   try(OutputStream dest=resolver.openOutputStream(out,"w")){
    if(dest==null)throw new IOException();
    byte[] buffer=new byte[65536];
    for(int n;(n=in.read(buffer))!=-1;){
     if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
     dest.write(buffer,0,n);total+=n;
    }
   }
   if(total==0||size>0&&total!=size)throw new IOException();
   return new Player.Song(name,out.toString());
  }catch(Exception e){
   if(file!=null)file.delete();
   else if(out!=null)try{DocumentsContract.deleteDocument(resolver,out);}catch(Exception ignored){}
   throw e;
  }
 }

 static java.util.List<Player.Song> scan(Context ctx,String folder)throws Exception{
  Uri tree=Uri.parse(folder);
  Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
  java.util.List<Player.Song> found=new java.util.ArrayList<>();
  try(Cursor c=ctx.getContentResolver().query(children,new String[]{"document_id","_display_name","mime_type","_size"},null,null,null)){
   if(c==null)throw new IOException();
   while(c.moveToNext()){
    String name=c.getString(1),type=c.getString(2);
    if(name==null||name.startsWith(".")||!c.isNull(3)&&c.getLong(3)==0)continue;
    if(!name.matches("(?i).+[.](mp4|mp3|m4a|ogg|opus|flac|wav|webm|mkv|aac|3gp|m4v)")||DocumentsContract.Document.MIME_TYPE_DIR.equals(type))continue;
    found.add(new Player.Song(name,DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0)).toString()));
   }
  }
  return found;
 }
}

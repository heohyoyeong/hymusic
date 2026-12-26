package kr.moonwave.music;

import android.content.Context;
import android.media.MediaExtractor;
import android.net.Uri;
import java.io.*;

/** Link a user-picked MP4 to a selected video, without editing the original. */
final class OwnedVideo {
 static Player.Song copy(Context context,Uri uri,String folder,Tube.Clip clip)throws Exception{
  VideoLink.watch(clip.id);
  if(uri==null||!"content".equals(uri.getScheme()))throw new IOException();
  String name=VideoLink.filename(clip.title,clip.id);
  File file=File.createTempFile("local-video-",".mp4",context.getCacheDir());
  try{
   try(android.content.res.AssetFileDescriptor asset=context.getContentResolver().openAssetFileDescriptor(uri,"r")){
    if(asset==null)throw new IOException();
    long length=asset.getLength();
    try(InputStream input=asset.createInputStream();FileOutputStream out=new FileOutputStream(file)){
     Mp4Header.copy(input,out,length);
    }
   }
   try(DataInputStream data=new DataInputStream(new FileInputStream(file))){
    if(!Mp4Header.valid(data,file.length()))throw new IOException();
   }
   MediaExtractor extractor=new MediaExtractor();
   try{
    extractor.setDataSource(file.getAbsolutePath());
    int track=Tube.track(extractor,"video/");
    extractor.selectTrack(track);
    if(extractor.getSampleTime()<0)throw new IOException();
   }finally{extractor.release();}
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
   return Importer.write(context,folder,name,"video/mp4",file.length(),new FileInputStream(file));
  }finally{file.delete();}
 }
}

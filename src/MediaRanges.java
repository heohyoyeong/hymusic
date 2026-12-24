package kr.moonwave.music;
import android.net.Uri;
import androidx.media3.datasource.*;
import java.io.IOException;

final class MediaRanges extends BaseDataSource {
 private final StreamInfo track;
 private final Trace trace;
 private final Trace.Step type;
 private RangeReader reader;
 private Uri uri;
 private long bytes;
 MediaRanges(StreamInfo track,Trace trace,Trace.Step type){
  super(true);this.track=track;this.trace=trace;this.type=type;
 }
 @Override public long open(DataSpec spec)throws IOException{
  transferInitializing(spec);
  bytes=0;
  try{
   reader=new RangeReader(track.url,track.headers);
   long available=reader.open(spec.position,spec.length);
   trace.track(type,Trace.Step.HTTP,reader.responseCode);
   uri=spec.uri;
   transferStarted(spec);
   return available;
  }catch(IOException e){trace.trackError(type,e);throw e;}
 }
 @Override public int read(byte[] buf,int off,int len)throws IOException{
  try{
   int n=reader.read(buf,off,len);
   if(n>0){
    if(bytes==0)trace.track(type,Trace.Step.FIRST_BYTES,n);
    bytes+=n;bytesTransferred(n);
   }
   return n;
  }catch(IOException e){trace.trackError(type,e);throw e;}
 }
 @Override public Uri getUri(){return uri;}
 @Override public void close(){
  if(reader!=null){reader.close();reader=null;}
  if(uri!=null){trace.track(type,Trace.Step.BYTES,bytes);uri=null;transferEnded();}
 }
}

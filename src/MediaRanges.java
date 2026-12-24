package kr.moonwave.music;
import android.net.Uri;
import androidx.media3.datasource.*;
import java.io.IOException;

final class MediaRanges extends BaseDataSource {
 private final StreamInfo track;
 private RangeReader reader;
 private Uri uri;
 MediaRanges(StreamInfo track){super(true);this.track=track;}
 @Override public long open(DataSpec spec)throws IOException{
  transferInitializing(spec);
  reader=new RangeReader(track.url,track.headers);
  long available=reader.open(spec.position,spec.length);
  uri=spec.uri;
  transferStarted(spec);
  return available;
 }
 @Override public int read(byte[] buf,int off,int len)throws IOException{
  int n=reader.read(buf,off,len);
  if(n>0)bytesTransferred(n);
  return n;
 }
 @Override public Uri getUri(){return uri;}
 @Override public void close(){
  if(reader!=null){reader.close();reader=null;}
  if(uri!=null){uri=null;transferEnded();}
 }
}

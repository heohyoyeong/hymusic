package kr.moonwave.music;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicReference;

public class DownloadWatchTest {
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  Path dir=Files.createTempDirectory("transfer-test");
  Path part=dir.resolve("source.mp4.part"),meta=dir.resolve("metadata.tmp");
  try{
   AtomicReference<String> label=new AtomicReference<>();
   Trace.clear();
   Trace log=new Trace(Trace.Job.DOWNLOAD);log.mark(Trace.Step.FETCH);
   DownloadWatch watch=new DownloadWatch(dir.toFile(),log,label::set);
   try{
    check(label.get().startsWith("응답 대기"));
    Files.write(part,new byte[4096]);Files.write(meta,new byte[30]);
    watch.sample();
    check(label.get().equals("수신 4 KiB"));
    check(Trace.report().contains("DOWNLOAD FIRST_BYTES 4096"));
    check(!Trace.report().contains("source."));
    check(DownloadWatch.label(99,1572864).equals("수신 1.5 MiB"));
    Thread other=new Thread(watch::cancel);
    other.start();
    try{Thread.sleep(1500);throw new AssertionError();}catch(InterruptedException ok){}
    other.join();
    check(watch.cancelled());watch.sample();check(label.get().equals("취소 중…"));
   }finally{watch.close();}
   DownloadWatch completed=new DownloadWatch(dir.toFile(),log,label::set);
   completed.close();completed.cancel();check(!completed.cancelled()&&!Thread.interrupted());
   check(Trace.report().contains("DOWNLOAD ELAPSED_MS"));
   System.out.println("Download wait, byte counts, redaction, cancellation and late taps passed");
  }finally{Files.deleteIfExists(part);Files.deleteIfExists(meta);Files.deleteIfExists(dir);}
 }
}

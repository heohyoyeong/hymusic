package kr.moonwave.music;

import java.io.File;
import java.util.Locale;
import java.util.function.Consumer;

/** Observe only this job's temporary files. Never log filenames or engine output. */
final class DownloadWatch implements AutoCloseable {
 private final Thread worker=Thread.currentThread();
 private final Thread monitor;
 private final File folder;
 private final Consumer<String> display;
 private final Trace log;
 private final long start=System.nanoTime();
 private boolean closed,cancelled;
 private long nextLog=15;
 private boolean received;

 DownloadWatch(File folder,Trace log,Consumer<String> display){
  this.folder=folder;this.log=log;this.display=display;
  monitor=new Thread(()->{
   try{
    while(!Thread.currentThread().isInterrupted()){
     Thread.sleep(1000);
     sample();
    }
   }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
  },"download-progress");
  sample();monitor.start();
 }
 static long bytes(File folder){
  long sum=0;
  File[] files=folder.listFiles();
  if(files!=null)for(File f:files){
   String name=f.getName();
   if(name.startsWith("source.")&&f.isFile())sum+=f.length();
  }
  return sum;
 }
 static String label(long seconds,long size){
  if(size==0)return "응답 대기 "+seconds+"초";
  if(size<1048576)return "수신 "+Math.max(1,size/1024)+" KiB";
  return String.format(Locale.ROOT,"수신 %.1f MiB",size/1048576d);
 }
 void sample(){
  long size=bytes(folder);
  long seconds=(System.nanoTime()-start)/1000000000L;
  synchronized(this){
   if(closed||cancelled)return;
   display.accept(label(seconds,size));
   if(!received&&size>0){received=true;log.value(Trace.Step.FIRST_BYTES,size);}
   if(seconds>=nextLog){
    nextLog=seconds+15;
    log.value(Trace.Step.ELAPSED_MS,seconds*1000);
    log.value(Trace.Step.BYTES,size);
   }
  }
 }
 synchronized void cancel(){
  if(closed||cancelled)return;
  cancelled=true;
  display.accept("취소 중…");
  worker.interrupt();
 }
 synchronized boolean cancelled(){return cancelled;}
 public synchronized void close(){
  closed=true;monitor.interrupt();
  log.value(Trace.Step.ELAPSED_MS,(System.nanoTime()-start)/1000000);
 }
}

package kr.moonwave.music;
import java.io.*;
final class Mp4Header {
 static long copy(InputStream in,OutputStream out,long expected)throws IOException{
  long bytes=0;
  byte[] buffer=new byte[65536];
  for(int n;(n=in.read(buffer))!=-1;){
   if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
   out.write(buffer,0,n);bytes+=n;
  }
  if(bytes==0||expected>=0&&expected!=bytes)throw new IOException("Incomplete file");
  return bytes;
 }
 static boolean valid(DataInputStream data,long length)throws IOException{
  if(length<16)return false;
  long size=Integer.toUnsignedLong(data.readInt());
  if(data.readInt()!=0x66747970)return false; // ftyp
  long header=8;
  if(size==1){size=data.readLong();header=16;}
  if(size<header+8||size>length||size>65536||size%4!=0)return false;
  int major=data.readInt();
  data.readInt(); // minor version
  if(mp4(major))return true;
  for(long i=header+8;i<size;i+=4)if(mp4(data.readInt()))return true;
  return false;
 }
 private static boolean mp4(int brand){
  return brand==0x69736f6d||brand==0x6d703431||brand==0x6d703432||brand==0x61766331||
   brand==0x4d345620||brand==0x64617368||brand>=0x69736f32&&brand<=0x69736f39;
 }
}

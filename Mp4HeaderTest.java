package kr.moonwave.music;
import java.io.*;
public class Mp4HeaderTest {
 static void check(boolean ok,int... fields)throws Exception{
  ByteArrayOutputStream buf=new ByteArrayOutputStream();
  DataOutputStream out=new DataOutputStream(buf);
  for(int field:fields)out.writeInt(field);
  if(Mp4Header.valid(new DataInputStream(new ByteArrayInputStream(buf.toByteArray())),buf.size())!=ok)throw new AssertionError();
 }
 public static void main(String[] args)throws Exception{
  int type=0x66747970,isom=0x69736f6d;
  check(true,16,type,isom,1);check(true,16,type,0x6d703432,0);
  check(true,20,type,1,2,isom);check(true,1,type,0,24,isom,0);
  check(false,16,type,0x71742020,0);check(false,20,type,isom,0);
  check(false,12,type,isom);check(false,16,0,isom,0);
  check(false,0,type,isom,0);check(false,1,type,0,24);
  check(false,16,type,0,isom);check(false,16,type,0x4d344120,0);
  byte[] bytes=new byte[200011];new java.util.Random(5).nextBytes(bytes);
  ByteArrayOutputStream dest=new ByteArrayOutputStream();
  Mp4Header.copy(new ByteArrayInputStream(bytes),dest,bytes.length);
  if(!java.util.Arrays.equals(bytes,dest.toByteArray()))throw new AssertionError();
  Mp4Header.copy(new ByteArrayInputStream(bytes),dest,-1);
  try{Mp4Header.copy(new ByteArrayInputStream(bytes),dest,bytes.length+1);throw new AssertionError();}
  catch(IOException expected){}
  try{Mp4Header.copy(new ByteArrayInputStream(new byte[0]),dest,-1);throw new AssertionError();}
  catch(IOException expected){}
  Thread.currentThread().interrupt();
  try{Mp4Header.copy(new ByteArrayInputStream(bytes),dest,-1);throw new AssertionError();}
  catch(InterruptedIOException expected){}finally{Thread.interrupted();}
  System.out.println("17 MP4 header, copy and cancellation checks passed");
 }
}

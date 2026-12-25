package kr.moonwave.music;

import java.io.IOException;
import java.net.SocketTimeoutException;
import org.schabi.newpipe.extractor.exceptions.*;

public final class AccessCheckTest {
 private static int tests;
 static void check(boolean value){if(!value)throw new AssertionError("Check "+(tests+1));tests++;}
 public static void main(String[] args)throws Exception{
  check(AccessCheck.target(null).equals(AccessCheck.SAMPLE));
  check(AccessCheck.target("").equals(AccessCheck.SAMPLE));
  check(AccessCheck.target("AbcdE-_1234").equals("AbcdE-_1234"));
  try{AccessCheck.target("https://example.org");throw new AssertionError();}
  catch(IllegalArgumentException ok){tests++;}
  StreamInfo.Catalog catalog=new StreamInfo.Catalog("sample");
  check(!AccessCheck.formats(catalog).playable&&!AccessCheck.formats(catalog).savable);
  catalog.video("https://example.org/v",480,false);
  check(!AccessCheck.formats(catalog).playable);
  catalog.audio("https://example.org/a",128,true);
  AccessCheck.Result ok=AccessCheck.formats(catalog);
  check(ok.playable&&ok.savable);
  AccessCheck.Result human=AccessCheck.failed(new SignInConfirmNotBotException("token=secret"));
  check(Trace.reason(new AgeRestrictedContentException("secret")).equals("AGE"));
  check(Trace.reason(new ReCaptchaException("challenge","https://example.org")).equals("HUMAN"));
  AccessCheck.Result net=AccessCheck.failed(new SocketTimeoutException());
  check(human.error.equals("HUMAN")&&!human.description().contains("secret"));
  check(AccessCheck.compare(human,human).contains("두 영상 모두 사람 확인"));
  check(AccessCheck.compare(human,ok).contains("기준 영상은 조회"));
  check(AccessCheck.compare(net,net).contains("연결에 실패"));
  check(AccessCheck.compare(ok,ok).contains("별도 확인"));
  check(AccessCheck.compare(ok,null).contains("별도 확인"));
  check(AccessCheck.compare(ok,net).contains("선택 영상만"));
  check(AccessCheck.compare(net,null).contains("연결하지 못"));
  Trace.clear();
  Trace log=new Trace(Trace.Job.PROBE);
  log.failAt(Trace.Step.SELECTED,new IOException("captcha token=secret"));
  log.track(Trace.Step.REFERENCE,Trace.Step.PLAY_FORMAT,1);
  check(Trace.report().contains("PROBE SELECTED FAIL HUMAN"));
  check(Trace.report().contains("REFERENCE PLAY_FORMAT 1"));
  check(!Trace.report().contains("secret")&&!Trace.report().contains(AccessCheck.SAMPLE));
  System.out.println(tests+" access checks passed");
 }
}

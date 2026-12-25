package kr.moonwave.music;

/** A format listing is not proof that a stream can be opened or saved. */
final class AccessCheck {
 static final String SAMPLE="aqz-KE-bpKQ";
 static final class Result {
  final boolean playable,savable;
  final String error;
  private Result(boolean canPlay,boolean canSave,String code){
   playable=canPlay;savable=canSave;error=code;
  }
  String description(){
   if(error==null)return "재생 형식 "+(playable?"있음":"없음")+" · 저장 형식 "+(savable?"있음":"없음");
   String detail=NativePolicy.explanation(error);
   if(detail!=null)return detail+" ("+error+")";
   if(networkError())return "연결 확인 필요 ("+error+")";
   if("FORMAT".equals(error))return "지원 형식 없음";
   return "조회 실패 ("+error+")";
  }
  boolean networkError(){
   return "TIME".equals(error)||"NET".equals(error)||"DNS".equals(error)||"TLS".equals(error);
  }
 }
 static Result failed(Throwable e){return new Result(false,false,Trace.reason(e));}
 static String target(String selected){
  if(selected==null||selected.isEmpty())return SAMPLE;
  VideoLink.watch(selected); // validate, never accept an arbitrary URL
  return selected;
 }
 static Result formats(StreamInfo.Catalog info){
  return new Result(info.select(false).length>0,info.select(true).length>0,null);
 }
 static String compare(Result selected,Result sample){
  if(sample==null){
   if(selected.error==null)return "형식 목록을 받았습니다. 실제 재생과 저장은 별도 확인이 필요합니다.";
   if(selected.networkError())return "기준 영상의 서버에 연결하지 못했습니다.";
   return "기준 영상에도 접근 제한이나 조회 오류가 있습니다.";
  }
  if("HUMAN".equals(selected.error)&&"HUMAN".equals(sample.error))
   return "두 영상 모두 사람 확인을 요구합니다. 이 결과만으로 VPN이 원인인지 판단할 수 없습니다.";
  if(selected.networkError()&&sample.networkError())
   return "두 영상 모두 연결에 실패했습니다. 현재 네트워크와 YouTube 연결을 확인하세요.";
  if(selected.error!=null&&sample.error==null)
   return "기준 영상은 조회됐습니다. 같은 영상이 브라우저에서 열리는지 확인하세요.";
  if(selected.error==null&&sample.error==null)
   return "두 형식 목록을 받았습니다. 실제 재생과 저장은 별도 확인이 필요합니다.";
  if(selected.error==null)return "선택 영상만 조회됐습니다. 기준 영상은 비교에 사용할 수 없습니다.";
  return "두 조회 모두 실패했습니다. 각 영상의 오류를 확인하세요.";
 }
}

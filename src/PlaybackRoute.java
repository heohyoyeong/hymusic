package kr.moonwave.music;

/** A failed account hand-off must never silently start an unauthenticated extractor. */
final class PlaybackRoute {
 static final int LOCAL=0, EMBED=1, ACCOUNT=2, LEGACY=3;
 static int choose(boolean local,boolean fromLibrary,int selection){
  if(local)return LOCAL;
  if(selection==ACCOUNT||selection==EMBED||selection==LEGACY)return selection;
  return fromLibrary?ACCOUNT:EMBED;
 }
 static boolean canSave(String id){
  return id!=null&&id.matches("[A-Za-z0-9_-]{11}");
 }
}

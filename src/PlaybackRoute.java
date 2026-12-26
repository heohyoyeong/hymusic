package kr.moonwave.music;

/** Both search and account playlists start inside HyMusic. */
final class PlaybackRoute {
 static final int LOCAL=0, EMBED=1, LEGACY=3;
 static int choose(boolean local,int requested){
  if(local)return LOCAL;
  return requested==LEGACY?LEGACY:EMBED;
 }
 static boolean canSave(String id){
  return id!=null&&id.matches("[A-Za-z0-9_-]{11}");
 }
}

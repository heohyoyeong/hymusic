package kr.moonwave.music;
import java.util.*;
class OrderTest {
 public static void main(String[] args){
  Order o=new Order();
  for(int n=0;n<100;n++){
   for(boolean shuffle:new boolean[]{false,true}){
    o.shuffle=shuffle;o.reset(n,-1);
    int i=-1;
    Set<Integer> seen=new HashSet<>();
    for(int j=0;j<n;j++){
     int next=o.move(i,1,false);
     if(next<0||next>=n||!seen.add(next)||(!shuffle&&next!=j))throw new AssertionError();
     if(j>0&&o.move(next,-1,true)!=i)throw new AssertionError();
     if(n>1&&o.random(next)==next)throw new AssertionError();
     i=next;
    }
    if(o.move(i,1,false)!=-1)throw new AssertionError();
    if(shuffle&&n>0){o.reset(n,i);if(o.queue.get(0)!=i)throw new AssertionError();}
   }
  }
  for(int n=0;n<100;n++){
   o.shuffle=false;
   int first=o.startShuffled(n);
   if(!o.shuffle||first!=(n==0?-1:o.queue.get(0)))throw new AssertionError();
   Set<Integer> played=new HashSet<>();
   for(int i=first;i!=-1;i=o.move(i,1,false)){
    if(!played.add(i)||i<0||i>=n)throw new AssertionError();
   }
   if(played.size()!=n)throw new AssertionError();
  }
  System.out.println("200 queue + 100 launch cases passed");
 }
}

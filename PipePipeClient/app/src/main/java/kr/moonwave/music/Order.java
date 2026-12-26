package kr.moonwave.music;
import java.util.*;
final class Order {
 boolean shuffle;
 final ArrayList<Integer> queue=new ArrayList<>();
 void reset(int size,int current){
  queue.clear();
  for(int i=0;i<size;i++)queue.add(i);
  if(shuffle){
   Collections.shuffle(queue);
   if(current>=0)Collections.swap(queue,0,queue.indexOf(current));
  }
 }
 int startShuffled(int size){
  shuffle=true;
  reset(size,-1);
  return move(-1,1,false);
 }
 int move(int current,int direction,boolean wrap){
  int n=queue.size();
  if(n==0)return -1;
  int at=current<0?0:queue.indexOf(current)+direction;
  if(!wrap&&(at<0||at>=n))return -1;
  return queue.get((at+n)%n);
 }
 int random(int current){
  int n=queue.size();
  if(n<2)return n-1;
  int i=new Random().nextInt(current<0?n:n-1);
  return current>=0&&i>=current?i+1:i;
 }
}

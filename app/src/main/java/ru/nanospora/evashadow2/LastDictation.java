package ru.nanospora.evashadow2;

/** One local, ephemeral completed dictation; never writes files or reads the clipboard. */
final class LastDictation {
 static final long TTL_MS=10*60*1000L;
 static final int LIMIT=64_000;
 static final LastDictation LOCAL=new LastDictation();
 record Entry(String text,long time,long wall){}
 private Entry last;
 synchronized Entry peek(long now,long wall){
  if(last!=null&&!valid(last,now,wall))last=null;
  return last;
 }
 synchronized void clear(){last=null;}
 synchronized boolean restore(Entry entry,long now,long wall){
  if(!valid(entry,now,wall))return false;
  last=entry;return true;
 }
 private static boolean valid(Entry e,long now,long wall){
  return e!=null&&e.text()!=null&&!e.text().isBlank()&&e.text().length()<=LIMIT
      &&e.time()>=0&&e.wall()>0&&now>=e.time()&&wall>=e.wall()
      &&now-e.time()<TTL_MS&&wall-e.wall()<TTL_MS;
 }
 synchronized boolean complete(Accumulator take,long now,long wall,boolean enabled){
  String text=take.completed();
  if(!enabled||text==null||text.isBlank())return false;
  last=new Entry(text,now,wall);
  return true;
 }

 static final class Accumulator {
  private final StringBuilder text=new StringBuilder();
  private boolean overflow;
  void append(String segment,DictationExpertRules rules){
   if(overflow||segment.isEmpty())return;
   String before=text.toString();
   boolean space=rules.spaceBetween(before,segment);
   if((long)text.length()+segment.length()+(space?1:0)>LIMIT){
    reset();overflow=true;return;
   }
   if(space)text.append(' ');
   text.append(segment);
  }
  String completed(){return overflow?null:text.toString();}
  void reset(){
   for(int i=0;i<text.length();i++)text.setCharAt(i,'\0');
   text.setLength(0);overflow=false;
  }
 }
}

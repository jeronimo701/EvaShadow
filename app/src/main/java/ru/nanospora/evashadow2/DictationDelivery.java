package ru.nanospora.evashadow2;

/** Separates recording segmentation from what is allowed to reach an editor. */
final class DictationDelivery {
 private DictationDelivery(){}
 enum Stop { NONE, USER, RECOVERY }
 static boolean buffered(boolean tap,boolean selected){
  return tap&&selected;
 }
 static boolean recoveryOnly(boolean buffered,Stop stop,boolean error,DictationStopPolicy.Mode mode){
  return buffered&&(error||stop==Stop.RECOVERY||(stop==Stop.NONE&&mode==DictationStopPolicy.Mode.MANUAL));
 }
 static void append(StringBuilder text,String part,boolean buffered){
  if(part.isEmpty())return;
  if(text.length()>0&&(!buffered||!attachesToPrevious(part.codePointAt(0))))text.append(' ');
  text.append(part);
 }
 private static boolean attachesToPrevious(int cp){
  return cp=='.'||cp==','||cp==';'||cp==':'||cp=='!'||cp=='?'||cp==0x2026;
 }
}

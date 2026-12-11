package ru.nanospora.evashadow2;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.InputMethod;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.SurroundingText;

/** Follows Android's current input session without replacing the user's keyboard. */
final class ShadowKeyboardBridge extends InputMethod {
 private static final int CONTEXT=24, MAX=8000;
 private final Runnable changed;
 private long generation;
 private int composingStart=-1,composingEnd=-1,selectionStart=-1,selectionEnd=-1;
 ShadowKeyboardBridge(AccessibilityService service,Runnable changed){super(service);this.changed=changed;}
 @Override public void onStartInput(EditorInfo editor,boolean restarting){
  generation++;composingStart=composingEnd=-1;
  selectionStart=editor==null?-1:editor.initialSelStart;selectionEnd=editor==null?-1:editor.initialSelEnd;
  changed.run();
 }
 @Override public void onFinishInput(){
  generation++;composingStart=composingEnd=selectionStart=selectionEnd=-1;
  // Do not call the default implementation: never clear composing text of the user's IME.
  changed.run();
 }
 @Override public void onUpdateSelection(int oldStart,int oldEnd,int start,int end,int candidateStart,int candidateEnd){
  composingStart=candidateStart;composingEnd=candidateEnd;selectionStart=start;selectionEnd=end;
 }
 boolean editableHost(String host){
  EditorInfo e=getCurrentInputEditorInfo();
  return host!=null&&getCurrentInputStarted()&&e!=null&&host.equals(e.packageName)
          &&DictationOverlayService.supportedInput(e.inputType)&&getCurrentInputConnection()!=null;
 }
 boolean sameSession(String host,long epoch){
  return generation==epoch&&editableHost(host);
 }
 record Target(String host,long epoch,int window,int first,int last,String before,String selection,String after) {
  boolean same(Target other){return equals(other);}
  Target compact(){
   int start=Math.max(0,before.length()-CONTEXT);
   if(!DictationOverlayService.boundary(before,start))start++;
   return new Target(host,epoch,window,first,last,before.substring(start),selection,after);
  }
  boolean sameHost(Target other){return other!=null&&window==other.window&&host.equals(other.host);}
  boolean samePositionAndContext(Target other){
   return sameHost(other)&&first==other.first&&last==other.last&&before.equals(other.before)
       &&selection.equals(other.selection)&&after.equals(other.after);
  }
  boolean sameEditor(Target other){return other!=null&&epoch==other.epoch&&window==other.window&&host.equals(other.host);}
 }
 boolean composing(){return composingStart>=0&&composingEnd>composingStart;}
 long epoch(){return generation;}
 Target snapshot(String host,int window){return composing()?null:snapshot(host,window,generation,CONTEXT);}
 Target snapshot(String host,int window,long epoch,int before){
  if(window<0||!sameSession(host,epoch))return null;
  try{
   var connection=getCurrentInputConnection();if(connection==null)return null;
   SurroundingText s=connection.getSurroundingText(Math.min(MAX+CONTEXT,Math.max(CONTEXT,before)),CONTEXT,0);
   if(s==null||s.getText()==null||!sameSession(host,epoch))return null;
   String text=s.getText().toString();
   int a=Math.min(s.getSelectionStart(),s.getSelectionEnd()),b=Math.max(s.getSelectionStart(),s.getSelectionEnd());
   if(a<0||b>text.length()||b-a>MAX||!DictationOverlayService.boundary(text,a)
       ||!DictationOverlayService.boundary(text,b))return null;
   int offset=s.getOffset();
   if(offset<0){
    int lo=Math.min(selectionStart,selectionEnd),hi=Math.max(selectionStart,selectionEnd);
    if(lo<a||hi<lo||hi-lo!=b-a)return null;
    offset=lo-a;
   }
   if(offset>Integer.MAX_VALUE-b)return null;
   return new Target(host,epoch,window,offset+a,offset+b,
         text.substring(0,a),text.substring(a,b),text.substring(b));
  }catch(RuntimeException refused){return null;}
 }
 boolean submit(Target target,String insert){return submit(target,insert,false);}
 boolean submit(Target target,String insert,boolean deferred){
  // Android's AccessibilityInputConnection finishes the active IME composing span
  // before committing; the stricter user-selected path can still wait for it.
  if(target==null||insert==null||insert.isEmpty()||insert.length()>MAX
          ||!sameSession(target.host,target.epoch)||(!deferred&&composing()))return false;
  try{
   var connection=getCurrentInputConnection();
   if(connection==null||!sameSession(target.host,target.epoch)||(!deferred&&composing()))return false;
   connection.commitText(insert,1,null);
   return true; // Android's method is asynchronous; verification happens before processing another chunk.
  }catch(RuntimeException e){return false;}
 }
 static String prepared(Target f,String segment){
  return prepared(f,segment,DictationExpertRules.defaults());
 }
 static String prepared(Target f,String segment,DictationExpertRules expert){
  if(segment==null||segment.isEmpty())return "";
  boolean left=expert.spaceBetween(f.before,segment);
  boolean right=expert.spaceBetween(segment,f.after);
  return (left?" ":"")+segment+(right?" ":"");
 }
 static boolean verified(Target original,Target fresh,String insert){
  return verified(original,fresh,insert,false);
 }
 /** The caller may allow epoch migration only after proving the same original editable node. */
 static boolean verified(Target original,Target fresh,String insert,boolean anchoredRestart){
  if(original==null||!original.sameHost(fresh)||(!anchoredRestart&&!original.sameEditor(fresh))
         ||insert==null||insert.isEmpty())return false;
  long caret=(long)original.first+insert.length();
  return fresh.first==caret&&fresh.last==caret&&fresh.before.endsWith(original.before+insert)
          &&fresh.after.equals(original.after);
 }
}


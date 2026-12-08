package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Commits and reads a real synthetic Android editor; injects only receipt scheduling. */
final class InsertReceiptChecks {
 private static final String EDITOR="lab.evashadow.dictation";
 private static final Class<?>[] NONE=new Class<?>[0];
 private static String shell(UiAutomation ui,String command)throws Exception{
  try(ParcelFileDescriptor fd=ui.executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
   return new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
  }
 }
 private static Field sfield(String name)throws Exception{
  var f=DictationOverlayService.class.getDeclaredField(name);f.setAccessible(true);return f;
 }
 private static Object get(Object object,String field)throws Exception{return sfield(field).get(object);}
 private static void put(Object object,String field,Object value)throws Exception{sfield(field).set(object,value);}
 private static Object call(Object service,String name,Class<?>[] types,Object...args)throws Exception{
  Method m=DictationOverlayService.class.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(service,args);
 }
 private static Object part(Object record,String name)throws Exception{
  var m=record.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(record);
 }
 private interface Step{void run()throws Exception;}
 private static void main(Instrumentation in,Step step){
  in.runOnMainSync(()->{try{step.run();}catch(Throwable e){throw new AssertionError(e);}});
 }
 private static void check(boolean truth,String message){if(!truth)throw new AssertionError(message);}
 private static void caret(Object f,int position)throws Exception{
  Bundle b=new Bundle();b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,position);
  b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,position);
  check(((AccessibilityNodeInfo)part(f,"node")).performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,b),"Native fixture did not move caret");
 }
 private static Object target(Object service)throws Exception{
  return call(service,"field",NONE);
 }
 private static void seedNativeWrite(Object service,String text)throws Exception{
  Object f=target(service);check(f!=null,"No native editor");
  int a=(Integer)part(f,"first"),b=(Integer)part(f,"last");
  var plan=DictationOverlayService.plan((String)part(f,"text"),a,b,text);
  var wr=sfield("write").getType();
  var ctor=wr.getDeclaredConstructor(long.class,DictationOverlayService.Plan.class,String.class);
  ctor.setAccessible(true);
  put(service,"target",f);put(service,"deferredNative",false);put(service,"token",10191L);
  put(service,"lastFailure","");put(service,"revisionFailed",false);
  put(service,"write",ctor.newInstance(10191L,plan,text));
 }
 private static void verifyNative(Object service)throws Exception{
  var type=sfield("write").getType();
  call(service,"verifyWrite",new Class<?>[]{type,int.class,boolean.class},get(service,"write"),0,false);
 }
 private static void seedKeyboardWrite(Object service,String text)throws Exception{
  Object f=target(service);check(f!=null,"No native reader for two-source fallback");
  var bridge=(ShadowKeyboardBridge)get(service,"keyboard");
  String pkg=(String)part(f,"pkg");int window=(Integer)part(f,"window"),p=(Integer)part(f,"first");
  bridge.onUpdateSelection(p,p,p,p,-1,-1);
  var snapshot=bridge.snapshot(pkg,window,bridge.epoch(),24);
  check(snapshot!=null,"No synchronized IME baseline");
  put(service,"keyboardTarget",snapshot);put(service,"keyboardNode",part(f,"node"));
  Object baseline=call(service,"readVerifiedBaseline",new Class<?>[]{ShadowKeyboardBridge.Target.class},snapshot);
  check(baseline!=null,"Native reader disagrees with IME baseline");
  String insert=ShadowKeyboardBridge.prepared(snapshot,text);
  var wr=sfield("keyboardWrite").getType();
  var ctor=wr.getDeclaredConstructor(long.class,ShadowKeyboardBridge.Target.class,String.class,String.class,sfield("target").getType());
  ctor.setAccessible(true);
  put(service,"deferredNative",false);put(service,"token",10192L);
  put(service,"lastFailure","");put(service,"revisionFailed",false);
  put(service,"keyboardWrite",ctor.newInstance(10192L,snapshot,text,insert,baseline));
 }
 private static void verifyKeyboard(Object service,boolean contradictory)throws Exception{
  var type=sfield("keyboardWrite").getType();
  call(service,"verifyKeyboard",new Class<?>[]{type,int.class,boolean.class},get(service,"keyboardWrite"),8,contradictory);
 }
 private static void waitClear(Object service)throws Exception{
  for(int i=0;i<45&&(Long)get(service,"token")!=0;i++)SystemClock.sleep(100);
  check((Long)get(service,"token")==0&&get(service,"write")==null&&get(service,"keyboardWrite")==null,
    "Receipt did not release the recording slot");
 }
 private static String contents(UiAutomation ui)throws Exception{
  return shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
 }
 private static void once(String contents,String text){
  check(contents.contains(text)&&contents.indexOf(text)==contents.lastIndexOf(text),"Expected exact-once "+text+": "+contents);
 }
 private static AccessibilityNodeInfo named(AccessibilityNodeInfo node,String text){
  if(node==null)return null;
  if(node.getText()!=null&&node.getText().toString().startsWith(text))return node;
  for(int i=0;i<node.getChildCount();i++){
   var child=named(node.getChild(i),text);if(child!=null)return child;
  }
  return null;
 }
 private static void experimentDialog(Instrumentation in,UiAutomation ui,android.content.SharedPreferences prefs)throws Exception{
  prefs.edit().remove(DictationStopSettings.EXPERIMENTAL_INSERT_FALLBACK).commit();
  check(!DictationStopSettings.experimentalInsertFallback(prefs),"Opt-in default is not off");
  var activity=in.startActivitySync(new Intent(in.getTargetContext(),MainActivity.class)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
  main(in,()->DictationStopSettings.show(activity));
  SystemClock.sleep(450);
  var link=named(ui.getRootInActiveWindow(),"Экспериментальное");
  if(link==null||!link.isVisibleToUser()){
   shell(ui,"input swipe 300 530 300 310 350");SystemClock.sleep(300);
   link=named(ui.getRootInActiveWindow(),"Экспериментальное");
  }
  check(link!=null&&link.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Could not open experimental subsection");
  SystemClock.sleep(500);
  var root=ui.getRootInActiveWindow();
  var row=named(root,"Резервная вставка");check(row!=null&&row.isCheckable()&&!row.isChecked(),"Switch not present/off in subsection");
  check(named(root,"Для режима «Проверять поле до записи».")!=null,"Missing explanatory warning");
  shell(ui,"screencap -p /sdcard/eva-insert-experiment-android15.png");
  check(row.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Could not enable experiment");
  var save=named(ui.getRootInActiveWindow(),"Сохранить");
  check(save!=null&&save.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Could not save experiment");
  SystemClock.sleep(400);
  check(DictationStopSettings.experimentalInsertFallback(prefs),"Opt-in was not persisted");
 }
 static void run(Instrumentation in)throws Exception{
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  var app=in.getTargetContext();
  var prefs=app.getSharedPreferences(DictationOverlayService.PREFS,0);
  prefs.edit().putBoolean("enabled",true).remove(DictationStopSettings.EXPERIMENTAL_INSERT_FALLBACK).commit();
  shell(ui,"settings put secure enabled_accessibility_services null");SystemClock.sleep(350);
  shell(ui,"settings put secure enabled_accessibility_services "+app.getPackageName()+"/"+DictationOverlayService.class.getName());
  shell(ui,"settings put secure accessibility_enabled 1");
  for(int i=0;i<60&&!DictationOverlayService.isConnected();i++)SystemClock.sleep(150);
  Object service=sfield("live").get(null);check(service!=null,"Accessibility service missing");
  shell(ui,"am force-stop "+EDITOR);shell(ui,"am start -W -n "+EDITOR+"/.TestEditor --ez imOnly false");
  boolean[] ready={false};
  for(int i=0;i<70&&!ready[0];i++){
   SystemClock.sleep(150);main(in,()->ready[0]=target(service)!=null&&call(service,"keyboardHost",NONE)!=null);
  }
  check(ready[0],"Fixture editor or IME window unavailable");
  main(in,()->{call(null,"resetRecovery",NONE);caret(target(service),6);});SystemClock.sleep(450);
  // Native text already landed but user/keyboard moved caret; receipt must never become a recovery duplicate.
  main(in,()->{
   seedNativeWrite(service,"Receipt alpha.");
   Object plan=part(get(service,"write"),"plan");
   Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,(String)part(plan,"text"));
   check(((AccessibilityNodeInfo)part(target(service),"node")).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"Fixture text action failed");
  });
  SystemClock.sleep(350);main(in,()->caret(target(service),1));SystemClock.sleep(350);
  main(in,()->verifyNative(service));waitClear(service);
  once(contents(ui),"Receipt alpha.");
  check("".equals(get(service,"lastFailure"))&&get(service,"revisionEnd")==null&&DictationOverlayService.peekRecovery().isEmpty(),
    "Known text with moved caret was misclassified, retried, or exposed to pencil");
  // A second real write into the same already nonempty editor uses the newly captured position.
  main(in,()->{
   Object field=target(service);
   put(service,"target",field);put(service,"token",10193L);put(service,"deferredNative",false);
   @SuppressWarnings("unchecked") var pending=(java.util.ArrayDeque<String>)get(service,"pending");
   pending.addLast("Receipt beta.");call(service,"drain",NONE);
  });waitClear(service);
  once(contents(ui),"Receipt alpha.");once(contents(ui),"Receipt beta.");
  // No edit observed and experiment OFF => uncertain original available for manual recovery only.
  main(in,()->{seedKeyboardWrite(service,"Missing gamma.");verifyKeyboard(service,false);});waitClear(service);
  check(!contents(ui).contains("Missing gamma.")&&DictationOverlayService.peekLatestRecovery().contains("Missing gamma.")
         &&DictationOverlayService.uncertainLatestRecovery(),"Opt-in OFF did not preserve uncertain recovery");
  // ON but disagreement occurred on an earlier observation; there must still be no write.
  prefs.edit().putBoolean(DictationStopSettings.EXPERIMENTAL_INSERT_FALLBACK,true).commit();
  main(in,()->{seedKeyboardWrite(service,"Rejected delta.");verifyKeyboard(service,true);});waitClear(service);
  check(!contents(ui).contains("Rejected delta.")&&DictationOverlayService.peekLatestRecovery().contains("Rejected delta."),
   "Contradictory reader triggered a retry");
  // ON plus ordered same-session IME and exact same plain field: one fallback, original earlier data retained.
  main(in,()->{seedKeyboardWrite(service,"Fallback epsilon.");verifyKeyboard(service,false);});waitClear(service);
  String got=contents(ui);once(got,"Fallback epsilon.");once(got,"Receipt alpha.");once(got,"Receipt beta.");
  check(got.contains("before")&&got.contains("after")&&!DictationOverlayService.peekRecovery().contains("Fallback epsilon."),
   "Plain fallback cut the draft or emitted a duplicate recovery");
  // Even with the opt-in on, the strict IME writer must not replay text that
  // accessibility can already see exactly once despite a moved caret.
  main(in,()->{
   seedKeyboardWrite(service,"Keyboard zeta.");
   Object rec=get(service,"keyboardWrite"),f=part(rec,"baseline");
   String exact=(String)call(null,"expectedText",new Class<?>[]{f.getClass(),String.class},f,part(rec,"insert"));
   Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,exact);
   check(((AccessibilityNodeInfo)part(f,"node")).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args),"Keyboard fixture text action failed");
  });
  SystemClock.sleep(350);main(in,()->caret(target(service),1));SystemClock.sleep(350);
  main(in,()->verifyKeyboard(service,false));waitClear(service);
  once(contents(ui),"Keyboard zeta.");
  check("".equals(get(service,"lastFailure"))&&get(service,"revisionEnd")==null
       &&!DictationOverlayService.peekRecovery().contains("Keyboard zeta."),"Confirmed strict IME text was replayed or exposed to unsafe undo");
  experimentDialog(in,ui,prefs);
  android.util.Log.i("EvaReceiptQA","PASS receipt vs undo, repeated nonempty editor, unknown recovery, strict OFF/ON, conflict blocks, settings opt-in");
 }
}

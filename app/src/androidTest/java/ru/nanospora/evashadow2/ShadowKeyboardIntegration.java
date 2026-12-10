package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.os.ParcelFileDescriptor;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Integration test uses only an external disposable editor; no production test hook. */
final class ShadowKeyboardIntegration {
 private static String shell(UiAutomation ui,String command)throws Exception{
  try(ParcelFileDescriptor fd=ui.executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
   return new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
  }
 }
 private static Field access(String name)throws Exception{
  Field f=DictationOverlayService.class.getDeclaredField(name);f.setAccessible(true);return f;
 }
 private static Method method(String name,Class<?>...args)throws Exception{
  Method m=DictationOverlayService.class.getDeclaredMethod(name,args);m.setAccessible(true);return m;
 }
 private static void waitFor(java.util.function.BooleanSupplier check,String reason)throws Exception{
  for(int i=0;i<55;i++){if(check.getAsBoolean())return;Thread.sleep(150);}
  throw new AssertionError(reason);
 }
 static void runDeliveryOnly(Instrumentation in)throws Exception{
  UiAutomation ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  String app=in.getTargetContext().getPackageName();
  shell(ui,"settings put secure enabled_accessibility_services null");
  Thread.sleep(350);
  shell(ui,"settings put secure enabled_accessibility_services "+app+"/"+DictationOverlayService.class.getName());
  shell(ui,"settings put secure accessibility_enabled 1");
  waitFor(DictationOverlayService::isConnected,"Overlay service not connected");
  var svc=(DictationOverlayService)access("live").get(null);
  var bridge=(ShadowKeyboardBridge)access("keyboard").get(svc);
  shell(ui,"am force-stop lab.evashadow.dictation");
  shell(ui,"am start -W -n lab.evashadow.dictation/.TestEditor --ez imOnly false");
  waitFor(()->{
   boolean[] found={false};
   in.runOnMainSync(()->{try{found[0]=method("field").invoke(svc)!=null&&method("keyboardHost").invoke(svc)!=null;}catch(Exception e){throw new AssertionError(e);}});
   return found[0];
  },"Native fixture missing plain editor and open IME");
  in.runOnMainSync(()->{try{
   Object field=method("field").invoke(svc);
   var accessor=field.getClass().getDeclaredMethod("node");accessor.setAccessible(true);
   var node=(AccessibilityNodeInfo)accessor.invoke(field);
   int end=node.getText().length();
   android.os.Bundle selection=new android.os.Bundle();
   selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,end);
   selection.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,end);
   if(!node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,selection))
    throw new AssertionError("Fixture refused initial caret placement");
  }catch(Exception e){throw new AssertionError(e);}});
  Thread.sleep(450);
  for(String part:new String[]{"Фрагмент один.","Фрагмент два."}){
   waitFor(()->{
    boolean[] found={false};
    in.runOnMainSync(()->{try{found[0]=method("keyboardHost").invoke(svc)!=null;}catch(Exception e){throw new AssertionError(e);}});
    return found[0];
   },"IME did not recover its focused host without touching keyboard");
   in.runOnMainSync(()->{try{
    Object host=method("keyboardHost").invoke(svc),field=method("field").invoke(svc);
    if(host==null)throw new AssertionError("No current keyboard host");
    var d=access("deferredEditor");
    var ctor=d.getType().getDeclaredConstructor(host.getClass(),long.class,
        method("field").getReturnType());
    ctor.setAccessible(true);d.set(svc,ctor.newInstance(host,bridge.epoch(),field));
    access("token").setLong(svc,900312L);
    access("deferredNative").setBoolean(svc,true);
    Field a=access("keyboard").getType().getDeclaredField("selectionStart"),z=access("keyboard").getType().getDeclaredField("selectionEnd");
    a.setAccessible(true);z.setAccessible(true);
    int first=a.getInt(bridge),last=z.getInt(bridge);
    bridge.onUpdateSelection(first,last,first,last,0,1);
    @SuppressWarnings("unchecked") var pending=(java.util.ArrayDeque<String>)access("pending").get(svc);
    pending.addLast(part);
    method("drain").invoke(svc);
   }catch(Exception e){throw new AssertionError(e);}});
   waitFor(()->{try{return access("token").getLong(svc)==0;}catch(Exception e){throw new AssertionError(e);}},"Delivery did not finish");
   if(!((String)access("lastFailure").get(svc)).isEmpty())throw new AssertionError("Unexpected false failure despite visible insertion: "+DictationOverlayService.status());
  }
  String got=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
  if(!got.contains("Фрагмент один. Фрагмент два.")||!got.contains("before")||!got.contains("after")
      ||got.indexOf("Фрагмент два.")!=got.lastIndexOf("Фрагмент два."))
   throw new AssertionError("Consecutive native deliveries must append once, retaining existing text: "+DictationOverlayService.status());
 }
 static void runLongRevision(Instrumentation in)throws Exception{
  UiAutomation ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  in.getTargetContext().getSharedPreferences(DictationOverlayService.PREFS,0).edit().putBoolean("enabled",true).commit();
  String app=in.getTargetContext().getPackageName();
  shell(ui,"pm grant "+app+" android.permission.RECORD_AUDIO");
  shell(ui,"settings put secure enabled_accessibility_services null");
  Thread.sleep(350);
  shell(ui,"settings put secure enabled_accessibility_services "+app+"/"+DictationOverlayService.class.getName());
  shell(ui,"settings put secure accessibility_enabled 1");
  waitFor(DictationOverlayService::isConnected,"Overlay service not connected");
  var svc=(DictationOverlayService)access("live").get(null);
  shell(ui,"am force-stop lab.evashadow.dictation");
  shell(ui,"am start -W -n lab.evashadow.dictation/.TestEditor --ez imOnly false");
  waitFor(()->{
   boolean[] found={false};
   in.runOnMainSync(()->{try{
    found[0]=method("field").invoke(svc)!=null&&(Integer)method("keyboardTop").invoke(svc)>=0;
   }catch(Exception e){throw new AssertionError(e);}});
   return found[0];
  },"Native fixture missing writable editor and open IME");
  in.runOnMainSync(()->{try{
   var f=method("field").invoke(svc);
   var m=f.getClass().getDeclaredMethod("node");m.setAccessible(true);
   var b=new android.os.Bundle();
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,6);
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,6);
   var node=(AccessibilityNodeInfo)m.invoke(f);
   boolean alreadyThere=node.getTextSelectionStart()==6&&node.getTextSelectionEnd()==6;
   if(!alreadyThere&&!node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,b))
    throw new AssertionError("Could not place caret between existing words");
  }catch(Exception e){throw new AssertionError(e);}});
  Thread.sleep(550);
  String sample=("Я завтра проверю принтер 17. ".repeat(36)).strip();
  in.runOnMainSync(()->{try{
   Object f=method("field").invoke(svc);
   if(f==null)throw new AssertionError("Fixture lost editor before inserting");
   access("target").set(svc,f);
   access("token").setLong(svc,901719L);
   access("deferredNative").setBoolean(svc,false);
   @SuppressWarnings("unchecked") var pending=(java.util.ArrayDeque<String>)access("pending").get(svc);
   pending.addLast(sample);
   method("drain").invoke(svc);
  }catch(Exception e){throw new AssertionError(e);}});
  var entry=access("revisionEnd");
  waitFor(()->{try{return entry.get(svc)!=null&&access("token").getLong(svc)==0;}catch(Exception e){throw new AssertionError(e);}},"No verified revision target; lastFailure="+access("lastFailure").get(svc)+", revisionFailed="+access("revisionFailed").get(svc));
  String original=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
  if(!original.contains(sample)||!original.contains("before")||!original.contains("after"))
   throw new AssertionError("Draft missing the initial raw text and its neighbours");
  if(sample.length()<=800||sample.length()>1100)throw new AssertionError("Invalid fixture length");
  for(var mode:DictationPolish.PLAYFUL){
   in.runOnMainSync(()->{try{
    var pencil=(android.view.View)access("revisionButton").get(svc);
    if(pencil==null||!pencil.isShown()||!pencil.performClick())throw new AssertionError("Pencil missing above the configured model limit");
    if(!((android.view.View)access("revisionBusiness").get(svc)).performClick())throw new AssertionError("Cannot open styles");
    var popup=(android.widget.PopupWindow)access("revisionStyles").get(svc);
    if(popup==null||!popup.isShowing())throw new AssertionError("No visible styles menu");
    var rows=(android.widget.LinearLayout)((android.widget.ScrollView)popup.getContentView()).getChildAt(0);
    for(int k=0;k<rows.getChildCount();k++){
      var row=(android.widget.TextView)rows.getChildAt(k);
      if(DictationPolish.label(mode).contentEquals(row.getText())&&row.performClick())return;
    }
    throw new AssertionError("Style absent: "+mode);
   }catch(Exception e){throw new AssertionError(e);}});
   waitFor(()->{try{return access("revisionApplied").getBoolean(svc)&&!access("revisionBusy").getBoolean(svc);}catch(Exception e){throw new AssertionError(e);}},"Long revision not applied: "+mode);
   String revised=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
   if(revised.equals(original)||!revised.contains("before")||!revised.contains("after"))throw new AssertionError("Long revision unchanged or neighbours lost: "+mode);
   in.runOnMainSync(()->{try{
    if(!((android.view.View)access("revisionButton").get(svc)).performClick()
       ||!((android.view.View)access("revisionUndo").get(svc)).performClick())throw new AssertionError("Cannot undo "+mode);
   }catch(Exception e){throw new AssertionError(e);}});
   waitFor(()->{try{return entry.get(svc)!=null&&!access("revisionApplied").getBoolean(svc)&&!access("revisionBusy").getBoolean(svc);}catch(Exception e){throw new AssertionError(e);}},"Undo not confirmed "+mode);
   if(!original.equals(shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml")))throw new AssertionError("Undo altered draft: "+mode);
  }
  in.runOnMainSync(()->{try{
   ((android.view.View)access("revisionButton").get(svc)).performClick();
   if(!((android.view.View)access("revisionGrammar").get(svc)).performClick())
      throw new AssertionError("Over-length Qwen path must not begin work");
  }catch(Exception e){throw new AssertionError(e);}});
  waitFor(()->{
   boolean[] ready={false};
   in.runOnMainSync(()->{try{
    var bubble=(android.view.View)access("thought").get(svc);
    var icon=(android.view.View)access("fairyHit").get(svc);
    ready[0]=!access("revisionBusy").getBoolean(svc)&&bubble!=null&&bubble.isAttachedToWindow()
     &&bubble.getHeight()>0&&icon!=null&&icon.isAttachedToWindow();
   }catch(Exception e){throw new AssertionError(e);}});
   return ready[0];
  },"Missing visible limit warning");
  in.runOnMainSync(()->{try{
   var bubble=(android.widget.FrameLayout)access("thought").get(svc);
   var icon=(android.view.View)access("fairyHit").get(svc);
   if(bubble==null||!bubble.isAttachedToWindow()||icon==null)throw new AssertionError("Missing anchored warning");
   var msg=((android.widget.TextView)bubble.getChildAt(0)).getText().toString();
   if(!msg.equals(DictationPolish.lengthWarning(svc,DictationPolish.Mode.GRAMMAR)))throw new AssertionError("Incorrect limit warning");
   var params=(android.view.WindowManager.LayoutParams)bubble.getLayoutParams();
   if((params.flags&android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)==0
       ||(params.flags&android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)==0)
     throw new AssertionError("Thought steals keyboard input");
   int[] bp=new int[2],ip=new int[2];
   bubble.getLocationOnScreen(bp);icon.getLocationOnScreen(ip);
   if(bp[1]+bubble.getHeight()>ip[1]+4||ip[1]-(bp[1]+bubble.getHeight())>16
       ||ip[0]+icon.getWidth()/2<bp[0]||ip[0]+icon.getWidth()/2>bp[0]+bubble.getWidth())
     throw new AssertionError("Warning not above the Fairy: "+bp[1]+":"+bubble.getHeight()+" vs "+ip[1]);
  }catch(Exception e){throw new AssertionError(e);}});
  android.util.Log.i("EvaThoughtQA","Visible limit warning anchored at the Fairy without taking focus");
  if(!original.equals(shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml")))throw new AssertionError("Qwen limit altered text");
  shell(ui,"input keyevent KEYCODE_BACK");
  waitFor(()->{try{return access("thought").get(svc)==null;}catch(Exception e){throw new AssertionError(e);}},
      "Thought left behind after hiding the keyboard");

 }
 static void runRevision(Instrumentation in)throws Exception{
  UiAutomation ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  in.getTargetContext().getSharedPreferences(DictationOverlayService.PREFS,0).edit().putBoolean("enabled",true).commit();
  String app=in.getTargetContext().getPackageName();
  shell(ui,"settings put secure enabled_accessibility_services null");
  Thread.sleep(350);
  shell(ui,"settings put secure enabled_accessibility_services "+app+"/"+DictationOverlayService.class.getName());
  shell(ui,"settings put secure accessibility_enabled 1");
  waitFor(DictationOverlayService::isConnected,"Overlay service not connected");
  var svc=(DictationOverlayService)access("live").get(null);
  shell(ui,"am force-stop lab.evashadow.dictation");
  shell(ui,"am start -W -n lab.evashadow.dictation/.TestEditor --ez imOnly false");
  waitFor(()->{
   boolean[] found={false};
   in.runOnMainSync(()->{try{
    found[0]=method("field").invoke(svc)!=null&&(Integer)method("keyboardTop").invoke(svc)>=0;
   }catch(Exception e){throw new AssertionError(e);}});
   return found[0];
  },"Native fixture missing writable editor and open IME");
  in.runOnMainSync(()->{try{
   var f=method("field").invoke(svc);
   var m=f.getClass().getDeclaredMethod("node");m.setAccessible(true);
   var b=new android.os.Bundle();
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,6);
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,6);
   if(!((AccessibilityNodeInfo)m.invoke(f)).performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,b))
    throw new AssertionError("Could not place caret between existing words");
  }catch(Exception e){throw new AssertionError(e);}});
  Thread.sleep(550);
  String sample="\u042f \u043f\u043e\u043b\u0443\u0447\u0438\u043b \u0434\u0432\u0430 \u043f\u0438\u0441\u044c\u043c\u0430 \u0438 \u043e\u0442\u0432\u0435\u0447\u0443 \u043d\u0430 \u043d\u0438\u0445 \u0437\u0430\u0432\u0442\u0440\u043e.";
  in.runOnMainSync(()->{try{
   Object f=method("field").invoke(svc);
   if(f==null)throw new AssertionError("Fixture lost editor before inserting");
   access("target").set(svc,f);
   access("token").setLong(svc,901712L);
   access("deferredNative").setBoolean(svc,false);
   @SuppressWarnings("unchecked") var pending=(java.util.ArrayDeque<String>)access("pending").get(svc);
   pending.addLast(sample);
   method("drain").invoke(svc);
  }catch(Exception e){throw new AssertionError(e);}});
  var entry=access("revisionEnd");
  waitFor(()->{try{return entry.get(svc)!=null&&access("token").getLong(svc)==0;}catch(Exception e){throw new AssertionError(e);}},"No verified revision target; lastFailure="+access("lastFailure").get(svc)+", revisionFailed="+access("revisionFailed").get(svc));
  String original=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
  if(!original.contains(sample)||!original.contains("before")||!original.contains("after"))
   throw new AssertionError("Draft missing the initial raw text and its neighbours");
  in.runOnMainSync(()->{try{
   var button=(android.view.View)access("revisionButton").get(svc);
   if(button==null||!button.isShown()||!button.performClick())throw new AssertionError("Edit action not exposed");
   var grammar=(android.view.View)access("revisionGrammar").get(svc);
   if(grammar==null||!grammar.isShown())throw new AssertionError("Grammar action not shown");
   var bridge=(ShadowKeyboardBridge)access("keyboard").get(svc);
   var current=entry.get(svc);
   Method a=current.getClass().getDeclaredMethod("first");a.setAccessible(true);
   int caret=(Integer)a.invoke(current);
   bridge.onUpdateSelection(caret,caret,caret,caret,-1,-1);
   if(!grammar.performClick())throw new AssertionError("Grammar action did not run");
   if(!((android.view.View)access("hint").get(svc)).isShown()||!access("revisionBusy").getBoolean(svc))throw new AssertionError("Offline rewrite progress not visible");
  }catch(Exception e){throw new AssertionError(e);}});
  for(int tries=0;tries<145&&!access("revisionApplied").getBoolean(svc);tries++)Thread.sleep(150);
  if(!access("revisionApplied").getBoolean(svc)){
   String diagnostic="anchor="+(entry.get(svc)!=null)+" busy="+access("revisionBusy").getBoolean(svc)
     +" editor="+shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
   var done=new java.util.concurrent.CountDownLatch(1);
   String[] transformed={""};
   in.runOnMainSync(()->{
    DictationPolish.start(in.getTargetContext(),DictationPolish.Mode.GRAMMAR,sample,true,x->{transformed[0]=x.text();done.countDown();});
   });
   done.await(22,java.util.concurrent.TimeUnit.SECONDS);
   throw new AssertionError("Offline grammar replacement not confirmed: "+diagnostic+"; model="+transformed[0]);
  }
  String amended=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
  if(!amended.contains("before")||!amended.contains("after")||!amended.contains("\u0437\u0430\u0432\u0442\u0440\u0430")
      ||amended.contains("\u0437\u0430\u0432\u0442\u0440\u043e"))
   throw new AssertionError("Model did not correct the typo or preserve draft context");
  in.runOnMainSync(()->{try{
   var button=(android.view.View)access("revisionButton").get(svc);button.performClick();
   var undo=(android.view.View)access("revisionUndo").get(svc);
   if(undo==null||!undo.isShown()||!undo.performClick())throw new AssertionError("Undo button missing");
  }catch(Exception e){throw new AssertionError(e);}});
  waitFor(()->{try{return entry.get(svc)!=null&&!access("revisionApplied").getBoolean(svc)&&!access("revisionBusy").getBoolean(svc);}catch(Exception e){throw new AssertionError(e);}},"Undo not confirmed");
  String undone=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
  if(!original.equals(undone))throw new AssertionError("Undo did not restore exact text");
  in.runOnMainSync(()->{try{
   ((android.view.View)access("revisionButton").get(svc)).performClick();
   ((android.view.View)access("revisionBusiness").get(svc)).performClick();
   var popup=(android.widget.PopupWindow)access("revisionStyles").get(svc);
   if(popup==null||!popup.isShowing())throw new AssertionError("Style picker not visible");
   var scroll=(android.widget.ScrollView)popup.getContentView();
   var rows=(android.widget.LinearLayout)scroll.getChildAt(0);
   var labels=new java.util.HashSet<String>();
   for(int i=0;i<rows.getChildCount();i++)labels.add(((android.widget.TextView)rows.getChildAt(i)).getText().toString());
   for(var mode:DictationPolish.STYLES)if(!labels.contains(DictationPolish.label(mode)))throw new AssertionError("Missing daily style "+mode);
   for(var mode:DictationPolish.PLAYFUL)if(!labels.contains(DictationPolish.label(mode)))throw new AssertionError("Missing playful style "+mode);
   if(popup.getContentView().getParent()==null)throw new AssertionError("Style content not attached to window");
  }catch(Exception e){throw new AssertionError(e);}});
  Thread.sleep(400);
  shell(ui,"screencap -p /sdcard/eva-beta11-styles-qa.png");
  in.runOnMainSync(()->{try{var p=(android.widget.PopupWindow)access("revisionStyles").get(svc);if(p!=null)p.dismiss();}catch(Exception e){throw new AssertionError(e);}});
  in.runOnMainSync(()->{try{
   Object old=entry.get(svc);
   var m=old.getClass().getDeclaredMethod("node");m.setAccessible(true);
   var node=(AccessibilityNodeInfo)m.invoke(old);
   var b=new android.os.Bundle();
   b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"a new draft the user typed");
   if(!node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,b))throw new AssertionError("Fixture refused user update");
  }catch(Exception e){throw new AssertionError(e);}});
  Thread.sleep(400);
  in.runOnMainSync(()->{try{
   method("applyRevision",entry.getType(),String.class,boolean.class).invoke(svc,entry.get(svc)," stale content ",false);
  }catch(Exception e){throw new AssertionError(e);}});
  Thread.sleep(400);
  String fresh=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
  if(!fresh.contains("a new draft the user typed")||fresh.contains("stale content"))
   throw new AssertionError("Changed field was overwritten");
 }
 static void run(Instrumentation in,boolean verifyNativeWarmup)throws Exception{
  UiAutomation ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Field live=access("live"), key=access("keyboardTarget"),running=access("capture");
  Method begin=method("begin",boolean.class),accept=method("acceptInterim",String.class),finish=method("finish");
  Method complete=method("completeTranscript",String.class,boolean.class,String.class);
  Field batched=access("bufferedDelivery"), round=access("token");
  shell(ui,"pm path lab.evashadow.dictation");
  // Instrumentation starts a new process; rebind the service inside the disposable fixture session.
  shell(ui,"settings put secure enabled_accessibility_services null");
  Thread.sleep(250);
  shell(ui,"settings put secure enabled_accessibility_services "+in.getTargetContext().getPackageName()+"/"+DictationOverlayService.class.getName());
  shell(ui,"settings put secure accessibility_enabled 1");
  waitFor(DictationOverlayService::isConnected,"Overlay not connected after instrumented rebind");
  shell(ui,"am force-stop lab.evashadow.dictation");
  String opened=shell(ui,"am start -W -n lab.evashadow.dictation/.TestEditor --ez imOnly true");
  if(!opened.contains("Status: ok"))throw new AssertionError("Fixture launch: "+opened);
  try{waitFor(()->DictationOverlayService.status().contains("через подключение"),"Input method target not found");}
  catch(AssertionError failed){
   var service=(DictationOverlayService)live.get(null);
   if(service==null)throw new AssertionError("Overlay service wasn't bound: "+DictationOverlayService.status());
   var keyboard=(ShadowKeyboardBridge)access("keyboard").get(service);
   String[] debug={""};
   in.runOnMainSync(()->{
    try{
     var editor=keyboard==null?null:keyboard.getCurrentInputEditorInfo();
     debug[0]="start="+(keyboard!=null&&keyboard.getCurrentInputStarted())+
        " editor="+(editor==null?"null":editor.packageName+" input="+editor.inputType)+
        " top="+method("keyboardTop").invoke(service)+" verifiedHost="+method("keyboardHost").invoke(service);
     for(var w:service.getWindows()){
       var n=w.getRoot();debug[0]+=" {"+w.getType()+"/f"+w.isFocused()+"/a"+w.isActive()+":"+(n==null?"null":n.getPackageName())+"}";
     }
    }catch(Exception e){debug[0]+=e;}
   });
   throw new AssertionError(DictationOverlayService.status()+" | "+debug[0]);
  }
  AccessibilityNodeInfo root=ui.getRootInActiveWindow();
  if(root!=null){
   AccessibilityNodeInfo focused=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
   if(focused!=null&&focused.isEditable())throw new AssertionError("Fixture still exposes a focused editable node");
  }
  var svc=(DictationOverlayService)live.get(null);
  if(svc==null)throw new AssertionError("Overlay service not connected");
  var policy=in.getTargetContext().getSharedPreferences(DictationAppearance.PREFS,android.content.Context.MODE_PRIVATE);
  String oldMode=policy.getString("dictationStopMode",null);
   boolean hadTimer=policy.contains("dictationTimerSec");int oldTimer=policy.getInt("dictationTimerSec",30);
  boolean hadBatch=policy.contains(DictationStopSettings.BATCH),oldBatch=DictationStopSettings.loadBatch(policy);
  boolean hadVerify=policy.contains(DictationStopSettings.VERIFY_FIRST),oldVerify=DictationStopSettings.verifyFirst(policy);
  policy.edit().putString("dictationStopMode","TIMER").putInt("dictationTimerSec",120).putBoolean(DictationStopSettings.VERIFY_FIRST,true).remove(DictationStopSettings.BATCH).commit();
  try{
   int[] tap=new int[2];
   int[] priorTap={-1,-1};
   int[] stableFrames={0};
   Field hit=access("fairyHit"), cancel=access("x");
   waitFor(()->{
    boolean[] laidOut={false};
    in.runOnMainSync(()->{
     try{
      var button=(android.view.View)hit.get(svc);
      if(button==null||!button.isShown()||!button.isLaidOut()
          ||button.getWidth()<=0||button.getHeight()<=0)return;
      button.getLocationOnScreen(tap);
      if(tap[0]==0&&tap[1]==0)return; // Window not placed by Android yet.
      tap[0]+=button.getWidth()/2;tap[1]+=button.getHeight()/2;
      laidOut[0]=true;
     }catch(Exception e){throw new AssertionError(e);}
    });
    if(!laidOut[0]){stableFrames[0]=0;return false;}
    if(java.util.Arrays.equals(priorTap,tap))stableFrames[0]++;
    else{priorTap[0]=tap[0];priorTap[1]=tap[1];stableFrames[0]=0;}
    return stableFrames[0]>=3; // Wait for settled WindowManager / IME frames before touching the actual bubble.
   },"Idle fairy position did not settle before the initial tap");
   String sameTap="input tap "+tap[0]+" "+tap[1];
   shell(ui,sameTap);
   waitFor(()->{try{return running.getBoolean(svc)&&key.get(svc)!=null;}catch(Exception e){throw new AssertionError(e);}},"IME-based capture not started: "+DictationOverlayService.status());
   var dictation=(DictationSession)access("session").get(svc);
   Field workerField=DictationSession.class.getDeclaredField("RECOGNITION");
   Field speechField=DictationSession.class.getDeclaredField("speech");
   Field loadedField=LocalSpeech.class.getDeclaredField("loaded");
   workerField.setAccessible(true);speechField.setAccessible(true);loadedField.setAccessible(true);
   var worker=(java.util.concurrent.ExecutorService)workerField.get(null);
   if(verifyNativeWarmup)waitFor(()->{
    try{return running.getBoolean(svc)&&worker.submit(()->loadedField.get(speechField.get(dictation)))
          .get(70,java.util.concurrent.TimeUnit.SECONDS)!=null;}
    catch(Exception e){throw new AssertionError(e);}
   },"Native model must be prepared while the microphone remains active");
   // Composing state belongs to the keyboard: observation must still work without committing.
   var bridge=(ShadowKeyboardBridge)access("keyboard").get(svc);
   in.runOnMainSync(()->{
    try{
     var source=(ShadowKeyboardBridge.Target)key.get(svc);
     bridge.onUpdateSelection(source.first(),source.last(),source.first(),source.last(),0,1);
     if(!bridge.composing()||!bridge.sameSession(source.host(),source.epoch()))
      throw new AssertionError("Composing text hid the same input session");
     if(bridge.snapshot(source.host(),source.window(),source.epoch(),24)==null)
      throw new AssertionError("Read-only verification cannot observe a composing editor");
     bridge.onUpdateSelection(source.first(),source.last(),source.first(),source.last(),-1,-1);
    }catch(Exception e){throw new AssertionError(e);}
   });
   // Restart is never inferred from text alone; explicit continuity cannot authorize another window.
   var proof=new ShadowKeyboardBridge.Target("host",2L,7,5,5,"hello","","suffix");
   var restarted=new ShadowKeyboardBridge.Target("host",3L,7,8,8,"helloNEW","","suffix");
   var wrong=new ShadowKeyboardBridge.Target("host",3L,9,8,8,"helloNEW","","suffix");
   var changed=new ShadowKeyboardBridge.Target("host",3L,7,8,8,"worldNEW","","suffix");
   if(ShadowKeyboardBridge.verified(proof,restarted,"NEW")
       ||!ShadowKeyboardBridge.verified(proof,restarted,"NEW",true)
       ||ShadowKeyboardBridge.verified(proof,wrong,"NEW",true)
       ||ShadowKeyboardBridge.verified(proof,changed,"NEW",true))
    throw new AssertionError("Wrong context accepted for restarted editor");
   in.runOnMainSync(()->{try{accept.invoke(svc,"пилот.");}catch(Exception e){throw new AssertionError(e);}});
   String value="";
   for(int i=0;i<40;i++){
    value=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
    if(value.contains("before пилот. after"))break;
    Thread.sleep(80);
   }
   if(!value.contains("before пилот. after"))throw new AssertionError("Native keyboard commit failed: "+DictationOverlayService.status());
   in.runOnMainSync(()->{try{accept.invoke(svc,"пилот. Снова");}catch(Exception e){throw new AssertionError(e);}});
   for(int i=0;i<40;i++){
    value=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
    if(value.contains("before пилот. Снова after"))break;
    Thread.sleep(80);
   }
   if(!value.contains("before пилот. Снова after"))throw new AssertionError("Second chunk did not follow new caret: "+DictationOverlayService.status());
   in.runOnMainSync(()->{
    try{
     var button=(android.view.View)hit.get(svc);
     var close=(android.view.View)cancel.get(svc);
     int[] pos=new int[2], cross=new int[2];
     button.getLocationOnScreen(pos);close.getLocationOnScreen(cross);
     if(tap[0]<pos[0]||tap[0]>=pos[0]+button.getWidth()||tap[1]<pos[1]||tap[1]>=pos[1]+button.getHeight())
      throw new AssertionError("Primary shifted: tap="+java.util.Arrays.toString(tap)+" new="+java.util.Arrays.toString(pos)+" size="+button.getWidth()+"x"+button.getHeight()+" cancel="+java.util.Arrays.toString(cross)+" row="+button.getParent()+" lp="+access("layout").get(svc));
     if(tap[0]>=cross[0]&&tap[0]<cross[0]+close.getWidth()&&tap[1]>=cross[1]&&tap[1]<cross[1]+close.getHeight())
      throw new AssertionError("Cancel covers the original tap");
    }catch(Exception e){throw new AssertionError(e);}
   });
   shell(ui,sameTap);
   waitFor(()->{try{return !running.getBoolean(svc);}catch(Exception e){throw new AssertionError(e);}},"Same-position tap did not end capture");
   waitFor(()->{try{return round.getLong(svc)==0&&!MicLease.busy()&&!((DictationSession)access("session").get(svc)).isActive();}catch(Exception e){throw new AssertionError(e);}},"First take did not fully finish");
   int[] liveCaret={-1,-1};
   String prior=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
   in.runOnMainSync(()->{try{
    policy.edit().putString("dictationStopMode","MANUAL").remove(DictationStopSettings.VERIFY_FIRST)
     .remove(DictationStopSettings.BATCH).commit();
    if(DictationStopSettings.verifyFirst(policy))throw new AssertionError("Deferred is not the default");
    if(method("keyboardHost").invoke(svc)==null)throw new AssertionError("No safe editor host");
    Field selStart=ShadowKeyboardBridge.class.getDeclaredField("selectionStart");
    Field selEnd=ShadowKeyboardBridge.class.getDeclaredField("selectionEnd");
    selStart.setAccessible(true);selEnd.setAccessible(true);
    liveCaret[0]=selStart.getInt(bridge);liveCaret[1]=selEnd.getInt(bridge);
    bridge.onUpdateSelection(liveCaret[0],liveCaret[1],liveCaret[0],liveCaret[1],0,1);
   }catch(Exception e){throw new AssertionError(e);}});
   shell(ui,sameTap);
   waitFor(()->{try{return running.getBoolean(svc)&&batched.getBoolean(svc)&&key.get(svc)==null
         &&access("deferredEditor").get(svc)!=null;}catch(Exception e){throw new AssertionError(e);}},
         "Second tap failed to start before a writable snapshot: "+DictationOverlayService.status());
   in.runOnMainSync(()->{try{
    if(!bridge.composing())throw new AssertionError("Composing state disappeared before microphone start");
    method("acceptInterim",String.class).invoke(svc,"interim must not reach editor");
    // Keep composing metadata active through commit; do not make test easier than SwiftKey.
   }catch(Exception e){throw new AssertionError(e);}});
   Thread.sleep(300);
   String still=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
   if(!still.equals(prior)||!running.getBoolean(svc))throw new AssertionError("Manual interim reached editor before second tap");
   in.runOnMainSync(()->{try{
    // Feed a deterministic decoder result after the same user-stop action; do not depend on ambient audio.
    finish.invoke(svc);
    complete.invoke(svc,"Первая мысль. Вторая мысль?",false,null);
   }catch(Exception e){throw new AssertionError(e);}});
   for(int i=0;i<35;i++){
    value=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
    if(value.contains("Первая мысль. Вторая мысль?"))break;
    Thread.sleep(75);
   }
   if(!value.contains("Первая мысль. Вторая мысль?")||value.indexOf("Первая мысль.")!=value.lastIndexOf("Первая мысль."))
    throw new AssertionError("Manual finish did not land as one exact combined result; caret="+java.util.Arrays.toString(liveCaret)+" status="+DictationOverlayService.status()+" value="+value);
   waitFor(()->{try{return round.getLong(svc)==0&&!MicLease.busy()&&!((DictationSession)access("session").get(svc)).isActive();}catch(Exception e){throw new AssertionError(e);}},"Manual write not verified");
   var latest=LastDictationStorage.peek(in.getTargetContext());
   if(latest==null||!"Первая мысль. Вторая мысль?".equals(latest.text()))
    throw new AssertionError("Successful manual insertion was not saved as the latest dictation");
   String savedAfter=shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml");
   in.runOnMainSync(()->{try{begin.invoke(svc,false);}catch(Exception e){throw new AssertionError(e);}});
   waitFor(()->{try{return running.getBoolean(svc)&&batched.getBoolean(svc);}catch(Exception e){throw new AssertionError(e);}},"Cap-recovery test capture not active");
   in.runOnMainSync(()->{try{
    method("finish",boolean.class).invoke(svc,true);
    complete.invoke(svc,"Текст после лимита",true,"Достигнут лимит.");
   }catch(Exception e){throw new AssertionError(e);}});
   if(!shell(ui,"run-as lab.evashadow.dictation cat shared_prefs/synthetic_field.xml").equals(savedAfter)
       ||!DictationOverlayService.peekRecovery().contains("Текст после лимита"))
    throw new AssertionError("Safety cap must recover, not insert");
   var unchanged=LastDictationStorage.peek(in.getTargetContext());
   if(unchanged==null||!unchanged.text().equals(latest.text()))
    throw new AssertionError("Safety cap draft must not replace the latest completed dictation");

  }finally{
   in.runOnMainSync(()->{try{finish.invoke(svc);}catch(Exception e){throw new AssertionError(e);}});
   var edit=policy.edit();
   if(oldMode==null)edit.remove("dictationStopMode");else edit.putString("dictationStopMode",oldMode);
   if(hadBatch)edit.putBoolean(DictationStopSettings.BATCH,oldBatch);else edit.remove(DictationStopSettings.BATCH); if(hadVerify)edit.putBoolean(DictationStopSettings.VERIFY_FIRST,oldVerify);else edit.remove(DictationStopSettings.VERIFY_FIRST); if(hadTimer)edit.putInt("dictationTimerSec",oldTimer);else edit.remove("dictationTimerSec"); edit.commit();
   DictationOverlayService.deleteRecovery(DictationOverlayService.peekRecovery());
   LastDictationStorage.clear(in.getTargetContext());
   shell(ui,"am force-stop lab.evashadow.dictation");
  }
 }
}


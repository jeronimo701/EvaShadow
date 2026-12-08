package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.PopupWindow;
import android.widget.TextView;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Native overlay touches and editor writes; recognition is supplied as a synthetic final callback. */
final class OneShotStylesUiChecks {
 private static final String EDITOR="lab.evashadow.dictation";
 private static final String SAMPLE="Alpha style sample.";
 private static String shell(UiAutomation ui,String command)throws Exception{
  try(ParcelFileDescriptor fd=ui.executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
   return new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
  }
 }
 private static Field field(String name)throws Exception{
  var f=DictationOverlayService.class.getDeclaredField(name);f.setAccessible(true);return f;
 }
 private static Object invoke(Object service,String name,Class<?>[] types,Object...args)throws Exception{
  Method m=DictationOverlayService.class.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(service,args);
 }
 private interface Step{void run()throws Exception;}
 private static void main(Instrumentation in,Step step){
  in.runOnMainSync(()->{try{step.run();}catch(Throwable e){throw new AssertionError(e);}});
 }
 private static Object get(Object svc,String name)throws Exception{return field(name).get(svc);}
 private static void set(Object svc,String name,Object value)throws Exception{field(name).set(svc,value);}
 private static final Class<?>[] NONE=new Class<?>[0];
 private static void tap(Instrumentation in,UiAutomation ui,View v){
  int[] pos=new int[2];
  main(in,()->{if(v==null||!v.isShown())throw new AssertionError("Expected visible overlay control");
   v.getLocationOnScreen(pos);pos[0]+=v.getWidth()/2;pos[1]+=v.getHeight()/2;});
  long t=SystemClock.uptimeMillis();
  for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
   var e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,pos[0],pos[1],0);
   e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
   if(!ui.injectInputEvent(e,true))throw new AssertionError("Overlay touch not injected");
   e.recycle();
  }
  SystemClock.sleep(330);
 }
 private static View row(View v,String name){
  if(v instanceof TextView text&&name.contentEquals(text.getText()))return text;
  if(v instanceof android.view.ViewGroup group)
   for(int i=0;i<group.getChildCount();i++){View x=row(group.getChildAt(i),name);if(x!=null)return x;}
  return null;
 }
 static void run(Instrumentation in)throws Exception{
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  var app=in.getTargetContext();
  app.getSharedPreferences(DictationOverlayService.PREFS,0).edit().putBoolean("enabled",true).commit();
  shell(ui,"pm grant "+app.getPackageName()+" android.permission.RECORD_AUDIO");
  shell(ui,"settings put secure enabled_accessibility_services null");SystemClock.sleep(350);
  shell(ui,"settings put secure enabled_accessibility_services "+app.getPackageName()+"/"+DictationOverlayService.class.getName());
  shell(ui,"settings put secure accessibility_enabled 1");
  for(int i=0;i<50&&!DictationOverlayService.isConnected();i++)SystemClock.sleep(150);
  Object service=field("live").get(null);
  if(service==null)throw new AssertionError("Accessibility overlay not connected");
  shell(ui,"am force-stop "+EDITOR);
  shell(ui,"am start -W -n "+EDITOR+"/.TestEditor --ez imOnly false");
  boolean[] visible={false};
  for(int i=0;i<60&&!visible[0];i++){
   SystemClock.sleep(150);main(in,()->visible[0]=invoke(service,"field",NONE)!=null&&get(service,"fairyHit")!=null);
  }
  if(!visible[0])throw new AssertionError("No visible standalone editor/IME/Fairy");
  main(in,()->{
   Object f=invoke(service,"field",NONE);
   var getter=f.getClass().getDeclaredMethod("node");getter.setAccessible(true);
   var node=(AccessibilityNodeInfo)getter.invoke(f);
   var b=new android.os.Bundle();
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,6);
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,6);
   if(!node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,b))throw new AssertionError("Could not anchor seed caret");
  });
  SystemClock.sleep(500);
  for(int pass=0;pass<2;pass++){
   final boolean change=pass==1;
   main(in,()->{
    Object editor=invoke(service,"field",NONE);
    if(editor==null)throw new AssertionError("Editor lost");
    set(service,"target",editor);
    if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("No anchored style target");
    set(service,"bufferedDelivery",true);set(service,"token",123997L);
    set(service,"capture",true);set(service,"hold",false);set(service,"keepTake",true);
    invoke(service,"render",NONE);
   });
   SystemClock.sleep(250);
   tap(in,ui,(View)get(service,"takeStylesChip"));
   var popup=(PopupWindow)get(service,"takeStylesPopup");
   if(popup==null||!popup.isShowing()||popup.isFocusable()||!(Boolean)get(service,"capture"))
    throw new AssertionError("Popup stopped dictation or claimed editor focus");
   tap(in,ui,row(popup.getContentView(),"Вставить без изменений"));
   if(!(Boolean)get(service,"capture")||get(service,"takeStyleSelected")!=DictationPolish.Mode.RAW
        ||get(service,"takeStylesPopup")!=null)
    throw new AssertionError("Style selection must be one-shot and not stop recording");
   if(shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml").contains(change?"beta switched target":SAMPLE))
    throw new AssertionError("Transcript was written before normal stop");
   tap(in,ui,(View)get(service,"fairyHit"));
   if((Boolean)get(service,"capture"))throw new AssertionError("Normal Fairy tap did not stop");
   main(in,()->{
    if(change){
     Object editor=invoke(service,"field",NONE);
     var accessor=editor.getClass().getDeclaredMethod("node");accessor.setAccessible(true);
     var node=(AccessibilityNodeInfo)accessor.invoke(editor);
     var caret=new android.os.Bundle();
     caret.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,0);
     caret.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,0);
     if(!node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,caret))
      throw new AssertionError("Synthetic editor refused caret change");
    }
   });
   SystemClock.sleep(250);
   main(in,()->invoke(service,"finalDictation",new Class<?>[]{String.class},change?"beta switched target":SAMPLE));
   for(int i=0;i<40&&(Long)get(service,"token")!=0;i++)SystemClock.sleep(125);
   var got=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
   if(!got.contains(SAMPLE)||got.indexOf(SAMPLE)!=got.lastIndexOf(SAMPLE)
       ||!got.contains("before")||!got.contains("after")||got.contains("beta switched target"))
    throw new AssertionError("Original editor must get exactly one insertion without data loss, changed caret none: "+got);
   if(get(service,"takeStyleSelected")!=null||get(service,"takeStylesChip")!=null)
    throw new AssertionError("One-shot mode leaked across sessions");
   if(change&&!DictationOverlayService.peekLatestRecovery().contains("beta switched target"))
    throw new AssertionError("Original text must be recoverable after a caret change");
  }
  fanGeometry();
  held(in,ui,service,true,1);
  held(in,ui,service,true,0);
  held(in,ui,service,false,0);
  qwen(in,ui,service,false);
  qwen(in,ui,service,true);
 }

 private static int[] center(Instrumentation in,View v){
  int[] p=new int[2];main(in,()->{if(v==null||!v.isShown())throw new AssertionError("Missing gesture target");
   v.getLocationOnScreen(p);p[0]+=v.getWidth()/2;p[1]+=v.getHeight()/2;});return p;
 }
 private static void touch(UiAutomation ui,long t,int action,int[] p){
  MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,p[0],p[1],0);
  e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
  if(!ui.injectInputEvent(e,true))throw new AssertionError("Touch test event not injected");
  e.recycle();SystemClock.sleep(65);
 }
 private static void held(Instrumentation in,UiAutomation ui,Object service,boolean select,int side)throws Exception{
  main(in,()->DictationAppearance.savePosition(in.getTargetContext(),side,0,4));
  SystemClock.sleep(480);
  final int[] fairy=center(in,(View)get(service,"fairyHit"));
  long down=SystemClock.uptimeMillis();touch(ui,down,MotionEvent.ACTION_DOWN,fairy);
  main(in,()->{
   var f=invoke(service,"field",NONE);
   set(service,"target",f);set(service,"token",156924L);
   set(service,"hold",true);set(service,"beganOnDown",true);set(service,"capture",true);
   if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("Cannot prove hold target");
   invoke(service,"render",NONE);
  });
  SystemClock.sleep(280);
  if(select){
   int[] chip=center(in,(View)get(service,"takeStylesChip"));
   touch(ui,down,MotionEvent.ACTION_MOVE,chip);SystemClock.sleep(220);
   var panel=(View)get(service,"heldStylePanel");
   if(panel==null||!panel.isAttachedToWindow()||!(Boolean)get(service,"capture"))
    throw new AssertionError("Held stream did not open the style overlay");
   var lp=(android.view.WindowManager.LayoutParams)panel.getLayoutParams();
   int both=android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
   if((lp.flags&both)!=both)throw new AssertionError("Held overlay may steal touch or focus");
   verifyFanCenter(in,(View)get(service,"takeStylesChip"),panel);
   var mode=side==1?DictationPolish.Mode.STONE:DictationPolish.Mode.RAW;
   View cell=row(panel,side==1?DictationPolish.label(mode):"Без изменений");
   int[] choice=center(in,cell);touch(ui,down,MotionEvent.ACTION_MOVE,choice);SystemClock.sleep(160);
   if(!cell.isSelected()||!(Boolean)get(service,"capture"))throw new AssertionError("Held entry not highlighted before release");
   shell(ui,"screencap -p /sdcard/eva-style-wheel-"+(side==1?"right":"left")+".png");
   touch(ui,down,MotionEvent.ACTION_UP,choice);
   if(get(service,"takeStyleSelected")!=mode)
    throw new AssertionError("Held release did not select exactly one style");
  }else{
   touch(ui,down,MotionEvent.ACTION_UP,fairy);
   if(get(service,"takeStyleSelected")!=null)throw new AssertionError("Default hold release chose a style");
  }
  if((Boolean)get(service,"capture")||get(service,"heldStylePanel")!=null)
   throw new AssertionError("Held release did not finalize and dismiss overlay");
  String sample=select?(side==1?"Я проверю правый принтер.":"Gamma left holding test."):"Delta default test.";
  String expected=select&&side==1?"Я проверять правый принтер.":sample;
  main(in,()->invoke(service,"finalDictation",new Class<?>[]{String.class},sample));
  for(int i=0;i<45&&(Long)get(service,"token")!=0;i++)SystemClock.sleep(120);
  String got=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
  if(!got.contains(expected)||got.lastIndexOf(expected)!=got.indexOf(expected)
      ||(select&&side==1&&got.contains(sample)))
   throw new AssertionError("Hold result not applied once: "+got);
 }

 private static void qwen(Instrumentation in,UiAutomation ui,Object service,boolean cancel)throws Exception{
  var models=new OfflineLlmModels(in.getTargetContext());
  if(!models.present(OfflineLlmModels.Model.QWEN_08B))return;
  String before=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
  String original=cancel?"Это исходный текст, который нужно сохранить после отмены.":"Я отправлю письмо Паше завтра, пожалуйста проверь документ.";
  main(in,()->{
   var f=invoke(service,"field",NONE);set(service,"target",f);
   if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("Cannot prove Qwen test target");
   set(service,"token",176942L);set(service,"bufferedDelivery",true);set(service,"hold",false);
   set(service,"capture",true);invoke(service,"render",NONE);
  });
  SystemClock.sleep(300);tap(in,ui,(View)get(service,"takeStylesChip"));
  PopupWindow popup=(PopupWindow)get(service,"takeStylesPopup");
  tap(in,ui,row(popup.getContentView(),DictationPolish.label(DictationPolish.Mode.BUSINESS)));
  if((Boolean)get(service,"takeStyleRunning"))throw new AssertionError("Qwen progress before stop");
  tap(in,ui,(View)get(service,"fairyHit"));
  main(in,()->{
   invoke(service,"finalDictation",new Class<?>[]{String.class},original);
   TextView busy=(TextView)get(service,"takeStyleBusyLabel");
   if(!(Boolean)get(service,"takeStyleRunning")||!busy.isShown()||!"Правлю текст…".contentEquals(busy.getText()))
    throw new AssertionError("No visible progress for a real accepted Qwen job");
  });
  if(cancel){
   tap(in,ui,(View)get(service,"x"));
   if((Long)get(service,"token")!=0||!DictationOverlayService.peekLatestRecovery().contains(original))
    throw new AssertionError("Cancel must keep the original draft and clear the token");
   if(!before.equals(shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml")))
    throw new AssertionError("Cancelled style must not modify the editor");
   android.util.Log.i("EvaOneShotQA","Actual style cancel retained original only in recovery");
   return;
  }
  for(int i=0;i<165&&(Long)get(service,"token")!=0;i++)SystemClock.sleep(125);
  if((Long)get(service,"token")!=0||(Boolean)get(service,"takeStyleRunning"))
   throw new AssertionError("Qwen reply/timeout leaked the recording token");
  String after=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
  if(after.equals(before)||!after.contains("before")||!after.contains("after"))
   throw new AssertionError("Qwen completion must insert exactly once retaining original editor text: "+after);
  android.util.Log.i("EvaOneShotQA","Qwen actual model accepted, progress visible, final insertion verified");
 }

 private static Object focusedFixture(Instrumentation in,UiAutomation ui)throws Exception{
  var app=in.getTargetContext();
  app.getSharedPreferences(DictationOverlayService.PREFS,0).edit().putBoolean("enabled",true).commit();
  shell(ui,"pm grant "+app.getPackageName()+" android.permission.RECORD_AUDIO");
  shell(ui,"settings put secure enabled_accessibility_services null");SystemClock.sleep(350);
  shell(ui,"settings put secure enabled_accessibility_services "+app.getPackageName()+"/"+DictationOverlayService.class.getName());
  shell(ui,"settings put secure accessibility_enabled 1");
  for(int i=0;i<85&&!DictationOverlayService.isConnected();i++)SystemClock.sleep(155);
  Object service=field("live").get(null);
  if(service==null)throw new AssertionError("Accessibility overlay not connected");
  shell(ui,"am force-stop "+EDITOR);
  shell(ui,"am start -W -n "+EDITOR+"/.TestEditor --ez imOnly false");
  // The fixture can come up behind a stock System UI ANR during a starved boot.
  for(int i=0;i<30;i++){
   var root=ui.getRootInActiveWindow();
   var wait=root==null?java.util.List.<AccessibilityNodeInfo>of():root.findAccessibilityNodeInfosByText("Wait");
   if(root!=null&&!root.findAccessibilityNodeInfosByText("System UI isn't responding").isEmpty()&&!wait.isEmpty()){
    wait.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);SystemClock.sleep(800);continue;
   }
   var editor=root==null?java.util.List.<AccessibilityNodeInfo>of():root.findAccessibilityNodeInfosByText("before");
   if(!editor.isEmpty()){
    var b=new android.graphics.Rect();editor.get(0).getBoundsInScreen(b);
    if(!b.isEmpty()){shell(ui,"input tap "+b.centerX()+" "+b.centerY());break;}
   }
   SystemClock.sleep(250);
  }
  boolean[] visible={false};
  for(int i=0;i<85&&!visible[0];i++){
   SystemClock.sleep(150);main(in,()->visible[0]=invoke(service,"field",NONE)!=null&&get(service,"fairyHit")!=null);
  }
  if(!visible[0])throw new AssertionError("No visible standalone editor/IME/Fairy");
  return service;
 }
 static void runWheel(Instrumentation in)throws Exception{
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=focusedFixture(in,ui);
  shell(ui,"input keyevent KEYCODE_MOVE_END");SystemClock.sleep(450);
  fanGeometry();
  held(in,ui,service,true,1);
  held(in,ui,service,true,0);
  held(in,ui,service,false,0);
  android.util.Log.i("EvaWheelQA","Both actual held fan sides centered, highlighted and inserted once; raw default retained.");
 }
 static void runStone(Instrumentation in)throws Exception{
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=focusedFixture(in,ui);
  String input="Я проверю принтер.", target="Я проверять принтер.";
  stoneTake(in,ui,service,input,target,20041L);
  android.util.Log.i("EvaStoneQA","Short Stone after actual popup scroll and tap: exactly one transformed insertion.");
  String longInput="Тест длинной диктовки. "+(input+" ").repeat(31)+"Конец проверки.";
  String longTarget="Тест длинной диктовки. "+(target+" ").repeat(31)+"Конец проверки.";
  stoneTake(in,ui,service,longInput,longTarget,20042L);
  android.util.Log.i("EvaStoneQA","Long Stone >540 after actual popup scroll and tap: exactly one transformed insertion.");
 }
 private static void stoneTake(Instrumentation in,UiAutomation ui,Object service,String original,String expected,long id)throws Exception{
  shell(ui,"input keyevent KEYCODE_MOVE_END");SystemClock.sleep(300);
  main(in,()->{
   Object f=invoke(service,"field",NONE);
   var getter=f.getClass().getDeclaredMethod("node");getter.setAccessible(true);
   var node=(AccessibilityNodeInfo)getter.invoke(f);
   int caret=node.getText().length();
   var b=new android.os.Bundle();
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,caret);
   b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,caret);
   if(node.getTextSelectionStart()!=caret||node.getTextSelectionEnd()!=caret)
    node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,b);
  });
  SystemClock.sleep(450);
  main(in,()->{
   Object f=invoke(service,"field",NONE);set(service,"target",f);
   if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("No anchored style target");
   set(service,"bufferedDelivery",true);set(service,"token",id);set(service,"capture",true);set(service,"hold",false);
   invoke(service,"render",NONE);
  });
  SystemClock.sleep(260);
  PopupWindow selectedPopup=null;
  for(int attempt=0;attempt<3&&selectedPopup==null;attempt++){
   View[] ready=new View[1];main(in,()->ready[0]=(View)get(service,"takeStylesChip"));
   if(ready[0]==null)throw new AssertionError("Styles chip missing; flags="+get(service,"lastFailure"));
   tap(in,ui,ready[0]);
   SystemClock.sleep(450);
   PopupWindow[] shown=new PopupWindow[1];main(in,()->shown[0]=(PopupWindow)get(service,"takeStylesPopup"));
   if(shown[0]!=null&&shown[0].isShowing())selectedPopup=shown[0];
  }
  final PopupWindow popup=selectedPopup;
  if(popup==null||popup.isFocusable()||!(Boolean)get(service,"capture"))
   throw new AssertionError("No non-focusable live popup after real touches; capture="+get(service,"capture")+", popup="+popup+", fail="+get(service,"lastFailure"));
  View stone=row(popup.getContentView(),DictationPolish.label(DictationPolish.Mode.STONE));
  if(stone==null)throw new AssertionError("Missing Stone mode in popup");
  for(int i=0;i<5;i++){
   var whole=new android.graphics.Rect();
   var clipped=new android.graphics.Rect();int[] screen=new int[2];
   main(in,()->{popup.getContentView().getGlobalVisibleRect(whole);popup.getContentView().getLocationOnScreen(screen);stone.getGlobalVisibleRect(clipped);});
   if(!clipped.isEmpty()&&clipped.height()>=stone.getHeight()*3/4&&whole.contains(clipped.centerX(),clipped.centerY()))break;
   long t=SystemClock.uptimeMillis();int x=screen[0]+whole.width()/2,from=screen[1]+whole.height()*5/6,to=screen[1]+whole.height()/6;
   touch(ui,t,MotionEvent.ACTION_DOWN,new int[]{x,from});
   for(int jump=1;jump<=6;jump++)touch(ui,t,MotionEvent.ACTION_MOVE,new int[]{x,from+(to-from)*jump/6});
   touch(ui,t,MotionEvent.ACTION_UP,new int[]{x,to});SystemClock.sleep(550);
  }
  tap(in,ui,stone);
  if(!(Boolean)get(service,"capture")||get(service,"takeStyleSelected")!=DictationPolish.Mode.STONE||get(service,"takeStylesPopup")!=null)
   throw new AssertionError("Actual bottom-row click did not select Stone while recording");
  var chip=(TextView)get(service,"takeStylesChip");
  if(chip==null||!chip.getText().toString().contains(DictationPolish.label(DictationPolish.Mode.STONE)))
   throw new AssertionError("Selected checkmark label missing");
  String before=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
  tap(in,ui,(View)get(service,"fairyHit"));
  if((Boolean)get(service,"capture")||get(service,"takeStyleSelected")!=DictationPolish.Mode.STONE)
   throw new AssertionError("Style selection did not survive regular Fairy stop");
  main(in,()->invoke(service,"finalDictation",new Class<?>[]{String.class},original));
  for(int i=0;i<65&&(Long)get(service,"token")!=0;i++)SystemClock.sleep(125);
  String after=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
  if(after.equals(before)||!after.contains("before")||!after.contains("after")||!after.contains(expected)
      ||after.indexOf(expected)!=after.lastIndexOf(expected)||after.contains(original))
   throw new AssertionError("Stone expected one transformed insertion; chars="+original.length()+", rawVisible="+after.contains(original)
     +", transformedVisible="+after.contains(expected)+", failure="+get(service,"lastFailure"));
  if(get(service,"takeStyleSelected")!=null||get(service,"takeStylesChip")!=null)
   throw new AssertionError("Style leaked to next recording");
 }

 private static void fanGeometry(){
  for(int[] shape:new int[][]{{6,25,387,740,310,468},{6,25,387,740,83,468},
       {6,44,290,510,243,180},{6,26,314,286,272,95},{6,26,634,356,565,145}}){
   java.util.List<HeldStyleFanLayout.Tile> complete=java.util.List.of();
   for(int w:new int[]{77,68,62,57}){
    var result=HeldStyleFanLayout.place(shape[0],shape[1],shape[2],shape[3],shape[4],shape[5],w,42,5,10);
    if(result.size()==10){complete=result;break;}
   }
   if(complete.size()!=10)throw new AssertionError("Could not fit 10 fan targets: "+java.util.Arrays.toString(shape));
   for(int i=0;i<complete.size();i++){
    var a=complete.get(i);
    if(a.left()<shape[0]||a.right()>shape[2]||a.top()<shape[1]||a.bottom()>shape[3])
     throw new AssertionError("Fan target escaped displayed bounds");
    if(shape[4]>=a.left()&&shape[4]<a.right()&&shape[5]>=a.top()&&shape[5]<a.bottom())
     throw new AssertionError("Style target covers the pencil center");
    for(int j=i+1;j<complete.size();j++)if(a.overlaps(complete.get(j),5))
     throw new AssertionError("Fan targets overlap");
   }
  }
 }
 private static void verifyFanCenter(Instrumentation in,View pencil,View panel){
  main(in,()->{
   var x=panel.getClass().getDeclaredField("centerX");x.setAccessible(true);
   var y=panel.getClass().getDeclaredField("centerY");y.setAccessible(true);
   int[] a=new int[2],b=new int[2];pencil.getLocationOnScreen(a);panel.getLocationOnScreen(b);
   if(Math.abs(a[0]+pencil.getWidth()/2-(b[0]+x.getInt(panel)))>5
        ||Math.abs(a[1]+pencil.getHeight()/2-(b[1]+y.getInt(panel)))>5)
    throw new AssertionError("Rendered fan center is not the on-screen pencil center: pencil "+java.util.Arrays.toString(a)+" fan "+java.util.Arrays.toString(b)+" offset "+x.getInt(panel)+","+y.getInt(panel)+" pencil size "+pencil.getWidth()+"x"+pencil.getHeight());
  });
 }
}

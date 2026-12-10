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
  var failure=new java.util.concurrent.atomic.AtomicReference<Throwable>();
  in.runOnMainSync(()->{try{step.run();}catch(Throwable e){failure.set(e);}});
  if(failure.get()!=null)throw new AssertionError(failure.get());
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
 private static void tapWithShell(Instrumentation in,UiAutomation ui,View v)throws Exception{
  int[] pos=new int[2];main(in,()->{v.getLocationOnScreen(pos);pos[0]+=v.getWidth()/2;pos[1]+=v.getHeight()/2;});
  shell(ui,"input tap "+pos[0]+" "+pos[1]);SystemClock.sleep(500);
 }
 private static View row(View v,String name){
  if(v instanceof TextView text&&(name.contentEquals(text.getText())||name.equals(text.getContentDescription())))return text;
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
   verifyFanMaterial(in,service,(android.widget.FrameLayout)panel);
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
  for(int i=0;i<350&&(Long)get(service,"token")!=0;i++)SystemClock.sleep(125);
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
 // Real service, focused Android editor and committed writes; inject only the ASR transcript.
 static void runQuickNote(Instrumentation in,String mode)throws Exception {
  var c=in.getTargetContext();
  if(!c.getPackageName().endsWith(".qa"))throw new AssertionError("Isolated QA only");
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=focusedFixture(in,ui);
  String expected="Синтетическая заметка " + System.currentTimeMillis() + ".";
  long take=88117L;
  boolean live=mode.equals("quickNoteLive"),held=mode.equals("quickNoteHold");
  if(live||held)main(in,()->{
   DictationAppearance.savePosition(c,1,0,4);set(service,"side",1);
   invoke(service,"loadStyle",NONE);invoke(service,"update",NONE);
  });
  shell(ui,"input keyevent KEYCODE_MOVE_END");
  SystemClock.sleep(450);
  int[] fairy=held?center(in,(View)get(service,"fairyHit")):null;
  long down=SystemClock.uptimeMillis();
  if(held)touch(ui,down,MotionEvent.ACTION_DOWN,fairy);
  main(in,()->{
   Object f=invoke(service,"field",NONE);
   set(service,"target",f);
   if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("No anchored target");
   set(service,"bufferedDelivery",true);set(service,"token",take);
   set(service,"capture",true);set(service,"hold",held);
   if(held)set(service,"beganOnDown",true);
   if(!held)invoke(service,"chooseLiveStyle",new Class<?>[]{long.class,DictationPolish.Mode.class},take,DictationPolish.Mode.RAW);
   invoke(service,"render",NONE);
  });
  if(live||held){
   SystemClock.sleep(300);
   var remember=(View)get(service,"takeRememberChip");
   var pencilView=(View)get(service,"takeStylesChip");
   int[] pencil=center(in,pencilView),save=center(in,remember);
   if(!((TextView)remember).getText().toString().isEmpty()||remember.getContentDescription()==null)
    throw new AssertionError("Remember must be an accessible icon, not text");
   var backdrop=(View)get(service,"overlay");
    float fairyAlpha=DictationAppearance.load(c).alpha();
    float buttonsAlpha=KeyboardButtonAppearance.load(c).alpha();
   main(in,()->{
    assertGlass(pencilView.getBackground());
    assertGlass(remember.getBackground());
     assertCompactGlass(pencilView);
     assertCompactGlass(remember);
     assertMaterialIndependence();
    if(live){
     if(backdrop.getBackground()!=null)throw new AssertionError("Fairy must not share a background with the status pill");
     assertGlass((android.graphics.drawable.Drawable)get(service,"recordingPill"));
      var dots=(RecordingDots)get(service,"hint");
      if(RecordingDots.hop(0,150,true)<.99f||RecordingDots.hop(1,150,true)!=0
       ||RecordingDots.hop(1,330,true)<.99f||RecordingDots.hop(2,510,true)<.99f
       ||RecordingDots.hop(0,150,false)!=0)throw new AssertionError("Dots should hop in a progressive wave");
      var activeField=RecordingDots.class.getDeclaredField("active");
      activeField.setAccessible(true);
      if(!activeField.getBoolean(dots))throw new AssertionError("Record dots not active");

    }
   });
    if(pencilView.getAlpha()!=buttonsAlpha||remember.getAlpha()!=buttonsAlpha||
       ((View)get(service,"fairyHit")).getAlpha()!=fairyAlpha||backdrop.getAlpha()!=1f)
     throw new AssertionError("Fairy and neighboring buttons need independent opacity");
    if(live&&fairyAlpha==buttonsAlpha)throw new AssertionError("Fixture must set different opacities");
    if(live&&KeyboardButtonAppearance.load(c).size()!=117)throw new AssertionError("Independent size fixture missing");
   if(live){
    if(save[0]>=pencil[0]||Math.abs(save[1]-pencil[1])>Math.round(4*c.getResources().getDisplayMetrics().density))throw new AssertionError("Remember must be to the left of the pencil; pencil="+java.util.Arrays.toString(pencil)+", save="+java.util.Arrays.toString(save));
    shell(ui,"screencap -p /sdcard/eva-beta30-glass-idle.png");
    tap(in,ui,remember);
    SystemClock.sleep(280);
    shell(ui,"screencap -p /sdcard/eva-beta30-glass-marked.png");
   }else{
    if(save[1]<=pencil[1])throw new AssertionError("Remember must be below the pencil when holding");
    touch(ui,down,MotionEvent.ACTION_MOVE,pencil);
    SystemClock.sleep(200);
    if(get(service,"heldStylePanel")==null)throw new AssertionError("Style fan missing");
    touch(ui,down,MotionEvent.ACTION_MOVE,save);
    if(!remember.isSelected())throw new AssertionError("Remember did not highlight");
    touch(ui,down,MotionEvent.ACTION_UP,save);
   }
   if(!(Boolean)get(service,"rememberCurrentTake")||get(service,"quickSavedText")!=null)
    throw new AssertionError("Must arm note without saving during recording");
  }
  main(in,()->invoke(service,"finalDictation",new Class<?>[]{String.class},expected));
  for(int i=0;i<80&&((Long)get(service,"token")!=0||get(service,"revisionEnd")==null);i++)SystemClock.sleep(120);
  String editorBefore=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
  if(!editorBefore.contains(expected))throw new AssertionError("Expected dictation missing");
   main(in,()->{
    var row=(View)get(service,"overlay");
    var pencil=(View)get(service,"revisionButton");
    if(row==null||pencil==null||pencil.getVisibility()!=View.VISIBLE||row.getBackground()!=null
     ||pencil.getBackground()!=null||get(service,"recordingPill")!=null)
      throw new AssertionError("An outer frame survived after insertion or pencil hidden");
   });
   if(live)shell(ui,"screencap -p /sdcard/eva-beta34-after-insert.png");
  if(!live&&!held)main(in,()->{
   if(!((android.view.View)get(service,"revisionButton")).performClick())throw new AssertionError("Could not open pencil");
   var save=(android.view.View)get(service,"revisionRemember");
   if(!save.isShown())throw new AssertionError("Missing quick note action on pencil row");
   if(!((View)get(service,"revisionBusiness")).performClick())throw new AssertionError("Could not open styles");
   var popup=(PopupWindow)get(service,"revisionStyles");
   if(popup==null||!popup.isShowing())throw new AssertionError("Styles popup missing");
   var rows=(android.widget.LinearLayout)((android.widget.ScrollView)popup.getContentView()).getChildAt(0);
   var firstAction=(TextView)rows.getChildAt(1);
   if(!"\u0417\u0430\u043f\u043e\u043c\u043d\u0438\u0442\u044c".contentEquals(firstAction.getText())||!firstAction.performClick())
    throw new AssertionError("Remember must be the first popup action");
  });
  for(int i=0;i<80&&!expected.equals(get(service,"quickSavedText"));i++)SystemClock.sleep(120);
  if(!expected.equals(get(service,"quickSavedText"))){
   Object bubble=get(service,"thought");
   String status=bubble==null?"no bubble":((TextView)bubbleLabel(bubble)).getText().toString();
   throw new AssertionError("No confirmed quick note; "+status+", busy="+get(service,"quickSaveBusy")
       +", request issued="+(get(service,"quickRequestId")!=null));
  }
  String id=(String)get(service,"quickRequestId");
  if(QuickNoteBridge.save(c,expected,id)!=QuickNoteBridge.Result.SAVED)
   throw new AssertionError("Retry did not find the same note");
  main(in,()->{invoke(service,"quickRemember",NONE);});
  if(!id.equals(get(service,"quickRequestId")))throw new AssertionError("Repeated action changed identity");
  String editorAfter=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
  if(!editorBefore.equals(editorAfter))throw new AssertionError("Quick note touched editor");
  String saved=shell(ui,"run-as ru.nanospora.evashadow.notebook.debug cat files/notes/"+id+"/text.txt");
  if(!saved.strip().equals(expected))throw new AssertionError("Notebook did not receive the exact dictated fragment");
 }
 static void markedNoteWithoutEditorReceipt(Instrumentation in)throws Exception{
  var c=in.getTargetContext();
  if(!android.os.Build.FINGERPRINT.contains("sdk_gphone")||
      android.provider.Settings.Global.getInt(c.getContentResolver(),"airplane_mode_on",0)!=1)
   throw new AssertionError("Dedicated offline emulator only");
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  var prefs=c.getSharedPreferences(DictationOverlayService.PREFS,0);
  var prev=prefs.getAll();
  Object service=focusedFixture(in,ui);
  String sample="Проверочная заметка без подтверждения вставки "+System.currentTimeMillis()+".";
  var keys=new String[]{DictationKeyboardTools.COLLAPSE,DictationKeyboardTools.REMEMBER_VISIBLE};
  try{
   main(in,()->{
    DictationKeyboardTools.collapseSwitch(c).setChecked(false);
    DictationKeyboardTools.rememberSwitch(c).setChecked(true);
    Object f=invoke(service,"field",NONE);set(service,"target",f);
    if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("No anchored editor");
    set(service,"bufferedDelivery",true);set(service,"token",912014L);
    set(service,"capture",true);set(service,"hold",false);
    invoke(service,"chooseLiveStyle",new Class<?>[]{long.class,DictationPolish.Mode.class},912014L,DictationPolish.Mode.RAW);
    invoke(service,"render",NONE);
   });
   SystemClock.sleep(450);
   tap(in,ui,(View)get(service,"takeRememberChip"));
   if(!(Boolean)get(service,"rememberCurrentTake"))throw new AssertionError("Remember was not explicitly selected");
   String before=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
   main(in,()->{
    set(service,"blocked",true);
    invoke(service,"completeTranscript",new Class<?>[]{String.class,boolean.class,String.class},sample,false,null);
   });
   for(int i=0;i<110&&!sample.equals(get(service,"quickSavedText"));i++)SystemClock.sleep(120);
   if(!sample.equals(get(service,"quickSavedText")))throw new AssertionError("Notebook did not confirm explicitly marked note");
   if(!before.equals(shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml")))
    throw new AssertionError("Rejected editor was changed");
   String request=(String)get(service,"quickRequestId");
   if(QuickNoteBridge.save(c,sample,request)!=QuickNoteBridge.Result.SAVED)
    throw new AssertionError("Idempotent retry lost the note");
  }finally{
   var e=prefs.edit();
   for(String k:keys){if(prev.get(k) instanceof Boolean b)e.putBoolean(k,b);else e.remove(k);}
   e.commit();
  }
 }
 static void keyboardStylesOff(Instrumentation in)throws Exception{
  var c=in.getTargetContext();
  var prefs=c.getSharedPreferences(DictationOverlayService.PREFS,0);
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=focusedFixture(in,ui);
  var initialMode=DictationPolish.mode(c);
  var key=DictationKeyboardTools.STYLES_VISIBLE;
  boolean has=prefs.contains(key),before=DictationKeyboardTools.styles(c);
  String sample="Synthetic style toggle " + System.currentTimeMillis() + ".";
  long take=99117L;
  try{
   main(in,()->{
    var toggle=DictationKeyboardTools.stylesSwitch(c);
    toggle.setChecked(true);toggle.setChecked(false);
    if(DictationKeyboardTools.styles(c)||DictationPolish.mode(c)!=initialMode)throw new AssertionError("Control must hide styles but keep saved mode");
    Object f=invoke(service,"field",NONE);
    set(service,"target",f);
    if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("No anchored target");
    set(service,"bufferedDelivery",true);set(service,"token",take);
    set(service,"capture",true);set(service,"hold",false);
    invoke(service,"render",NONE);
   });
   SystemClock.sleep(300);
   if(get(service,"takeStylesChip")!=null||get(service,"heldStylePanel")!=null)
    throw new AssertionError("Style UI still visible while off");
   var book=(View)get(service,"takeRememberChip");
   center(in,book);
   main(in,()->invoke(service,"finalDictation",new Class<?>[]{String.class},sample));
   for(int i=0;i<80&&((Long)get(service,"token")!=0||get(service,"revisionEnd")==null);i++)SystemClock.sleep(120);
   String editor=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
   if(!editor.contains(sample)||editor.indexOf(sample)!=editor.lastIndexOf(sample))throw new AssertionError("Raw dictation not inserted exactly once");
   main(in,()->{
    if(((View)get(service,"revisionButton")).isShown())throw new AssertionError("Pencil still visible after insertion");
    var item=(View)get(service,"revisionRemember");
    if(!item.isShown()||!item.performClick())throw new AssertionError("Independent Remember button missing");
   });
   for(int i=0;i<80&&!sample.equals(get(service,"quickSavedText"));i++)SystemClock.sleep(120);
   if(!sample.equals(get(service,"quickSavedText")))throw new AssertionError("Remember while styles are off must save exact text");
   if(!editor.equals(shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml")))throw new AssertionError("Remember changed the editor");
   main(in,()->{
    var toggle=DictationKeyboardTools.stylesSwitch(c);toggle.setChecked(true);
    invoke(service,"render",NONE);
    if(!DictationKeyboardTools.styles(c)||DictationPolish.mode(c)!=initialMode
        ||!((View)get(service,"revisionButton")).isShown())throw new AssertionError("Did not restore style controls");
   });
  }finally{var restore=prefs.edit();if(has)restore.putBoolean(key,before);else restore.remove(key);restore.commit();}
 }
 static void recordingDotsBalance(Instrumentation in,android.os.Bundle options)throws Exception{
  var c=in.getTargetContext();
  if(!c.getPackageName().endsWith(".factory52b")||!android.os.Build.FINGERPRINT.contains("sdk_gphone")
     ||android.provider.Settings.Global.getInt(c.getContentResolver(),"airplane_mode_on",0)!=1)
   throw new AssertionError("Dedicated offline QA app only");
  var pref=c.getSharedPreferences(DictationOverlayService.PREFS,0);var old=pref.getAll();
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=null;
  try{
   pref.edit().putString("engine","GIGA4").commit();
   boolean collapsed=!"independent".equals(options.getString("dotsPanel","collapsed"));
   main(in,()->DictationKeyboardTools.collapseSwitch(c).setChecked(collapsed));
   int selectedSide=Integer.parseInt(options.getString("dotsSide","1"));
   DictationAppearance.savePosition(c,selectedSide,-107,10);
   for(boolean dark:new boolean[]{Boolean.parseBoolean(options.getString("dotsDark","false"))}){
    shell(ui,"cmd uimode night "+(dark?"yes":"no"));SystemClock.sleep(700);
    service=focusedFixture(in,ui);
    for(int side:new int[]{selectedSide}){
     final Object live=service;
     main(in,()->{DictationAppearance.savePosition(c,side,-107,10);
      invoke(live,"loadStyle",NONE);invoke(live,"update",NONE);});
     SystemClock.sleep(1200);
     var root=ui.getRootInActiveWindow();
     var editors=root==null?java.util.List.<AccessibilityNodeInfo>of():root.findAccessibilityNodeInfosByText("before");
     if(editors.isEmpty())throw new AssertionError("Synthetic text field missing");
     var targetBounds=new android.graphics.Rect();editors.get(0).getBoundsInScreen(targetBounds);
     shell(ui,"input tap "+targetBounds.centerX()+" "+targetBounds.centerY());
     SystemClock.sleep(700);main(in,()->invoke(live,"update",NONE));
     // Use the user's actual Fairy tap; do not fake a capture flag or transcript.
     tapWithShell(in,ui,(View)get(live,"fairyHit"));
     for(int i=0;i<100&&!(Boolean)get(live,"capture");i++)SystemClock.sleep(150);
     if(!(Boolean)get(live,"capture")){
      shell(ui,"screencap -p /sdcard/dots-200-failed.png");
      throw new AssertionError("Actual recording did not start: dark="+dark+" side="+side+" gate="+get(live,"lastGate")+" token="+get(live,"token")+" waiting="+get(live,"waiting")+" failure="+get(live,"lastFailure"));
     }
     SystemClock.sleep(900);
     if("open".equals(options.getString("dotsPanel"))){
      tapWithShell(in,ui,(View)get(live,"takeCategoriesChip"));SystemClock.sleep(300);
      if(get(live,"inlineTools")==null)throw new AssertionError("Arrow did not reveal tools");
     }
     main(in,()->{
      var pill=new android.graphics.Rect();
      if(!(Boolean)invoke(live,"recordingPillBounds",new Class<?>[]{android.graphics.Rect.class},pill))throw new AssertionError("Missing pill");
      var dots=(View)get(live,"hint");var cancel=(TextView)get(live,"x");
      var buttons=KeyboardButtonAppearance.load(c);float den=c.getResources().getDisplayMetrics().density;
      float center=dots.getLeft()+dots.getWidth()/2f+dots.getTranslationX();
      float radius=(2.35f*buttons.scale()+.9f)*den,spread=8*den*buttons.scale();
      float cancelCenter=cancel.getLeft()+cancel.getWidth()/2f;
      var ink=new android.graphics.Rect();cancel.getPaint().getTextBounds("×",0,1,ink);
      float frameGap=side>0?pill.right-.9f*den-(center+spread+radius):center-spread-radius-(pill.left+.9f*den);
      float cancelGap=Math.abs(center-cancelCenter)-spread-radius-ink.width()/2f;
      if(Math.abs(frameGap-cancelGap)>3*den||frameGap<5*den||cancelGap<5*den)
       throw new AssertionError("Unbalanced dots: frame="+frameGap/den+" cancel="+cancelGap/den);
      if(cancel.getWidth()!=Math.round(buttons.hit()*den)||cancel.getHeight()!=Math.round(buttons.hit()*den))
       throw new AssertionError("Cancel hit target changed");
      int[] cp=new int[2];cancel.getLocationOnScreen(cp);
      var cancelCore=new android.graphics.Rect(cp[0],cp[1],cp[0]+cancel.getWidth(),cp[1]+cancel.getHeight());cancelCore.inset(Math.round(14*den),Math.round(14*den));
      for(String name:new String[]{"takeRememberChip","takeStylesChip","takeCategoriesChip","inlineTools"}){
       var tool=(View)get(live,name);if(tool==null||!tool.isShown())continue;
       int[] tp=new int[2];tool.getLocationOnScreen(tp);
       var bounds=new android.graphics.Rect(tp[0],tp[1],tp[0]+tool.getWidth(),tp[1]+tool.getHeight());
       if(android.graphics.Rect.intersects(cancelCore,bounds))throw new AssertionError("Cancel covered by "+name);
      }
      if("open".equals(options.getString("dotsPanel"))){
       var row=(View)get(live,"inlineTools");var arrow=(View)get(live,"takeCategoriesChip");
       int[] rp=new int[2],ap=new int[2];row.getLocationOnScreen(rp);arrow.getLocationOnScreen(ap);
       boolean above=rp[1]+row.getHeight()<=ap[1];
       if(!above&&(side>0?rp[0]+row.getWidth()>ap[0]:rp[0]<ap[0]+arrow.getWidth()))
        throw new AssertionError("Tools open towards the pill instead of away from it");
       var pencil=(View)get(live,"inlineStyle");var remember=(View)get(live,"inlineRemember");
       if(pencil!=null&&remember!=null&&(side>0?pencil.getLeft()<remember.getLeft():pencil.getLeft()>remember.getLeft()))
        throw new AssertionError("Tool order is not mirrored");
      }
      if(RecordingDots.hop(0,150,true)<.99f||RecordingDots.hop(1,330,true)<.99f||RecordingDots.hop(2,510,true)<.99f)
       throw new AssertionError("Animation changed");
     });
     shell(ui,"screencap -p /sdcard/dots-200-"+(dark?"dark":"light")+"-"+(side>0?"right":"left")+"-"+options.getString("dotsPanel","collapsed")+".png");
     tapWithShell(in,ui,(View)get(live,"x"));
     for(int i=0;i<30&&((Boolean)get(live,"capture")||(Long)get(live,"token")!=0);i++)SystemClock.sleep(100);
     if((Boolean)get(live,"capture")||(Long)get(live,"token")!=0)throw new AssertionError("Cancel tap did not stop recording");
    }
   }
  }finally{
   if(service!=null){final Object live=service;main(in,()->invoke(live,"abort",new Class<?>[]{boolean.class},true));}
   var e=pref.edit().clear();
   for(var item:old.entrySet()){
    Object v=item.getValue();String k=item.getKey();
    if(v instanceof String x)e.putString(k,x);else if(v instanceof Boolean x)e.putBoolean(k,x);
    else if(v instanceof Integer x)e.putInt(k,x);else if(v instanceof Long x)e.putLong(k,x);
    else if(v instanceof Float x)e.putFloat(k,x);
   }
   e.commit();
  }
 }
 static void factoryChipSpacing(Instrumentation in)throws Exception{
  var c=in.getTargetContext();
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=focusedFixture(in,ui);
  var pref=c.getSharedPreferences(DictationOverlayService.PREFS,0);
  var old=pref.getAll();
  try{
   for(int side:new int[]{1,0}){
    main(in,()->{try{
     DictationKeyboardTools.collapseSwitch(c).setChecked(true);
     DictationKeyboardTools.stylesSwitch(c).setChecked(true);
     DictationAppearance.savePosition(c,side,-107,10);
     invoke(service,"loadStyle",NONE);invoke(service,"update",NONE);
     set(service,"target",invoke(service,"field",NONE));
     if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("Editor missing");
     set(service,"bufferedDelivery",true);set(service,"token",88132L);
     set(service,"capture",true);set(service,"hold",false);invoke(service,"render",NONE);
    }catch(Exception e){throw new AssertionError(e);}});
    SystemClock.sleep(780);
    main(in,()->{
     var pill=new android.graphics.Rect();
     if(!(Boolean)invoke(service,"recordingPillBounds",new Class<?>[]{android.graphics.Rect.class},pill))
      throw new AssertionError("Pill not visible");
     var overlay=(View)get(service,"overlay");var glyph=(View)get(service,"fairy");var chip=(View)get(service,"takeCategoriesChip");
     if(chip==null||!chip.isShown())throw new AssertionError("Arrow missing");
     int[] base=new int[2],face=new int[2],arrow=new int[2];
     overlay.getLocationOnScreen(base);glyph.getLocationOnScreen(face);chip.getLocationOnScreen(arrow);
     var b=KeyboardButtonAppearance.load(c);float den=c.getResources().getDisplayMetrics().density;
     float inset=(.9f+(b.hit()-b.visualChip())/2f)*den;
     float bodyInset=.9f*den;
     float fairyGap=side>0?face[0]-(base[0]+pill.right-bodyInset):base[0]+pill.left+bodyInset-(face[0]+glyph.getWidth());
     float chipGap=side>0?base[0]+pill.left+bodyInset-(arrow[0]+chip.getWidth()-inset):arrow[0]+inset-(base[0]+pill.right-bodyInset);
     if(Math.abs(fairyGap-chipGap)>2.5f||chipGap<0)
      throw new AssertionError("Side "+side+" fairy gap="+fairyGap+" arrow gap="+chipGap);
    });
    tap(in,ui,(View)get(service,"takeCategoriesChip"));SystemClock.sleep(300);
    if(get(service,"inlineTools")==null)throw new AssertionError("Arrow did not expand tools");
    main(in,()->invoke(service,"abort",new Class<?>[]{boolean.class},true));
   }
  }finally{
   var e=pref.edit();
   for(String k:new String[]{DictationKeyboardTools.COLLAPSE,DictationKeyboardTools.STYLES_VISIBLE}){
    if(old.get(k) instanceof Boolean v)e.putBoolean(k,v);else e.remove(k);
   }
   e.commit();
  }
 }
 static void keyboardCategories(Instrumentation in)throws Exception{
  var c=in.getTargetContext();
  var prefs=c.getSharedPreferences(DictationOverlayService.PREFS,0);
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=focusedFixture(in,ui);
  String[] keys={DictationKeyboardTools.STYLES_VISIBLE,DictationKeyboardTools.TRANSLATION_VISIBLE,DictationKeyboardTools.COLLAPSE,DictationKeyboardTools.REMEMBER_VISIBLE};
  java.util.Map<String,?> saved=prefs.getAll();
  long take=99218L;
  try{
   main(in,()->{
    DictationKeyboardTools.stylesSwitch(c).setChecked(true);
    DictationKeyboardTools.translationSwitch(c).setChecked(true);
    DictationKeyboardTools.collapseSwitch(c).setChecked(true);
     DictationKeyboardTools.rememberSwitch(c).setChecked(true);
    var f=invoke(service,"field",NONE);set(service,"target",f);
    if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("No anchored target");
    set(service,"bufferedDelivery",true);set(service,"token",take);set(service,"capture",true);set(service,"hold",false);
    invoke(service,"render",NONE);
   });
   if(get(service,"takeStylesChip")!=null||get(service,"takeRememberChip")!=null)throw new AssertionError("Individual tools still visible");
   SystemClock.sleep(460);
   View arrow=(View)get(service,"takeCategoriesChip");
   tap(in,ui,arrow);
   SystemClock.sleep(250);
    if(get(service,"takeCategoriesPopup")!=null)throw new AssertionError("Arrow must not open a popup");
    View expanded=(View)get(service,"inlineTools"), translation=(View)get(service,"inlineTranslation");
    View remember=(View)get(service,"inlineRemember"), pencil=(View)get(service,"inlineStyle");
    if(expanded==null||translation==null||remember==null||pencil==null)throw new AssertionError("Inline actions missing row="+(expanded!=null)+" trans="+(translation!=null)
      +" remember="+(remember!=null)+" pencil="+(pencil!=null)+" expanded="+get(service,"categoriesExpanded")
      +" collapse="+DictationKeyboardTools.collapsed(c)+" enabled="+DictationKeyboardTools.styles(c)+"/"+
         DictationKeyboardTools.translation(c)+"/"+DictationKeyboardTools.remember(c)
      +" token="+get(service,"token")+" capture="+get(service,"capture"));
    int[] placed=center(in,expanded),origin=center(in,arrow);
    int y1=center(in,remember)[1],y2=center(in,translation)[1],y3=center(in,pencil)[1];
    if(y1!=y2||y2!=y3)throw new AssertionError("Inline icons not on the same centerline: "+y1+"/"+y2+"/"+y3);
    if(placed[0]>=origin[0]&&placed[1]>=origin[1])
      throw new AssertionError("Right-hand tools must expand left or move above on narrow screens");
    assertTranslationBadge(in,translation,"","Переводчик диктовки");
    tap(in,ui,translation);
    SystemClock.sleep(250);
    var second=(PopupWindow)get(service,"takeCategoriesPopup");
    if(second==null||row(second.getContentView(),"Английский → Русский")==null)throw new AssertionError("Directions unavailable");
    tap(in,ui,row(second.getContentView(),"Русский → Английский"));
    if(get(service,"takeTranslation")!=DictationTranslation.Direction.RU_TO_EN)throw new AssertionError("Wrong translation direction");
    assertTranslationBadge(in,(View)get(service,"inlineTranslation"),"EN","Переводчик диктовки: на английский");
    chooseTranslation(in,ui,service,"inlineTranslation","Английский → русский");
    assertTranslationBadge(in,(View)get(service,"inlineTranslation"),"RU","Переводчик диктовки: на русский");
    chooseTranslation(in,ui,service,"inlineTranslation","Не переводить");
    assertTranslationBadge(in,(View)get(service,"inlineTranslation"),"","Переводчик диктовки");
    main(in,()->{DictationKeyboardTools.collapseSwitch(c).setChecked(false);invoke(service,"render",NONE);});
    SystemClock.sleep(350);
    assertTranslationBadge(in,(View)get(service,"takeCategoriesChip"),"","Переводчик диктовки");
    chooseTranslation(in,ui,service,"takeCategoriesChip","Английский → русский");
    assertTranslationBadge(in,(View)get(service,"takeCategoriesChip"),"RU","Переводчик диктовки: на русский");
    chooseTranslation(in,ui,service,"takeCategoriesChip","Русский → английский");
    assertTranslationBadge(in,(View)get(service,"takeCategoriesChip"),"EN","Переводчик диктовки: на английский");
    main(in,()->{DictationKeyboardTools.collapseSwitch(c).setChecked(true);invoke(service,"render",NONE);});
    SystemClock.sleep(320);
    arrow=(View)get(service,"takeCategoriesChip");tap(in,ui,arrow);SystemClock.sleep(260);
    tap(in,ui,(View)get(service,"inlineRemember"));
    if(!(Boolean)get(service,"rememberCurrentTake")||get(service,"takeTranslation")!=DictationTranslation.Direction.RU_TO_EN)
     throw new AssertionError("Bookmark and translation should be independently selectable");
    tap(in,ui,arrow);SystemClock.sleep(280);
    if(get(service,"inlineTools")!=null||get(service,"takeCategoriesPopup")!=null)
      throw new AssertionError("Inline row did not close");
    main(in,()->DictationKeyboardTools.rememberSwitch(c).setChecked(false));
    tap(in,ui,arrow);SystemClock.sleep(250);
    if(get(service,"inlineRemember")!=null||(Boolean)get(service,"rememberCurrentTake")||
       get(service,"inlineStyle")==null||get(service,"inlineTranslation")==null)
      throw new AssertionError("Remember visibility not independent");
    main(in,()->DictationKeyboardTools.rememberSwitch(c).setChecked(true));
    SystemClock.sleep(250);
    tap(in,ui,(View)get(service,"inlineRemember"));
   if(!DictationPolish.editorModelInstalled(c)){
    String source="Проверь 2 принтера к 14:30. Тест " + System.currentTimeMillis() + ".";
    main(in,()->invoke(service,"finalDictation",new Class<?>[]{String.class},source));
    for(int i=0;i<80&&((Long)get(service,"token")!=0||get(service,"quickSavedText")==null);i++)SystemClock.sleep(120);
    String editor=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
    if(!editor.contains(source)||editor.indexOf(source)!=editor.lastIndexOf(source))
     throw new AssertionError("Missing model did not preserve exact editor text");
    if(!source.equals(get(service,"quickSavedText")))throw new AssertionError("Missing model lost requested backup");
   }else main(in,()->invoke(service,"abort",new Class<?>[]{boolean.class},true));
   if(get(service,"takeCategoriesPopup")!=null||get(service,"takeTranslation")!=null||get(service,"inlineTools")!=null)
    throw new AssertionError("Actions leaked after completion");
  }finally{
   var edit=prefs.edit();
   for(var k:keys){if(saved.get(k) instanceof Boolean b)edit.putBoolean(k,b);else edit.remove(k);}
   edit.commit();
  }
 }
 private static void assertTranslationBadge(Instrumentation in,View view,String expected,String description)throws Exception{
  main(in,()->{
   if(!(view instanceof android.widget.TextView text)||!view.isShown()||
       !expected.contentEquals(text.getText())||!description.contentEquals(text.getContentDescription()))
    throw new AssertionError("Unexpected translator badge; expected "+expected+" / "+description);
   if(expected.isEmpty()){
    var ink=android.graphics.Bitmap.createBitmap(view.getWidth(),view.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
    view.draw(new android.graphics.Canvas(ink));
    int count=0;
    for(int y=ink.getHeight()/4;y<3*ink.getHeight()/4;y++)
     for(int x=ink.getWidth()/4;x<3*ink.getWidth()/4;x++){
      int color=ink.getPixel(x,y);
      if(color==text.getCurrentTextColor())count++;
     }
    ink.recycle();
    if(count<12)throw new AssertionError("Idle translator icon did not render");
   }
  });
 }
 private static void chooseTranslation(Instrumentation in,UiAutomation ui,Object service,String field,String label)throws Exception{
  SystemClock.sleep(420);
  View action=null;
  for(int n=0;n<3&&action==null;n++){
   var popup=(PopupWindow)get(service,"takeCategoriesPopup");
   if(popup==null){
    tap(in,ui,(View)get(service,field));SystemClock.sleep(330);
    popup=(PopupWindow)get(service,"takeCategoriesPopup");
   }
   if(popup!=null&&popup.getContentView() instanceof android.widget.ScrollView scroll
       &&scroll.getChildAt(0) instanceof android.widget.LinearLayout rows){
    action=row(popup.getContentView(),label);
    if(action==null){
     int index=label.startsWith("Английский")?2:label.startsWith("Русский")?1:3;
     var item=rows.getChildAt(index);
     if(item instanceof TextView option&&option.getText()!=null&&option.getText().toString().toLowerCase(java.util.Locale.ROOT).contains(label.toLowerCase(java.util.Locale.ROOT)))
      action=item;
     else if(n==2){
      var list=new java.util.ArrayList<String>();
      for(int j=0;j<rows.getChildCount();j++)if(rows.getChildAt(j) instanceof TextView v)list.add(v.getText().toString());
      throw new AssertionError("Expected "+label+"; visible options: "+list);
     }
    }
   }
   if(action==null)SystemClock.sleep(320);
  }
  if(action==null)throw new AssertionError("Missing translation option: "+label+" popup="+(get(service,"takeCategoriesPopup")!=null));
  tap(in,ui,action);SystemClock.sleep(360);
 }
 private static void assertMaterialIndependence(){
  var clear=new KeyboardButtonAppearance.Settings(100,30,0,100);
  var matte=new KeyboardButtonAppearance.Settings(100,30,95,100);
  var shaded=new KeyboardButtonAppearance.Settings(100,95,95,100);
  var small=new KeyboardButtonAppearance.Settings(100,30,95,75);
  var big=new KeyboardButtonAppearance.Settings(100,30,95,130);
  int a=materialCenter(clear),b=materialCenter(matte),d=materialCenter(shaded);
  if(android.graphics.Color.alpha(b)<=android.graphics.Color.alpha(a)+120
     ||android.graphics.Color.alpha(d)!=android.graphics.Color.alpha(b)
     ||android.graphics.Color.red(d)>=android.graphics.Color.red(b)
     ||small.hit()<48||small.visualChip()>=big.visualChip()||small.alpha()!=big.alpha())
   throw new AssertionError("Matte, shade, opacity and scale must be independent");
 }
 private static int materialCenter(KeyboardButtonAppearance.Settings s){
  var tile=s.chip(2f,false,false);
  tile.setBounds(0,0,96,96);
  var bmp=android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888);
  tile.draw(new android.graphics.Canvas(bmp));
  int color=bmp.getPixel(48,48);bmp.recycle();return color;
 }
 private static void assertCompactGlass(View target){
  int w=target.getWidth(),h=target.getHeight();
  float d=target.getResources().getDisplayMetrics().density;
  if(w<Math.round(47*d)||h<Math.round(47*d))throw new AssertionError("Touch target was made too small");
  var bmp=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);
  target.getBackground().draw(new android.graphics.Canvas(bmp));
  int outer=android.graphics.Color.alpha(bmp.getPixel(w/2,Math.round(3*d)));
  int rim=0;
  for(int y=Math.round(6*d);y<Math.min(h/2,Math.round(13*d));y++)
   rim=Math.max(rim,android.graphics.Color.alpha(bmp.getPixel(w/2,y)));
  bmp.recycle();
  if(outer!=0||rim<80)throw new AssertionError("Glass shape not optically compact: "+outer+"/"+rim);
 }
 private static void assertGlass(android.graphics.drawable.Drawable background){
  if(!(background instanceof DictationGlass))throw new AssertionError("Not the transparent glass material");
  var fresh=new DictationGlass(2f,24,0xff74429a,false);
  fresh.setBounds(0,0,96,96);
  var bitmap=android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888);
  fresh.draw(new android.graphics.Canvas(bitmap));
  int center=android.graphics.Color.alpha(bitmap.getPixel(48,48)),rim=0;
  for(int x=2;x<94;x++)for(int y=2;y<11;y++)rim=Math.max(rim,android.graphics.Color.alpha(bitmap.getPixel(x,y)));
  if(center>45||rim<100)throw new AssertionError("Glass alpha incorrect center="+center+" rim="+rim);
  bitmap.recycle();
 }
 private static Object bubbleLabel(Object bubble)throws ReflectiveOperationException {
  var label=bubble.getClass().getDeclaredField("label");
  label.setAccessible(true);
  return label.get(bubble);
 }
 static void runRewriteMatrix(Instrumentation in)throws Exception{
  var ui=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  Object service=focusedFixture(in,ui);
  var prefs=in.getTargetContext().getSharedPreferences("shadow_dictation",0);
  String oldRules=prefs.getString("polishRules",null),oldModel=prefs.getString("polishModel",null);
  String rules="Замени слово «фотку» на «фотографию». Убери слово «Слушай».";
  prefs.edit().remove("polishModel").putString("polishRules",rules).commit();
  try{
   int seq=0;
   for(var mode:DictationPolish.Mode.values()){
    long take=311001L+seq;
    int distinct=20+seq++;
    String source=mode==DictationPolish.Mode.GRAMMAR?"я завтра проверю "+distinct+" принтеров а ты их не трогай":
     "Слушай, Сергей, я завтра проверю "+distinct+" принтеров, а последний пока не трогай. Если один опять зажуёт бумагу, скинь мне фотку.";
    String expected=mode==DictationPolish.Mode.RAW?source:LocalDictationStyles.apply(source,mode,mode==DictationPolish.Mode.CUSTOM?rules:"");
    if(mode!=DictationPolish.Mode.RAW&&source.equals(expected))throw new AssertionError("Fixture not expressive "+mode);
    shell(ui,"input keyevent KEYCODE_MOVE_END");SystemClock.sleep(250);
    main(in,()->{
     Object f=invoke(service,"field",NONE);set(service,"target",f);
     if(!(Boolean)invoke(service,"captureTakeStyleTarget",NONE))throw new AssertionError("No anchored matrix target");
     set(service,"bufferedDelivery",true);set(service,"token",take);set(service,"capture",true);set(service,"hold",false);
     invoke(service,"chooseLiveStyle",new Class<?>[]{long.class,DictationPolish.Mode.class},take,mode);
     invoke(service,"finalDictation",new Class<?>[]{String.class},source);
    });
    for(int i=0;i<60&&(Long)get(service,"token")!=0;i++)SystemClock.sleep(130);
    String after=shell(ui,"run-as "+EDITOR+" cat shared_prefs/synthetic_field.xml");
    if((Long)get(service,"token")!=0||after.indexOf(expected)<0||after.indexOf(expected)!=after.lastIndexOf(expected)
      ||(mode!=DictationPolish.Mode.RAW&&after.contains(source))||!after.contains("before")||!after.contains("after"))
     throw new AssertionError("Incorrect keyboard commit for "+mode+" expected="+expected+" fixture="+after+" failure="+get(service,"lastFailure"));
    android.util.Log.i("EvaRewrite25QA","Verified exactly one commit via keyboard flow: "+mode);
   }
  }finally{prefs.edit().putString("polishRules",oldRules).putString("polishModel",oldModel).commit();}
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
  String longInput="Я проверю принтер 17. ".repeat(32).strip();
  String longTarget="Я проверять принтер 17. ".repeat(32).strip();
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

 private static void verifyFanMaterial(Instrumentation in,Object service,android.widget.FrameLayout panel){
  main(in,()->{
   int[] origin=new int[2];panel.getLocationOnScreen(origin);
   int ime=(Integer)invoke(service,"keyboardTop",NONE);
   var cfg=KeyboardButtonAppearance.load(in.getTargetContext());
   for(int j=0;j<panel.getChildCount();j++){
    View v=panel.getChildAt(j);
    if(origin[1]+v.getBottom()>ime||!(v.getBackground() instanceof DictationGlass)||v.getAlpha()!=cfg.alpha())
     throw new AssertionError("Held tile crosses keyboard or ignores button appearance");
   }
   var bmp=android.graphics.Bitmap.createBitmap(panel.getWidth(),panel.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
   panel.draw(new android.graphics.Canvas(bmp));
   for(int y=1;y<bmp.getHeight();y+=7)for(int x=1;x<bmp.getWidth();x+=7){
    boolean covered=false;
    for(int j=0;j<panel.getChildCount();j++){
     View v=panel.getChildAt(j);
     if(x>=v.getLeft()&&x<v.getRight()&&y>=v.getTop()&&y<v.getBottom()){covered=true;break;}
    }
    if(!covered&&android.graphics.Color.alpha(bmp.getPixel(x,y))!=0)
     throw new AssertionError("A line or shared background appeared between held tiles");
   }
   bmp.recycle();
  });
 }
 private static void fanGeometry(){
  var packed=HeldStyleFanLayout.strip(6,26,394,140,332,182,57,34,5,10);
  if(packed.size()!=10||packed.stream().anyMatch(t->t.bottom()>140||t.top()<26))
   throw new AssertionError("Compact fallback crossed the top of the keyboard");
  if(!HeldStyleFanLayout.strip(6,26,394,57,332,182,57,34,5,10).isEmpty())
   throw new AssertionError("Impossible geometry must not leak onto keys");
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

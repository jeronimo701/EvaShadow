package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;

import android.view.accessibility.AccessibilityNodeInfo;

final class ConversationalCommandChecks {
 static final String[] HELP={"покажи команды","покажи мне команды","привет, покажи команды",
  "покажи мне команды, пожалуйста","Привет! Покажи, пожалуйста, список команд.",
  "Ева, можешь показать мне доступные команды?", "можешь мне показать команды"};
 static final String[] REJECT={"не показывай команды","привет, не показывай мне команды, пожалуйста",
  "покажи мне команды, если захочу","покажи мне не команды","объясни фразу: покажи команды"};
 static void parse() {
  for(String utterance:HELP){
   var r=OfflinePhoneActions.parse(utterance);
   if(r==null||r.kind()!=OfflinePhoneActions.Kind.HELP)throw new AssertionError("Help not recognized: "+utterance);
  }
  for(String utterance:REJECT)if(OfflinePhoneActions.parse(utterance)!=null)
   throw new AssertionError("Unexpected action: "+utterance);
  var maps=AppAliases.parse("привет, открой мне карты, пожалуйста");
  if(maps==null||maps.kind()!=AppAliases.Kind.MAPS)throw new AssertionError("Map alias lost");
  if(AppAliases.parse("пожалуйста, не открывай карты")!=null)throw new AssertionError("Negative map alias");
  var browser=AppAliases.parse("Привет, открой мне другой браузер, пожалуйста!");
  if(browser==null||browser.kind()!=AppAliases.Kind.BROWSER||!browser.alternate())throw new AssertionError("Browser alias lost");
  var files=AppAliases.parse("открой файлы через другое приложение");
  if(files==null||files.kind()!=AppAliases.Kind.FILES||!files.alternate())throw new AssertionError("Files alias lost");
  var volume=Commands.parseSequence("Ева, поставь мне громкость на 70 процентов, пожалуйста");
  if(volume.size()!=1||volume.get(0).percent()!=70)throw new AssertionError("Volume parsing lost");
  var sms=OfflinePhoneActions.parse("напиши SMS на номер 123456: Покажи мне команды, пожалуйста!");
  if(sms==null||!"Покажи мне команды, пожалуйста!".equals(sms.body()))throw new AssertionError("SMS payload changed");
 }
 static void ui(Instrumentation test)throws Exception {
  var ui=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  var app=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
  var run=MainActivity.class.getDeclaredMethod("runCommand",String.class);run.setAccessible(true);
  try{
   for(int i=1;i<=3;i++){
    final String cmd=HELP[i]; invoke(test,app,run,cmd);
    if(!awaitHelp(ui,true))throw new AssertionError("Guide did not open: "+cmd);
    var root=ui.getRootInActiveWindow();
    var close=root==null?null:root.findAccessibilityNodeInfosByText("Закрыть").stream()
      .filter(n->n.isClickable()&&n.isVisibleToUser()).findFirst().orElse(null);
    if(close==null||!close.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Guide close button missing");
    if(!awaitHelp(ui,false))throw new AssertionError("Guide did not close");
   }
   invoke(test,app,run,REJECT[1]);
   if(!awaitHelp(ui,false))throw new AssertionError("Negative command opened guide");
  }finally{test.runOnMainSync(app::finish);}
 }
 private static void invoke(Instrumentation test,MainActivity app,java.lang.reflect.Method run,String cmd){
  final Throwable[] error={null};
  test.runOnMainSync(()->{try{run.invoke(app,cmd);}catch(Exception e){error[0]=e;}});
  if(error[0]!=null)throw new AssertionError(error[0]);
 }
 private static boolean awaitHelp(UiAutomation ui,boolean want)throws Exception{
  for(int i=0;i<35;i++){
   AccessibilityNodeInfo root=ui.getRootInActiveWindow();
   boolean shown=root!=null&&root.findAccessibilityNodeInfosByText("Команды ассистента").stream()
    .anyMatch(n->n.isVisibleToUser()&&n.getText()!=null&&"Команды ассистента".contentEquals(n.getText()));
   if(shown==want)return true;
   Thread.sleep(100);
  }
  return false;
 }
}
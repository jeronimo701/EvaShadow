package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.view.accessibility.AccessibilityNodeInfo;

final class LearnedCommandUi {
 static void run(Instrumentation test)throws Exception {
  var ui=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  var app=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
  var run=MainActivity.class.getDeclaredMethod("runCommand",String.class);run.setAccessible(true);
  String phrase="учебная команда "+Math.floorMod(System.nanoTime(),100000000);
  var prefs=test.getTargetContext().getSharedPreferences("learned_commands",Context.MODE_PRIVATE);
  try{
   invoke(test,app,run,"Научи команду: "+phrase);
   node(ui,"Новая команда",false);
   node(ui,"Сказать фразу",true);
   if(prefs.contains(phrase))throw new AssertionError("Training saved before choice");
   click(ui,"Выбрать действие");
   node(ui,"Действие для фразы",false);
   click(ui,"Показать команды");
   node(ui,"Сохранить команду?",false);
   if(prefs.contains(phrase))throw new AssertionError("Training saved without confirmation");
   click(ui,"Сохранить");
   node(ui,"Мои команды",false);
   if(!prefs.contains(phrase))throw new AssertionError("Training did not save");
   click(ui,"Закрыть");
   invoke(test,app,run,phrase);
   node(ui,"Команды ассистента",false);
   click(ui,"Закрыть");
  }finally{
   prefs.edit().remove(phrase).commit();
   test.runOnMainSync(app::finish);
  }
 }
 private static AccessibilityNodeInfo node(UiAutomation ui,String title,boolean actionable)throws Exception{
  for(int i=0;i<40;i++){
   var root=ui.getRootInActiveWindow();
   if(root!=null)for(var n:root.findAccessibilityNodeInfosByText(title)){
    if(n.isVisibleToUser()&&n.getText()!=null&&title.contentEquals(n.getText())&&(!actionable||n.isClickable()))return n;
   }
   Thread.sleep(125);
  }
  throw new AssertionError("Not visible: "+title);
 }
 private static void click(UiAutomation ui,String title)throws Exception{
  if(!node(ui,title,true).performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Not clickable: "+title);
 }
 private static void invoke(Instrumentation test,MainActivity a,java.lang.reflect.Method m,String cmd) {
  Throwable[] fail={null};
  test.runOnMainSync(()->{try{m.invoke(a,cmd);}catch(Exception ex){fail[0]=ex;}});
  if(fail[0]!=null)throw new AssertionError(fail[0]);
 }
}
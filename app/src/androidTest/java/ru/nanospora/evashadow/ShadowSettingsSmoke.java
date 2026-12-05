package ru.nanospora.evashadow;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityNodeInfo;

final class ShadowSettingsSmoke {
 static void run(Instrumentation test)throws Exception{
  UiAutomation ui=test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  MainActivity app=(MainActivity)test.startActivitySync(new Intent(test.getTargetContext(),MainActivity.class)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
  try{
   var entry=await(ui,"Настройки",true);
   if(!entry.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Settings entry not actionable");
   var dict=await(ui,"Паузы, вставка, словарь",true);
   var command=await(ui,"Фразы, приложения, погода",true);
   var left=new android.graphics.Rect();var right=new android.graphics.Rect();
   dict.getBoundsInScreen(left);command.getBoundsInScreen(right);
   if(app.getResources().getConfiguration().screenWidthDp>=340&&
      app.getResources().getConfiguration().fontScale<1.1f&&
      (left.top!=right.top||left.right>=right.left))throw new AssertionError("The first cards are not in two columns");
   test.runOnMainSync(()->{
    var row=new SettingsCards.Row(app,new android.widget.Button(app),new android.widget.Button(app));
    row.measure(android.view.View.MeasureSpec.makeMeasureSpec(1,android.view.View.MeasureSpec.EXACTLY),
      android.view.View.MeasureSpec.makeMeasureSpec(0,android.view.View.MeasureSpec.UNSPECIFIED));
    if(row.getOrientation()!=android.widget.LinearLayout.VERTICAL)throw new AssertionError("Single-column fallback missing");
   });
   var footer=await(ui,"Микрофон включается только по нажатию.");
   var footerBounds=new android.graphics.Rect();footer.getBoundsInScreen(footerBounds);
   var settingsPageField=MainActivity.class.getDeclaredField("settingsPage");settingsPageField.setAccessible(true);
   var scroll=(android.widget.ScrollView)settingsPageField.get(app);
   var viewport=new int[3];
   test.runOnMainSync(()->{scroll.getLocationOnScreen(viewport);viewport[2]=scroll.getHeight();});
   if(app.getResources().getConfiguration().screenHeightDp>=670&&app.getResources().getConfiguration().fontScale<1.1f){
    int gap=viewport[1]+viewport[2]-footerBounds.bottom;
    int maxGap=Math.round(app.getResources().getDisplayMetrics().density*24);
    if(gap<0||gap>maxGap)throw new AssertionError("Settings are not bottom aligned: "+gap);
   }
   var about=await(ui,"О приложении",true);
   var draft=await(ui,"Последняя диктовка",true);
   var draftRect=new android.graphics.Rect();draft.getBoundsInScreen(draftRect);
   var aboutRect=new android.graphics.Rect();about.getBoundsInScreen(aboutRect);
   if(draftRect.bottom>aboutRect.top||draftRect.left!=aboutRect.left||draftRect.right!=aboutRect.right)
    throw new AssertionError("Recovery shortcut is not directly above About at full width");
   var wide=new android.graphics.Rect();about.getBoundsInScreen(wide);
   var appearance=new android.graphics.Rect();await(ui,"Феечка и рабочий стол",true).getBoundsInScreen(appearance);
   if(app.getResources().getConfiguration().screenWidthDp>=340&&app.getResources().getConfiguration().fontScale<1.1f&&
      (wide.left!=left.left||wide.right!=right.right||wide.top<appearance.bottom))
     throw new AssertionError("About button is not full-width below the grid");
   if(!about.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("About button not actionable");
   await(ui,app.getPackageManager().getPackageInfo(app.getPackageName(),0).versionName);
   click(ui,"Закрыть");
   dict=await(ui,"Паузы, вставка, словарь",true);
   if(!dict.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Dictation tile not actionable");
   var stopSetting=await(ui,"Остановка диктовки",true);
   if(!stopSetting.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Dictation stop tile not actionable");
   await(ui,"Вставлять всё после остановки");
   click(ui,"Отмена");
   await(ui,"Настроить доступ к вставке",true);
   await(ui,"Показывать всплывающие подсказки диктовки",true);
   click(ui,"Назад");
   await(ui,"Фразы, приложения, погода",true);
   var look=await(ui,"Феечка и рабочий стол",true);
   if(!look.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Appearance tile not actionable");
   await(ui,"Виджеты рабочего стола",true);
   click(ui,"Назад");
   await(ui,"Фразы, приложения, погода",true);
   click(ui,"Назад");
   await(ui,"Настройки",true);
   click(ui,"Настройки");
   click(ui,"Фразы, приложения, погода");
   click(ui,"Приложения для команд");
   await(ui,"Приложения для команд");
   var aliases=new AppAliases(app);
   var kind=AppAliases.Kind.BROWSER;
   var previous=aliases.getDefault(kind);
   try{
    click(ui,"Браузер");
    await(ui,"Браузер по умолчанию");
    var candidates=aliases.candidates(kind);
    if(candidates.isEmpty()){
     await(ui,"Android не показал доступных приложений");
     click(ui,"Назад");
    }else{
     click(ui,candidates.get(0).label());
     await(ui,"Запомнить приложение?");
     click(ui,"Запомнить");
     await(ui,"Приложения для команд");
     if(!candidates.get(0).component().equals(aliases.getDefault(kind)))
      throw new AssertionError("Browser assignment did not persist through the visible picker");
    }
   }finally{aliases.setDefault(kind,previous);}
   click(ui,"Плеер");
   await(ui,"Плеер по умолчанию");
   click(ui,"Назад");
   click(ui,"Закрыть");
   await(ui,"Приложения для команд",true);
   click(ui,"Назад");
   click(ui,"Назад");
   test.runOnMainSync(()->DictationDictionaryUi.show(app));
   await(ui,"Маскировать мат");
   await(ui,"Экспертные правила",true);
   var rules=await(ui,"Править правила",true);
   if(!rules.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Dictionary rules not actionable");
   await(ui,"Правила словаря");
   pressBack(ui);
   invoke(test,app,"voiceMenu",new Class<?>[0]);
   await(ui,"Характер голоса");
   pressBack(ui);
   test.runOnMainSync(()->DictationStopSettings.show(app));
   await(ui,"Остановка диктовки");
   await(ui,"Только повторным нажатием");
   await(ui,"Остановить после тишины");
   await(ui,"Остановить по таймеру");
   await(ui,"Вставлять всё после остановки");
   pressBack(ui);
   test.runOnMainSync(()->PhonePermissionSettings.show(app));
   await(ui,"Разрешения для команд");
   await(ui,"Изменение системных настроек");
   await(ui,"Управление режимом");
   var permission=await(ui,"Настроить доступ",true);
   if(!permission.performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Permission action not clickable");
   boolean opened=false;
   for(int i=0;i<35;i++){
    var root=ui.getRootInActiveWindow();
    if(root!=null&&root.getPackageName()!=null&&root.getPackageName().toString().startsWith("com.android.settings")){
     opened=true;break;
    }
    Thread.sleep(100);
   }
   if(!opened)throw new AssertionError("Android permission settings did not open");
   pressBack(ui);
  }finally{test.runOnMainSync(app::finish);}
 }
 private static AccessibilityNodeInfo await(UiAutomation ui,String text)throws Exception{return await(ui,text,false);}
 private static AccessibilityNodeInfo await(UiAutomation ui,String text,boolean clickable)throws Exception{
  for(int i=0;i<30;i++){
   var root=ui.getRootInActiveWindow();
   if(root!=null){
    for(var node:root.findAccessibilityNodeInfosByText(text))if(node.isVisibleToUser()&&(!clickable||node.isClickable()))return node;
   }
   Thread.sleep(130);
  }
  throw new AssertionError("Visible text not found: "+text);
 }
 private static void click(UiAutomation ui,String title)throws Exception{
  if(!await(ui,title,true).performAction(AccessibilityNodeInfo.ACTION_CLICK))throw new AssertionError("Not actionable: "+title);
 }
 private static void pressBack(UiAutomation ui)throws Exception{
  ui.injectInputEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK),true);
  ui.injectInputEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_BACK),true);
  Thread.sleep(350);
 }
 private static void invoke(Instrumentation test,MainActivity app,String name,Class<?>[] params,Object... args)throws Exception{
  var method=MainActivity.class.getDeclaredMethod(name,params);method.setAccessible(true);
  Throwable[] failure={null};
  test.runOnMainSync(()->{try{method.invoke(app,args);}catch(Exception ex){failure[0]=ex;}});
  if(failure[0]!=null)throw new AssertionError(failure[0]);
 }
}
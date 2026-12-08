package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.view.accessibility.AccessibilityNodeInfo;

final class WidgetHostSmoke {
 static void run(Instrumentation test)throws Exception{
  var context=test.getTargetContext();
  var manager=AppWidgetManager.getInstance(context);
  var host=new AppWidgetHost(context,65429);
  Class<?>[] providers={ShadowWidget.class,ShadowWideWidget.class,ShadowTallWidget.class};
  int[][] dims={{1,1},{4,1},{1,4}};
  int[] ids={-1,-1,-1};
  try{
   for(int i=0;i<3;i++){
    var component=new ComponentName(context,providers[i]);
    ids[i]=host.allocateAppWidgetId();
    if(!manager.bindAppWidgetIdIfAllowed(ids[i],component))throw new AssertionError("Test emulator did not bind "+component.getClassName());
    var info=manager.getAppWidgetInfo(ids[i]);
    if(info==null||!component.equals(info.provider)||info.targetCellWidth!=dims[i][0]||info.targetCellHeight!=dims[i][1])
     throw new AssertionError("Missing provider or wrong widget cell size: "+component.getClassName());
   }
   var first=new WidgetPreferences.Options(30,DictationFairyGlyph.CLASSIC,WidgetPreferences.DICTATION);
   var second=new WidgetPreferences.Options(80,1,WidgetPreferences.ASSISTANT);
   WidgetPreferences.save(context,ids[0],first);
   WidgetPreferences.save(context,ids[1],second);
   test.runOnMainSync(()->{for(int id:ids)ShadowWidget.updateOne(context,id);});
   if(!first.equals(WidgetPreferences.load(context,ids[0]))||!second.equals(WidgetPreferences.load(context,ids[1])))
    throw new AssertionError("Widget preferences not independent");
   var ui=test.getUiAutomation();
   var c=test.startActivitySync(new Intent(context,WidgetConfigureActivity.class)
       .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
       .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,ids[0])
       .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
   try{
    required(ui,"Виджет Тени");
    required(ui,"Изменения относятся только к этому виджету");
   }finally{test.runOnMainSync(c::finish);}
  }finally{
   for(int id:ids)if(id>0){WidgetPreferences.delete(context,id);host.deleteAppWidgetId(id);}
  }
 }
 private static void required(android.app.UiAutomation ui,String text)throws Exception{
  for(int i=0;i<35;i++){
   AccessibilityNodeInfo root=ui.getRootInActiveWindow();
   if(root!=null&&root.findAccessibilityNodeInfosByText(text).stream().anyMatch(AccessibilityNodeInfo::isVisibleToUser))return;
   Thread.sleep(125);
  }
  throw new AssertionError("Missing widget configuration text: "+text);
 }
}
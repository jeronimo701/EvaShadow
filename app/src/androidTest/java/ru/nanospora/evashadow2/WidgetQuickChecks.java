package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Rect;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;

/** Tests the visible dialog with a forged launcher intent and a typed offline command; never records. */
final class WidgetQuickChecks {
 static void run(Instrumentation i)throws Exception{
  long now=10_000;
  String token=WidgetLaunchGate.issue(WidgetLaunchGate.Mode.COMPACT_ASSISTANT,now);
  require(WidgetLaunchGate.consume("fake",now)==null,"Accepted forged token");
  require(WidgetLaunchGate.consume(token,now).mode()==WidgetLaunchGate.Mode.COMPACT_ASSISTANT,"Wrong compact grant");
  require(WidgetLaunchGate.consume(token,now)==null,"Replayed grant");
  Rect screen=new Rect(0,0,400,800);
  Rect low=new Rect(180,720,230,770);
  Rect near=WidgetAssistantActivity.anchored(screen,low,300,320,12);
  require(near!=null&&near.bottom==708,"Widget launcher anchor should prefer above");
  require(WidgetAssistantActivity.anchored(screen,new Rect(-5,0,40,40),300,320,12)==null,"Out-of-bounds accepted");
  require(WidgetAssistantActivity.anchored(screen,null,300,320,12)==null,"Missing source should fall back");
  Intent forged=new Intent(i.getTargetContext(),WidgetAssistantActivity.class)
    .setAction(ShadowQuickWidgetEntryActivity.TAP)
    .putExtra("ru.nanospora.evashadow2.widget.CAPABILITY","not-from-the-widget")
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
  WidgetAssistantActivity a=(WidgetAssistantActivity)i.startActivitySync(forged);
  try{
   i.waitForIdleSync();
   require(a.getWindow().isFloating(),"Widget opened full screen");
   var current=MainActivity.class.getDeclaredField("current");current.setAccessible(true);
   require(current.get(a)==null,"Forged launch opened microphone");
   var input=MainActivity.class.getDeclaredField("input");input.setAccessible(true);
   var status=MainActivity.class.getDeclaredField("status");status.setAccessible(true);
   EditText draft=(EditText)input.get(a);
   TextView output=(TextView)status.get(a);
   i.runOnMainSync(()->{draft.setText("который час");draft.onEditorAction(EditorInfo.IME_ACTION_SEND);});
   require(output.getText().toString().startsWith("Сейчас "),"Result not shown in the compact dialog: "+output.getText());
  }finally{i.runOnMainSync(a::finishAndRemoveTask);}
 }
 private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
}

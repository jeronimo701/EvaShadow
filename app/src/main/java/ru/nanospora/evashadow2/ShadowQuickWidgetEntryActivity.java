package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

/** Private launcher PendingIntent endpoint for the compact 1×1 assistant only. */
public final class ShadowQuickWidgetEntryActivity extends Activity {
 static final String TAP="ru.nanospora.evashadow2.widget.QUICK_ASSISTANT";
 @Override protected void onCreate(Bundle saved){
  super.onCreate(saved);
  try{
   Intent click=getIntent();
   if(saved!=null||click==null||!TAP.equals(click.getAction()))return;
   Intent quick=new Intent(this,WidgetAssistantActivity.class)
      .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   var bounds=click.getSourceBounds();
   if(bounds!=null)quick.setSourceBounds(bounds);
   ShadowWidgetEntryActivity.grant(quick,WidgetLaunchGate.Mode.COMPACT_ASSISTANT,SystemClock.elapsedRealtime());
   startActivity(quick);
  }finally{finish();}
 }
}

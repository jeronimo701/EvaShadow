package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

/** Private trampoline for launcher-owned, immutable widget PendingIntents. */
public final class ShadowWidgetEntryActivity extends Activity {
    static final String ASSISTANT="ru.nanospora.evashadow2.widget.ASSISTANT";
    static final String DICTATION="ru.nanospora.evashadow2.widget.DICTATION";
    private static final String CAPABILITY="ru.nanospora.evashadow2.widget.CAPABILITY";

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        try{
            if(saved!=null)return;
            Intent click=getIntent();
            String action=click==null?null:click.getAction();
            WidgetLaunchGate.Mode mode=ASSISTANT.equals(action)?WidgetLaunchGate.Mode.ASSISTANT:
                DICTATION.equals(action)?WidgetLaunchGate.Mode.DICTATION:null;
            if(mode==null)return;
            String token=WidgetLaunchGate.issue(mode,SystemClock.elapsedRealtime());
            var ui=new Intent(this,MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            ui.putExtra(CAPABILITY,token);
            startActivity(ui);
        }finally{finish();}
    }

    static void grant(Intent target,WidgetLaunchGate.Mode mode,long now){
        target.putExtra(CAPABILITY,WidgetLaunchGate.issue(mode,now));
    }

    static WidgetLaunchGate.Action consume(Intent incoming){
        if(incoming==null)return null;
        String capability;
        try{
            capability=incoming.getStringExtra(CAPABILITY);
            incoming.removeExtra(CAPABILITY);
        }catch(RuntimeException malformed){return null;}
        return WidgetLaunchGate.consume(capability,SystemClock.elapsedRealtime());
    }
}
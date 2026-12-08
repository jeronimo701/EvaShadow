package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.reflect.Field;

final class ChatVoiceUiChecks {
    private static Object field(OfflineChatActivity a,String name)throws Exception {
        Field f=OfflineChatActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(a);
    }
    private static int occurrences(View v,String text) {
        int count=v instanceof TextView item && text.contentEquals(item.getText())?1:0;
        if(v instanceof ViewGroup vg)for(int i=0;i<vg.getChildCount();i++)count+=occurrences(vg.getChildAt(i),text);
        return count;
    }
    static void run(Instrumentation in)throws Exception {
        var a=(OfflineChatActivity)in.startActivitySync(new Intent(in.getTargetContext(),OfflineChatActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        in.waitForIdleSync();
        Throwable[] failure={null};
        in.runOnMainSync(()->{
            try {
                Button mic=(Button)field(a,"mic");
                EditText draft=(EditText)field(a,"draft");
                LinearLayout transcript=(LinearLayout)field(a,"transcript");
                var factory=OfflineChatActivity.class.getDeclaredMethod("chatDictationListener");factory.setAccessible(true);
                var listener=(DictationSession.Listener)factory.invoke(a);
                if(mic.getWidth()<mic.getHeight()*1.4||mic.getText().length()!=0||!mic.isEnabled())
                    throw new AssertionError("Voice pill does not have the requested icon and hit area");
                draft.setText("Unsent draft");
                String question="Погода на завтра";
                listener.onState(DictationSession.State.RECORDING);
                if(!"Остановить запись и отправить".contentEquals(mic.getContentDescription())||!mic.performClick())
                    throw new AssertionError("Recording stop not available");
                listener.onState(DictationSession.State.FINALIZING);
                if(mic.isEnabled())throw new AssertionError("Finalization can double-submit");
                listener.onResult(question);
                if(occurrences(transcript,question)!=0)throw new AssertionError("Question sent while recording");
                listener.onState(DictationSession.State.IDLE);
                listener.onState(DictationSession.State.IDLE);
                if(occurrences(transcript,question)!=1||!mic.isEnabled()||
                        !"Unsent draft".contentEquals(draft.getText())||
                        !"Задать вопрос голосом".contentEquals(mic.getContentDescription()))
                    throw new AssertionError("Expected one voice turn, unchanged draft, and restored microphone");
                String retry="Погода на неделю";
                listener.onState(DictationSession.State.RECORDING);
                mic.performClick();listener.onState(DictationSession.State.FINALIZING);
                listener.onResult(retry);listener.onState(DictationSession.State.IDLE);
                if(occurrences(transcript,retry)!=1)throw new AssertionError("Second turn failed");
                listener.onState(DictationSession.State.RECORDING);
                listener.onResult("Timeout only");listener.onState(DictationSession.State.IDLE);
                if(occurrences(transcript,"Timeout only")!=0||!draft.getText().toString().contains("Timeout only"))
                    throw new AssertionError("Timeout must not send");
                draft.setText("Погода на сегодня");
                ((Button)field(a,"send")).performClick();
                if(occurrences(transcript,"Погода на сегодня")!=1||draft.length()!=0)
                    throw new AssertionError("Manual compose stopped working");
            }catch(Throwable e){failure[0]=e;}finally{a.finish();}
        });
        if(failure[0]!=null)throw new AssertionError(failure[0]);
    }
}

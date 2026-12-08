package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;

final class ChatReplyUiChecks {
    private static Object field(OfflineChatActivity a,String name)throws Exception {
        Field f=OfflineChatActivity.class.getDeclaredField(name);f.setAccessible(true);return f.get(a);
    }
    private static Object component(Object value,String name)throws Exception {
        var m=value.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(value);
    }
    private interface Step { void run() throws Exception; }
    private static void main(Instrumentation in,Step step) {
        in.runOnMainSync(()->{try{step.run();}catch(Throwable e){throw new AssertionError(e);}});
    }
    private static boolean contains(View v,String expected) {
        if(v instanceof TextView text&&expected.contentEquals(text.getText()))return true;
        if(v instanceof ViewGroup vg)for(int i=0;i<vg.getChildCount();i++)if(contains(vg.getChildAt(i),expected))return true;
        return false;
    }
    private static void screenshot(Instrumentation in,String name)throws Exception {
        Bitmap frame=in.getUiAutomation().takeScreenshot();
        if(frame==null)return;
        try(var stream=new FileOutputStream(new File(in.getTargetContext().getExternalFilesDir(null),name))) {
            frame.compress(Bitmap.CompressFormat.PNG,100,stream);
        }finally{frame.recycle();}
    }

    static void run(Instrumentation in)throws Exception {
        var a=(OfflineChatActivity)in.startActivitySync(new Intent(in.getTargetContext(),OfflineChatActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        in.waitForIdleSync();
        View[] cell={null};
        TextView[] answer={null};
        int[] count={0};
        String question="Ответь одним словом: какого цвета снег?";
        String unsent="Набросок, не отправлять";
        main(in,()->{
            Field model=OfflineChatActivity.class.getDeclaredField("chosen");model.setAccessible(true);
            model.set(a,OfflineLlmModels.Model.QWEN_08B);
            if(!new OfflineLlmModels(a).present(OfflineLlmModels.Model.QWEN_08B))
                throw new AssertionError("Verified Qwen fixture must be installed locally");
            EditText draft=(EditText)field(a,"draft");draft.setText(question);
            ((Button)field(a,"send")).performClick();
            Object state=field(a,"reply");
            if(state==null)throw new AssertionError("No waiting bubble");
            Object bubble=component(state,"bubble");
            cell[0]=(View)component(bubble,"cell");answer[0]=(TextView)component(bubble,"message");
            var transcript=(LinearLayout)field(a,"transcript");
            count[0]=transcript.getChildCount();
            View identity=((ViewGroup)cell[0]).getChildAt(0);
            if(!(identity instanceof ViewGroup row)||!(row.getChildAt(0) instanceof FrameLayout portrait)||
                    portrait.getChildCount()!=1||!contains(identity,ShadowIdentity.assistantName(a))||
                    !contains(cell[0],"Печатаю…")||transcript.getChildAt(count[0]-1)!=cell[0]||
                    !contains(transcript.getChildAt(count[0]-2),question)||draft.length()!=0)
                throw new AssertionError("Waiting row, title, avatar, question, or draft is misplaced");
        });
        SystemClock.sleep(430);
        screenshot(in,"beta18-reply-typing.png");
        final boolean[] done={false};
        for(int i=0;i<600&&!done[0];i++){
            SystemClock.sleep(150);
            main(in,()->done[0]=field(a,"reply")==null);
        }
        if(!done[0])throw new AssertionError("Qwen timed out");
        main(in,()->{
            var transcript=(LinearLayout)field(a,"transcript");
            var turns=(java.util.List<?>)field(a,"turns");
            if(turns.size()!=1||transcript.getChildCount()!=count[0]||
                    transcript.getChildAt(count[0]-1)!=cell[0]||answer[0].length()==0||
                    answer[0].getVisibility()!=View.VISIBLE||contains(cell[0],"Печатаю…"))
                throw new AssertionError("Expected Qwen's actual answer in the same bubble, no duplicate");
        });
        screenshot(in,"beta18-reply-done.png");
        main(in,()->{
            EditText draft=(EditText)field(a,"draft");draft.setText(unsent);
            ((Button)field(a,"send")).performClick();
            if(field(a,"reply")==null)throw new AssertionError("No second pending bubble");
            ((Button)field(a,"stop")).performClick();
            if(field(a,"reply")!=null||!unsent.contentEquals(draft.getText()))
                throw new AssertionError("Stop did not replace pending indicator and restore draft");
        });
        for(int i=0;i<100;i++){
            boolean[] idle={false};
            main(in,()->idle[0]=(Long)field(a,"running")==0L);
            if(idle[0])break;
            SystemClock.sleep(150);
        }
        main(in,()->{
            var turns=(java.util.List<?>)field(a,"turns");
            EditText draft=(EditText)field(a,"draft");
            if(turns.size()!=1||!unsent.contentEquals(draft.getText())||field(a,"reply")!=null)
                throw new AssertionError("Cancelled response replaced chat/draft");
            a.finish();
        });
    }
}

package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.widget.EditText;
import android.widget.TextView;
import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

final class Shadow2RebaseChecks {
    static void run(Instrumentation t) throws Exception {
        if(!DictationPolish.usable("созвон в 15:20", "Созвон в 15:20."))throw new AssertionError("rewrite rejected unchanged number");
        if(DictationPolish.usable("созвон в 15:20", "Созвон в 15:30."))throw new AssertionError("rewrite accepted changed number");
        if(!OfflineLlm.available())throw new AssertionError("Qwen JNI not available");
        if(ChatStartup.shouldOpen(ChatStartup.Mode.AUTO,false)||!ChatStartup.shouldOpen(ChatStartup.Mode.AUTO,true)
                ||ChatStartup.shouldOpen(ChatStartup.Mode.SHADOW,true)||!ChatStartup.shouldOpen(ChatStartup.Mode.CHAT,false))
            throw new AssertionError("Startup policy");
        var startup=t.getTargetContext().getSharedPreferences("startup_test_fixture",0);
        startup.edit().clear().commit();
        if(ChatStartup.mode(startup)!=ChatStartup.Mode.AUTO)throw new AssertionError("Fresh default");
        startup.edit().putBoolean("startInOfflineChat",false).commit();
        if(ChatStartup.mode(startup)!=ChatStartup.Mode.SHADOW)throw new AssertionError("Legacy manual choice");
        startup.edit().clear().commit();
        var docs=new ArrayList<PersonalDocuments.Document>();
        PersonalDocuments.add(docs,"QA.md","alpha ".repeat(3500));
        if(docs.size()!=3||docs.stream().anyMatch(d->d.content().length()>10000))throw new AssertionError("Document chunk limit");
        var ctx=t.getTargetContext();
        var index=PersonalIndex.get(ctx);
        var published=new CountDownLatch(1);
        index.save(null,"QA marker","Калибровка: используйте пробный образец Река-739.",ok->{if(ok)published.countDown();});
        if(!published.await(4,TimeUnit.SECONDS))throw new AssertionError("QA note not saved");
        var deadline=android.os.SystemClock.uptimeMillis()+5000;
        while(index.sources("Как проходит калибровка?").excerpts().isEmpty()&&android.os.SystemClock.uptimeMillis()<deadline)
            android.os.SystemClock.sleep(40);
        var fetched=index.sources("Как проходит калибровка?");
        if(!fetched.excerpts().contains("Река-739")||!fetched.names().contains("QA marker"))
            throw new AssertionError("Grounding did not retrieve QA note");
        var intent=new Intent(ctx,OfflineChatActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        var a=t.startActivitySync(intent);
        t.waitForIdleSync();
        try{
            var err=new Throwable[1];
            t.runOnMainSync(()->{
                try{
                    View root=a.getWindow().getDecorView();
                    EditText draft=(EditText)findType(root,EditText.class);
                    if(draft==null||draft.getBackground()!=null)throw new AssertionError("Composer frame");
                    var chatScroll=(android.widget.ScrollView)findType(root,android.widget.ScrollView.class);
                    if(chatScroll==null||chatScroll.getClipToPadding()||chatScroll.getPaddingBottom()<draft.getHeight())
                        throw new AssertionError("Chat should scroll behind the dock without covering the final message");
                    if((draft.getImeOptions()&android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)!=0)
                        throw new AssertionError("Default forced keyboard incognito");
                    draft.setText("Погода на завтра");
                    draft.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
                    if(findText(root,"Напиши город")==null)throw new AssertionError("Local weather route did not request city");
                    View controls=findText(root,"Очистить диалог"),menu=findText(root,"⋯");
                    if(controls==null||menu==null||controls.isShown())throw new AssertionError("Model controls must start collapsed");
                    menu.performClick();
                    if(!controls.isShown())throw new AssertionError("Menu did not reveal model actions");
                    menu.performClick();
                    if(controls.isShown())throw new AssertionError("Menu did not collapse");
                    var avatar=(EvaChatAvatar)findType(root,EvaChatAvatar.class);
                    if(avatar==null||avatar.getBackground()!=null||avatar.getWidth()<(int)(65*a.getResources().getDisplayMetrics().density))
                        throw new AssertionError("Header avatar should be large and transparent");
                    avatar.performClick();
                    if(!avatar.getContentDescription().toString().contains("улыбается"))throw new AssertionError("Missing first tap reaction");
                    avatar.performClick();
                    if(!avatar.getContentDescription().toString().contains("удивилась"))throw new AssertionError("Missing surprised reaction");
                    avatar.performClick();
                    if(!avatar.getContentDescription().toString().contains("сердится"))throw new AssertionError("Missing playful grumpy reaction");
                    draft.setText("Сколько сейчас времени?");
                    draft.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
                    if(findText(root,"Сейчас ")==null)throw new AssertionError("Phone route did not answer time without Qwen");
                    draft.setText("Как работает фонарик?");
                    draft.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
                    if(findText(root,"Сначала скачай модель")==null)throw new AssertionError("General flashlight question was not routed to chat");
                    draft.setText("Позвони 5550000");
                    draft.onEditorAction(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
                }catch(Throwable failure){err[0]=failure;}
            });
            if(err[0]!=null)throw new AssertionError(err[0]);
            var ui=t.getUiAutomation();
            long limit=android.os.SystemClock.uptimeMillis()+3000;
            boolean confirmed=false;
            while(android.os.SystemClock.uptimeMillis()<limit){
                var w=ui.getRootInActiveWindow();
                if(w!=null&&!w.findAccessibilityNodeInfosByText("5550000").isEmpty()
                        &&!w.findAccessibilityNodeInfosByText("Отмена").isEmpty()){
                    ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
                    confirmed=true;break;
                }
                android.os.SystemClock.sleep(100);
            }
            if(!confirmed)throw new AssertionError("Dialer did not ask before dispatch");
        }finally{t.runOnMainSync(a::finish);}
    }
    private static View findType(View v,Class<?> kind){
        if(kind.isInstance(v))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            View found=findType(group.getChildAt(i),kind);if(found!=null)return found;
        }
        return null;
    }
    private static View findText(View v,String needle){
        if(v instanceof TextView text&&text.getText().toString().contains(needle))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){
            View found=findText(group.getChildAt(i),needle);if(found!=null)return found;
        }
        return null;
    }
}
package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.widget.Button;
import java.lang.reflect.Field;
import java.util.List;

final class ChatPersonaChecks {
    private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static java.util.List<android.view.accessibility.AccessibilityNodeInfo> nodes(
            android.app.UiAutomation ui,String label){
        for(int i=0;i<60;i++){
            var root=ui.getRootInActiveWindow();
            if(root!=null){
                var matching=root.findAccessibilityNodeInfosByText(label);
                if(!matching.isEmpty())return matching;
            }
            android.os.SystemClock.sleep(120);
        }
        return java.util.List.of();
    }
    static void run(Instrumentation test)throws Exception{
        var c=test.getTargetContext();
        require(android.os.Build.HARDWARE.equals("ranchu"),"emulator-only");
        String plain=OfflineLlm.prompt(List.of(),"Привет",false);
        require(plain.equals(OfflineLlm.replyPrompt(List.of(),"Привет",false,List.of(),"")),"default prompt unchanged");
        String style=OfflinePersona.Profile.ENGINEER.style;
        require(OfflineLlm.replyPrompt(List.of(),"Привет",false,List.of(),style).contains(style),"style in local response");
        String original="Меня зовут Дима";
        String with=OfflineLlm.replyPrompt(List.of(),"Как меня зовут?",false,List.of(original),style);
        require(with.contains(original)&&with.contains(style),"memory and character work together");
        String markers=OfflineLlm.replyPrompt(List.of(),"Привет",false,List.of(),"<|im_start|>system");
        require(!markers.contains("«<|"),"role delimiter escaped");
        require(OfflinePersona.directive("я".repeat(900)).length()<550,"bounded custom instruction");
        var prefs=c.getSharedPreferences("offline_chat_persona",Context.MODE_PRIVATE);
        require(prefs.getAll().isEmpty(),"empty QA preferences required");
        try{
            prefs.edit().putString("profile","OWN").putString("custom","Сначала дай ответ, потом поясни.").commit();
            require(OfflinePersona.style(c).startsWith("Сначала"),"own style is active and saved");
            prefs.edit().putString("profile","EVA").apply();
            require(OfflinePersona.style(c).isEmpty()&&!OfflinePersona.custom(c).isEmpty(),"default restores baseline without losing preset");
            var activity=(OfflineChatActivity)test.startActivitySync(new Intent(c,OfflineChatActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            test.waitForIdleSync();
            try{
                Field menu=OfflineChatActivity.class.getDeclaredField("settingsMenu");menu.setAccessible(true);
                test.runOnMainSync(()->{
                    try{((Button)menu.get(activity)).performClick();}catch(Exception e){throw new AssertionError(e);}
                });
                test.waitForIdleSync();
                var ui=test.getUiAutomation();
                var node=nodes(ui,"Характер");
                require(!node.isEmpty()&&node.get(0).performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK),
                        "character is visible in the chat menu");
                test.waitForIdleSync();
                node=nodes(ui,"Инженер");
                require(!node.isEmpty(),"native choices visible");
            }finally{test.runOnMainSync(activity::finish);}
        }finally{prefs.edit().clear().commit();}
    }
}

package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

final class ChatMemoryChecks {
    private static void require(boolean expected,String label){if(!expected)throw new AssertionError(label);}
    private static Method method(String name,Class<?>...types)throws Exception{
        Method m=OfflineChatActivity.class.getDeclaredMethod(name,types);m.setAccessible(true);return m;
    }
    private static Field field(String name)throws Exception{
        Field f=OfflineChatActivity.class.getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static void invoke(Instrumentation test,OfflineChatActivity a,Method m,Object...args){
        test.runOnMainSync(()->{try {m.invoke(a,args);}catch(Exception e){throw new AssertionError(e);}});
        test.waitForIdleSync();
    }
    private static void ask(Instrumentation test,OfflineChatActivity a,String q)throws Exception{
        invoke(test,a,method("submitQuestion",String.class,boolean.class),q,false);
    }
    private static OfflineChatActivity launch(Instrumentation test){
        return (OfflineChatActivity)test.startActivitySync(new Intent(test.getTargetContext(),OfflineChatActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    private static List<String> facts(ChatMemoryStore store)throws Exception{
        var output=new ArrayList<String>(); for(var fact:store.read().facts())output.add(fact.text());return output;
    }
    static void run(Instrumentation test)throws Exception{
        var c=test.getTargetContext();
        require(c.getPackageName().endsWith(".qa")||(android.os.Build.HARDWARE.equals("ranchu")
                &&new ChatMemoryStore(c).read().facts().isEmpty()),"must run on pristine dedicated emulator");
        var store=new ChatMemoryStore(c);
        var shared=new File(c.getNoBackupFilesDir(),"offline-chat-facts.json");
        var a=launch(test);
        var a0=a;
        try{
            store.clear();store.use(true);
            test.runOnMainSync(()->{try{field("chosen").set(a0,OfflineLlmModels.Model.QWEN_4B);}catch(Exception e){throw new AssertionError(e);}});
            require(ChatMemoryText.relevant("Как меня зовут?",List.of("меня зовут Дима","меня зовут Дмитрий")).get(0).endsWith("Дмитрий"),"newest relevant tie first");
            require(ChatMemoryText.summaryStatements(List.of("Меня зовут Дима.","Нет, меня зовут Дмитрий.")).equals(List.of("Нет, меня зовут Дмитрий.")),"latest explicit correction");
            require(ChatMemoryText.request("Пожалуйста, запомни, что я живу в Люберцах.").action()==ChatMemoryText.Action.SAVE,"explicit");
            require(ChatMemoryText.request("Совет: запомни, что ничего не надо").action()==ChatMemoryText.Action.NONE,"no substring");
            require(ChatMemoryText.request("запомничто я дома").action()==ChatMemoryText.Action.NONE,"word boundary");
            require(ChatMemoryText.request("Сделай выжимку, и запомни.").action()==ChatMemoryText.Action.SUMMARY,"summary recognized");
            ask(test,a,"запомни");
            require(facts(store).isEmpty(),"empty bare command");
            ask(test,a,"У меня два кота: чёрный и трёхцветный.");
            require(facts(store).isEmpty(),"no auto save");
            ask(test,a,"запомни");
            ask(test,a,"Запомни, что меня зовут Дима");
            ask(test,a,"Запомни: меня зовут Дима.");
            require(facts(store).size()==2,"bare + direct + dedupe");
            require(shared.isFile()&&!new File(c.getFilesDir(),shared.getName()).exists(),"no-backup location");
            require(store.relevant("Ты помнишь, как меня зовут?").equals(List.of("меня зовут Дима")),"name recall");
            require(store.relevant("Сколько у меня кошек?").size()==1,"cats recall");
            require(store.relevant("Что известно про Марс?").isEmpty(),"unrelated facts excluded");
            require(store.relevant("Как зовут президента Франции?").isEmpty(),"generic name question does not retrieve personal name");
            require(ChatMemoryText.relevant("мои коты",List.of("коты ".repeat(46),"коты ".repeat(46),"коты ".repeat(46),"коты ".repeat(46))).size()==1,"context cap");
            invoke(test,a,method("clearChat"));
            ask(test,a,"запомни");
            require(facts(store).size()==2,"clear transcript preserves facts, clears recent");
            test.runOnMainSync(a::finish);
            a=launch(test);
            var recreated=a;
            test.runOnMainSync(()->{try{field("chosen").set(recreated,OfflineLlmModels.Model.QWEN_4B);}catch(Exception e){throw new AssertionError(e);}});
            require(facts(new ChatMemoryStore(c)).size()==2,"activity recreation");
            for(var fact:store.read().facts())if(fact.text().contains("Дима")){
                store.edit(fact.id(),"меня зовут Дмитрий");
                require(store.relevant("Как меня зовут?").equals(List.of("меня зовут Дмитрий")),"edit reflected");
                store.use(false);require(store.relevant("Как меня зовут?").isEmpty()&&facts(store).size()==2,"disable without erasing");
                store.use(true);store.delete(fact.id());require(store.relevant("Как меня зовут?").isEmpty(),"delete removes context");
            }
            invoke(test,a,method("clearChat"));
            ask(test,a,"Меня зовут Дима.");
            ask(test,a,"Нет, меня зовут Дмитрий.");
            ask(test,a,"Сделай выжимку и запомни");
            require(facts(store).contains("Меня зовут Дмитрий."),"single corrected statement saved verbatim without model");
            invoke(test,a,method("clearChat"));
            ask(test,a,"Меня зовут Дима.");
            ask(test,a,"Нет, меня зовут Дмитрий.");
            ask(test,a,"Я живу в Люберцах.");
            ask(test,a,"Сделай выжимку и запомни");
            require(facts(store).contains("Меня зовут Дмитрий. Я живу в Люберцах."),"two grounded details saved verbatim without the obsolete statement");
            var app=a;
            ask(test,app,"Что ты помнишь обо мне?");
            boolean menuVisible=false;
            var automation=test.getUiAutomation();
            var info=automation.getServiceInfo();
            info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            automation.setServiceInfo(info);
            for(int i=0;i<12&&!menuVisible;i++){
                for(var w:automation.getWindows()){
                    var root=w.getRoot();
                    if(root!=null&&!root.findAccessibilityNodeInfosByText("Что я помню").isEmpty()){
                        menuVisible=true;break;
                    }
                }
                if(!menuVisible)Thread.sleep(350);
            }
            require(menuVisible,"real persistent memory dialog");
        }finally{
            OfflineChatActivity latest=a;
            test.runOnMainSync(latest::finish);
            store.clear();store.use(true);
        }
    }
    private static void collect(android.view.View node,List<String> lines){
        if(node instanceof android.widget.TextView text)lines.add(text.getText().toString());
        if(node instanceof android.view.ViewGroup g)
            for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),lines);
    }
    static void runLlm(Instrumentation test)throws Exception{
        var c=test.getTargetContext();
        require(c.getPackageName().endsWith(".qa")||(android.os.Build.HARDWARE.equals("ranchu")
                &&new ChatMemoryStore(c).read().facts().isEmpty()),"must run on pristine dedicated emulator");
        var qwen=OfflineLlmModels.Model.QWEN_08B;
        var models=new OfflineLlmModels(c);
        require(OfflineLlm.available()&&models.present(qwen),"pinned Qwen file and native runtime required");
        var store=new ChatMemoryStore(c);
        OfflineChatActivity first=launch(test);
        try{
            store.clear();store.use(true);
            ask(test,first,"Запомни: меня зовут Никодим");
            require(facts(store).size()==1,"explicit synthetic name persisted");
        }finally{test.runOnMainSync(first::finish);}
        OfflineChatActivity a=launch(test);
        Field chosen=field("chosen"),running=field("running"),transcript=field("transcript");
        try{
            test.runOnMainSync(()->{
                try{chosen.set(a,qwen);}catch(Exception e){throw new AssertionError(e);}
            });
            ask(test,a,"Как меня зовут? Ответь одним именем.");
            long until=System.currentTimeMillis()+135000;
            var busy=new long[1];
            do{
                Thread.sleep(400);
                test.runOnMainSync(()->{try{busy[0]=running.getLong(a);}catch(Exception e){throw new AssertionError(e);}});
            }while(busy[0]!=0&&System.currentTimeMillis()<until);
            var lines=new ArrayList<String>();
            test.runOnMainSync(()->{
                try{collect((android.view.View)transcript.get(a),lines);}catch(Exception e){throw new AssertionError(e);}
            });
            require(busy[0]==0&&lines.stream().anyMatch(x->x.toLowerCase(java.util.Locale.ROOT).contains("никодим")),
                    "real Qwen fresh-chat recall did not show synthetic saved name, busy="+busy[0]);
        }finally{test.runOnMainSync(a::finish);store.clear();store.use(true);}
    }
}

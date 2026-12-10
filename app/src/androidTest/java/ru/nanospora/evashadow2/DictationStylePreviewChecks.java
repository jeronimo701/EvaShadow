package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.util.EnumMap;

final class DictationStylePreviewChecks {
    private static void require(boolean expected,String label){if(!expected)throw new AssertionError(label);}
    private static Field field(String n)throws Exception{
        var f=DictationStylePreviewActivity.class.getDeclaredField(n);f.setAccessible(true);return f;
    }
    private static void tap(Instrumentation i,Button b){
        i.runOnMainSync(()->{require(b.isEnabled(),"preview style must be enabled");b.performClick();});
        i.waitForIdleSync();
    }
    private static boolean idle(Instrumentation i,DictationStylePreviewActivity a,Field work)throws Exception{
        boolean[] state={false};
        i.runOnMainSync(()->{try{state[0]=work.get(a)==null;}catch(Exception e){throw new AssertionError(e);}});
        return state[0];
    }
    private static void await(Instrumentation i,DictationStylePreviewActivity a,boolean model)throws Exception{
        var w=field("working");long limit=System.currentTimeMillis()+(model?70000:3000);
        while(!idle(i,a,w)&&System.currentTimeMillis()<limit)Thread.sleep(140);
        require(idle(i,a,w),"preview should finish within its own deadline");
    }
    private static String value(Instrumentation i,TextView v){
        String[] result={""};i.runOnMainSync(()->result[0]=v.getText().toString());return result[0];
    }
    static String run(Instrumentation i,String profile)throws Exception{
        var c=i.getTargetContext();
        require(c.getPackageName().endsWith(".qa"),"isolated emulator only");
        boolean model=profile.startsWith("qwen"),two=profile.equals("twoMissing");
        String source="Слушай, Кирилл, я завтра к 10:00 проверю 2 принтера, а третий пока не трогай. Если один опять зажуёт бумагу, скинь мне фотку.";
        if(profile.equals("qwenSecond"))source="Слушай, Андрей, я завтра к 14:30 проверю 4 сканера, а пятый пока не трогай. Если один опять зависнет, скинь мне фотку.";
        String grammar="я завтра проверю принтер а ты его не трогай";
        
        require(DictationPolish.evaluate(source,"Урк! "+source,DictationPolish.Mode.STONE).state()==DictationPolish.PreviewState.SAME,"no wrapper as success");
        require(DictationPolish.evaluate(source,"И было сказано: «"+source+"».",DictationPolish.Mode.BIBLICAL).state()==DictationPolish.PreviewState.SAME,"no quote wrapper as success");
        require(DictationPolish.evaluate(source,source.replaceAll("Кирилл|Андрей","Владимир"),DictationPolish.Mode.BUSINESS).state()==DictationPolish.PreviewState.FILTERED,"name kept");
        require(DictationPolish.evaluate(source,source.replaceAll("(?:10:00|14:30)","12:00"),DictationPolish.Mode.BUSINESS).state()==DictationPolish.PreviewState.FILTERED,"time kept");
        require(DictationPolish.evaluate(source,source.replace("не трогай","трогай"),DictationPolish.Mode.BUSINESS).state()==DictationPolish.PreviewState.FILTERED,"negation kept");
        require(DictationPolish.evaluate(source,source.replace("проверю","не проверю").replace("не трогай","трогай"),DictationPolish.Mode.SHORT).state()==DictationPolish.PreviewState.FILTERED,"do not transfer negation to a different action");
        require(DictationPolish.evaluate(grammar,"Я завтра проверю принтер, а ты его не трогай.",DictationPolish.Mode.GRAMMAR).changed(),"grammar correction accepted");
        var prefs=c.getSharedPreferences("shadow_dictation",0);
        String wasModel=prefs.getString("polishModel",null), rules=prefs.getString("polishRules",null);
        int oldLimit=DictationPolish.modelInputLimit(c);
        prefs.edit().remove("polishModel").putString("polishRules","Замени слово «фотку» на «фотографию». Убери слово «Слушай».").remove("polishInputLimit").commit();
        var chatPrefs=c.getSharedPreferences("OfflineChatActivity",0);
        String chatBefore=chatPrefs.getString("modelName",null);
        require(DictationPolish.editorModel(c)==OfflineLlmModels.Model.QWEN_08B,"default stylist separate Qwen 0.8");
        if(two)DictationPolish.selectEditorModel(c,OfflineLlmModels.Model.QWEN_2B);
        require(DictationPolish.previewModelInstalled(c)==model,"fixture presence");
        var appMode=DictationPolish.mode(c);
        var a=(DictationStylePreviewActivity)i.startActivitySync(new Intent(c,DictationStylePreviewActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            var input=(EditText)field("original").get(a);
            var outcome=(TextView)field("outcome").get(a);
            var output=(TextView)field("result").get(a);
            @SuppressWarnings("unchecked") var choices=(EnumMap<DictationPolish.Mode,Button>)field("styles").get(a);
            var failed=new java.util.ArrayList<String>();
            var actual=new java.util.HashSet<String>();
            for(var style:DictationPolish.Mode.values()){
                require(choices.containsKey(style),"Missing button "+style);
                String sample=style==DictationPolish.Mode.GRAMMAR?grammar:source;
                i.runOnMainSync(()->input.setText(sample));
                long began=System.currentTimeMillis();
                tap(i,choices.get(style));await(i,a,model&&style!=DictationPolish.Mode.RAW);
                String info=value(i,outcome), rendered=value(i,output);
                require(value(i,input).equals(sample),"Original changed "+style);
                android.util.Log.i("EvaStyle25QA",style+" elapsed="+(System.currentTimeMillis()-began)+" "+info+" -> "+rendered);
                if(style==DictationPolish.Mode.CUSTOM)require(!rendered.contains("Слушай")&&!rendered.contains("фотку")&&rendered.contains("фотографию"),"Both independent custom rules must be applied");
                if(style==DictationPolish.Mode.SHORT)require(rendered.contains("не трогай"),"Short tone must retain negation");
                if(style==DictationPolish.Mode.RAW)require(rendered.equals(sample),"RAW must be bit-exact");
                else {
                    if((!info.contains("текст переписан")&&!info.contains("локальная правка"))||rendered.equals(sample))failed.add(style+"="+info);
                    else { require(DictationPolish.usable(sample,rendered),"Lost fact "+style);actual.add(rendered); }
                }
            }
            prefs.edit().putInt("polishInputLimit",450).commit();
            for(var style:DictationPolish.Mode.values())
                require(DictationPolish.exceedsLimit(c,style,"x".repeat(451))==(style!=DictationPolish.Mode.RAW),"Limit reaches every edited style");
            require(java.util.Objects.equals(chatBefore,chatPrefs.getString("modelName",null))&&DictationPolish.mode(c)==appMode,"Chat/global mode untouched");
            i.runOnMainSync(()->input.setText("Новый исходный текст"));
            require(value(i,output).isBlank(),"Editing clears stale results");
            require(failed.isEmpty(),"Failed meaningful edits: "+failed);
            require(actual.size()==9,"Styles should create distinct edits on their fixtures: "+actual);
            if(!model){
                i.runOnMainSync(()->input.setText("Оригинал с защищённой ссылкой https://example.com/id/17"));
                tap(i,choices.get(DictationPolish.Mode.YODA));await(i,a,false);
                require(value(i,outcome).contains("нужна "+(two?"Qwen 2B":"Qwen 0,8B"))&&value(i,output).isBlank(),"unknown input with no model must not claim a rewrite");
            }
            return model?"Installed 0.8B, user-facing outcomes: "+actual.size()+" distinct edits":"All supported local styles rewritten, model absence shown for unsupported text, RAW unchanged";
        }finally{
            i.runOnMainSync(a::finish);
            prefs.edit().putString("polishModel",wasModel).putString("polishRules",rules).putInt("polishInputLimit",oldLimit).commit();
        }
    }
}

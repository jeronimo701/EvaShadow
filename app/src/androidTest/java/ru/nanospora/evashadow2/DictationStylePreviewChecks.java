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
        require(c.getPackageName().endsWith(".qa")||android.os.Build.HARDWARE.equals("ranchu"),"must run on dedicated Android emulator");
        String positive="Я проверю принтер завтра.";
        String negative="Я не могу проверить принтер завтра.";
        require(DictationPolish.review(positive,negative,DictationPolish.Mode.BUSINESS).equals(positive),"do not introduce refusal");
        require(DictationPolish.review(negative,positive,DictationPolish.Mode.BUSINESS).equals(negative),"do not drop negation");
        String differentNegation="Я не пропущу проверку завтра.";
        require(DictationPolish.review(differentNegation,negative,DictationPolish.Mode.FRIENDLY).equals(differentNegation),"unsolicited first-person refusal rejected even with equal negation counts");
        require(DictationPolish.review("Я проверю принтор завтра",positive,DictationPolish.Mode.GRAMMAR).equals(positive),"ordinary grammar correction accepted");
        require(DictationPolish.review("Я не проверю принтор завтра", "Я не проверю принтер завтра.",DictationPolish.Mode.GRAMMAR).equals("Я не проверю принтер завтра."),"ordinary edit preserving negation accepted");
        boolean model=profile.equals("qwen"),two=profile.equals("twoMissing");
        require(DictationPolish.editorModel(c)==OfflineLlmModels.Model.QWEN_08B,"default stylist independently Qwen 0.8");
        require(DictationPolish.editorTimeoutMillis(c,false)==12000&&DictationPolish.editorTimeoutMillis(c,true)==18000,"default limits unchanged");
        var chatPrefs=c.getSharedPreferences("OfflineChatActivity",0);
        String chatBefore=chatPrefs.getString("modelName",null);
        if(two){
            DictationPolish.selectEditorModel(c,OfflineLlmModels.Model.QWEN_2B);
            require(DictationPolish.editorModel(c)==OfflineLlmModels.Model.QWEN_2B,"2B selection persists");
            var p=new OfflineLlmModels(c).path(DictationPolish.editorModel(c));
            require(p.getName().endsWith("Qwen_Qwen3.5-2B-Q4_0.gguf"),"shared existing 2B file resolver");
            require(DictationPolish.editorTimeoutMillis(c,true)==32000,"opt-in 2B wait is also bounded");
        }
        require(java.util.Objects.equals(chatBefore,chatPrefs.getString("modelName",null)),"chat model selection unchanged");
        require(DictationPolish.previewModelInstalled(c)==model,"fixture presence");
        var mode=DictationPolish.mode(c);
        var a=(DictationStylePreviewActivity)i.startActivitySync(new Intent(c,DictationStylePreviewActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            var input=(EditText)field("original").get(a);
            var outcome=(TextView)field("outcome").get(a);
            var output=(TextView)field("result").get(a);
            var modelHint=(TextView)field("modelHint").get(a);
            var speechHint=(TextView)field("speechHint").get(a);
            @SuppressWarnings("unchecked") var choices=(EnumMap<DictationPolish.Mode,Button>)field("styles").get(a);
            if(!model){
                tap(i,(Button)field("microphone").get(a));
                require(value(i,speechHint).contains("Установи GigaAM"),"missing selected Giga guides setup");
            }
            String original="Я проверю принтер завтра.";
            var recognized=DictationStylePreviewActivity.class.getDeclaredMethod("acceptSpeech",String.class);
            recognized.setAccessible(true);
            i.runOnMainSync(()->{try{recognized.invoke(a,original);}catch(Exception e){throw new AssertionError(e);}});
            require(value(i,input).equals(original)&&value(i,speechHint).contains("распознана"),"recognized phrase populates original only");
            require(value(i,modelHint).contains(model?"найдена на телефоне":"не найдена"),"model readiness caption");
            tap(i,choices.get(DictationPolish.Mode.BIBLICAL));await(i,a,false);
            require(value(i,output).contains(original)&&value(i,outcome).contains("без Qwen"),"playful preview operates without inference");
            tap(i,choices.get(DictationPolish.Mode.YODA));await(i,a,false);
            require(!value(i,output).contains("И было сказано")&&value(i,input).equals(original),"each preview starts from the original");
            tap(i,choices.get(DictationPolish.Mode.RAW));await(i,a,false);
            require(value(i,output).equals(original),"raw output mirrors original exactly");
            if(!model){
                var prefs=c.getSharedPreferences("shadow_dictation",0);
                String previousRules=prefs.getString("polishRules",null);
                prefs.edit().putString("polishRules","Keep all facts.").commit();
                try{
                    String phrase="\u042f \u043f\u0440\u043e\u0432\u0435\u0440\u044e \u043f\u0440\u0438\u043d\u0442\u0435\u0440 17.";
                    String longInput=(phrase+" ").repeat(55).substring(0,899)+".";
                    require(DictationPolish.modelInputLimit(c)==800,"default limit");
                    prefs.edit().putInt("polishInputLimit",450).commit();
                    require(DictationPolish.exceedsLimit(c,DictationPolish.Mode.BUSINESS,"x".repeat(451))&&
                            !DictationPolish.exceedsLimit(c,DictationPolish.Mode.STONE,"x".repeat(451))&&
                            DictationPolish.lengthWarning(c,DictationPolish.Mode.BUSINESS).contains("450"),"adjusted limit isolated from local styles");
                    prefs.edit().remove("polishInputLimit").commit();
                    for(var style:DictationPolish.Mode.values()){
                        require(choices.containsKey(style),"missing button "+style);
                        boolean local=DictationPolish.playful(style), raw=style==DictationPolish.Mode.RAW;
                        for(var sample:new String[]{phrase,longInput}){
                            i.runOnMainSync(()->input.setText(sample));
                            tap(i,choices.get(style));await(i,a,false);
                            String rendered=value(i,output), info=value(i,outcome);
                            require(value(i,input).equals(sample),"source changed: "+style);
                            if(raw)require(rendered.equals(sample),"RAW changed");
                            else if(local)require(!rendered.isBlank()&&!rendered.equals(sample)&&DictationPolish.usable(sample,rendered),"local did not transform or lost facts: "+style);
                            else if(sample.length()>800)require(rendered.isBlank()&&info.contains("800"),"Qwen length was hidden: "+style);
                            else require(rendered.isBlank()&&info.contains(two?"Qwen 2B":"Qwen 0,8B"),"selected model not requested: "+style);
                        }
                        if(!raw)require(!DictationPolish.exceedsLimit(style,"x".repeat(local?4000:800))
                                &&DictationPolish.exceedsLimit(style,"x".repeat(local?4001:801)),"wrong keyboard bounds: "+style);
                    }
                }finally{if(previousRules==null)prefs.edit().remove("polishRules").commit();
                    else prefs.edit().putString("polishRules",previousRules).commit();}
            }
            i.runOnMainSync(()->input.setText(original));
            long started=android.os.SystemClock.elapsedRealtime();
            tap(i,choices.get(DictationPolish.Mode.BUSINESS));await(i,a,model);
            long elapsed=android.os.SystemClock.elapsedRealtime()-started;
            String finalStatus=value(i,outcome),finalResult=value(i,output);
            if(model){
                require((finalStatus.contains("ответ Qwen 0,8B получен")||finalStatus.contains("Qwen 0,8B вернула")||
                         finalStatus.contains("Qwen 0,8B не прошёл"))&&!finalResult.isBlank(),"actual Qwen return required: "+finalStatus);
            }else require(finalStatus.contains(two?"нужна Qwen 2B":"нужна Qwen 0,8B")&&finalResult.isBlank(),"missing selected model cannot report a rewrite");
            require(value(i,input).equals(original)&&DictationPolish.mode(c)==mode,"original and global dictation preference unchanged");
            if(model){
                i.runOnMainSync(()->{
                    var frame=a.getWindow().getDecorView();
                    var bitmap=android.graphics.Bitmap.createBitmap(frame.getWidth(),frame.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);
                    frame.draw(new android.graphics.Canvas(bitmap));
                    try(var stream=new java.io.FileOutputStream(new java.io.File(c.getNoBackupFilesDir(),"style-preview-qa.png"))){
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream);
                    }catch(java.io.IOException ex){throw new AssertionError(ex);}
                    finally{bitmap.recycle();}
                });
            }
            i.runOnMainSync(()->input.setText("Новый исходный текст"));
            require(value(i,output).isBlank(),"editing invalidates stale results");
            return model?"actual Qwen 0.8B elapsedMs="+elapsed+"; "+finalStatus:"matrix PASS: 10 modes x 2 lengths; bounds pass; no model generation expected";
        }finally{i.runOnMainSync(a::finish);if(two)c.getSharedPreferences("shadow_dictation",0).edit().remove("polishModel").commit();}
    }
}

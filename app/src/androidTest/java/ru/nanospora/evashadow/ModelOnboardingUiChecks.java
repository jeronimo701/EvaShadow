package ru.nanospora.evashadow;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Context;
import android.content.Intent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

/** Optional test for a clean disposable thin install, or a fixture with an existing valid model. */
final class ModelOnboardingUiChecks {
    static void run(Instrumentation instrumentation,String mode) throws Exception {
        var activity=(MainActivity)instrumentation.startActivitySync(new Intent(instrumentation.getTargetContext(),MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        var ui=instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
        try{
            instrumentation.waitForIdleSync();
            if(!"fresh".equals(mode)){
                var saved=ModelOnboarding.read(mode);
                require(saved!=null,"Invalid preserved-model fixture name: "+mode);
                require(!get(activity,"firstModelPicker",Button.class).isShown(),"Installed active model shows onboarding");
                require(get(activity,"chosen",LocalSpeech.Model.class)==saved,"Active model changed on opening the upgrade");
                require(saved.name().equals(activity.getPreferences(Context.MODE_PRIVATE).getString("engine",null)),"Stored model was overwritten");
                return;
            }
            require(!BuildConfig.BUNDLED_GIGA4,"Fresh case requires a thin APK");
            var prefs=activity.getPreferences(Context.MODE_PRIVATE);
            require(prefs.getString("engine",null)==null,"Fresh test requires clean preferences");
            var picker=get(activity,"firstModelPicker",Button.class);
            var download=get(activity,"download",Button.class);
            var input=get(activity,"input",EditText.class);
            var send=get(activity,"sendText",Button.class);
            var status=get(activity,"status",TextView.class);
            require(picker.isShown()&&picker.getText().toString().contains("GigaAM v4"),"Fresh thin install did not suggest v4");
            require(download.isShown()&&download.getText().toString().contains("160 МБ"),"Fresh selection missing v4 archive size");
            instrumentation.runOnMainSync(()->{input.setText("сколько времени");send.performClick();});
            require(status.getText().toString().contains("Сейчас"),"Text commands not available before downloading a model");
            instrumentation.runOnMainSync(picker::performClick);
            find(ui,"GigaAM v4 · Рекомендуется",false);
            AccessibilityNodeInfo second=find(ui,"GigaAM v3 E2E",true);
            require(second.performAction(AccessibilityNodeInfo.ACTION_CLICK),"Picker row not actionable");
            instrumentation.waitForIdleSync();
            require(download.getText().toString().contains("GigaAM v3 E2E")&&download.getText().toString().contains("170 МБ"),"Selected model did not control CTA");
            instrumentation.runOnMainSync(download::performClick);
            find(ui,"Скачать GigaAM v3 E2E?",false);
            require(prefs.getLong("modelDownloadId",-1)<0&&prefs.getString("engine",null)==null,
                "Opening picker/confirmation started a download or activated a model without approval");
            require(find(ui,"Не сейчас",true).performAction(AccessibilityNodeInfo.ACTION_CLICK),"Can't dismiss confirmation");
        }finally{instrumentation.runOnMainSync(activity::finish);}
    }

    private static <T> T get(MainActivity activity,String name,Class<T> cls)throws Exception{
        var field=MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return cls.cast(field.get(activity));
    }

    private static AccessibilityNodeInfo find(UiAutomation ui,String text,boolean click)throws Exception{
        for(int count=0;count<65;count++){
            var root=ui.getRootInActiveWindow();
            if(root!=null){
                for(var node:root.findAccessibilityNodeInfosByText(text)){
                    CharSequence label=node.getText();
                    if(label!=null&&label.toString().startsWith(text)&&node.isVisibleToUser()
                        &&(!click||node.isClickable()))return node;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Missing or unavailable model control: "+text);
    }
    private static void require(boolean value,String reason){if(!value)throw new AssertionError(reason);}
}

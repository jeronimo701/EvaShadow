package ru.nanospora.evashadow2;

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
            if("wizardPermissions".equals(mode)){
                checkWizardPermissions(instrumentation,activity,ui);
                return;
            }
            if("wizardProgress".equals(mode)){
                checkWizardProgress(instrumentation,activity,ui);
                return;
            }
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

    private static void checkWizardPermissions(Instrumentation inst,MainActivity a,UiAutomation ui)throws Exception{
        for(String perm:new String[]{android.Manifest.permission.RECORD_AUDIO,android.Manifest.permission.READ_CONTACTS,
                android.Manifest.permission.POST_NOTIFICATIONS})
            require(a.checkSelfPermission(perm)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"Use the disposable package without granted permissions");
        if(get(a,"firstSetup",android.app.Dialog.class)==null)callUi(inst,a,"showFirstSetup");
        var next=get(a,"setupNext",Button.class);
        inst.runOnMainSync(next::performClick);
        var contact=get(a,"setupContacts",android.widget.CheckBox.class);
        var notices=get(a,"setupNotifications",android.widget.CheckBox.class);
        require(!contact.isChecked()&&!notices.isChecked(),"Optional permissions must start unchecked");
        inst.runOnMainSync(()->{contact.setChecked(true);notices.setChecked(true);});
        var button=get(a,"setupAllPermissions",Button.class);
        inst.runOnMainSync(button::performClick);
        systemPermissionButton(ui,"permission_deny_button");
        systemPermissionButton(ui,"permission_allow_button");
        systemPermissionButton(ui,"permission_allow_button");
        for(int i=0;i<60;i++){
            boolean mic=a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0;
            boolean contacts=a.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)==0;
            boolean notifications=a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==0;
            if(!mic&&contacts&&notifications)return;
            Thread.sleep(100);
        }
        throw new AssertionError("Permission queue didn't continue after a denied microphone");
    }
    private static void systemPermissionButton(UiAutomation ui,String id)throws Exception{
        for(int i=0;i<65;i++){
            var root=ui.getRootInActiveWindow();
            if(root!=null&&root.getPackageName()!=null&&root.getPackageName().toString().contains("permissioncontroller")){
                for(String provider:new String[]{"com.android.permissioncontroller","com.google.android.permissioncontroller"}){
                    var views=root.findAccessibilityNodeInfosByViewId(provider+":id/"+id);
                    for(var view:views)if(view.isVisibleToUser()
                        &&view.performAction(AccessibilityNodeInfo.ACTION_CLICK)){Thread.sleep(350);return;}
                }
                boolean deny=id.contains("deny");
                for(String label:deny?new String[]{"Don't allow","Don’t allow","Не разрешать"}:new String[]{"Allow","Разрешить"}){
                    for(var view:root.findAccessibilityNodeInfosByText(label))
                        if(view.isVisibleToUser()&&label.contentEquals(view.getText())
                            &&view.performAction(AccessibilityNodeInfo.ACTION_CLICK)){Thread.sleep(350);return;}
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("No matching system permission button: "+id);
    }

    private static void checkWizardProgress(Instrumentation inst,MainActivity a,UiAutomation ui)throws Exception{
        if(get(a,"firstSetup",android.app.Dialog.class)==null)callUi(inst,a,"showFirstSetup");
        find(ui,"Быстрая настройка",false);
        var text=get(a,"setupTransferStatus",TextView.class);
        var bar=get(a,"setupTransferProgress",android.widget.ProgressBar.class);
        var button=get(a,"setupModelAction",Button.class);
        require(!text.isShown()&&!bar.isShown(),"No download should be shown before confirmation");
        require(button.getText().toString().equals("Скачать по Wi-Fi"),"Model download must start only via the explicit Wi-Fi button");
        require(a.getPreferences(Context.MODE_PRIVATE).getLong("modelDownloadId",-1)<0,"Opening wizard started a download");
        Class<?>[] types={ModelDownload.State.class,LocalSpeech.Model.class};
        var m=LocalSpeech.Model.GIGA4;
        callUi(inst,a,"showDownloadState",types,new ModelDownload.State(android.app.DownloadManager.STATUS_PENDING,0,0,-1),m);
        require(text.isShown()&&text.getText().toString().contains("очереди")&&bar.isShown()&&bar.isIndeterminate(),"Wizard does not expose pending state");
        callUi(inst,a,"showDownloadState",types,new ModelDownload.State(android.app.DownloadManager.STATUS_RUNNING,0,80_000_000,160_000_000),m);
        require(text.getText().toString().contains("50%")&&text.getText().toString().contains("80 МБ из 160 МБ")&&!bar.isIndeterminate()&&bar.getProgress()==50,"In-dialog progress did not advance");
        callUi(inst,a,"showDownloadState",types,new ModelDownload.State(android.app.DownloadManager.STATUS_PAUSED,android.app.DownloadManager.PAUSED_QUEUED_FOR_WIFI,80_000_000,160_000_000),m);
        require(text.getText().toString().contains("Жду Wi-Fi")&&bar.getProgress()==50,"Wi-Fi wait lost current progress");
        callUi(inst,a,"setModelTransfer",new Class<?>[]{String.class,boolean.class,int.class},"Архив готов. Проверяю и устанавливаю…",true,-1);
        require(bar.isShown()&&bar.isIndeterminate()&&text.getText().toString().contains("устанавливаю"),"Missing install progress");
        callUi(inst,a,"setModelTransfer",new Class<?>[]{String.class,boolean.class,int.class},"Не удалось скачать модель.",false,-1);
        require(!bar.isShown()&&text.isShown()&&text.getText().toString().contains("Не удалось"),"Error was hidden behind wizard");
        callUi(inst,a,"refreshFirstSetup");
        find(ui,"Повторить по Wi-Fi",true);
    }

    private static void callUi(Instrumentation inst,MainActivity a,String method)throws Exception{
        callUi(inst,a,method,new Class<?>[0]);
    }
    private static void callUi(Instrumentation inst,MainActivity a,String method,Class<?>[] types,Object... values)throws Exception{
        var m=MainActivity.class.getDeclaredMethod(method,types);
        m.setAccessible(true);
        inst.runOnMainSync(()->{
            try{m.invoke(a,values);}catch(ReflectiveOperationException e){throw new AssertionError(e);}
        });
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

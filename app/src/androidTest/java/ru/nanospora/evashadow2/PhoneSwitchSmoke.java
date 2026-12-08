package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.provider.Settings;

final class PhoneSwitchSmoke {
    static void run(Instrumentation test) throws Exception {
        var app=test.getTargetContext();
        var resolver=app.getContentResolver();
        var activity=(MainActivity)test.startActivitySync(new Intent(app,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        test.waitForIdleSync();
        var action=MainActivity.class.getDeclaredMethod("runCommand",String.class);
        action.setAccessible(true);
        String[] keys={Settings.System.ACCELEROMETER_ROTATION,Settings.System.SCREEN_BRIGHTNESS_MODE};
        String[] names={"автоповорот","автояркость"};
        try {
            if(!Settings.System.canWrite(app))throw new AssertionError("Test emulator must grant WRITE_SETTINGS first");
            for(int i=0;i<keys.length;i++){
                String key=keys[i];
                int before=Settings.System.getInt(resolver,key);
                String command=(before==0?"включи ":"выключи ")+names[i];
                try {
                    test.runOnMainSync(()->{
                        try{action.invoke(activity,command);}catch(Exception e){throw new IllegalStateException(e);}
                    });
                    if(Settings.System.getInt(resolver,key)!=(before==0?1:0))
                        throw new AssertionError("Switch did not change: "+key);
                }finally{
                    Settings.System.putInt(resolver,key,before);
                }
            }
        }finally{
            test.runOnMainSync(activity::finish);
        }
    }
}
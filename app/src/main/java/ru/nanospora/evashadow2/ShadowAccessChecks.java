package ru.nanospora.evashadow2;

import android.Manifest;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;

/** Read-only permission audit. Every system request remains a separate explicit action. */
final class ShadowAccessChecks {
    private static final int PANEL=0xff231b30, CARD=0xff30243f, FG=0xfff7f0ff,
            MUTED=0xffc7b9d8, ACC=0xffe9d7ff, GOOD=0xffade4bd, WARNING=0xffffd6a5;
    private static final int DP_WIDTH=420;
    private static final String A11Y_SETTING=Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
    private ShadowAccessChecks(){}
    static boolean serviceEnabled(Context c){
        ComponentName wanted=new ComponentName(c,DictationOverlayService.class);
        AccessibilityManager manager=c.getSystemService(AccessibilityManager.class);
        if(manager!=null){
            try{
                for(AccessibilityServiceInfo item:manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)){
                    var si=item.getResolveInfo();
                    if(si!=null&&si.serviceInfo!=null&&wanted.equals(new ComponentName(si.serviceInfo.packageName,si.serviceInfo.name)))return true;
                }
            }catch(RuntimeException ignored){}
        }
        try{
            String value=Settings.Secure.getString(c.getContentResolver(),A11Y_SETTING);
            if(value!=null)for(String name:value.split(":"))if(wanted.equals(ComponentName.unflattenFromString(name)))return true;
        }catch(RuntimeException ignored){}
        return false;
    }
    private static boolean granted(Context c,String perm){return c.checkSelfPermission(perm)==PackageManager.PERMISSION_GRANTED;}
    private static boolean notification(Context c){
        NotificationManager n=c.getSystemService(NotificationManager.class);
        return n!=null&&granted(c,Manifest.permission.POST_NOTIFICATIONS)&&n.areNotificationsEnabled();
    }
    private static boolean assistant(Context c){
        RoleManager r=c.getSystemService(RoleManager.class);
        return r!=null&&r.isRoleAvailable(RoleManager.ROLE_ASSISTANT)&&r.isRoleHeld(RoleManager.ROLE_ASSISTANT);
    }
    private static int dp(Context c,int v){return Math.round(c.getResources().getDisplayMetrics().density*v);}
    private static GradientDrawable bg(Context c,int color,int radius){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(c,radius));return b;}
    private static TextView label(Context c,String value,int size,int color){
        TextView t=new TextView(c);t.setText(value);t.setTextSize(size);t.setTextColor(color);return t;
    }
    private static LinearLayout width(Context c){
        LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private static boolean open(Activity a, Intent intent){
        try{a.startActivity(intent);return true;}catch(RuntimeException e){return false;}
    }
    private static Intent appInfo(Activity a){
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.fromParts("package",a.getPackageName(),null));
    }
    private static void setBrightness(Activity a){
        if(!open(a,new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.fromParts("package",a.getPackageName(),null))))open(a,appInfo(a));
    }
    private static void notifications(Activity a){
        Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,a.getPackageName());
        if(!open(a,i))open(a,appInfo(a));
    }
    private static Button action(Context a,String title,Runnable run){
        Button b=new Button(a);b.setAllCaps(false);b.setText(title);b.setTextSize(14);b.setTextColor(ACC);
        b.setGravity(Gravity.CENTER);b.setMinHeight(dp(a,48));b.setMinimumHeight(dp(a,48));
        b.setBackgroundTintList(ColorStateList.valueOf(0xff46355d));b.setOnClickListener(v->run.run());return b;
    }
    private static void row(LinearLayout host,String title,String state,boolean good,String details,String button,Runnable onClick){
        Context c=host.getContext();LinearLayout entry=width(c);entry.setBackground(bg(c,CARD,14));
        entry.setPadding(dp(c,12),dp(c,10),dp(c,12),dp(c,10));
        var margin=new LinearLayout.LayoutParams(-1,-2);margin.bottomMargin=dp(c,8);host.addView(entry,margin);
        TextView n=label(c,title,16,FG);n.setTypeface(null,Typeface.BOLD);entry.addView(n);
        TextView s=label(c,state,14,good?GOOD:WARNING);s.setPadding(0,dp(c,3),0,0);entry.addView(s);
        TextView d=label(c,details,13,MUTED);d.setPadding(0,dp(c,4),0,0);entry.addView(d);
        if(button!=null&&onClick!=null){
            var lp=new LinearLayout.LayoutParams(-2,-2);lp.topMargin=dp(c,3);
            entry.addView(action(c,button,onClick),lp);
        }
    }
    static void show(Activity a,View pane,BooleanSupplier modelReady,Runnable mic,Runnable role,Runnable model,Runnable toggle){
        Dialog d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Rect bounds=a.getWindowManager().getCurrentWindowMetrics().getBounds();
        boolean split=pane!=null&&pane.getWidth()>dp(a,160)&&pane.getHeight()>dp(a,140)
                &&(pane.getWidth()<bounds.width()*.80f||pane.getHeight()<bounds.height()*.64f);
        int limit=split?pane.getHeight()-dp(a,20):Integer.MAX_VALUE;
        ScrollView scroll=new ScrollView(a){
            @Override protected void onMeasure(int w,int h){
                if(split){
                    int size=View.MeasureSpec.getMode(h)==View.MeasureSpec.UNSPECIFIED?limit:Math.min(limit,View.MeasureSpec.getSize(h));
                    h=View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.AT_MOST);
                }
                super.onMeasure(w,h);
            }
        };
        scroll.setBackground(bg(a,PANEL,22));
        LinearLayout all=width(a);all.setPadding(dp(a,14),dp(a,8),dp(a,14),dp(a,14));
        scroll.addView(all,new ScrollView.LayoutParams(-1,-2));
        FrameLayout top=new FrameLayout(a);
        all.addView(top,new LinearLayout.LayoutParams(-1,dp(a,52)));
        TextView title=label(a,"Проверка доступов",20,FG);title.setTypeface(null,Typeface.BOLD);title.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(-1,-1);hp.setMarginEnd(dp(a,49));top.addView(title,hp);
        TextView close=label(a,"×",27,ACC);close.setGravity(Gravity.CENTER);close.setContentDescription("Закрыть");
        close.setOnClickListener(v->d.dismiss());close.setFocusable(true);
        top.addView(close,new FrameLayout.LayoutParams(dp(a,48),dp(a,48),Gravity.END|Gravity.CENTER_VERTICAL));
        LinearLayout rows=width(a);all.addView(rows);
        Runnable refresh=()->{
            rows.removeAllViews();
            boolean enabled=a.getSharedPreferences("shadow_dictation",Context.MODE_PRIVATE).getBoolean("enabled",false);
            boolean system=serviceEnabled(a), connected=DictationOverlayService.isConnected();
            boolean microphone=granted(a,Manifest.permission.RECORD_AUDIO), speech=modelReady.getAsBoolean();
            boolean notices=notification(a), brightness=Settings.System.canWrite(a), assigned=assistant(a);
            var absent=new ArrayList<String>();
            if(!granted(a,Manifest.permission.INTERNET))absent.add("интернет");
            if(!granted(a,Manifest.permission.MODIFY_AUDIO_SETTINGS))absent.add("громкость");
            if(!granted(a,Manifest.permission.FOREGROUND_SERVICE)
                    ||(android.os.Build.VERSION.SDK_INT>=34&&!granted(a,Manifest.permission.FOREGROUND_SERVICE_MICROPHONE)))absent.add("служба записи");
            if(!granted(a,"com.android.alarm.permission.SET_ALARM"))absent.add("будильник");
            boolean auto=absent.isEmpty();
            row(rows,"Диктовка возле клавиатуры",enabled?"Включена в Тени":"Выключена в Тени",enabled,
                    "Отдельный режим. Системный помощник для него не нужен.",
                    enabled?null:"Включить феечку у клавиатуры",enabled?null:()->{d.dismiss();toggle.run();});
            String summary=!system?"Не включена в Android":connected?"Включена и подключена":"Включена, но не подключена";
            String next=!system?"Найди «Тень Евы: диктовка» в загруженных службах."
                    :!connected?"Если статус не меняется, выключи и снова включи службу."
                    :"В паролях и PIN феечка специально скрыта.";
            row(rows,"Служба диктовки Android",summary,system&&connected,next,"Специальные возможности",()->{
                if(!open(a,new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))open(a,appInfo(a));
            });
            if(connected){
                String last=DictationOverlayService.status();
                if(last!=null&&!last.isBlank()){
                    TextView hint=label(a,"Последняя проверка поля: "+last,14,ACC);hint.setPadding(dp(a,6),dp(a,2),dp(a,6),dp(a,11));
                    hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                    rows.addView(hint);
                }
            }
            row(rows,"Микрофон",microphone?"Разрешён":"Не разрешён",microphone,
                    "Нужен для записи. Тень открывает его только после твоего действия.",
                    microphone?null:"Разрешить микрофон",microphone?null:mic);
            row(rows,"Модель распознавания",speech?"Готова":"Не установлена",speech,
                    "Это не разрешение. Одна модель работает и для диктовки, и для команд.",
                    speech?null:"К модели",speech?null:()->{d.dismiss();model.run();});
            row(rows,"Уведомления",notices?"Разрешены":"Не разрешены",notices,
                    "Необязательно. Показывают, что идёт запись, и дают кнопку отмены.",
                    "Настроить уведомления",()->notifications(a));
            row(rows,"Помощник по умолчанию",assigned?"Выбрана Тень Евы":"Тень не выбрана",assigned,
                    "Необязательно. Нужно только для системного вызова помощника.",assigned?null:"Выбрать помощника",assigned?null:role);
            row(rows,"Изменение системной яркости",brightness?"Разрешено":"Не разрешено",brightness,
                    "Необязательно. Нужно только для голосовой команды яркости, не для цвета феечки.",
                    brightness?null:"Настроить доступ",brightness?null:()->setBrightness(a));
            row(rows,"Базовые доступы Android",auto?"Выданы при установке":"Недоступно: "+String.join(", ",absent),auto,
                    "Громкость, открытие будильника, служба записи и интернет. Отдельный доступ поверх других приложений не нужен.",
                    null,null);
        };
        all.addView(action(a,"Обновить статус",refresh));
        all.addView(action(a,"Карточка приложения",()->open(a,appInfo(a))));
        d.setContentView(scroll);
        Window w=d.getWindow();
        if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.5f);}
        d.show();refresh.run();
        if(w!=null){
            int width=Math.min(dp(a,DP_WIDTH),(split?pane.getWidth():bounds.width())-dp(a,24));
            w.setLayout(width,-2);
            if(split){
                int[] anchor=new int[2];pane.getLocationInWindow(anchor);
                WindowManager.LayoutParams attr=w.getAttributes();attr.gravity=Gravity.TOP|Gravity.LEFT;
                attr.x=anchor[0]+(pane.getWidth()-width)/2;attr.y=anchor[1]+dp(a,4);w.setAttributes(attr);
            }
            w.getDecorView().getViewTreeObserver().addOnWindowFocusChangeListener(focused->{if(focused&&d.isShowing())refresh.run();});
        }
    }
}


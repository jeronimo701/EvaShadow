package ru.nanospora.evashadow2;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Read-only status plus explicit links to Android's permission controls. */
final class PhonePermissionSettings {
    private static final int INK=0xfff6edff,MUTED=0xffc8b8d8,ACCENT=0xffe6ceff;
    private record Check(TextView state,Button link,Supplier<Boolean> granted, boolean androidPageOnly) {}

    static void show(Activity activity){
        var checks=new ArrayList<Check>();
        LinearLayout panel=new LinearLayout(activity){
            @Override public void onWindowFocusChanged(boolean focused){
                super.onWindowFocusChanged(focused);
                if(focused)refresh(checks);
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        Uri app=Uri.fromParts("package",activity.getPackageName(),null);
        card(activity,panel,checks,"Изменение системных настроек",
            "Нужно для команд автояркости и автоповорота экрана.",
            ()->Settings.System.canWrite(activity),
            new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,app),false);
        card(activity,panel,checks,"Управление режимом «Не беспокоить»",
            "Нужно, чтобы включать и выключать этот режим голосом. Доступ к содержимому уведомлений не требуется.",
            ()->{
                var manager=activity.getSystemService(NotificationManager.class);
                return manager==null?null:manager.isNotificationPolicyAccessGranted();
            },
            new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS),false);
        card(activity,panel,checks,"Чтение контактов",
            "Нужно, чтобы найти номер по имени для звонка или SMS. Поиск идёт на телефоне, звонок и отправку подтверждаешь ты.",
            ()->activity.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED,
            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,app),true);
        TextView note=label(activity,"Wi-Fi, Bluetooth и авиарежим",16,INK);
        note.setTypeface(null,Typeface.BOLD);
        panel.addView(note);
        TextView limitation=label(activity,
            "Обычному приложению Android не даёт разрешения переключать эти режимы напрямую. Тень может открыть нужную настройку, а сам переключатель остаётся за тобой.",
            14,MUTED);
        add(activity,panel,limitation,4);
        refresh(checks);
        CommandAppDialog.showContent(activity,"Разрешения для команд",
            "Каждый доступ выдаётся отдельно в настройках Android.",List.of(),panel,true,
            new CommandAppDialog.Action("Закрыть",false,null));
    }

    private static void card(Activity a,LinearLayout panel,List<Check> checks,String title,String body,
                             Supplier<Boolean> granted,Intent settings,boolean androidPageOnly){
        LinearLayout card=new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad=CommandAppDialog.dp(a,12);
        card.setPadding(pad,pad,pad,pad);
        card.setBackground(CommandAppDialog.shape(a,0xff38294b,14,0xff514067));
        TextView heading=label(a,title,16,INK);
        heading.setTypeface(null,Typeface.BOLD);
        card.addView(heading);
        TextView state=label(a,"",14,ACCENT);
        add(a,card,state,4);
        add(a,card,label(a,body,14,MUTED),4);
        Button link=new Button(a);
        link.setAllCaps(false);
        link.setTextSize(14);
        link.setGravity(Gravity.CENTER);
        link.setMinHeight(CommandAppDialog.dp(a,48));
        link.setTextColor(0xff2d1d41);
        link.setBackground(CommandAppDialog.shape(a,ACCENT,12,0));
        link.setOnClickListener(v->{
            try{a.startActivity(settings);}
            catch(RuntimeException unavailable){
                Toast.makeText(a,"Не удалось открыть этот раздел настроек Android.",Toast.LENGTH_LONG).show();
            }
        });
        add(a,card,link,8);
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);
        row.bottomMargin=CommandAppDialog.dp(a,10);
        panel.addView(card,row);
        checks.add(new Check(state,link,granted,androidPageOnly));
    }

    private static void refresh(List<Check> checks){
        for(Check check:checks){
            Boolean allowed;
            try{allowed=check.granted().get();}catch(RuntimeException unavailable){allowed=null;}
            check.state().setText(allowed==null?"Статус: не удалось проверить":
                allowed?"Доступ выдан":"Доступ не выдан");
            check.link().setText(check.androidPageOnly()?"Разрешения приложения":
                Boolean.FALSE.equals(allowed)?"Настроить доступ":"Открыть настройки Android");
        }
    }
    private static TextView label(Activity a,String text,int size,int color){
        return CommandAppDialog.text(a,text,size,color);
    }
    private static void add(Activity a,LinearLayout parent,android.view.View child,int margin){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=CommandAppDialog.dp(a,margin);
        parent.addView(child,lp);
    }
}

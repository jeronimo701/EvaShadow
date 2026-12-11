package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

final class ShadowBranding {
    private static final String PREFS="shadow_brand", NAME="name", ICON="icon";
    private static final String PIN_ID="shadow-personal-home";
    private static final String DEFAULT_NAME="Тень Евы";
    static String[] suggestedNames(){return new String[]{DEFAULT_NAME,"Ева","ТДС","Эхо","Луч","Шёпот","Сумрак","Чернила","Фантом","Иней","Мерцание"};}
    private static final int[] ICONS={R.drawable.shadow_icon,R.drawable.shadow_shortcut_spark,R.drawable.shadow_shortcut_echo,R.drawable.shadow_shortcut_whisper,R.drawable.shadow_shortcut_lum,R.drawable.shadow_shortcut_halo,R.drawable.shadow_shortcut_dusk,R.drawable.shadow_shortcut_ink,R.drawable.shadow_shortcut_phantom,R.drawable.shadow_shortcut_frost,R.drawable.shadow_shortcut_glimmer};
    private static final String[] ICON_LABELS={"Оригинальная","Искра","Волна","Речь","Кристалл","Нимб","Луна","Капля","Призрак","Снежинка","Мерцание"};

    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    private static int icon(Context c){
        int i=prefs(c).getInt(ICON,0);return i>=0&&i<ICONS.length?i:0;
    }
    static String name(Context c){return clean(prefs(c).getString(NAME,DEFAULT_NAME));}
    static String clean(String raw){
        if(raw==null)return DEFAULT_NAME;
        String n=raw.replaceAll("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069]","").strip();
        if(n.codePointCount(0,n.length())>30)n=n.substring(0,n.offsetByCodePoints(0,30)).strip();
        return n.isBlank()?DEFAULT_NAME:n;
    }
    private static int dp(Context c,int n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    private static void notice(Context c,String message){Toast.makeText(c,message,Toast.LENGTH_LONG).show();}
    private static ShortcutInfo shortcut(Context c,String title,int icon){
        return new ShortcutInfo.Builder(c,PIN_ID)
            .setShortLabel(title).setLongLabel(title)
            .setIcon(Icon.createWithResource(c,ICONS[icon]))
            .setIntent(new Intent(Intent.ACTION_VIEW).setClass(c,MainActivity.class))
            .build();
    }
    private static void updatePinned(Context c,String title,int icon){
        try {
            ShortcutManager manager=c.getSystemService(ShortcutManager.class);
            if(manager==null)return;
            for(ShortcutInfo existing:manager.getPinnedShortcuts()){
                if(PIN_ID.equals(existing.getId())){
                    if(!manager.updateShortcuts(List.of(shortcut(c,title,icon))))
                        notice(c,"Имя сохранено. Лаунчер пока не обновил ярлык.");
                    break;
                }
            }
        } catch(RuntimeException e){
            notice(c,"Имя сохранено. Лаунчер не обновил ярлык.");
        }
    }
    private static void pin(Context c,String title,int icon){
        try{
            ShortcutManager manager=c.getSystemService(ShortcutManager.class);
            if(manager!=null&&manager.isRequestPinShortcutSupported()&&manager.requestPinShortcut(shortcut(c,title,icon),null)){
                notice(c,"Подтверди добавление ярлыка, если лаунчер спросит.");return;
            }
        }catch(RuntimeException ignored){}
        notice(c,"Этот лаунчер не добавляет ярлыки из приложения.");
    }

    static void saveName(Context c,String raw){
        String value=clean(raw);
        if(value.equals(name(c)))return;
        prefs(c).edit().putString(NAME,value).apply();
        updatePinned(c,value,icon(c));
    }

    static void showShortcut(MainActivity activity){
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);
        TextView chosen=CommandAppDialog.text(activity,"",14,0xffdec5ff);
        body.addView(chosen);
        int[] selected={icon(activity)};
        ImageButton[] swatches=new ImageButton[ICONS.length];
        Runnable repaint=()->{
            chosen.setText("Выбран значок: "+ICON_LABELS[selected[0]]);
            for(int i=0;i<swatches.length;i++){
            ImageButton b=swatches[i];if(b==null)continue;
            b.setSelected(i==selected[0]);
            b.setStateDescription(i==selected[0]?"Выбрана":null);
            b.setBackgroundColor(i==selected[0]?0xff614683:0xff261e32);
        }};
        for(int start=0;start<ICONS.length;start+=4){
            LinearLayout row=new LinearLayout(activity);body.addView(row);
            for(int col=0;col<4;col++){
                int i=start+col;
                if(i>=ICONS.length){row.addView(new TextView(activity),new LinearLayout.LayoutParams(0,dp(activity,56),1));continue;}
                ImageButton b=new ImageButton(activity);swatches[i]=b;
                b.setImageResource(ICONS[i]);b.setContentDescription(ICON_LABELS[i]);
                b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                int p=dp(activity,8);b.setPadding(p,p,p,p);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(activity,56),1);
                lp.setMargins(dp(activity,2),dp(activity,2),dp(activity,2),dp(activity,2));row.addView(b,lp);
                b.setOnClickListener(v->{selected[0]=i;repaint.run();});
            }
        }
        repaint.run();
        Runnable save=()->{
            prefs(activity).edit().putInt(ICON,selected[0]).apply();
            updatePinned(activity,name(activity),selected[0]);
        };
        CommandAppDialog.showContent(activity,"Ярлык на рабочем столе",
                "Это дополнительный значок для запуска приложения с рабочего стола. Он не меняет значок в списке приложений и не меняет персонажа.",
                List.of(),body,true,
                new CommandAppDialog.Action("Сохранить",true,save),
                new CommandAppDialog.Action("Добавить ярлык",false,()->{save.run();pin(activity,name(activity),selected[0]);}),
                new CommandAppDialog.Action("Отмена",false,null));
    }
}

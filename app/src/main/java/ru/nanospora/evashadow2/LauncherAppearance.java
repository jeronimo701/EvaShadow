package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** App drawer entry only; never rename or disable MainActivity (assistant/widgets/shortcuts). */
final class LauncherAppearance {
    record Option(String suffix,String label,int artwork,String requiredArt){
        ComponentName component(Context c){return new ComponentName(c,c.getPackageName()+".Launcher"+suffix);}
        boolean available(Context c){return requiredArt.isEmpty()||artAvailable(c,requiredArt);}
    }
    static final Option[] OPTIONS={
        new Option("Original","Оригинальный",R.mipmap.shadow_launcher,""),
        new Option("Spark","Искра",R.drawable.shadow_shortcut_spark,""),
        new Option("Echo","Эхо",R.drawable.shadow_shortcut_echo,""),
        new Option("Whisper","Шёпот",R.mipmap.eva_appearance_launcher_whisper,""),
        new Option("Lum","Лум",R.mipmap.eva_appearance_launcher_lum,""),
        new Option("Halo","Ореол",R.drawable.shadow_shortcut_halo,""),
        new Option("Dusk","Сумрак",R.mipmap.eva_appearance_launcher_dusk,""),
        new Option("Ink","Чернила",R.mipmap.eva_appearance_launcher_ink,""),
        new Option("Phantom","Призрак",R.drawable.shadow_shortcut_phantom,""),
        new Option("Frost","Иней",R.drawable.shadow_shortcut_frost,""),
        new Option("Glimmer","Мерцание",R.drawable.shadow_shortcut_glimmer,""),
        new Option("Mushroom","Гриб",R.mipmap.eva_appearance_launcher_mushroom,"mushroom"),
        new Option("DuckMonowheel","Утёнок на моноколесе",R.mipmap.eva_appearance_launcher_duck_monowheel,"duck_monowheel")
    };
    private LauncherAppearance(){}
    static boolean artAvailable(Context c,String key){
        return c.getResources().getIdentifier("eva_appearance_"+key+"_art","drawable",c.getPackageName())!=0;
    }
    static int selected(Context c){
        var pm=c.getPackageManager();
        for(int i=0;i<OPTIONS.length;i++){
            int state=pm.getComponentEnabledSetting(OPTIONS[i].component(c));
            if(state==PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    ||(i==0&&state==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT))return i;
        }
        return 0;
    }
    static boolean choose(Context c,int index){
        if(index<0||index>=OPTIONS.length||!OPTIONS[index].available(c))return false;
        var pm=c.getPackageManager();
        var settings=new ArrayList<PackageManager.ComponentEnabledSetting>();
        for(int i=0;i<OPTIONS.length;i++){
            var component=OPTIONS[i].component(c);
            int old=pm.getComponentEnabledSetting(component);
            boolean enabled=old==PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    ||(i==0&&old==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT);
            if(enabled==(i==index))continue;
            int desired=i==index?PackageManager.COMPONENT_ENABLED_STATE_ENABLED:PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
            settings.add(new PackageManager.ComponentEnabledSetting(component,desired,PackageManager.DONT_KILL_APP));
        }
        try{
            // API 33 min: make enabling new alias and disabling previous alias atomic.
            if(!settings.isEmpty())pm.setComponentEnabledSettings(settings);
            return selected(c)==index;
        }catch(RuntimeException denied){return false;}
    }
    static void show(Activity a){
        var body=new LinearLayout(a);body.setOrientation(LinearLayout.VERTICAL);
        var tiles=new LinkedHashMap<Integer,LinearLayout>();
        int[] staged={selected(a)};
        var options=new ArrayList<Integer>();
        for(int i=0;i<OPTIONS.length;i++)if(OPTIONS[i].available(a))options.add(i);
        Runnable redraw=()->{
            for(var entry:tiles.entrySet()){
                boolean selected=entry.getKey()==staged[0];
                var tile=entry.getValue();tile.setSelected(selected);tile.setStateDescription(selected?"Выбрано":null);
                GradientDrawable bg=new GradientDrawable();
                bg.setColor(selected?0xff503b67:0xff30263e);bg.setCornerRadius(CommandAppDialog.dp(a,16));
                bg.setStroke(CommandAppDialog.dp(a,1),selected?0xffc7aaff:0xff59426c);
                tile.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33d5bfff),bg,null));
            }
        };
        for(int start=0;start<options.size();start+=3){
            var row=new LinearLayout(a);body.addView(row);
            for(int col=0;col<3;col++){
                var lp=new LinearLayout.LayoutParams(0,CommandAppDialog.dp(a,87),1f);
                int m=CommandAppDialog.dp(a,4);lp.setMargins(m,m,m,m);
                if(start+col>=options.size()){row.addView(new View(a),lp);continue;}
                int i=options.get(start+col);var option=OPTIONS[i];
                var tile=new LinearLayout(a);tile.setOrientation(LinearLayout.VERTICAL);tile.setGravity(Gravity.CENTER);
                tile.setFocusable(true);tile.setContentDescription(option.label);
                var image=new ImageView(a);image.setImageResource(option.artwork);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                tile.addView(image,new LinearLayout.LayoutParams(CommandAppDialog.dp(a,49),CommandAppDialog.dp(a,49)));
                var label=CommandAppDialog.text(a,option.label,11,0xfff7f0ff);label.setMaxLines(2);label.setGravity(Gravity.CENTER);
                label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);tile.addView(label,new LinearLayout.LayoutParams(-1,-2));
                row.addView(tile,lp);tiles.put(i,tile);
                tile.setOnClickListener(v->{staged[0]=i;redraw.run();});
            }
        }
        redraw.run();
        CommandAppDialog.showContent(a,"Значок приложения",
                "Это значок в списке приложений. Рабочий стол может обновить его с задержкой. Закреплённый ярлык и персонажи не изменятся.",
                List.of(),body,true,
                new CommandAppDialog.Action("Сохранить",true,()->{
                    if(!choose(a,staged[0]))Toast.makeText(a,"Android не сменил значок приложения.",Toast.LENGTH_SHORT).show();
                }),new CommandAppDialog.Action("Отмена",false,null));
    }
}

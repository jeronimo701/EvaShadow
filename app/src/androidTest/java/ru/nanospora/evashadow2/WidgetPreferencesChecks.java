package ru.nanospora.evashadow2;

import android.content.ComponentName;
import android.content.Context;
import java.util.Objects;

final class WidgetPreferencesChecks {
    static void run(Context c){
        String name="shadow_widget_preferences_test_"+System.nanoTime();
        var prefs=c.getSharedPreferences(name,Context.MODE_PRIVATE);
        try{
            var defaults=WidgetPreferences.defaults();
            eq(100,defaults.backgroundTransparency());
            eq(WidgetPreferences.FOLLOW_APP,defaults.avatar());
            eq(WidgetPreferences.ASSISTANT,defaults.action());
            var one=new WidgetPreferences.Options(25,DictationFairyGlyph.CLASSIC,WidgetPreferences.DICTATION);
            var another=new WidgetPreferences.Options(61,7,WidgetPreferences.ASSISTANT);
            WidgetPreferences.save(prefs,11,one);
            WidgetPreferences.save(prefs,17,another);
            WidgetPreferences.save(prefs,0,another);
            eq(defaults,WidgetPreferences.load(prefs,0));
            eq(one,WidgetPreferences.load(prefs,11));
            eq(another,WidgetPreferences.load(prefs,17));
            eq(defaults,WidgetPreferences.load(prefs,18));
            WidgetPreferences.restore(prefs,new int[]{11,17},new int[]{17,21});
            eq(defaults,WidgetPreferences.load(prefs,11));
            eq(one,WidgetPreferences.load(prefs,17));
            eq(another,WidgetPreferences.load(prefs,21));
            WidgetPreferences.delete(prefs,17);
            eq(defaults,WidgetPreferences.load(prefs,17));
            eq(another,WidgetPreferences.load(prefs,21));
            var invalid=new WidgetPreferences.Options(-2,-3,"other");
            eq(0,invalid.backgroundTransparency());
            eq(WidgetPreferences.FOLLOW_APP,invalid.avatar());
            eq(WidgetPreferences.ASSISTANT,invalid.action());
            var upper=new WidgetPreferences.Options(111,999,null);
            eq(100,upper.backgroundTransparency());
            eq(WidgetPreferences.FOLLOW_APP,upper.avatar());
            eq(WidgetPreferences.ASSISTANT,upper.action());
            String pkg=c.getPackageName();
            eq(true,WidgetPreferences.owns(pkg,new ComponentName(pkg,pkg+".ShadowWideWidget")));
            eq(true,WidgetPreferences.owns(pkg,new ComponentName(pkg,pkg+".ShadowTallWidget")));
            eq(true,WidgetPreferences.owns(pkg,new ComponentName(pkg,pkg+".ShadowWidget")));
            eq(false,WidgetPreferences.owns(pkg,new ComponentName("other",pkg+".ShadowWidget")));
            eq(false,WidgetPreferences.owns(pkg,new ComponentName(pkg,pkg+".NotWidget")));
        }finally{c.deleteSharedPreferences(name);}
    }
    private static void eq(Object want,Object got){
        if(!Objects.equals(want,got))throw new AssertionError("WidgetPreferences: expected="+want+", got="+got);
    }
}

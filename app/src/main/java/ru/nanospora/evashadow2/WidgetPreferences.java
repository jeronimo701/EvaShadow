package ru.nanospora.evashadow2;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import java.util.LinkedHashMap;

/** Settings are local and scoped to one launcher widget ID. */
final class WidgetPreferences {
    static final String ASSISTANT="assistant",DICTATION="dictation";
    static final int FOLLOW_APP=-1, DEFAULT_TRANSPARENCY=100;
    record Options(int backgroundTransparency,int avatar,String action) {
        Options {
            backgroundTransparency=Math.max(0,Math.min(100,backgroundTransparency));
            if(avatar<FOLLOW_APP||avatar>=DictationFairyGlyph.skinCount())avatar=FOLLOW_APP;
            action=DICTATION.equals(action)?DICTATION:ASSISTANT;
        }
    }
    static Options defaults(){return new Options(DEFAULT_TRANSPARENCY,FOLLOW_APP,ASSISTANT);}
    private static SharedPreferences prefs(Context context){
        return context.getSharedPreferences("shadow_widget_preferences",Context.MODE_PRIVATE);
    }
    private static String key(int id,String option){return id+":"+option;}
    static Options load(Context context,int id){return load(prefs(context),id);}
    static Options load(SharedPreferences preferences,int id){
        Options d=defaults();
        try{
            return new Options(preferences.getInt(key(id,"transparency"),d.backgroundTransparency()),
                preferences.getInt(key(id,"avatar"),d.avatar()),preferences.getString(key(id,"mode"),d.action()));
        }catch(ClassCastException corrupt){return d;}
    }
    static void save(Context context,int id,Options options){save(prefs(context),id,options);}
    static void save(SharedPreferences preferences,int id,Options options){
        if(id<=AppWidgetManager.INVALID_APPWIDGET_ID)return;
        write(preferences.edit(),id,options).apply();
    }
    private static SharedPreferences.Editor write(SharedPreferences.Editor editor,int id,Options options){
        return editor.putInt(key(id,"transparency"),options.backgroundTransparency()).putInt(key(id,"avatar"),options.avatar())
            .putString(key(id,"mode"),options.action());
    }
    private static void remove(SharedPreferences.Editor editor,int id){
        editor.remove(key(id,"transparency")).remove(key(id,"avatar")).remove(key(id,"mode"));
    }
    static void delete(Context context,int id){delete(prefs(context),id);}
    static void delete(SharedPreferences preferences,int id){
        SharedPreferences.Editor editor=preferences.edit();remove(editor,id);editor.apply();
    }
    static void restore(Context context,int[] oldIds,int[] newIds){restore(prefs(context),oldIds,newIds);}
    static void restore(SharedPreferences preferences,int[] oldIds,int[] newIds){
        if(oldIds==null||newIds==null||oldIds.length!=newIds.length)return;
        var values=new LinkedHashMap<Integer,Options>();
        var editor=preferences.edit();
        for(int i=0;i<oldIds.length;i++){
            int oldId=oldIds[i],newId=newIds[i];
            if(oldId<=AppWidgetManager.INVALID_APPWIDGET_ID||newId<=AppWidgetManager.INVALID_APPWIDGET_ID)continue;
            values.put(newId,load(preferences,oldId));
            remove(editor,oldId);
        }
        values.forEach((key,value)->write(editor,key,value));
        editor.apply();
    }
    static boolean owns(String expectedPackage,ComponentName component){
        if(component==null||!expectedPackage.equals(component.getPackageName()))return false;
        String name=component.getClassName();
        return name.equals(expectedPackage+".ShadowWidget")||name.equals(expectedPackage+".ShadowWideWidget")
            ||name.equals(expectedPackage+".ShadowTallWidget");
    }
}

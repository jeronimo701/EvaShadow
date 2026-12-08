package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;

final class ChatStartup {
 enum Mode { AUTO, SHADOW, CHAT }
 private static final String KEY="launchMode";
 private static final String LEGACY="startInOfflineChat";
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("MainActivity",Context.MODE_PRIVATE);}
 static Mode mode(SharedPreferences p){
  try{
   String value=p.getString(KEY,null);
   if(value!=null)return Mode.valueOf(value);
   if(p.contains(LEGACY))return p.getBoolean(LEGACY,false)?Mode.CHAT:Mode.SHADOW;
  }catch(IllegalArgumentException|ClassCastException ignored){}
  return Mode.AUTO;
 }
 static boolean shouldOpen(Mode mode,boolean ready){return mode==Mode.CHAT||(mode==Mode.AUTO&&ready);}
 static boolean shouldOpen(Context c){
  Mode mode=mode(prefs(c));
  return shouldOpen(mode,mode==Mode.AUTO&&installed(c)!=null&&OfflineLlm.available());
 }
 static OfflineLlmModels.Model installed(Context c){
  var models=new OfflineLlmModels(c);
  try{
   String saved=c.getSharedPreferences("OfflineChatActivity",Context.MODE_PRIVATE).getString("modelName",null);
   if(saved!=null){
    var selected=OfflineLlmModels.Model.valueOf(saved);
    if(models.present(selected))return selected;
   }
  }catch(IllegalArgumentException|ClassCastException ignored){}
  for(var item:OfflineLlmModels.DISPLAY_ORDER)if(models.present(item))return item;
  return null;
 }
 static void settings(Activity a){
  var p=prefs(a);
  String[] entries={"Автоматически: офлайн-чат после установки модели","Тень","Офлайн-чат"};
  FairyMenus.alert(a).setTitle("Экран при открытии")
    .setSingleChoiceItems(entries,mode(p).ordinal(),(d,index)->{
     p.edit().putString(KEY,Mode.values()[index].name()).remove(LEGACY).apply();d.dismiss();
    }).setNegativeButton("Отмена",null).show();
 }
}
package ru.nanospora.evashadow;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.ViewGroup;

/** Opt-in smoke: verify actual hero, shared avatar, and persisted preference in a test emulator. */
final class ShadowAvatarChecks {
 static void run(Instrumentation i){
  Context c=i.getTargetContext();
  SharedPreferences p=c.getSharedPreferences(DictationAppearance.PREFS,Context.MODE_PRIVATE);
  String key="bubbleGlyphSkin";
  Object before=p.getAll().get(key);
  if(before!=null&&!(before instanceof Integer))throw new IllegalStateException("Unexpected legacy skin type");
  i.runOnMainSync(()->p.edit().remove(key).apply());
  MainActivity activity=null;
  try{
   activity=(MainActivity)i.startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
   i.waitForIdleSync();final MainActivity a=activity;
   i.runOnMainSync(()->{
    ShadowAvatar hero=find(a.findViewById(android.R.id.content));
    if(hero==null||hero.getWidth()<=0)throw new AssertionError("No visible hero on main screen");
    require(hero,DictationFairyGlyph.CLASSIC,FairyFace.class);
    p.edit().putInt(key,1).apply();
    require(hero,1,DictationFairyGlyph.class);
    ShadowAvatar chat=new ShadowAvatar(a,false);
    require(chat,1,DictationFairyGlyph.class);
    p.edit().putInt(key,DictationFairyGlyph.CLASSIC).apply();
    require(hero,DictationFairyGlyph.CLASSIC,FairyFace.class);
   });
  }finally{
   MainActivity old=activity;
   i.runOnMainSync(()->{
    SharedPreferences.Editor reset=p.edit();
    if(before==null)reset.remove(key);else reset.putInt(key,(Integer)before);
    reset.apply();
    if(old!=null)old.finish();
   });
  }
 }
 private static void require(ShadowAvatar a,int skin,Class<?> shown){
  if(a.selectedSkin()!=skin)throw new AssertionError("Incorrect avatar skin: "+a.selectedSkin()+" != "+skin);
  int visible=0;
  for(int child=0;child<a.getChildCount();child++){
   View v=a.getChildAt(child);
   if(v.getVisibility()==View.VISIBLE){visible++;if(!shown.isInstance(v))throw new AssertionError("Wrong avatar renderer");}
  }
  if(visible!=1)throw new AssertionError("Expected exactly one visible renderer");
 }
 private static ShadowAvatar find(View v){
  if(v instanceof ShadowAvatar a)return a;
  if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){
   ShadowAvatar a=find(g.getChildAt(n));if(a!=null)return a;
  }
  return null;
 }
}

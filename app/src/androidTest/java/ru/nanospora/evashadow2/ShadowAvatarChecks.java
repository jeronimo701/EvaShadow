package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.InputStream;

/** The standalone synthetic AVD verifies all four surfaces through the settings UI. */
final class ShadowAvatarChecks {
 static void run(Instrumentation in)throws Exception{
  var c=in.getTargetContext();var u=in.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  var keyboard=c.getSharedPreferences(DictationAppearance.PREFS,Context.MODE_PRIVATE);
  var identity=c.getSharedPreferences("shadow_identity",Context.MODE_PRIVATE);
  var brand=c.getSharedPreferences("shadow_brand",Context.MODE_PRIVATE);
  c.getSharedPreferences("MainActivity",0).edit().putBoolean("firstSetupSeen",true).commit();
  var originalAlias=LauncherAppearance.selected(c);
  check(LauncherAppearance.choose(c,0),"Could not reset original launcher in QA fixture");
  // Simulate an already installed person: local Fairy inherited colorful keyboard,
  // chat explicitly chose a different legacy picture; user & shortcut names exist.
  keyboard.edit().putInt("bubbleGlyphSkin",12).putInt("bubbleColor",0xff75dddf).putInt("bubbleBrightness",84).commit();
  identity.edit().remove("fairyDefaultIsolated").remove("fairyDefaultSkin").remove("fairyDefaultInk")
    .remove("fairyDefaultBrightness").putString("fairy","DEFAULT").putString("offline_chat","INK")
    .putString("nickname","Дима QA").commit();
  brand.edit().putString("name","Шёпот QA").putInt("icon",5).commit();
  MainActivity a=(MainActivity)in.startActivitySync(new Intent(c,MainActivity.class)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
  in.waitForIdleSync();
  in.runOnMainSync(()->{
   var hero=find(a.findViewById(android.R.id.content));
   check(hero!=null&&hero.getWidth()>0&&hero.selectedSkin()==12,"Migrated local Fairy must render old glyph");
   var style=ShadowIdentity.legacyFairyColors(c);
   check(style.ink()==0xff75dddf&&style.brightness()==84,"Migrated local Fairy must keep old tint and brightness");
   check(ShadowIdentity.avatar(c,ShadowIdentity.Surface.OFFLINE_CHAT)==ShadowIdentity.Choice.INK,"Existing chat pick changed");
  });
  check(launcher(c).equals(".LauncherOriginal"),"Wrong original activity alias");
  click(u,"\u2699");click(u,"Внешний вид");
  shell(u,"screencap -p /sdcard/eva-appearance-settings.png");
  check(named(u.getRootInActiveWindow(),"Значок приложения")!=null,"Launcher control missing");
  check(named(u.getRootInActiveWindow(),"Феечка у клавиатуры")!=null,"Keyboard control missing");
  check(named(u.getRootInActiveWindow(),"Персонаж · Феечка")!=null,"Local character control missing");
  check(named(u.getRootInActiveWindow(),"Аватар · Чат")!=null,"Chat avatar control missing");

  click(u,"Феечка у клавиатуры");click(u,"НЛО");click(u,"Сохранить");
  check(DictationAppearance.skin(c)==11&&ShadowIdentity.legacyFairySkin(c)==12
      &&ShadowIdentity.legacyFairyColors(c).ink()==0xff75dddf,"Keyboard change leaked to local Fairy");
  fixed(c,11,ShadowIdentity.Choice.DEFAULT,ShadowIdentity.Choice.INK,".LauncherOriginal");

  click(u,"Персонаж · Феечка");click(u,"Ретро");click(u,"Сохранить");
  fixed(c,11,ShadowIdentity.Choice.RETRO,ShadowIdentity.Choice.INK,".LauncherOriginal");

  click(u,"Аватар · Чат");click(u,"Мини-дракончик");click(u,"Сохранить");
  fixed(c,11,ShadowIdentity.Choice.RETRO,ShadowIdentity.Choice.DINO,".LauncherOriginal");
  in.runOnMainSync(()->{
   check(ShadowIdentity.avatarView(c,ShadowIdentity.Surface.OFFLINE_CHAT,new View(c)) instanceof DictationFairyGlyph,
         "Chat did not render its selected glyph");
   check(ShadowIdentity.avatarView(c,ShadowIdentity.Surface.FAIRY,new View(c)) instanceof DictationFairyGlyph,
         "Local Fairy did not render its selected glyph");
  });

  click(u,"Аватар · Чат");click(u,"Утёнок на моноколесе");shell(u,"screencap -p /sdcard/eva-appearance-chat.png");click(u,"Сохранить");
  fixed(c,11,ShadowIdentity.Choice.RETRO,ShadowIdentity.Choice.DUCK_MONOWHEEL,".LauncherOriginal");
  in.runOnMainSync(()->{
   check(ShadowIdentity.avatarView(c,ShadowIdentity.Surface.OFFLINE_CHAT,new View(c)) instanceof android.widget.ImageView,
         "Chat did not render pet portrait");
  });

  click(u,"Значок приложения");click(u,"Гриб");shell(u,"screencap -p /sdcard/eva-appearance-icons.png");click(u,"Сохранить");
  fixed(c,11,ShadowIdentity.Choice.RETRO,ShadowIdentity.Choice.DUCK_MONOWHEEL,".LauncherMushroom");
  check(brand.getInt("icon",-1)==5&&"Шёпот QA".equals(ShadowIdentity.assistantName(c))&&"Дима QA".equals(ShadowIdentity.userName(c)),
        "Shortcut or name leaked when changing icon");
  check(c.getPackageManager().getComponentEnabledSetting(new ComponentName(c,MainActivity.class))==PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
        "Main activity enabled state was changed");
  var assist=new Intent(Intent.ACTION_ASSIST).setPackage(c.getPackageName());
  check(c.getPackageManager().resolveActivity(assist,0)!=null,"Assist intent filter lost");
  click(u,"Значок приложения");click(u,"Оригинальный");click(u,"Сохранить");
  fixed(c,11,ShadowIdentity.Choice.RETRO,ShadowIdentity.Choice.DUCK_MONOWHEEL,".LauncherOriginal");

  String started=shell(u,"am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "+c.getPackageName()+"/.LauncherOriginal");
  check(started.contains("Status: ok"),"Restored actual launcher alias did not open: "+started);
  check(LauncherAppearance.choose(c,originalAlias),"Could not restore prior AVD alias");
  android.util.Log.i("EvaAppearanceQA","PASS four isolated settings, exact migrated colors/skin, both pet & launcher use, original launcher and ASSIST restored");
 }
 private static void fixed(Context c,int keyboard,ShadowIdentity.Choice local,ShadowIdentity.Choice chat,String alias){
  check(DictationAppearance.skin(c)==keyboard,"Keyboard glyph was affected by another surface");
  check(ShadowIdentity.avatar(c,ShadowIdentity.Surface.FAIRY)==local,"Local Fairy choice changed unexpectedly");
  check(ShadowIdentity.avatar(c,ShadowIdentity.Surface.OFFLINE_CHAT)==chat,"Local Chat choice changed unexpectedly");
  check(launcher(c).equals(alias),"Launcher affected by another surface: "+launcher(c));
 }
 private static String launcher(Context c){
  var intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(c.getPackageName());
  var entries=c.getPackageManager().queryIntentActivities(intent,0);
  check(entries.size()==1,"Expected exactly one actual launcher activity, got "+entries.size());
  return entries.get(0).activityInfo.name.substring(c.getPackageName().length());
 }
 private static AccessibilityNodeInfo named(AccessibilityNodeInfo n,String label){
  if(n==null)return null;
  if(n.getContentDescription()!=null&&n.getContentDescription().toString().equalsIgnoreCase(label))return n;
  if(n.getText()!=null&&(n.getText().toString().equalsIgnoreCase(label)||n.getText().toString().startsWith(label+"\n")))return n;
  for(int i=0;i<n.getChildCount();i++){var hit=named(n.getChild(i),label);if(hit!=null)return hit;}
  return null;
 }
 private static AccessibilityNodeInfo scroll(AccessibilityNodeInfo n){
  if(n==null)return null;
  if(n.isScrollable())return n;
  for(int i=0;i<n.getChildCount();i++){var hit=scroll(n.getChild(i));if(hit!=null)return hit;}
  return null;
 }
 private static void click(UiAutomation u,String label)throws Exception{
  for(int i=0;i<11;i++){
   var root=u.getRootInActiveWindow();
   if(named(root,"System UI isn't responding")!=null){
    var wait=named(root,"Wait");
    if(wait!=null)wait.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    SystemClock.sleep(900);continue;
   }
   var n=named(root,label);
   if(n!=null&&n.isVisibleToUser()&&n.performAction(AccessibilityNodeInfo.ACTION_CLICK)){
    SystemClock.sleep(430);return;
   }
   if(i>=2){
    var sc=scroll(root);
    if(sc!=null)sc.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
   }
   SystemClock.sleep(280);
  }
  throw new AssertionError("No clickable settings node: "+label);
 }
 private static void check(boolean condition,String detail){if(!condition)throw new AssertionError(detail);}
 private static String shell(UiAutomation ui,String command)throws Exception{
  try(ParcelFileDescriptor fd=ui.executeShellCommand(command);InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
   return new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
  }
 }
 private static ShadowAvatar find(View v){
  if(v instanceof ShadowAvatar a)return a;
  if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){
   ShadowAvatar a=find(g.getChildAt(n));if(a!=null)return a;
  }
  return null;
 }
}

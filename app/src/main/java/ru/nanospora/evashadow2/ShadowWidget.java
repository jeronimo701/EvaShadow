package ru.nanospora.evashadow2;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;

/** Inert launcher UI: renders a static avatar and wakes an activity only after a tap. */
public class ShadowWidget extends AppWidgetProvider {
 private static final int AVATAR_PX=128;

 @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){
  for(int id:ids)updateOne(c,id);
 }
 @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager manager,int id,android.os.Bundle options){
  updateOne(c,id);
 }
 @Override public void onDeleted(Context c,int[] ids){
  for(int id:ids)WidgetPreferences.delete(c,id);
 }
 @Override public void onRestored(Context c,int[] oldIds,int[] newIds){
  WidgetPreferences.restore(c,oldIds,newIds);
 }

 static void refreshAll(Context c){refresh(c,false);}
 static void refreshFollowingAppearance(Context c){refresh(c,true);}
 private static void refresh(Context c,boolean justFollowers){
  AppWidgetManager manager=AppWidgetManager.getInstance(c);
  for(Class<? extends ShadowWidget> provider:java.util.List.of(ShadowWidget.class,ShadowWideWidget.class,ShadowTallWidget.class)){
   for(int id:manager.getAppWidgetIds(new ComponentName(c,provider)))if(!justFollowers||WidgetPreferences.load(c,id).avatar()<0)updateOne(c,id);
  }
 }
 static void updateOne(Context c,int id){
  AppWidgetManager manager=AppWidgetManager.getInstance(c);
  var info=manager.getAppWidgetInfo(id);
  if(info==null||info.provider==null)return;
  String provider=info.provider.getClassName();
  int layout=provider.equals(ShadowWideWidget.class.getName())?R.layout.shadow_widget_wide:
    provider.equals(ShadowTallWidget.class.getName())?R.layout.shadow_widget_tall:R.layout.shadow_widget;
  manager.updateAppWidget(id,buildViews(c,id,layout,WidgetPreferences.load(c,id)));
 }
 static RemoteViews buildViews(Context c,int id,int layout,WidgetPreferences.Options prefs){
  boolean dictate=WidgetPreferences.DICTATION.equals(prefs.action());
  RemoteViews view=new RemoteViews(c.getPackageName(),layout);
  view.setInt(R.id.shadow_widget_touch,"setBackgroundColor",panelColor(prefs.backgroundTransparency()));
  view.setImageViewBitmap(R.id.shadow_widget_avatar,renderAvatar(c,prefs.avatar()));
  view.setContentDescription(R.id.shadow_widget_primary,dictate?"Открыть диктовку":"Открыть помощника");
  view.setOnClickPendingIntent(R.id.shadow_widget_primary,open(c,id,dictate,!dictate&&layout==R.layout.shadow_widget));
  if(layout!=R.layout.shadow_widget){
   view.setContentDescription(R.id.shadow_widget_assistant,"Открыть помощника");
   view.setOnClickPendingIntent(R.id.shadow_widget_assistant,open(c,id,false,false));
   view.setContentDescription(R.id.shadow_widget_dictation,"Открыть диктовку");
   view.setOnClickPendingIntent(R.id.shadow_widget_dictation,open(c,id,true,false));
   Intent settings=new Intent(c,WidgetConfigureActivity.class)
       .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).setData(route(id,"settings"))
       .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
       .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
   view.setContentDescription(R.id.shadow_widget_settings,"Настроить этот виджет");
   view.setOnClickPendingIntent(R.id.shadow_widget_settings,activity(c,id,settings));
  }
  return view;
 }

 static int panelColor(int transparency){
  int alpha=Math.round((100-Math.max(0,Math.min(100,transparency)))*2.55f);
  return (alpha<<24)|0x00201830;
 }
 static int effectiveAvatar(Context c,int setting){
  if(setting<0)return DictationAppearance.skin(c);
  return setting<DictationFairyGlyph.skinCount()?setting:DictationFairyGlyph.CLASSIC;
 }
 static Bitmap renderAvatar(Context c,int setting){
  DictationAppearance.Settings palette=setting<0?DictationAppearance.load(c):DictationAppearance.defaults();
  return renderAvatar(c,effectiveAvatar(c,setting),palette);
 }
 static Bitmap renderAvatar(Context c,int skin,DictationAppearance.Settings palette){
  boolean original=skin==DictationFairyGlyph.CLASSIC;
  View avatar;
  if(original)avatar=new FairyFace(c);
  else{
   DictationFairyGlyph glyph=new DictationFairyGlyph(c);
   glyph.style(palette,skin);avatar=glyph;
  }
  int spec=View.MeasureSpec.makeMeasureSpec(AVATAR_PX,View.MeasureSpec.EXACTLY);
  avatar.measure(spec,spec);avatar.layout(0,0,AVATAR_PX,AVATAR_PX);
  Bitmap bitmap=Bitmap.createBitmap(AVATAR_PX,AVATAR_PX,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(bitmap);
  var tint=original?palette.faceColorFilter():null;
  if(tint==null)avatar.draw(canvas);
  else{
   // Launcher RemoteViews use a software bitmap; View.setRenderEffect is hardware-only.
   android.graphics.Paint paint=new android.graphics.Paint();paint.setColorFilter(tint);
   int layer=canvas.saveLayer(0,0,AVATAR_PX,AVATAR_PX,paint);
   avatar.draw(canvas);canvas.restoreToCount(layer);
  }
  return bitmap;
 }
  private static PendingIntent open(Context c,int id,boolean dictate,boolean quick){
  if(quick){
   Intent compact=new Intent(c,ShadowQuickWidgetEntryActivity.class)
     .setAction(ShadowQuickWidgetEntryActivity.TAP).setData(route(id,"quick-assistant"))
     .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
   return activity(c,id,compact);
  }
  Intent open=new Intent(c,ShadowWidgetEntryActivity.class)
     .setAction(dictate?ShadowWidgetEntryActivity.DICTATION:ShadowWidgetEntryActivity.ASSISTANT)
     .setData(route(id,dictate?"dictation":"assistant"))
     .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  return activity(c,id,open);
 }
 private static Uri route(int id,String action){
  return new Uri.Builder().scheme("evashadow").authority("widget").appendPath(Integer.toString(id)).appendPath(action).build();
 }
 private static PendingIntent activity(Context c,int id,Intent intent){
  return PendingIntent.getActivity(c,id,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
}

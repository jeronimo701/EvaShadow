package ru.nanospora.evashadow2;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;

/** A normal, foreground floating Activity, not a system overlay or persistent mic service. */
public final class WidgetAssistantActivity extends MainActivity {
 private boolean showOnline;
 static final String MAIN_PREFS="MainActivity";
 @Override public SharedPreferences getPreferences(int mode){return getSharedPreferences(MAIN_PREFS,mode);}
 @Override public void onCreate(Bundle saved){
  super.onCreate(saved);
  setFinishOnTouchOutside(true);
  position();
 }
 @Override protected void onNewIntent(android.content.Intent incoming){
  super.onNewIntent(incoming);setIntent(incoming);position();
 }
 @Override protected void onStart(){super.onStart();position();}
 @Override public void onConfigurationChanged(Configuration cfg){
  super.onConfigurationChanged(cfg);position();
 }
 private int px(int dp){return Math.round(getResources().getDisplayMetrics().density*dp);}
 void onlineSize(boolean open){showOnline=open;position();}
 private void position(){
  var metrics=getWindowManager().getMaximumWindowMetrics();
  Rect area=new Rect(metrics.getBounds());
  var insets=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
  area.set(area.left+insets.left,area.top+insets.top,area.right-insets.right,area.bottom-insets.bottom);
  int margin=px(12);
  int w=Math.max(1,Math.min(px(388),area.width()-2*margin));
  int preferred=showOnline?Math.min(px(730),Math.max(px(480),Math.round(area.height()*.88f))):px(330);
  int h=Math.max(1,Math.min(preferred,area.height()-2*margin));
  var attrs=getWindow().getAttributes();
  attrs.width=w;attrs.height=h;
  Rect source=getIntent()==null?null:getIntent().getSourceBounds();
  Rect near=anchored(area,source,w,h,margin);
  if(near==null){attrs.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;attrs.x=0;attrs.y=margin;}
  else{attrs.gravity=Gravity.TOP|Gravity.LEFT;attrs.x=near.left-area.left;attrs.y=near.top-area.top;}
  attrs.dimAmount=.25f;getWindow().setAttributes(attrs);
  getWindow().setBackgroundDrawableResource(android.R.color.transparent);
 }
 /** Source bounds are only a launcher hint; reject impossible or unsuitably placed anchors. */
 static Rect anchored(Rect area,Rect source,int width,int height,int gap){
  if(source==null||source.isEmpty()||!area.contains(source)||source.width()>area.width()/2||source.height()>area.height()/2
     ||width>area.width()-2*gap||height>area.height()-2*gap)return null;
  int x=Math.max(area.left+gap,Math.min(source.centerX()-width/2,area.right-gap-width));
  int above=source.top-gap-height,below=source.bottom+gap;
  int y=above>=area.top+gap?above:below+height<=area.bottom-gap?below:-1;
  return y<area.top?null:new Rect(x,y,x+width,y+height);
 }
}

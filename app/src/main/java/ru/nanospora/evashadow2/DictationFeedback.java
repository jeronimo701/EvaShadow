package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.widget.CheckBox;

/** Optional teaching/status toasts; no effect on capture, admission, or recovery. */
final class DictationFeedback {
 static final String SHOW="showDictationPopups", KEEP="keepLastDictation";
 static boolean keepLast(SharedPreferences prefs){
  if(prefs==null)return true;
  try{return prefs.getBoolean(KEEP,true);}catch(ClassCastException mismatch){return true;}
 }
 static CheckBox keepCheckbox(Activity a){
  SharedPreferences prefs=a.getSharedPreferences(DictationOverlayService.PREFS,Context.MODE_PRIVATE);
  var row=new CheckBox(a);
  row.setText("Хранить последнюю диктовку");row.setTextColor(0xfff6edff);row.setTextSize(15);
  row.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
  row.setMinHeight(CommandAppDialog.dp(a,46));
  row.setChecked(keepLast(prefs));
  row.setOnCheckedChangeListener((button,checked)->{
   prefs.edit().putBoolean(KEEP,checked).apply();
   if(!checked)LastDictationStorage.clear(a);
  });
  return row;
 }
 private DictationFeedback(){}
 static boolean showPopups(SharedPreferences prefs){
  if(prefs==null)return true;
  try{return prefs.getBoolean(SHOW,true);}catch(ClassCastException mismatch){return true;}
 }
 static CheckBox checkbox(Activity a){
  SharedPreferences prefs=a.getSharedPreferences(DictationOverlayService.PREFS,Context.MODE_PRIVATE);
  var row=new CheckBox(a);
  row.setText("Показывать всплывающие подсказки диктовки");
  row.setTextColor(0xfff6edff);row.setTextSize(15);
  row.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
  row.setMinHeight(CommandAppDialog.dp(a,46));
  row.setChecked(showPopups(prefs));
  row.setOnCheckedChangeListener((button,checked)->prefs.edit().putBoolean(SHOW,checked).apply());
  return row;
 }
}

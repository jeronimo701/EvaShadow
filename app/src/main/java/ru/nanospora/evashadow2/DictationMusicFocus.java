package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.widget.CheckBox;

/** Temporary Android audio focus, never media TransportControls (including resume). */
final class DictationMusicFocus implements AutoCloseable {
 private static final String KEY="pauseMusicDuringDictation";
 private final AudioManager manager;
 private final AudioFocusRequest request;
 private boolean open=true;

 private DictationMusicFocus(AudioManager manager,AudioFocusRequest request){
  this.manager=manager;this.request=request;
 }
 private static SharedPreferences prefs(Context c){
  return c.getSharedPreferences(DictationOverlayService.PREFS,Context.MODE_PRIVATE);
 }
 private static boolean enabled(SharedPreferences prefs){return enabled(prefs,true);}
 private static boolean enabled(SharedPreferences prefs,boolean defaultEnabled){
  try{return prefs.getBoolean(KEY,defaultEnabled);}
  catch(ClassCastException corrupt){return false;}
 }
 static DictationMusicFocus tryAcquire(Context c){return tryAcquire(c,true);}
 // Keep legacy voice-command behavior unchanged until an explicit preference is saved.
 static DictationMusicFocus tryAcquire(Context c,boolean defaultEnabled){
  if(!enabled(prefs(c),defaultEnabled))return null;
  try{
   var manager=c.getSystemService(AudioManager.class);
   if(manager==null||!manager.isMusicActive())return null;
   var usage=new AudioAttributes.Builder()
     .setUsage(AudioAttributes.USAGE_ASSISTANT)
     .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
   var request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
     .setAudioAttributes(usage)
     .setAcceptsDelayedFocusGain(false)
     .setOnAudioFocusChangeListener(change->{})
     .build();
   return manager.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED
     ?new DictationMusicFocus(manager,request):null;
  }catch(RuntimeException ignored){return null;}
 }
 @Override public synchronized void close(){
  if(!open)return;
  open=false;
  try{manager.abandonAudioFocusRequest(request);}
  catch(RuntimeException ignored){}
 }
 static CheckBox checkbox(Activity a){
  var prefs=prefs(a);
  var row=new CheckBox(a);
  row.setText("Приостанавливать музыку во время записи");
  row.setTextColor(0xfff6edff);row.setTextSize(15);
  row.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
  row.setMinHeight(CommandAppDialog.dp(a,46));
  row.setChecked(enabled(prefs));
  row.setOnCheckedChangeListener((button,checked)->prefs.edit().putBoolean(KEY,checked).apply());
  return row;
 }
}

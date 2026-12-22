package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.os.SystemClock;
import android.view.View;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import java.util.List;
import java.util.function.BooleanSupplier;

final class DictationMic {
 enum Mode { AUTO, PHONE, HEADSET }
 private static final String KEY="dictationMicSource";
 private static final String[] LABELS={"Авто","Микрофон телефона","Гарнитура"};

 static Mode load(Context context){
  var prefs=context.getSharedPreferences(DictationOverlayService.PREFS,Context.MODE_PRIVATE);
  try{return Mode.valueOf(prefs.getString(KEY,Mode.AUTO.name()));}
  catch(RuntimeException invalid){return Mode.AUTO;}
 }
 static void show(Activity a){
  var prefs=a.getSharedPreferences(DictationOverlayService.PREFS,Context.MODE_PRIVATE);
  var group=new RadioGroup(a);
  group.setOrientation(RadioGroup.VERTICAL);
  Mode[] modes=Mode.values();
  for(int i=0;i<modes.length;i++){
   var radio=new RadioButton(a);
   radio.setId(View.generateViewId());
   radio.setText(LABELS[i]);radio.setTextSize(15);radio.setTextColor(0xfff6edff);
   radio.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
   radio.setMinHeight(CommandAppDialog.dp(a,46));
   group.addView(radio);
   if(modes[i]==load(a))group.check(radio.getId());
  }
  CommandAppDialog.showContent(a,"Микрофон диктовки",
      "Авто — источник выбирает Android. При ручном выборе диктовка не переключится на другой микрофон без предупреждения.",
      List.of(),group,true,new CommandAppDialog.Action("Сохранить",true,()->{
       int i=group.indexOfChild(group.findViewById(group.getCheckedRadioButtonId()));
       if(i>=0 && i<modes.length)prefs.edit().putString(KEY,modes[i].name()).apply();
      }),new CommandAppDialog.Action("Отмена",false,null));
 }
 static boolean matches(Mode mode,int type){
  return switch(mode){
   case AUTO -> true;
   case PHONE -> type==AudioDeviceInfo.TYPE_BUILTIN_MIC;
   case HEADSET -> type==AudioDeviceInfo.TYPE_WIRED_HEADSET || type==AudioDeviceInfo.TYPE_USB_HEADSET ||
     type==AudioDeviceInfo.TYPE_USB_DEVICE || type==AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
     type==AudioDeviceInfo.TYPE_BLE_HEADSET;
  };
 }
 static final class Unavailable extends IllegalStateException {
  private static final long serialVersionUID=1L;
  Unavailable(Mode mode){super(mode==Mode.HEADSET
      ?"Android не открыл микрофон гарнитуры. Проверь подключение или выбери «Авто»."
      :"Android не открыл микрофон телефона. Выбери «Авто» и повтори запись.");}
 }
 static AudioDeviceInfo prefer(Context context,AudioRecord record,Mode mode){
  if(mode==Mode.AUTO)return null;
  AudioManager audio=context.getSystemService(AudioManager.class);
  if(audio!=null){
   for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_INPUTS)){
    if(d.isSource() && matches(mode,d.getType()) && record.setPreferredDevice(d))return d;
   }
  }
  throw new Unavailable(mode);
 }
 static boolean awaitRoute(AudioRecord record,AudioDeviceInfo chosen,Mode mode,BooleanSupplier cancelled)
     throws InterruptedException {
  if(chosen==null)return !cancelled.getAsBoolean();
  long end=SystemClock.elapsedRealtime()+700L;
  do{
   if(cancelled.getAsBoolean())return false;
   if(confirmed(record,chosen))return true;
   // Some audio HALs report an input route only after the stream first reads.
   // Never send an unconfirmed-route sample to the recognizer or any buffer it owns.
   short[] probe=new short[1];
   try{
    if(record.read(probe,0,1,AudioRecord.READ_NON_BLOCKING)<0)throw new Unavailable(mode);
   }finally{probe[0]=0;}
   Thread.sleep(15);
  }while(SystemClock.elapsedRealtime()<end);
  throw new Unavailable(mode);
 }
 static boolean confirmed(AudioRecord record,AudioDeviceInfo chosen){
  if(chosen==null)return true;
  AudioDeviceInfo routed=record.getRoutedDevice();
  return routed!=null && routed.getId()==chosen.getId();
 }
}

package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.*;
import android.media.AudioManager;
import android.provider.AlarmClock;
import java.util.*;
import java.util.function.Consumer;

/** One deterministic implementation for the normal assistant and the local chat. */
final class DeviceCommandExecution {
 private final Activity activity;
 private final Consumer<String> reply;
 private final Consumer<String> onSequenceSuccess;
 DeviceCommandExecution(Activity a,Consumer<String> r){this(a,r,ignored->{});}
 DeviceCommandExecution(Activity a,Consumer<String> r,Consumer<String> spoken){activity=a;reply=r;onSequenceSuccess=spoken;}
 private <T> T getSystemService(Class<T> type){return activity.getSystemService(type);}
 private boolean safeStart(Intent i){try{activity.startActivity(i);return true;}catch(ActivityNotFoundException|SecurityException ex){return false;}}
 void run(List<Commands.Command> parsed){
  if(parsed.size()>1){runSequence(parsed);return;}
  final Commands.Command c=parsed.get(0);
  try{
   switch(c.kind()){
    case ON,OFF,UP,DOWN,MUTE,VOLUME -> runSequence(parsed);
    case ALARM -> showAlarmConfirmation(c);
    case APP -> {
     var pm=activity.getPackageManager();var query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);var matches=new LinkedHashMap<String,ResolveInfo>();
     for(ResolveInfo info:pm.queryIntentActivities(query,0)){String title=info.loadLabel(pm).toString();if(Commands.normalize(title).equals(c.name()))matches.put(info.activityInfo.packageName,info);}
     if(matches.size()!=1){reply.accept(matches.isEmpty()?"Не нашла приложение «"+c.name()+"». Скажи точное название.":"Есть несколько приложений с таким названием. Уточни.");return;}
     ResolveInfo match=matches.values().iterator().next();
     reply.accept(safeStart(query.setComponent(new ComponentName(match.activityInfo.packageName,match.activityInfo.name)))?"Открываю: "+match.loadLabel(pm):"Не удалось открыть приложение.");
    }
   }
  }catch(Exception ex){reply.accept("Android не разрешил выполнить команду или устройство занято.");}
 }
 private boolean torchAction(Commands.Command c){return c.kind()==Commands.Kind.ON||c.kind()==Commands.Kind.OFF;}
 private String findTorch(CameraManager cameras)throws CameraAccessException{
  if(cameras==null)return null;
  for(String id:cameras.getCameraIdList()){
   CameraCharacteristics info=cameras.getCameraCharacteristics(id);
   if(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))&&Objects.equals(info.get(CameraCharacteristics.LENS_FACING),CameraCharacteristics.LENS_FACING_BACK))return id;
  }
  return null;
 }
 private void runSequence(List<Commands.Command> items){
  var completed=new ArrayList<String>();
  try{
   CameraManager cameras=getSystemService(CameraManager.class);
   String torch=items.stream().anyMatch(this::torchAction)?findTorch(cameras):null;
   AudioManager audio=getSystemService(AudioManager.class);
   if(items.stream().anyMatch(this::torchAction)&&torch==null){reply.accept("На этом устройстве не нашла управляемый фонарик. Команды не выполнены.");return;}
   if(items.stream().anyMatch(x->!torchAction(x))&&(audio==null||audio.isVolumeFixed())){
    reply.accept("На этом устройстве нельзя изменить громкость медиа. Команды не выполнены.");return;
   }
   for(Commands.Command c:items){
    if(torchAction(c)){
     boolean on=c.kind()==Commands.Kind.ON;cameras.setTorchMode(torch,on);completed.add(on?"фонарик включён":"фонарик выключен");continue;
    }
    int stream=AudioManager.STREAM_MUSIC;
    switch(c.kind()){
     case VOLUME -> {
      int min=audio.getStreamMinVolume(stream),max=audio.getStreamMaxVolume(stream);
      int target=min+Math.round((max-min)*c.percent()/100f);
      if(c.percent()>0&&audio.isStreamMute(stream))audio.adjustStreamVolume(stream,AudioManager.ADJUST_UNMUTE,0);
      audio.setStreamVolume(stream,target,AudioManager.FLAG_SHOW_UI);
      completed.add("громкость медиа: "+c.percent()+"%");
     }
     case UP,DOWN,MUTE -> {
      int dir=c.kind()==Commands.Kind.UP?AudioManager.ADJUST_RAISE:c.kind()==Commands.Kind.DOWN?AudioManager.ADJUST_LOWER:AudioManager.ADJUST_MUTE;
      if(c.kind()==Commands.Kind.UP)audio.adjustStreamVolume(stream,AudioManager.ADJUST_UNMUTE,0);
      audio.adjustStreamVolume(stream,dir,AudioManager.FLAG_SHOW_UI);
      completed.add("громкость медиа изменена");
     }
     default -> throw new IllegalStateException();
    }
   }
   String message;
   if(completed.size()==1){String one=completed.get(0);message=Character.toUpperCase(one.charAt(0))+one.substring(1)+".";}
   else message="Готово: "+String.join("; ",completed)+".";
   reply.accept(message);onSequenceSuccess.accept(message);
   
  }catch(Exception e){
   reply.accept(completed.isEmpty()?"Android не разрешил выполнить команду или устройство занято.":"Выполнила: "+String.join("; ",completed)+". Остальное не получилось.");
  }
 }
 private void showAlarmConfirmation(Commands.Command c){
  String time=String.format(Locale.ROOT,"%02d:%02d",c.hour(),c.minute());
  boolean tomorrow=AlarmVoice.TOMORROW.equals(c.name());
  var now=java.time.LocalDateTime.now();
  var target=tomorrow?now.toLocalDate().plusDays(1):null;
  var dialog=FairyMenus.alert(activity).setTitle(tomorrow?"Будильник завтра в "+time+"?":"Будильник на "+time+"?")
     .setNegativeButton("Отмена",null);
  if(tomorrow)dialog.setMessage("Если обычный будильник на это время сработал бы сегодня, открою «Часы» без установки. Выбери дату вручную, если «Часы» это поддерживают.");
  dialog.setPositiveButton("Открыть в Часах",(d,b)->{
   if(target!=null&&!AlarmVoice.isNextOccurrence(java.time.LocalDateTime.now(),target,c.hour(),c.minute())){
    reply.accept(safeStart(new Intent(AlarmClock.ACTION_SHOW_ALARMS))?
        "Будильник не ставила. Если «Часы» поддерживают выбор даты, укажи "+target.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM"))+" в "+time+".":
        "Будильник не ставила: не удалось открыть приложение «Часы».");
    return;
   }
   var i=new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR,c.hour())
       .putExtra(AlarmClock.EXTRA_MINUTES,c.minute()).putExtra(AlarmClock.EXTRA_SKIP_UI,false);
   reply.accept(safeStart(i)?"Передала "+time+" приложению «Часы». Проверь время и день срабатывания.":
       "Не нашла приложение, которое принимает будильники.");
  }).show();
 }


}
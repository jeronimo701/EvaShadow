package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.KeyEvent;
import android.widget.ScrollView;
import android.widget.TextView;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Short, exact commands for the manually activated assistant. Never called by dictation. */
final class OfflinePhoneActions {
  enum Kind { HELP, TIMER, TIMER_INVALID, SHOW_TIMERS, STOP_TIMER, TIME, DATE, BATTERY, PLAY, PAUSE, NEXT, PREVIOUS, CAMERA,
    VIDEO_CAMERA, SELFIE, WIFI, BLUETOOTH, AIRPLANE, SAVER, SAVER_STATE, DISPLAY, DIAL, SMS, MEDIA_TOGGLE, VOLUME_LEVEL, INTERNET, MOBILE_DATA, SOUND, NOTIFICATIONS, DND, STORAGE, NFC, ACCESSIBILITY, LOCATION, APPS, HOTSPOT, SHOW_ALARMS, SHOW_WORLD_CLOCK }
  record Request(Kind kind,int seconds,String number,String body){}
  private static final int MAX_TIMER=24*60*60;
  private static final String OPEN="(?:(?:открой|покажи|запусти|открыть|показать) )";
  private static final String PANEL="(?:(?:открой|покажи|включи|выключи|включить|выключить|отключи|активируй|деактивируй) )?(?:настройки )?";
  private static final String TIMER_UNITS="(час(?:а|ов)?|минут(?:а|у|ы)?|секунд(?:а|у|ы)?)";
  private static final Pattern TIMER=Pattern.compile("^(?:(?:(?:поставь|установи|запусти|поставить|установить|запустить|включи) )?таймер (?:на )?|(?:засеки|засечь|отсчитай|отсчитать) (?:мне )?)(.+)$");
  private static final Pattern UNIT=Pattern.compile("(?:([0-9]{1,5}|[а-я]+(?: [а-я]+){0,2}?)\\s*)?"+TIMER_UNITS+"(?=$|[ ,])");
  private static final Pattern SEP=Pattern.compile("(?: *, *(?:и )?| +(?:и +)?)");
  private static final Pattern SMS=Pattern.compile("^(?:(?:тень евы|ева|пожалуйста)[, :]+){0,3}(?:напиши|подготовь|открой|создай) (?:смс|sms|смс[- ]сообщение|сообщение смс)(?: (?:на номер|по номеру))? +([^:\\r\\n]{1,120})(?:: *(.*))?$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
  private static final Pattern SPOKEN_BODY=Pattern.compile("^(.+?) (?:с текстом|текст сообщения) (.+)$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
  private static final Pattern DIAL=Pattern.compile("^(?:позвони|набери|набор|открой номер)(?: (?:на номер|по номеру|номер))? (.+)$");
  private static final Map<String,String> DIGITS=Map.of("ноль","0","один","1","два","2","три","3",
    "четыре","4","пять","5","шесть","6","семь","7","восемь","8","девять","9");
  private static Request action(Kind k){return new Request(k,0,null,null);}

  static Request parse(String raw){
    if(raw==null||raw.length()>180||raw.indexOf('\n')>=0||raw.indexOf('\r')>=0)return null;
    String t=Commands.stripCourtesy(raw);
    if(t.isEmpty())return null;
    if(t.matches("(?:что ты умеешь|что ты можешь|что умеешь|какие команды ты знаешь|какие (?:у тебя )?команды (?:есть|доступны)|(?:покажи|открой|назови) (?:(?:все|доступные|голосовые) )?команды|(?:покажи|открой|назови) список команд|список команд|помощь по командам|что можно сказать)"))return action(Kind.HELP);
    Matcher sms=SMS.matcher(raw.replace('\u00a0',' ').replace('\u202f',' ').strip());
    if(sms.matches()){
      String numberText=sms.group(1);
      String body=sms.group(2);
      if(body==null){
        Matcher spoken=SPOKEN_BODY.matcher(numberText);
        if(spoken.matches()){numberText=spoken.group(1);body=spoken.group(2);}
      }
      String phone=phone(numberText.strip().toLowerCase(Locale.ROOT).replaceFirst("[.!?]+$",""));
      if(phone!=null)return new Request(Kind.SMS,0,phone,body==null?"":body.strip());
      return null;
    }
    Matcher dial=DIAL.matcher(t);
    if(dial.matches()){
      String phone=phone(dial.group(1));
      return phone==null?null:new Request(Kind.DIAL,0,phone,null);
    }
    if(t.matches("(?:проиграй или поставь на паузу|пауза или воспроизведение|переключи воспроизведение)"))return action(Kind.MEDIA_TOGGLE);
    if(t.matches("(?:какая (?:сейчас )?громкость(?: музыки| медиа)?|сколько (?:сейчас )?(?:громкости|процентов громкости)|покажи уровень громкости)"))return action(Kind.VOLUME_LEVEL);
    if(t.matches(PANEL+"(?:интернет|подключение к интернету|соединение с интернетом)"))return action(Kind.INTERNET);
    if(t.matches(PANEL+"(?:мобильные данные|мобильный интернет|сотовые данные|передачу данных)"))return action(Kind.MOBILE_DATA);
    if(t.matches(OPEN+"(?:звук|настройки звука|настройки громкости|настройки вибрации)"))return action(Kind.SOUND);
    if(t.matches(OPEN+"(?:уведомления|настройки уведомлений)"))return action(Kind.NOTIFICATIONS);
    if(t.matches(PANEL+"(?:(?:режим )?не беспокоить)"))return action(Kind.DND);
    if(t.matches(OPEN+"(?:память телефона|хранилище|настройки хранилища)"))return action(Kind.STORAGE);
    if(t.matches(PANEL+"(?:nfc|эн эф си|нфс|бесконтактную оплату)"))return action(Kind.NFC);
    if(t.matches(OPEN+"(?:специальные возможности|настройки специальных возможностей)"))return action(Kind.ACCESSIBILITY);
    if(t.matches(PANEL+"(?:геолокацию|местоположение|gps|джи пи эс)"))return action(Kind.LOCATION);
    if(t.matches(OPEN+"(?:настройки приложений|список приложений|приложения в настройках)"))return action(Kind.APPS);
    if(t.matches(PANEL+"(?:точку доступа|режим модема|раздачу интернета)"))return action(Kind.HOTSPOT);
    if(t.matches(OPEN+"(?:будильники|список будильников)|(?:отключи|отмени) будильник"))return action(Kind.SHOW_ALARMS);
    if(t.matches(OPEN+"(?:часы|приложение часы)"))return action(Kind.SHOW_WORLD_CLOCK);
    Matcher timer=TIMER.matcher(t);
    if(timer.matches()){
      int seconds=duration(timer.group(1));
      return seconds>0?new Request(Kind.TIMER,seconds,null,null):action(Kind.TIMER_INVALID);
    }
    if(t.matches("(?:останови|отмени|сбрось|выключи) таймер"))return action(Kind.STOP_TIMER);
    if(t.matches(OPEN+"(?:таймер|таймеры)|(?:сколько осталось на таймере|сколько осталось у таймера)"))return action(Kind.SHOW_TIMERS);
    if(t.matches("(?:который час|сколько (?:сейчас )?времени|сколько времени сейчас|скажи (?:текущее )?время|(?:покажи|назови) (?:текущее )?время)"))return action(Kind.TIME);
    if(t.matches("(?:какое (?:сегодня )?число(?: сегодня)?|какая (?:сегодня )?дата(?: сегодня)?|какой (?:сегодня )?день(?: недели| сегодня)?|какой сегодня день недели|(?:скажи|назови|покажи) (?:сегодняшнюю |текущую )?дату|(?:скажи|назови) (?:сегодняшний )?день недели)"))return action(Kind.DATE);
    if(t.matches("(?:играй музыку|(?:включи|запусти|возобнови|продолжи) (?:музыку|воспроизведение|проигрывание)|(?:продолжи|возобнови) (?:песню|трек)|сними (?:музыку )?с паузы)"))return action(Kind.PLAY);
    if(t.matches("(?:пауза|(?:поставь|поставить) (?:музыку |воспроизведение |трек )?на паузу|(?:приостанови|останови) (?:музыку|воспроизведение)|пауза музыки)"))return action(Kind.PAUSE);
    if(t.matches("(?:(?:поставь|включи|переключи на) )?(?:следующ(?:ий трек|ую (?:песню|композицию)|ая (?:песня|композиция)))"))return action(Kind.NEXT);
    if(t.matches("(?:(?:поставь|включи|переключи на) )?(?:предыдущ(?:ий трек|ую (?:песню|композицию)|ая (?:песня|композиция)))"))return action(Kind.PREVIOUS);
    if(t.matches("(?:сколько (?:еще )?(?:заряда|процентов заряда|процентов батареи|процентов|заряда батареи)(?: осталось)?|сколько осталось (?:заряда|батареи)|(?:покажи|скажи|назови) (?:(?:текущий )?уровень )?(?:заряд|заряд батареи|заряда батареи|заряда|батарею))"))return action(Kind.BATTERY);
    if(t.matches("(?:включено ли энергосбережение|включен ли режим энергосбережения)"))return action(Kind.SAVER_STATE);
    if(t.matches(PANEL+"(?:wi[ -]?fi|вай[ -]?фай|беспроводн(?:ая сеть|ую сеть|ой сети))"))return action(Kind.WIFI);
    if(t.matches(PANEL+"(?:bluetooth|блюту[зс]|блютуз[а]?)"))return action(Kind.BLUETOOTH);
    if(t.matches(PANEL+"(?:авиарежим|режим полета|режим в самолете|режим самолета)"))return action(Kind.AIRPLANE);
    if(t.matches(PANEL+"(?:(?:режим )?энергосбережени[ея]|режим экономии (?:заряда|энергии))"))return action(Kind.SAVER);
    if(t.matches(OPEN+"(?:настройки экрана|настройки дисплея|экран и яркость)"))return action(Kind.DISPLAY);
    if(t.matches(OPEN+"(?:селфи|фронтальную камеру|переднюю камеру|камеру для селфи)"))return action(Kind.SELFIE);
    if(t.matches(OPEN+"(?:видеокамеру|камеру в режиме видео|камеру для видео|камеру в видео режиме)"))return action(Kind.VIDEO_CAMERA);
    if(t.matches(OPEN+"(?:камеру|фотокамеру|камеру для фото|камеру в режиме фото)"))return action(Kind.CAMERA);
    return null;
  }

  private static String phone(String text){
    String s=text.strip().replaceFirst("^плюс +","+");
    if(s.matches("\\+?[0-9][0-9 ()-]{1,24}")){
      String norm=s.replaceAll("[ ()-]","");
      return norm.matches("\\+?[0-9]{3,15}")?norm:null;
    }
    StringBuilder digits=new StringBuilder();
    if(s.startsWith("+")){digits.append('+');s=s.substring(1).strip();}
    for(String word:s.split(" +")){
      if(word.matches("[0-9]+")){digits.append(word);continue;}
      String value=DIGITS.get(word);
      if(value==null)return null;
      digits.append(value);
    }
    String norm=digits.toString();
    return norm.matches("\\+?[0-9]{3,15}")?norm:null;
  }

  static int duration(String text){
    if(text.matches("полчаса|пол часа"))return 1800;
    if(text.matches("полминуты|пол минуты"))return 30;
    if(text.equals("час с половиной"))return 5400;
    if(text.equals("минута с половиной"))return 90;
    if(text.matches("полтора часа"))return 5400;
    if(text.matches("полторы минуты"))return 90;
    Matcher part=UNIT.matcher(text),sep=SEP.matcher(text);
    int next=0,previous=3601,total=0;
    while(next<text.length()){
      if(!part.region(next,text.length()).lookingAt())return -1;
      String amount=part.group(1),unit=part.group(2);
      int scale=unit.startsWith("час")?3600:unit.startsWith("минут")?60:1;
      if(scale>=previous || (amount==null && (next!=0 || part.end()!=text.length())))return -1;
      Integer n=amount==null?Integer.valueOf(1):number(amount);
      if(n==null||n<1||n>MAX_TIMER/scale)return -1;
      total+=n*scale;previous=scale;next=part.end();
      if(total>MAX_TIMER)return -1;
      if(next==text.length())return total;
      if(!sep.region(next,text.length()).lookingAt())return -1;
      next=sep.end();
    }
    return -1;
  }

  private static Integer number(String amount){
    if(amount.matches("[0-9]{1,5}"))return Integer.valueOf(amount);
    Integer n=Commands.number(amount);
    if(n!=null)return n;
    String[] tens={"шестьдесят","семьдесят","восемьдесят","девяносто"};
    for(int i=0;i<tens.length;i++){
      int value=(i+6)*10;
      if(amount.equals(tens[i]))return value;
      if(amount.startsWith(tens[i]+" ")){
        Integer rest=Commands.number(amount.substring(tens[i].length()+1));
        if(rest!=null&&rest>0&&rest<10)return value+rest;
      }
    }
    return null;
  }

  static boolean handle(Activity a,String raw,Consumer<String> status,Consumer<String> speech){
    String reply=ShadowSmallTalk.answer(raw);
    if(reply!=null){speak(status,speech,reply);return true;}
    return handleDevice(a,raw,status,speech);
  }

  static boolean handleDevice(Activity a,String raw,Consumer<String> status,Consumer<String> speech){
    if(PhoneSwitches.handle(a,raw,status,speech))return true;
    Request r=parse(raw);
    if(r==null)return ShadowContacts.handle(a,raw,status);
    switch(r.kind()){
      case MEDIA_TOGGLE->media(a,status,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
      case VOLUME_LEVEL->volumeLevel(a,status,speech);
      case INTERNET->panel(a,status,"Интернет",Settings.Panel.ACTION_INTERNET_CONNECTIVITY,Settings.ACTION_WIRELESS_SETTINGS);
      case MOBILE_DATA->panel(a,status,"Мобильные данные",Settings.ACTION_DATA_USAGE_SETTINGS,Settings.Panel.ACTION_INTERNET_CONNECTIVITY);
      case SOUND->panel(a,status,"Звук",Settings.ACTION_SOUND_SETTINGS);
      case NOTIFICATIONS->panel(a,status,"Уведомления","android.settings.NOTIFICATION_SETTINGS");
      case DND->panel(a,status,"Не беспокоить","android.settings.ZEN_MODE_SETTINGS",Settings.ACTION_SOUND_SETTINGS);
      case STORAGE->panel(a,status,"Хранилище",Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
      case NFC->panel(a,status,"NFC",Settings.Panel.ACTION_NFC,Settings.ACTION_NFC_SETTINGS);
      case ACCESSIBILITY->panel(a,status,"Специальные возможности",Settings.ACTION_ACCESSIBILITY_SETTINGS);
      case LOCATION->panel(a,status,"Местоположение",Settings.ACTION_LOCATION_SOURCE_SETTINGS);
      case APPS->panel(a,status,"Приложения",Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
      case HOTSPOT->panel(a,status,"Точка доступа","android.settings.TETHER_SETTINGS",Settings.ACTION_WIRELESS_SETTINGS);
      case SHOW_ALARMS->report(a,status,new Intent(AlarmClock.ACTION_SHOW_ALARMS),
        "Открываю список будильников. Изменить или отключить нужный можно в «Часах».","Не нашла приложение для будильников.");
      case SHOW_WORLD_CLOCK->report(a,status,new Intent(AlarmClock.ACTION_SHOW_ALARMS),
        "Открываю часы.","Не нашла приложение «Часы».");
      case HELP->showHelp(a);
      case TIME->speak(status,speech,"Сейчас "+DateFormat.getTimeFormat(a).format(new Date())+".");
      case DATE->{
        DateTimeFormatter format=DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy",Locale.forLanguageTag("ru-RU"));
        speak(status,speech,"Сегодня "+LocalDate.now().format(format)+".");
      }
      case PLAY->media(a,status,KeyEvent.KEYCODE_MEDIA_PLAY);
      case PAUSE->media(a,status,KeyEvent.KEYCODE_MEDIA_PAUSE);
      case NEXT->media(a,status,KeyEvent.KEYCODE_MEDIA_NEXT);
      case PREVIOUS->media(a,status,KeyEvent.KEYCODE_MEDIA_PREVIOUS);
      case BATTERY->battery(a,status,speech);
      case TIMER_INVALID->status.accept("Укажи время от секунды до суток. Например: «Таймер на 5 минут»."); 
      case TIMER->FairyMenus.alert(a).setTitle("Таймер на "+timerLabel(r.seconds())+"?")
        .setNegativeButton("Отмена",null).setPositiveButton("Передать в Часы",(d,w)->
          report(a,status,new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH,r.seconds())
              .putExtra(AlarmClock.EXTRA_SKIP_UI,false),
            "Время передано в приложение «Часы».","На устройстве нет приложения, которое принимает таймеры.")).show();
      case SHOW_TIMERS, STOP_TIMER->report(a,status,new Intent(AlarmClock.ACTION_SHOW_TIMERS),
        r.kind()==Kind.STOP_TIMER?"Таймеры открыты. Останови нужный в приложении «Часы».":"Таймеры открыты.",
        "Не удалось открыть список таймеров. Проверь виджет или приложение «Часы».");
      case CAMERA->report(a,status,new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        "Открываю камеру.","Не удалось открыть камеру.");
      case VIDEO_CAMERA->report(a,status,new Intent(MediaStore.INTENT_ACTION_VIDEO_CAMERA),
        "Открываю видеокамеру. Запись не начата.","Камера не принимает команду режима видео. Открой камеру и выбери «Видео».");
      case SELFIE->report(a,status,new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        "Открываю камеру. Переключи её на фронтальную, если нужно.","Не удалось открыть камеру.");
      case WIFI->panel(a,status,"Wi-Fi",Settings.Panel.ACTION_WIFI,Settings.ACTION_WIFI_SETTINGS);
      case BLUETOOTH->panel(a,status,"Bluetooth",Settings.ACTION_BLUETOOTH_SETTINGS);
      case AIRPLANE->panel(a,status,"авиарежим",Settings.ACTION_AIRPLANE_MODE_SETTINGS,Settings.ACTION_WIRELESS_SETTINGS);
      case SAVER->panel(a,status,"энергосбережение",Settings.ACTION_BATTERY_SAVER_SETTINGS);
      case DISPLAY->panel(a,status,"экран",Settings.ACTION_DISPLAY_SETTINGS);
      case SAVER_STATE->{
        PowerManager pm=a.getSystemService(PowerManager.class);
        if(pm==null)status.accept("Не удалось проверить режим энергосбережения.");
        else speak(status,speech,pm.isPowerSaveMode()?"Энергосбережение включено.":"Энергосбережение выключено.");
      }
      case DIAL->FairyMenus.alert(a).setTitle("Открыть номер в звонилке?")
        .setMessage(r.number()+"\nЗвонок начнётся только по нажатию в звонилке.")
        .setNegativeButton("Отмена",null).setPositiveButton("Открыть",(d,w)->report(a,status,
          new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",r.number(),null)),
          "Номер открыт в звонилке.","Не удалось открыть звонилку.")).show();
      case SMS->FairyMenus.alert(a).setTitle("Открыть черновик SMS?")
        .setMessage(r.number()+(r.body().isBlank()?"":"\n\n"+r.body())+"\n\nСообщение не отправится автоматически.")
        .setNegativeButton("Отмена",null).setPositiveButton("Открыть",(d,w)->{
          Intent intent=new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",r.number(),null));
          if(!r.body().isBlank())intent.putExtra("sms_body",r.body());
          report(a,status,intent,"Черновик открыт. Проверь номер и текст перед отправкой.","Не удалось открыть приложение SMS.");
        }).show();
    }
    return true;
  }

  static void showHelp(Activity a){AssistantQuickGuide.show(a);}

  private static String timerLabel(int s){
    if(s%3600==0)return (s/3600)+" ч";
    if(s%60==0)return (s/60)+" мин";
    if(s<60)return s+" с";
    return s>=3600?String.format(Locale.ROOT,"%d:%02d:%02d",s/3600,s%3600/60,s%60):
      String.format(Locale.ROOT,"%d мин %d с",s/60,s%60);
  }

  private static void media(Activity a,Consumer<String> status,int keyCode){
    AudioManager manager=a.getSystemService(AudioManager.class);
    if(manager==null){status.accept("Android не предоставил управление плеером.");return;}
    try{
      long downTime=SystemClock.uptimeMillis();
      manager.dispatchMediaKeyEvent(new KeyEvent(downTime,downTime,KeyEvent.ACTION_DOWN,keyCode,0));
      manager.dispatchMediaKeyEvent(new KeyEvent(downTime,SystemClock.uptimeMillis(),KeyEvent.ACTION_UP,keyCode,0));
      status.accept("Команда передана Android; результат зависит от плеера.");
    }catch(RuntimeException unavailable){status.accept("Не удалось передать медиакоманду Android.");}
  }
  private static void volumeLevel(Activity a,Consumer<String> status,Consumer<String> speech){
    AudioManager am=a.getSystemService(AudioManager.class);
    if(am==null){status.accept("Android не сообщил громкость мультимедиа.");return;}
    try{
      int stream=AudioManager.STREAM_MUSIC,min=am.getStreamMinVolume(stream),max=am.getStreamMaxVolume(stream);
      if(max<=min){status.accept("Громкость мультимедиа фиксированная.");return;}
      int value=am.isStreamMute(stream)?0:Math.max(0,Math.min(100,Math.round(100f*(am.getStreamVolume(stream)-min)/(max-min))));
      speak(status,speech,"Громкость мультимедиа: "+value+"%.");
    }catch(RuntimeException e){status.accept("Не удалось прочитать громкость мультимедиа.");}
  }
  private static void battery(Activity a,Consumer<String> status,Consumer<String> speech){
    BatteryManager bm=a.getSystemService(BatteryManager.class);
    int percent=bm==null?-1:bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    boolean charging=bm!=null&&bm.isCharging();
    if(percent<0||percent>100){
      try{
        Intent sticky=a.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if(sticky!=null){
          int level=sticky.getIntExtra(BatteryManager.EXTRA_LEVEL,-1),scale=sticky.getIntExtra(BatteryManager.EXTRA_SCALE,-1);
          if(level>=0&&scale>0&&level<=scale)percent=Math.round(100f*level/scale);
          int state=sticky.getIntExtra(BatteryManager.EXTRA_STATUS,-1);
          charging=state==BatteryManager.BATTERY_STATUS_CHARGING;
        }
      }catch(SecurityException ignored){}
    }
    if(percent<0||percent>100){status.accept("Android не сообщил уровень заряда.");return;}
    speak(status,speech,"Заряд батареи: "+percent+"%."+(charging?" Телефон подключён к зарядке.":""));
  }

  private static void speak(Consumer<String> status,Consumer<String> speech,String text){
    status.accept(text);speech.accept(text);
  }
  private static void panel(Activity a,Consumer<String> status,String name,String... actions){
    for(String action:actions)if(launch(a,new Intent(action))){
      status.accept("Открываю настройки Android: "+name+". Измени переключатель там.");return;
    }
    if(launch(a,new Intent(Settings.ACTION_SETTINGS))){
      status.accept("Открываю общие настройки Android. Найди «"+name+"».");return;
    }
    status.accept("Не удалось открыть настройки Android.");
  }
  private static void report(Activity a,Consumer<String> status,Intent intent,String ok,String fail){
    status.accept(launch(a,intent)?ok:fail);
  }
  private static boolean launch(Activity a,Intent intent){
    try{a.startActivity(intent);return true;}
    catch(ActivityNotFoundException|SecurityException unavailable){return false;}
  }
}

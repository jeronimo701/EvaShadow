package ru.nanospora.evashadow2;

import java.util.Objects;

final class OfflinePhoneActionChecks {
  public static void main(String[] args){run();System.out.println("OfflinePhoneActions checks passed");}
  static void run(){
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.WIFI,true),PhoneSwitches.parse("Ева, включи Wi-Fi, пожалуйста."));
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.AIRPLANE,false),PhoneSwitches.parse("Выключи режим полёта."));
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.BLUETOOTH,true),PhoneSwitches.parse("Включи блютуз"));
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.LOCATION,true),PhoneSwitches.parse("Включи геолокацию"));
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.HOTSPOT,true),PhoneSwitches.parse("Включи точку доступа"));
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.DND,false),PhoneSwitches.parse("Отключи режим Не беспокоить"));
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.ROTATION,true),PhoneSwitches.parse("Включи автоповорот экрана"));
    equals(new PhoneSwitches.Request(PhoneSwitches.Target.AUTO_BRIGHTNESS,false),PhoneSwitches.parse("Выключи автояркость"));
    equals(null,PhoneSwitches.parse("Открой Wi-Fi"));
    equals(null,PhoneSwitches.parse("Не включай Wi-Fi"));
    equals(null,PhoneSwitches.parse("Включи Wi-Fi, если надо"));
    equals(true,PhoneSwitches.containsSwitchChain("Включи Wi-Fi и поставь громкость на 70 процентов"));
    equals(true,PhoneSwitches.containsSwitchChain("Включи фонарик и выключи авиарежим"));
    equals(false,PhoneSwitches.containsSwitchChain("Включи фонарик и поставь громкость на 70 процентов"));
    equals(2,Commands.parseSequence("Включи фонарик и поставь громкость на 70 процентов").size());
    for(String phrase:new String[]{"громкость на 70 процентов","Громкость на 70%.","Громкость, на 70 %. ",
        "Громкость на семьдесят процентов!","Поставь громкость музыки на семьдесят процентов",
        "уровень громкости до 70％","Громкость на 70% на телефоне"}){
      var commands=Commands.parseSequence(phrase);
      equals(1,commands.size());
      equals(Commands.Kind.VOLUME,commands.get(0).kind());
      equals(70,commands.get(0).percent());
    }
    equals(0,Commands.parseSequence("громкость на 101 процентов").size());
    equals(0,Commands.parseSequence("не ставь громкость на 70 процентов").size());
    equals(0,Commands.parseSequence("громкость на 70 процентов, если слушаю").size());
    equals(2,Commands.parseSequence("включи вспышку и громкость на 70 процентов").size());
    equals(Commands.Kind.UP,Commands.parse("погромче").kind());
    equals(Commands.Kind.DOWN,Commands.parse("снизь громкость медиа").kind());
    check("какая сейчас громкость?",OfflinePhoneActions.Kind.VOLUME_LEVEL,0);
    check("таймер 5 минут",OfflinePhoneActions.Kind.TIMER,300);
    check("переключи воспроизведение",OfflinePhoneActions.Kind.MEDIA_TOGGLE,0);
    check("открой интернет",OfflinePhoneActions.Kind.INTERNET,0);
    check("включи мобильные данные",OfflinePhoneActions.Kind.MOBILE_DATA,0);
    check("открой настройки звука",OfflinePhoneActions.Kind.SOUND,0);
    check("открой уведомления",OfflinePhoneActions.Kind.NOTIFICATIONS,0);
    check("включи не беспокоить",OfflinePhoneActions.Kind.DND,0);
    check("открой хранилище",OfflinePhoneActions.Kind.STORAGE,0);
    check("открой NFC",OfflinePhoneActions.Kind.NFC,0);
    check("открой специальные возможности",OfflinePhoneActions.Kind.ACCESSIBILITY,0);
    check("открой геолокацию",OfflinePhoneActions.Kind.LOCATION,0);
    check("открой настройки приложений",OfflinePhoneActions.Kind.APPS,0);
    check("открой точку доступа",OfflinePhoneActions.Kind.HOTSPOT,0);
    check("покажи будильники",OfflinePhoneActions.Kind.SHOW_ALARMS,0);
    check("открой часы",OfflinePhoneActions.Kind.SHOW_WORLD_CLOCK,0);
    equals(null,OfflinePhoneActions.parse("открой интернет если загрузилось"));

    check("Что ты умеешь?",OfflinePhoneActions.Kind.HELP,0);
    check("Ева, покажи команды, пожалуйста.",OfflinePhoneActions.Kind.HELP,0);
    check("список команд",OfflinePhoneActions.Kind.HELP,0);
    check("Открой список команд.",OfflinePhoneActions.Kind.HELP,0);
    equals(null,OfflinePhoneActions.parse("не показывай список команд"));
    equals(null,OfflinePhoneActions.parse("покажи команды в терминале"));
    check("Ева, поставь таймер на полторы минуты.",OfflinePhoneActions.Kind.TIMER,90);
    check("таймер на 1 час, 20 минут и 3 секунды",OfflinePhoneActions.Kind.TIMER,4803);
    check("запусти таймер на пять минут",OfflinePhoneActions.Kind.TIMER,300);
    check("таймер на 24 часа",OfflinePhoneActions.Kind.TIMER,86400);
    check("таймер на 25 часов",OfflinePhoneActions.Kind.TIMER_INVALID,0);
    check("таймер на 100000 секунд",OfflinePhoneActions.Kind.TIMER_INVALID,0);
    check("таймер на минуту минуту",OfflinePhoneActions.Kind.TIMER_INVALID,0);
    check("таймер на 5 минут и включи фонарик",OfflinePhoneActions.Kind.TIMER_INVALID,0);
    check("останови таймер",OfflinePhoneActions.Kind.STOP_TIMER,0);
    check("покажи таймеры",OfflinePhoneActions.Kind.SHOW_TIMERS,0);
    check("Сколько сейчас времени?",OfflinePhoneActions.Kind.TIME,0);
    check("Какая сегодня дата?",OfflinePhoneActions.Kind.DATE,0);
    check("Какой сегодня день недели?",OfflinePhoneActions.Kind.DATE,0);
    check("Продолжи музыку",OfflinePhoneActions.Kind.PLAY,0);
    check("Поставь музыку на паузу",OfflinePhoneActions.Kind.PAUSE,0);
    check("Следующий трек",OfflinePhoneActions.Kind.NEXT,0);
    check("Следующая песня",OfflinePhoneActions.Kind.NEXT,0);
    check("Переключи на предыдущую песню.",OfflinePhoneActions.Kind.PREVIOUS,0);
    equals(null,OfflinePhoneActions.parse("не ставь музыку на паузу"));
    equals(null,OfflinePhoneActions.parse("включи музыку, если уже дома"));
    equals(null,OfflinePhoneActions.parse("следующий трек и включи фонарик"));
    check("Сколько заряда батареи?",OfflinePhoneActions.Kind.BATTERY,0);
    check("Отключи Wi-Fi",OfflinePhoneActions.Kind.WIFI,0);
    check("Открой настройки Bluetooth",OfflinePhoneActions.Kind.BLUETOOTH,0);
    check("Включи режим полёта",OfflinePhoneActions.Kind.AIRPLANE,0);
    check("Выключи режим энергосбережения",OfflinePhoneActions.Kind.SAVER,0);
    check("Включён ли режим энергосбережения?",OfflinePhoneActions.Kind.SAVER_STATE,0);
    check("Открой настройки экрана",OfflinePhoneActions.Kind.DISPLAY,0);
    check("Покажи фронтальную камеру",OfflinePhoneActions.Kind.SELFIE,0);
    check("Запусти видеокамеру",OfflinePhoneActions.Kind.VIDEO_CAMERA,0);
    equals("+79991234567",OfflinePhoneActions.parse("Набери +7 (999) 123-45-67.").number());
    equals("+7123",OfflinePhoneActions.parse("Набери плюс семь один два три.").number());
    equals(new OfflinePhoneActions.Request(OfflinePhoneActions.Kind.SMS,0,"+79991234567","Привет, Дима!"),
      OfflinePhoneActions.parse("Ева, напиши SMS на номер +79991234567: Привет, Дима!"));
    equals(new OfflinePhoneActions.Request(OfflinePhoneActions.Kind.SMS,0,"12345","Жду."),
      OfflinePhoneActions.parse("подготовь смс 12345 с текстом Жду."));
    equals(null,OfflinePhoneActions.parse("не открывай камеру"));
    equals(null,OfflinePhoneActions.parse("позвони маме"));
    equals(null,OfflinePhoneActions.parse("напиши смс маме: Привет"));
    equals(null,OfflinePhoneActions.parse("набери *100#"));
    equals(null,OfflinePhoneActions.parse("отправь смс 12345: авто"));
    equals(null,OfflinePhoneActions.parse("скажи коллегам что открой камеру"));
    equals(null,OfflinePhoneActions.parse("выключи вай фай если отвлекает"));
  }
  private static void check(String text,OfflinePhoneActions.Kind k,int s){
    equals(new OfflinePhoneActions.Request(k,s,null,null),OfflinePhoneActions.parse(text));
  }
  private static void equals(Object expected,Object actual){
    if(!Objects.equals(expected,actual))throw new AssertionError(expected+" != "+actual);
  }
}

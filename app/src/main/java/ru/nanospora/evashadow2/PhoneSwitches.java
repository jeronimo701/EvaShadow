package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.NotificationManager;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.location.LocationManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.nfc.NfcManager;
import android.os.PowerManager;
import android.provider.Settings;
import android.telephony.TelephonyManager;
import android.widget.Toast;

import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Separates requests to actually change a switch from requests to open its settings. */
final class PhoneSwitches {
    enum Target {
        WIFI("Wi-Fi",Settings.Panel.ACTION_WIFI,Settings.ACTION_WIFI_SETTINGS),
        BLUETOOTH("Bluetooth",Settings.ACTION_BLUETOOTH_SETTINGS),
        AIRPLANE("Авиарежим",Settings.ACTION_AIRPLANE_MODE_SETTINGS,Settings.ACTION_WIRELESS_SETTINGS),
        MOBILE_DATA("Мобильные данные",Settings.ACTION_DATA_USAGE_SETTINGS,Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
        SAVER("Режим энергосбережения",Settings.ACTION_BATTERY_SAVER_SETTINGS),
        NFC("NFC",Settings.Panel.ACTION_NFC,Settings.ACTION_NFC_SETTINGS),
        LOCATION("Геолокация",Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        HOTSPOT("Точка доступа","android.settings.TETHER_SETTINGS",Settings.ACTION_WIRELESS_SETTINGS),
        DND("Режим «Не беспокоить»","android.settings.ZEN_MODE_SETTINGS",Settings.ACTION_SOUND_SETTINGS),
        ROTATION("Автоповорот",Settings.ACTION_DISPLAY_SETTINGS),
        AUTO_BRIGHTNESS("Автояркость",Settings.ACTION_DISPLAY_SETTINGS);
        final String label;
        final String[] settings;
        Target(String label,String... settings){this.label=label;this.settings=settings;}
    }

    record Request(Target target,boolean enabled) {}
    private static final Pattern TOGGLE=Pattern.compile(
        "^(включи|активируй|запусти|выключи|отключи|деактивируй) (?:системный )?(.+)$");

    static Request parse(String raw) {
        if(raw==null||raw.length()>180||raw.indexOf('\n')>=0||raw.indexOf('\r')>=0)return null;
        var command=TOGGLE.matcher(Commands.stripCourtesy(raw));
        if(!command.matches())return null;
        Target target=matchTarget(command.group(2));
        if(target==null)return null;
        boolean on=switch(command.group(1)){
            case "включи","активируй","запусти"->true;
            default->false;
        };
        return new Request(target,on);
    }

    static boolean containsSwitchChain(String raw){
        String[] clauses=Commands.stripCourtesy(raw).split(" *(?:[,;]| +и +| +затем +| +потом +) *");
        if(clauses.length<2)return false;
        for(String clause:clauses)if(parse(clause)!=null)return true;
        return false;
    }

    private static Target matchTarget(String name){
        if(name.matches("wi[ -]?fi|вай[ -]?фай|вайфай|беспроводн(?:ую сеть|ая сеть|ые сети)"))return Target.WIFI;
        if(name.matches("bluetooth|блюту[зс]|блюту[зс]а|блютус"))return Target.BLUETOOTH;
        if(name.matches("авиа[ -]?режим|режим полета|режим в самолете|режим самолета"))return Target.AIRPLANE;
        if(name.matches("мобильн(?:ые данные|ый интернет)|сотовые данные|передачу данных"))return Target.MOBILE_DATA;
        if(name.matches("(?:режим )?энергосбережени[ея]|режим экономии (?:заряда|энергии)"))return Target.SAVER;
        if(name.matches("nfc|эн эф си|нфс|бесконтактную оплату"))return Target.NFC;
        if(name.matches("геолокаци[яю]|местоположение|gps|джи пи эс"))return Target.LOCATION;
        if(name.matches("точку доступа|режим модема|раздачу интернета"))return Target.HOTSPOT;
        if(name.matches("(?:режим )?не беспокоить"))return Target.DND;
        if(name.matches("автоповорот(?: экрана)?|автоматический поворот(?: экрана)?"))return Target.ROTATION;
        if(name.matches("автояркость|автоматическую яркость(?: экрана)?"))return Target.AUTO_BRIGHTNESS;
        return null;
    }

    static boolean handle(Activity a,String raw,Consumer<String> status,Consumer<String> speech){
        Request request=parse(raw);
        if(request==null){
            if(!containsSwitchChain(raw))return false;
            announce(status,speech,"Скажи команду для системного переключателя отдельно. Ничего не изменила.");
            return true;
        }
        var target=request.target();
        boolean desired=request.enabled();
        Boolean before=state(a,target);
        if(before!=null&&before==desired){
            announce(status,speech,target.label+": уже "+stateLabel(desired)+".");
            return true;
        }
        if(target==Target.ROTATION||target==Target.AUTO_BRIGHTNESS){
            if(!Settings.System.canWrite(a)){
                explainPermission(a,target,"Android требует отдельное разрешение менять системные настройки. После выдачи повтори команду.",
                    ()->open(a,Settings.ACTION_MANAGE_WRITE_SETTINGS,Uri.parse("package:"+a.getPackageName())),status);
                return true;
            }
            try{
                String key=target==Target.ROTATION?Settings.System.ACCELEROMETER_ROTATION:Settings.System.SCREEN_BRIGHTNESS_MODE;
                Settings.System.putInt(a.getContentResolver(),key,desired?1:0);
            }catch(RuntimeException unavailable){/* fall through and verify */}
            if(Boolean.valueOf(desired).equals(state(a,target))){
                announce(status,speech,target.label+": "+stateLabel(desired)+".");
                return true;
            }
        }
        if(target==Target.DND){
            var manager=a.getSystemService(NotificationManager.class);
            if(manager!=null&&!manager.isNotificationPolicyAccessGranted()){
                explainPermission(a,target,"Чтобы переключать режим голосом, Android требует доступ к настройкам «Не беспокоить». После выдачи повтори команду.",
                    ()->open(a,Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,null),status);
                return true;
            }
            try{
                if(manager!=null)manager.setInterruptionFilter(desired?NotificationManager.INTERRUPTION_FILTER_PRIORITY:NotificationManager.INTERRUPTION_FILTER_ALL);
            }catch(RuntimeException unavailable){/* fall through and verify */}
            if(Boolean.valueOf(desired).equals(state(a,target))){
                announce(status,speech,target.label+": "+stateLabel(desired)+".");
                return true;
            }
        }
        String verb=desired?"включи":"выключи";
        String manual=target.label+": "+verb+" вручную в настройках Android.";
        if(open(a,target.settings)){
            status.accept(manual);
            Toast.makeText(a,manual,Toast.LENGTH_LONG).show();
        }else announce(status,speech,manual+" Не получилось открыть нужный экран.");
        return true;
    }

    private static String stateLabel(boolean on){return on?"вкл.":"выкл.";}

    private static Boolean state(Activity a,Target target){
        try{
            return switch(target){
                case WIFI -> {
                    var service=a.getApplicationContext().getSystemService(WifiManager.class);
                    if(service==null)yield null;
                    int current=service.getWifiState();
                    yield current==WifiManager.WIFI_STATE_ENABLED?Boolean.TRUE:
                        current==WifiManager.WIFI_STATE_DISABLED?Boolean.FALSE:null;
                }
                case BLUETOOTH -> {
                    var service=a.getSystemService(BluetoothManager.class);
                    var adapter=service==null?null:service.getAdapter();
                    if(adapter==null)yield null;
                    int current=adapter.getState();
                    yield current==android.bluetooth.BluetoothAdapter.STATE_ON?Boolean.TRUE:
                        current==android.bluetooth.BluetoothAdapter.STATE_OFF?Boolean.FALSE:null;
                }
                case AIRPLANE -> readGlobal(a,Settings.Global.AIRPLANE_MODE_ON);
                case MOBILE_DATA -> {
                    if(!a.getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_TELEPHONY))yield null;
                    var service=a.getSystemService(TelephonyManager.class);
                    yield service==null?null:service.isDataEnabled();
                }
                case SAVER -> {
                    var service=a.getSystemService(PowerManager.class);
                    yield service==null?null:service.isPowerSaveMode();
                }
                case NFC -> {
                    var service=a.getSystemService(NfcManager.class);
                    var adapter=service==null?null:service.getDefaultAdapter();
                    yield adapter==null?null:adapter.isEnabled();
                }
                case LOCATION -> {
                    var service=a.getSystemService(LocationManager.class);
                    yield service==null?null:service.isLocationEnabled();
                }
                case DND -> {
                    var manager=a.getSystemService(NotificationManager.class);
                    int value=manager==null?NotificationManager.INTERRUPTION_FILTER_UNKNOWN:manager.getCurrentInterruptionFilter();
                    yield value==NotificationManager.INTERRUPTION_FILTER_UNKNOWN?null:value!=NotificationManager.INTERRUPTION_FILTER_ALL;
                }
                case ROTATION -> readSystem(a,Settings.System.ACCELEROMETER_ROTATION);
                case AUTO_BRIGHTNESS -> readSystem(a,Settings.System.SCREEN_BRIGHTNESS_MODE);
                case HOTSPOT -> null; // Public APIs do not expose the real tethering switch.
            };
        }catch(RuntimeException notVisible){return null;}
    }

    private static Boolean readGlobal(Activity a,String key){
        int value=Settings.Global.getInt(a.getContentResolver(),key,-1);
        return value==0?Boolean.FALSE:value==1?Boolean.TRUE:null;
    }

    private static Boolean readSystem(Activity a,String key){
        int value=Settings.System.getInt(a.getContentResolver(),key,-1);
        return value==0?Boolean.FALSE:value==1?Boolean.TRUE:null;
    }

    private static void announce(Consumer<String> status,Consumer<String> speech,String message){
        status.accept(message);
        speech.accept(message);
    }

    private static void explainPermission(Activity a,Target target,String detail,java.util.function.BooleanSupplier open,
                                          Consumer<String> status){
        status.accept(target.label+": нужен системный доступ.");
        CommandAppDialog.show(a,target.label,detail,List.of(),
            new CommandAppDialog.Action("Открыть настройки доступа",true,()->{
                if(!open.getAsBoolean())status.accept("Не удалось открыть настройки доступа Android.");
            }),new CommandAppDialog.Action("Отмена",false,null));
    }

    private static boolean open(Activity a,String... actions){
        for(String action:actions)if(open(a,action,null))return true;
        return false;
    }

    private static boolean open(Activity a,String action,Uri data){
        try{
            a.startActivity(data==null?new Intent(action):new Intent(action,data));
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
}

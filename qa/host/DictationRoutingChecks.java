package ru.nanospora.evashadow2;
import android.content.SharedPreferences;
import android.media.AudioDeviceInfo;
import java.lang.reflect.Proxy;
class DictationRoutingChecks {
 static void test(boolean ok){if(!ok)throw new AssertionError();}
 static SharedPreferences prefs(Object value){
   return (SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(), new Class[]{SharedPreferences.class}, (o,m,a)->{
     if(value instanceof Exception exception)throw exception;
     return value==null?a[1]:value;
   });
 }
 public static void main(String[] args)throws Exception{
  test(DictationMic.matches(DictationMic.Mode.AUTO,99));
  test(DictationMic.matches(DictationMic.Mode.PHONE,AudioDeviceInfo.TYPE_BUILTIN_MIC));
  test(!DictationMic.matches(DictationMic.Mode.PHONE,AudioDeviceInfo.TYPE_BLUETOOTH_SCO));
  test(DictationMic.matches(DictationMic.Mode.HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADSET));
  test(DictationMic.matches(DictationMic.Mode.HEADSET,AudioDeviceInfo.TYPE_USB_HEADSET));
  test(DictationMic.matches(DictationMic.Mode.HEADSET,AudioDeviceInfo.TYPE_BLE_HEADSET));
  test(!DictationMic.matches(DictationMic.Mode.HEADSET,AudioDeviceInfo.TYPE_BUILTIN_MIC));
  test(!DictationMic.matches(DictationMic.Mode.HEADSET,AudioDeviceInfo.TYPE_BLUETOOTH_A2DP));
  var m=DictationMusicFocus.class.getDeclaredMethod("enabled",SharedPreferences.class);m.setAccessible(true);
  test((Boolean)m.invoke(null,prefs(null)));
  test(!(Boolean)m.invoke(null,prefs(false)));
  test((Boolean)m.invoke(null,prefs(true)));
  test(!(Boolean)m.invoke(null,prefs(new ClassCastException())));
  System.out.println("PASS 12 mic route and preference checks");
 }
}

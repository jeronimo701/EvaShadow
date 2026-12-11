package ru.nanospora.evashadow2;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.os.UserManager;

/** Private credential-protected local storage, for one completed record only. */
final class LastDictationStorage {
 private static final String FILE="last_dictation_local", TEXT="text", ELAPSED="elapsed", WALL="wall";
 private LastDictationStorage(){}
 private static SharedPreferences prefs(Context context){
  Context app=context.getApplicationContext();
  if(app.isDeviceProtectedStorage())throw new IllegalStateException("Credential storage required");
  return app.getSharedPreferences(FILE,Context.MODE_PRIVATE);
 }
 static boolean unlocked(Context context){
  var guard=context.getSystemService(KeyguardManager.class);
  var user=context.getSystemService(UserManager.class);
  return user!=null&&user.isUserUnlocked()&&guard!=null&&!guard.isKeyguardLocked()&&!guard.isDeviceLocked();
 }
 static synchronized void complete(Context c,LastDictation.Accumulator take){
  if(!unlocked(c))return;
  long now=SystemClock.elapsedRealtime(), wall=System.currentTimeMillis();
  if(!LastDictation.LOCAL.complete(take,now,wall,true))return;
  var entry=LastDictation.LOCAL.peek(now,wall);
  if(entry==null)return;
  try{prefs(c).edit().putString(TEXT,entry.text()).putLong(ELAPSED,now).putLong(WALL,wall).apply();}
  catch(RuntimeException refused){/* Keep the ephemeral process-local fallback. */}
 }
 static synchronized LastDictation.Entry peek(Context c){
  if(!unlocked(c)){clear(c);return null;}
  long now=SystemClock.elapsedRealtime(), wall=System.currentTimeMillis();
  var inMemory=LastDictation.LOCAL.peek(now,wall);
  if(inMemory!=null)return inMemory;
  try{
   var p=prefs(c);
   if(!p.contains(TEXT))return null;
   var stored=new LastDictation.Entry(p.getString(TEXT,""),p.getLong(ELAPSED,-1),p.getLong(WALL,-1));
   if(LastDictation.LOCAL.restore(stored,now,wall))return stored;
   p.edit().clear().apply();
  }catch(RuntimeException refused){clear(c);}
  return null;
 }
 static long remaining(LastDictation.Entry entry){
  return Math.max(0,Math.min(LastDictation.TTL_MS-(SystemClock.elapsedRealtime()-entry.time()),
      LastDictation.TTL_MS-(System.currentTimeMillis()-entry.wall())));
 }
 static synchronized void clear(Context c){
  LastDictation.LOCAL.clear();
  try{var p=prefs(c);if(p.contains(TEXT))p.edit().clear().apply();}
  catch(RuntimeException ignored){/* Credential storage may be unavailable before unlock. */}
 }
}

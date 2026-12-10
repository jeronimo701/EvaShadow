package ru.nanospora.evashadow2;
import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;
import java.nio.*;
import java.util.Objects;
public final class ShadowChecks extends Instrumentation {
 private Bundle opts;
 @Override public void onCreate(Bundle b){super.onCreate(b);opts=b;start();}
 private static void equal(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 @Override public void onStart(){
  Bundle out=new Bundle();
  if("dotsBalance".equals(opts.getString("keyboardBridge"))){
   try{OneShotStylesUiChecks.recordingDotsBalance(this,opts);out.putString("result","PASS actual Fairy recording and cancel; balanced dots on light/dark, left/right");finish(-1,out);}
   catch(Throwable e){out.putString("result","FAIL: "+e);out.putString("trace",android.util.Log.getStackTraceString(e));finish(0,out);}return;
  }

  if("factoryAppearanceAndSpacing".equals(opts.getString("keyboardBridge"))){
   try{
    var c=getTargetContext();
    if(!c.getPackageName().endsWith(".factory52b")||!android.os.Build.FINGERPRINT.contains("sdk_gphone")
       ||android.provider.Settings.Global.getInt(c.getContentResolver(),"airplane_mode_on",0)!=1)
     throw new AssertionError("Dedicated clean QA app only");
    FairyAppearanceProfileChecks.run(c);
    var expected=new DictationAppearance.Settings(0xffc5a3ff,100,56,49,1,-107,false,10);
    if(!expected.equals(DictationAppearance.load(c))||DictationAppearance.recordingGrowth(c)!=5
        ||DictationAppearance.skin(c)!=DictationFairyGlyph.CLASSIC
        ||!new KeyboardButtonAppearance.Settings(80,60,80,95).equals(KeyboardButtonAppearance.load(c)))
     throw new AssertionError("Active defaults differ from the clean-install profile");
    OneShotStylesUiChecks.factoryChipSpacing(this);
    out.putString("result","PASS factory preset and equal visual spacing on both sides");finish(-1,out);
   }catch(Throwable e){out.putString("result","FAIL: "+e);out.putString("trace",android.util.Log.getStackTraceString(e));finish(0,out);}
   return;
  }
  if("markedNoteWithoutEditorReceipt".equals(opts.getString("keyboardBridge"))){
   try{OneShotStylesUiChecks.markedNoteWithoutEditorReceipt(this);out.putString("result","PASS marked note independent of editor receipt");finish(-1,out);}
   catch(Throwable error){out.putString("result","FAIL: "+error);out.putString("trace",android.util.Log.getStackTraceString(error));finish(0,out);}
   return;
  }
  if("coldNotebook".equals(opts.getString("keyboardBridge"))){
   try{
    var c=getTargetContext();
    if(!android.os.Build.FINGERPRINT.contains("sdk_gphone")||
        android.provider.Settings.Global.getInt(c.getContentResolver(),"airplane_mode_on",0)!=1)
     throw new AssertionError("Dedicated offline emulator only");
    String id=System.currentTimeMillis()+"-"+java.util.UUID.randomUUID().toString().replace("-","");
    String draft="Cold notebook synthetic fixture "+id;
    var first=QuickNoteBridge.save(c,draft,id);
    var repeat=QuickNoteBridge.save(c,draft,id);
    out.putString("result",first+"/"+repeat);
    out.putString("synthetic_id",id);
    finish(first==QuickNoteBridge.Result.SAVED&&repeat==first?-1:0,out);
   }catch(Throwable error){out.putString("result",String.valueOf(error));finish(0,out);}
   return;
  }
  if(java.util.Set.of("quickNote","quickNoteLive","quickNoteHold").contains(opts.getString("keyboardBridge",""))){
   var prefs=getTargetContext().getSharedPreferences("shadow_dictation",0);
   String[] keys={"bubbleOpacity","keyButtonOpacity","keyButtonShade","keyButtonMatte","keyButtonSize"};
   boolean[] existed=new boolean[keys.length];int[] old=new int[keys.length];
   boolean live="quickNoteLive".equals(opts.getString("keyboardBridge"));
   if(live){
    for(int i=0;i<keys.length;i++){existed[i]=prefs.contains(keys[i]);old[i]=prefs.getInt(keys[i],0);}
    prefs.edit().putInt("bubbleOpacity",42).putInt("keyButtonOpacity",83).putInt("keyButtonShade",58)
      .putInt("keyButtonMatte",74).putInt("keyButtonSize",117).commit();
   }
   int code=-1;
   try{OneShotStylesUiChecks.runQuickNote(this,opts.getString("keyboardBridge"));out.putString("result","PASS quick note");}
   catch(Throwable e){code=0;out.putString("result","FAIL: "+e);out.putString("trace",android.util.Log.getStackTraceString(e));}
   finally{if(live){var edit=prefs.edit();for(int i=0;i<keys.length;i++)if(existed[i])edit.putInt(keys[i],old[i]);else edit.remove(keys[i]);edit.commit();}}
   finish(code,out);return;
  }
  if("realTranslation".equals(opts.getString("keyboardBridge"))){
   try{
    var c=getTargetContext();
    if(!DictationPolish.editorModelInstalled(c))throw new AssertionError("No checked QA model installed");
    String[] sample={"Закрой, пожалуйста, окно до 18:00.","Please send the document on Friday."};
    var dirs=DictationTranslation.Direction.values();
    var summary=new StringBuilder();
    for(int i=0;i<dirs.length;i++){
     final int idx=i;var latch=new java.util.concurrent.CountDownLatch(1);
     var result=new java.util.concurrent.atomic.AtomicReference<DictationTranslation.Result>();
     long start=android.os.SystemClock.elapsedRealtime();
     var job=DictationTranslation.start(c,dirs[i],sample[i],r->{result.set(r);latch.countDown();});
     if(!latch.await(70,java.util.concurrent.TimeUnit.SECONDS)){job.cancel();throw new AssertionError("QA callback timed out");}
     var r=result.get();summary.append(dirs[i]).append(": ").append(r.status())
        .append(" ").append(android.os.SystemClock.elapsedRealtime()-start).append(" ms: ")
        .append(r.text()).append("\n");
    }
    out.putString("result",summary.toString());finish(-1,out);
   }catch(Throwable failure){out.putString("result","FAIL: "+failure);finish(0,out);}
   return;
  }
  if("keyboardCategories".equals(opts.getString("keyboardBridge"))){
   try{OneShotStylesUiChecks.keyboardCategories(this);out.putString("result","PASS collapsed controls and translation direction");finish(-1,out);}
   catch(Throwable failure){out.putString("result","FAIL: "+failure);out.putString("trace",android.util.Log.getStackTraceString(failure));finish(0,out);}
   return;
  }
  if("stylesOff".equals(opts.getString("keyboardBridge"))){
   try{OneShotStylesUiChecks.keyboardStylesOff(this);out.putString("result","PASS styles switch, raw insertion and standalone Remember");finish(-1,out);}
   catch(Throwable failure){out.putString("result","FAIL: "+failure);out.putString("trace",android.util.Log.getStackTraceString(failure));finish(0,out);}
   return;
  }
  if("rewriteMatrix".equals(opts.getString("keyboardBridge"))){
   try{OneShotStylesUiChecks.runRewriteMatrix(this);out.putString("result","PASS all styles keyboard finalization and commit");finish(-1,out);}
   catch(Throwable failure){out.putString("result","FAIL: "+failure);out.putString("trace",android.util.Log.getStackTraceString(failure));finish(0,out);}
   return;
  }
  if("longRevision".equals(opts.getString("keyboardBridge"))){
   try{ShadowKeyboardIntegration.runLongRevision(this);out.putString("result","PASS long post-insertion pencil: 3 local styles, undo, Qwen untouched");finish(-1,out);}
   catch(Throwable failure){out.putString("result","FAIL: "+failure);out.putString("trace",android.util.Log.getStackTraceString(failure));finish(0,out);}
   return;
  }
  if("stone".equals(opts.getString("keyboardBridge"))||"wheel".equals(opts.getString("keyboardBridge"))){
   try{if("wheel".equals(opts.getString("keyboardBridge")))OneShotStylesUiChecks.runWheel(this);else OneShotStylesUiChecks.runStone(this);out.putString("result","PASS focused one-shot editor integration");finish(-1,out);}
   catch(Throwable failure){out.putString("result","FAIL: "+failure);out.putString("trace",android.util.Log.getStackTraceString(failure));finish(0,out);}
   return;
  }
  try{
   if("yes".equals(opts.getString("overlayLifecycleSetup"))){
    getTargetContext().getSharedPreferences("shadow_dictation",android.content.Context.MODE_PRIVATE)
        .edit().putBoolean("enabled",true).commit();
    out.putString("result","OVERLAY_QA_SETUP_ONLY");finish(android.app.Activity.RESULT_OK,out);return;
   }
   if("yes".equals(opts.getString("fairyAppearanceProfile"))){
    FairyAppearanceProfileChecks.run(getTargetContext());
    out.putString("result","FAIRY_APPEARANCE_PROFILE_OK");finish(android.app.Activity.RESULT_OK,out);return;
   }
   if("yes".equals(opts.getString("appearanceUi"))){
    ShadowAvatarChecks.run(this);
    out.putString("result","APPEARANCE_UI_OK");finish(android.app.Activity.RESULT_OK,out);return;
   }
   if("yes".equals(opts.getString("chatPersona"))){
    ChatPersonaChecks.run(this);
    out.putString("result","CHAT_PERSONA_OK");finish(android.app.Activity.RESULT_OK,out);return;
   }
   if("yes".equals(opts.getString("chatMemoryLlm"))){
    ChatMemoryChecks.runLlm(this);
    out.putString("result","CHAT_MEMORY_LLM_OK");finish(android.app.Activity.RESULT_OK,out);return;
   }
   if("yes".equals(opts.getString("chatMemory"))){
    ChatMemoryChecks.run(this);
    out.putString("result","CHAT_MEMORY_OK");finish(android.app.Activity.RESULT_OK,out);return;
   }
   if(opts.getString("stylePreview")!=null){
    String summary=DictationStylePreviewChecks.run(this,opts.getString("stylePreview"));
    out.putString("result","DICTATION_STYLE_PREVIEW_OK "+opts.getString("stylePreview")+" "+summary);finish(android.app.Activity.RESULT_OK,out);return;
   }
   if("yes".equals(opts.getString("chatReplyUi"))){
    ChatReplyUiChecks.run(this);
    out.putString("result","CHAT_REPLY_UI_OK");finish(android.app.Activity.RESULT_OK,out);return;
   }
   if("yes".equals(opts.getString("chatVoiceUi"))){
    ChatVoiceUiChecks.run(this);
    out.putString("result","CHAT_VOICE_UI_OK");finish(android.app.Activity.RESULT_OK,out);return;
   }
   var easter=new ShadowAbout.EasterDeck();
   int prior=-1;
   for(int cycle=0;cycle<6;cycle++){
    var seen=new java.util.HashSet<Integer>();
    for(int i=0;i<10;i++){
     equal(easter.tap(),-1);equal(easter.tap(),-1);
     int line=easter.tap();
     if(line<0||line>=10||line==prior||!seen.add(line))
      throw new AssertionError("Invalid or repeated easter egg");
     prior=line;
    }
    equal(seen.size(),10);
   }
   Object assistant=new Object(),dictation=new Object();
   equal(MicLease.acquire(assistant),true);equal(MicLease.acquire(dictation),false);
   MicLease.release(dictation);equal(MicLease.acquire(dictation),false);
   MicLease.release(assistant);equal(MicLease.acquire(dictation),true);MicLease.release(dictation);
   OfflinePhoneActionChecks.run();
   if("yes".equals(opts.getString("shadow2Rebase")))Shadow2RebaseChecks.run(this);
   if("yes".equals(opts.getString("beta8Sources")))Beta8SourcesChecks.run(this);
   OnlineSearchChecks.run();
   if("yes".equals(opts.getString("onlineUi")))OnlineSearchUi.run(this);
   if("yes".equals(opts.getString("onlineLive")))OnlineSearchUi.live(this);
   if("yes".equals(opts.getString("googleGuestDiagnostic")))OnlineSearchUi.diagnoseGoogleGuest(this);
   WidgetPreferencesChecks.run(getTargetContext());
   WidgetLaunchChecks.run();
   final Throwable[] widgetFailure={null};
   runOnMainSync(()->{try{ShadowWidgetChecks.run(getTargetContext());}catch(Throwable t){widgetFailure[0]=t;}});
   if(widgetFailure[0]!=null)throw new AssertionError(widgetFailure[0]);
   if("yes".equals(opts.getString("widgetHost")))WidgetHostSmoke.run(this);
   if("yes".equals(opts.getString("widgetQuick")))WidgetQuickChecks.run(this);
   if("yes".equals(opts.getString("browserAlias")))AppAliasBrowserChecks.run(getTargetContext());
   if("yes".equals(opts.getString("dictationFeedback")))DictationFeedbackChecks.run(getTargetContext());
   if("yes".equals(opts.getString("lastDictation")))LastDictationChecks.run();
   ConversationalCommandChecks.parse();
   OfflineCalculatorChecks.parse();
   TimeCommandChecks.run();
   ModelOnboardingChecks.run();
   if(opts.getString("modelOnboardingUi")!=null)ModelOnboardingUiChecks.run(this,opts.getString("modelOnboardingUi"));
   LearnedCommandChecks.run(getTargetContext());
   if("yes".equals(opts.getString("learnedUi")))LearnedCommandUi.run(this);
   ShadowSmallTalkChecks.run();
   if("yes".equals(opts.getString("conversationalUi")))ConversationalCommandChecks.ui(this);
   if("yes".equals(opts.getString("composerUi")))ShadowComposerChecks.run(this);
   MicEnvelopeChecks.run();
   ShadowContactChecks.run();
   if("yes".equals(opts.getString("talkWave")))TalkButtonChecks.run(this);
   if("yes".equals(opts.getString("avatarUi")))ShadowAvatarChecks.run(this);
   DictationSessionAudioChecks.run();
   DictationDeliveryChecks.run();
   DictationSpacingChecks.run();
   DictationStopChecks.run();
   DictationProfanityChecks.run();
   DictationExpertRulesChecks.run();
   ShadowFlexChecks.run();
   DictationAppearanceChecks.run(getTargetContext());
   OfflineVoiceOptionsChecks.run(getTargetContext());
   WeatherPlaceChecks.run();
   WeatherForecastChecks.run();
   if("yes".equals(opts.getString("weatherUi")))WeatherForecastChecks.ui(this);
   if("yes".equals(opts.getString("settingsUi")))ShadowSettingsSmoke.run(this);
   if("yes".equals(opts.getString("noteModelFixture")))NoteModelFixture.run(this);
   if("yes".equals(opts.getString("phoneSwitches")))PhoneSwitchSmoke.run(this);
   modelInventory(getTargetContext());
   if("yes".equals(opts.getString("iconPreview"))){
    Throwable[] failure={null};
    runOnMainSync(()->{try{ShadowIconPreview.write(getTargetContext());ShadowIconPreview.newSkins(getTargetContext());}catch(Throwable ex){failure[0]=ex;}});
    if(failure[0]!=null)throw new AssertionError(failure[0]);
   }

   var originalEditor=new ShadowKeyboardBridge.Target("test.host",7,11,3,6,"abc","old","def");
   String pushed=ShadowKeyboardBridge.prepared(originalEditor,"new");
   equal(pushed," new ");
   equal(ShadowKeyboardBridge.verified(originalEditor,new ShadowKeyboardBridge.Target("test.host",7,11,8,8,"abc new ","","def"),pushed),true);
   equal(ShadowKeyboardBridge.verified(originalEditor,new ShadowKeyboardBridge.Target("test.host",8,11,8,8,"abc new ","","def"),pushed),false);
   equal(ShadowKeyboardBridge.verified(originalEditor,new ShadowKeyboardBridge.Target("test.host",7,12,8,8,"abc new ","","def"),pushed),false);
   equal(ShadowKeyboardBridge.verified(originalEditor,new ShadowKeyboardBridge.Target("test.host",7,11,1,1,"abc new ","","def"),pushed),false);

   equal(DictationOverlayService.plan("abcXYZdef",3,6,"новое"),
    new DictationOverlayService.Plan("abc новое def",9));
   equal(DictationOverlayService.plan("abc новое def",9,9,"еще"),
    new DictationOverlayService.Plan("abc новое еще def",13));
   equal(DictationOverlayService.plan("до старое после",3,9,"\n"),
    new DictationOverlayService.Plan("до \n после",4));
   short[] silence=new short[SpeechPause.FRAME], tone=new short[SpeechPause.FRAME];
   java.util.Arrays.fill(tone,(short)1200);
   SpeechPause quiet=new SpeechPause();
   for(int i=0;i<199;i++)quiet.observe(silence,silence.length);
   equal(quiet.shouldStop(true),false);
   quiet.observe(silence,silence.length);
   equal(quiet.shouldStop(true),true);equal(quiet.shouldStop(false),false);
   SpeechPause utterance=new SpeechPause();
   for(int i=0;i<3;i++)utterance.observe(tone,tone.length);
   equal(utterance.hasSpeech(),true);
   for(int i=0;i<59;i++)utterance.observe(silence,silence.length);
   equal(utterance.shouldStop(true),false);
   utterance.observe(silence,silence.length);
   equal(utterance.shouldStop(true),true);equal(utterance.shouldStop(false),false);
   if("yes".equals(opts.getString("weather"))){
    WeatherData weather=WeatherData.fetch(WeatherData.City.LYUBERTSY);
    equal(weather.city(),WeatherData.City.LYUBERTSY);
    if(!weather.summary().contains("°"))throw new AssertionError("Missing degrees");
   }
   if("yes".equals(opts.getString("volume"))){
    var activity=(MainActivity)startActivitySync(new android.content.Intent(getTargetContext(),MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
    waitForIdleSync();
    var audio=activity.getSystemService(android.media.AudioManager.class);int id=android.media.AudioManager.STREAM_MUSIC;
    int before=audio.getStreamVolume(id);
    int expected=audio.getStreamMinVolume(id)+Math.round((audio.getStreamMaxVolume(id)-audio.getStreamMinVolume(id))*.7f);
    var entry=MainActivity.class.getDeclaredMethod("runCommand",String.class);entry.setAccessible(true);
    Throwable[] error={null};
    try{
     runOnMainSync(()->{try{entry.invoke(activity,"громкость на 70 процентов");}catch(Throwable ex){error[0]=ex;}});
     if(error[0]!=null)throw new AssertionError(error[0].getCause()==null?error[0]:error[0].getCause());
     for(int i=0;i<20&&audio.getStreamVolume(id)!=expected;i++)Thread.sleep(100);
     equal(audio.getStreamVolume(id),expected);
    }finally{audio.setStreamVolume(id,before,0);runOnMainSync(activity::finish);}
   }
   equal(AppAliases.parse("открой другой плеер").alternate(),true);
   equal(AppAliases.parse("открой карты").kind(),AppAliases.Kind.MAPS);
   equal(AppAliases.parse("не открывай карты"),null);
   var aliases=new AppAliases(getTargetContext());
   var original=aliases.getDefault(AppAliases.Kind.PLAYER);
   var installed=aliases.candidates(AppAliases.Kind.PLAYER);
   if(!installed.isEmpty()){
    try{
     var choice=installed.get(0).component();
     aliases.setDefault(AppAliases.Kind.PLAYER,choice);
     equal(new AppAliases(getTargetContext()).getDefault(AppAliases.Kind.PLAYER),choice);
     if(aliases.launchIntent(choice)==null)throw new AssertionError("Missing chosen launch target");
    }finally{aliases.setDefault(AppAliases.Kind.PLAYER,original);}
   }
   equal(Commands.parse("Ева, вруби фонарь!").kind(),Commands.Kind.ON);
   equal(Commands.parse("Погаси фонарик").kind(),Commands.Kind.OFF);
   equal(Commands.parse("сделай потише").kind(),Commands.Kind.DOWN);
   equal(Commands.parse("прибавь громкость").kind(),Commands.Kind.UP);
   equal(Commands.parse("поставь будильник на 7:30").minute(),30);
   equal(Commands.parse("поставь будильник на семь тридцать").minute(),30);
   equal(Commands.parse("поставь будильник на семь вечера").hour(),19);
   equal(Commands.parse("поставь будильник на 25:00"),null);
   equal(Commands.parse("не включай фонарик"),null);
   equal(Commands.parse("включи фонарик и открой браузер"),null);
   equal(Commands.parse("открой Часы").name(),"часы");
   var pair=Commands.parseSequence("включи фонарик и поставь громкость на 30 процентов");
   equal(pair.size(),2); equal(pair.get(0).kind(),Commands.Kind.ON);
   equal(pair.get(1).kind(),Commands.Kind.VOLUME); equal(pair.get(1).percent(),30);
   pair=Commands.parseSequence("Ева, включив фонарик, и поставив громкость на 30% на телефоне!");
   equal(pair.size(),2); equal(pair.get(0).kind(),Commands.Kind.ON); equal(pair.get(1).percent(),30);
   pair=Commands.parseSequence("установи громкость на девяносто девять процентов; выключить фонарик");
   equal(pair.size(),2); equal(pair.get(0).percent(),99); equal(pair.get(1).kind(),Commands.Kind.OFF);
   equal(Commands.parseSequence("выставь громкость на сто процентов").get(0).percent(),100);
   equal(Commands.parseSequence("поставь громкость на ноль процентов").get(0).percent(),0);
   equal(Commands.parseSequence("поставь будильник на 7:30").get(0).minute(),30);
   equal(Commands.parseSequence("открой карты").get(0).kind(),Commands.Kind.APP);
   equal(Commands.parseSequence("сделай потише").get(0).kind(),Commands.Kind.DOWN);
   for(String invalid : new String[]{
     "не включай фонарик и поставь громкость на 30 процентов",
     "включи фонарик или поставь громкость на 30 процентов",
     "включи фонарик и поставь громкость на 101%",
     "включи фонарик и поставь громкость на сто один процент",
     "включи фонарик и поставь громкость на 30% умной колонки",
     "включи фонарик и поставь громкость на 30% или 40%",
     "включи фонарик и открой карты",
     "открой карты и включи фонарик",
     "включи фонарик и поставь будильник на 7",
     "включи фонарик и выключи фонарик",
     "сделай потише и поставь громкость на 30%",
     "включи фонарик и сделай что-нибудь",
     "включи фонарик и поставь громкость на 30% и выключи фонарик"
   }) equal(Commands.parseSequence(invalid).isEmpty(),true);

   pair=Commands.parseSequence("сделай громкость 20% и включи фонарик");
   equal(pair.size(),2); equal(pair.get(0).percent(),20); equal(pair.get(1).kind(),Commands.Kind.ON);
   pair=Commands.parseSequence("привет, сделай громкость на 20% и включи фонарик, пожалуйста");
   equal(pair.size(),2); equal(pair.get(0).percent(),20); equal(pair.get(1).kind(),Commands.Kind.ON);
   pair=Commands.parseSequence("привет ева сделай громкость на двадцать процентов и включи фонарик пожалуйста");
   equal(pair.size(),2); equal(pair.get(0).percent(),20); equal(pair.get(1).kind(),Commands.Kind.ON);
   pair=Commands.parseSequence("Привет! Ева, сделай громкость на двадцать один процент и включи фонарик, спасибо!");
   equal(pair.size(),2); equal(pair.get(0).percent(),21); equal(pair.get(1).kind(),Commands.Kind.ON);
   equal(Commands.parseSequence("привет, ева, включи фонарик, пожалуйста").get(0).kind(),Commands.Kind.ON);
   equal(Commands.parseSequence("привет, не включай фонарик, пожалуйста").isEmpty(),true);
   equal(Commands.parseSequence("привет, включи фонарик и не меняй громкость, пожалуйста").isEmpty(),true);
   equal(Commands.parseSequence("привет, включи фонарик и сделай громкость на двадцать процентов для колонки, пожалуйста").isEmpty(),true);
   equal(Commands.parseSequence("приветливо включи фонарик, пожалуйста").isEmpty(),true);

   if("yes".equals(opts.getString("keyboardBridge")))ShadowKeyboardIntegration.run(this,true);
   if("oneshot".equals(opts.getString("keyboardBridge")))OneShotStylesUiChecks.run(this);
   if("receipt".equals(opts.getString("keyboardBridge")))InsertReceiptChecks.run(this);
   if("revision".equals(opts.getString("keyboardBridge")))ShadowKeyboardIntegration.runRevision(this);
   if("yes".equals(opts.getString("stylesOffline")))ShadowStyleChecks.run(this,out);
   if("delivery".equals(opts.getString("keyboardBridge")))ShadowKeyboardIntegration.runDeliveryOnly(this);
   if("yes".equals(opts.getString("setup312")))quickSetup312();
   var iconContext=getTargetContext();
   var icon=iconContext.getDrawable(iconContext.getApplicationInfo().icon);
   if(!(icon instanceof android.graphics.drawable.AdaptiveIconDrawable layers)
      ||layers.getBackground()==null||layers.getForeground()==null)
    throw new AssertionError("Launcher must use the full-bleed adaptive fairy icon");
   if("yes".equals(opts.getString("prepBenchmark"))){
    var model=LocalSpeech.Model.GIGA;
    var clip=wav(new File(getTargetContext().getNoBackupFilesDir(),"fixture.wav"));
    LocalSpeech first=new LocalSpeech(getTargetContext()),second=new LocalSpeech(getTargetContext());
    try{
     long start=android.os.SystemClock.elapsedRealtime();
     String cold=first.decode(model,clip);
     long coldMs=android.os.SystemClock.elapsedRealtime()-start;
     first.close();
     start=android.os.SystemClock.elapsedRealtime();
     second.prepare(model);
     long prepMs=android.os.SystemClock.elapsedRealtime()-start;
     start=android.os.SystemClock.elapsedRealtime();
     String warm=second.decode(model,clip);
     long warmMs=android.os.SystemClock.elapsedRealtime()-start;
     if(cold.isBlank()||!cold.equals(warm))throw new AssertionError("Warm preparation changed the recognizer result");
     out.putString("prep_benchmark_ms","cold="+coldMs+" prepare="+prepMs+" warm="+warmMs);
    }finally{first.close();second.close();}
   }
   if(opts.getString("model")!=null){
    LocalSpeech asr=new LocalSpeech(getTargetContext());String text; var model=LocalSpeech.Model.valueOf(opts.getString("model"));
    try{
     if("yes".equals(opts.getString("importPack")))
      asr.installArchive(getTargetContext(),android.net.Uri.fromFile(new File(getTargetContext().getNoBackupFilesDir(),"fixture-model.tar.bz2")),model);
     text=asr.decode(model,wav(new File(getTargetContext().getNoBackupFilesDir(),"fixture.wav")));
    }finally{asr.close();}
    if("en".equals(opts.getString("lang")) && (text.length()<6 || !text.matches("(?s).*[A-Za-z].*")))throw new AssertionError("No English transcript");
    if(!"en".equals(opts.getString("lang"))&&(text.length()<6||!text.matches("(?s).*[А-Яа-яЁё].*")))throw new AssertionError("No Russian transcript");
    out.putString("result","PASS: legacy and chained command cases and real offline "+model.label+": "+text);
   }else out.putString("result","PASS: legacy and chained command cases");
   finish(android.app.Activity.RESULT_OK,out);
  }catch(Throwable e){out.putString("result","FAIL: "+e+" | "+android.util.Log.getStackTraceString(e));finish(android.app.Activity.RESULT_CANCELED,out);}
 }
 private static void modelInventory(android.content.Context base)throws Exception {
  File fixture=java.nio.file.Files.createTempDirectory(base.getCacheDir().toPath(),"shadow-model-check-").toFile();
  var ctx=new android.content.ContextWrapper(base){
   @Override public File getNoBackupFilesDir(){return fixture;}
  };
  LocalSpeech speech=new LocalSpeech(ctx);
  try{
   for(var model:LocalSpeech.Model.values()){
    File dir=new File(fixture,model.dir);
    if(!dir.mkdir())throw new IOException("Fixture model directory");
    for(int i=0;i<model.names.length;i++){
     try(RandomAccessFile f=new RandomAccessFile(new File(dir,model.names[i]),"rw")){f.setLength(model.sizes[i]);}
    }
    if(!new File(dir,"ready").createNewFile())throw new IOException("Fixture ready marker");
    equal(speech.ready(model),true);
   }
   var old=LocalSpeech.Model.GIGA;
   File sentinel=new File(new File(fixture,old.dir),"unrelated");
   if(!sentinel.createNewFile())throw new IOException("Fixture sentinel");
   speech.delete(old);
   equal(speech.ready(old),false);
   equal(sentinel.isFile(),true);
   for(var model:LocalSpeech.Model.values()){
    if(model!=old)equal(speech.ready(model),true);
   }
  }finally{
   speech.close();
   for(var model:LocalSpeech.Model.values()){
    File folder=new File(fixture,model.dir);
    new File(folder,"unrelated").delete();
    speech.delete(model);
   }
   fixture.delete();
  }
 }

 private static float[] wav(File f)throws Exception{
  var b=ByteBuffer.wrap(java.nio.file.Files.readAllBytes(f.toPath())).order(ByteOrder.LITTLE_ENDIAN);
  b.position(12);int rate=0,channels=0,bits=0;
  while(b.remaining()>=8){
   byte[] id=new byte[4];b.get(id);int n=b.getInt();int start=b.position();
   if(n<0||n>b.remaining())throw new IOException("Broken wav");
   String tag=new String(id,java.nio.charset.StandardCharsets.US_ASCII);
   if(tag.equals("fmt ")){equal((int)b.getShort(),1);channels=b.getShort();rate=b.getInt();b.getInt();b.getShort();bits=b.getShort();}
   if(tag.equals("data")){
    equal(rate,16000);equal(channels,1);equal(bits,16);float[] a=new float[n/2];for(int i=0;i<a.length;i++)a[i]=b.getShort()/32768f;return a;
   }
   b.position(start+n+(n&1));
  }throw new IOException("No PCM");
 }
 private void quickSetup312() throws Exception {
  var activity=(MainActivity)startActivitySync(new android.content.Intent(getTargetContext(),MainActivity.class)
   .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK|android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK));
  var f=MainActivity.class.getDeclaredField("input");f.setAccessible(true);
  var prefs=activity.getPreferences(android.content.Context.MODE_PRIVATE);
  boolean had=prefs.contains("privateCommandKeyboard"),old=prefs.getBoolean("privateCommandKeyboard",false);
  java.util.concurrent.atomic.AtomicReference<Throwable> failure=new java.util.concurrent.atomic.AtomicReference<>();
  runOnMainSync(()->{try{
   var input=(android.widget.EditText)f.get(activity);
   var wizard=MainActivity.class.getDeclaredField("firstSetup");wizard.setAccessible(true);
   var show=MainActivity.class.getDeclaredMethod("showFirstSetup");show.setAccessible(true);
   if(wizard.get(activity)==null)show.invoke(activity);
   var dialog=(android.app.Dialog)wizard.get(activity);
   if(dialog==null||!dialog.isShowing())throw new AssertionError("Setup dialog did not open");
   var root=dialog.getWindow().getDecorView();
   for(String title:new String[]{"Быстрая настройка","Выбрать образ Феечки","Разрешения для команд","Готово"})
    if(findSetupView(root,title)==null)throw new AssertionError("Missing setup control: "+title);
   var checkbox=(android.widget.CheckBox)findSetupView(root,"Не обучать клавиатуру на командах");
   int flag=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
   var voicePrefs=activity.getSharedPreferences(DictationAppearance.PREFS,android.content.Context.MODE_PRIVATE);
   boolean hadStrict=voicePrefs.contains(DictationStopSettings.VERIFY_FIRST),origStrict=DictationStopSettings.verifyFirst(voicePrefs);
   boolean hadBatch=voicePrefs.contains(DictationStopSettings.BATCH),origBatch=DictationStopSettings.loadBatch(voicePrefs);
   try{
    voicePrefs.edit().remove(DictationStopSettings.VERIFY_FIRST).remove(DictationStopSettings.BATCH).commit();
    if(DictationStopSettings.verifyFirst(voicePrefs)||!DictationStopSettings.loadBatch(voicePrefs))
     throw new AssertionError("Unsafe defaults for repeat dictation");
    for(int flags=0;flags<8;flags++){
     boolean strict=(flags&1)!=0,batch=(flags&2)!=0,privacy=(flags&4)!=0;
     voicePrefs.edit().putBoolean(DictationStopSettings.VERIFY_FIRST,strict).putBoolean(DictationStopSettings.BATCH,batch).commit();
     checkbox.setChecked(privacy);
     if(DictationStopSettings.verifyFirst(voicePrefs)!=strict||DictationStopSettings.loadBatch(voicePrefs)!=batch
         ||((input.getImeOptions()&flag)!=0)!=privacy)
      throw new AssertionError("Checkbox isolation failed for mask "+flags);
     var configured=DictationStopSettings.verifyFirst(voicePrefs);
     // The ordinary tap path always batches when the safety check is deferred;
     // the stored batch toggle takes effect only in the strict branch.
     boolean buffered=!configured||DictationDelivery.buffered(true,DictationStopSettings.loadBatch(voicePrefs));
     if(buffered!=(flags%4!=1))throw new AssertionError("Wrong effective delivery for mask "+flags);
    }
   }finally{
    var e=voicePrefs.edit();
    if(hadStrict)e.putBoolean(DictationStopSettings.VERIFY_FIRST,origStrict);else e.remove(DictationStopSettings.VERIFY_FIRST);
    if(hadBatch)e.putBoolean(DictationStopSettings.BATCH,origBatch);else e.remove(DictationStopSettings.BATCH);
    e.commit();
   }
   checkbox.setChecked(false);
   if((input.getImeOptions()&flag)!=0)throw new AssertionError("Command input starts in private mode");
   checkbox.setChecked(true);
   var info=new android.view.inputmethod.EditorInfo();
   input.onCreateInputConnection(info);
   if((input.getImeOptions()&flag)==0||(info.imeOptions&flag)==0)throw new AssertionError("Privacy option not propagated");
   checkbox.setChecked(false);
   if((input.getImeOptions()&flag)!=0)throw new AssertionError("Privacy flag not removed");
   findSetupView(root,"Готово").performClick();
   if(dialog.isShowing())throw new AssertionError("Setup did not close");
  }catch(Throwable e){failure.set(e);}
  finally{
   var edit=prefs.edit();
   if(had)edit.putBoolean("privateCommandKeyboard",old);else edit.remove("privateCommandKeyboard");
   edit.commit();activity.finish();
  }});
  if(failure.get()!=null)throw new AssertionError("Quick setup and keyboard privacy",failure.get());
 }
 private static android.view.View findSetupView(android.view.View view,String title){
  if(view instanceof android.widget.TextView text&&title.contentEquals(text.getText()))return view;
  if(view instanceof android.view.ViewGroup group)for(int i=0;i<group.getChildCount();i++){
   var child=findSetupView(group.getChildAt(i),title);
   if(child!=null)return child;
  }
  return null;
 }}





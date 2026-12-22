package ru.nanospora.evashadow2;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Gesture-started, local-only microphone session independent of command recognition.
 * Host is responsible for a visible activity or microphone foreground service and any text insertion.
 */
final class DictationSession implements AutoCloseable {
 enum State { RECORDING, FINALIZING, IDLE }
 interface Listener {
  void onState(State state);
  void onText(String cumulativeText);
  void onResult(String cumulativeText);
  void onDraft(String cumulativeText,String message);
  void onError(String message);
 }
 // Gesture duration is bounded by the immutable policy captured at admission.
 private static final ExecutorService RECOGNITION=Executors.newSingleThreadExecutor(job->new Thread(job,"EvaDictation-ASR"));
 private final Context app;
 private final LocalSpeech speech;
 private final Listener listener;
 private static final long MODEL_IDLE_MS=120_000L;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final Runnable unloadIdleModel=()->RECOGNITION.execute(this::unloadIfIdle);
 private final ExecutorService recorder=Executors.newSingleThreadExecutor(job->new Thread(job,"EvaDictation-Mic"));
 private final Object lock=new Object();
 private volatile Run current;
 private volatile boolean closed;
 private long generation;
 private volatile long modelIdleDeadline;

 DictationSession(Context context,Listener listener){
  this.app=context.getApplicationContext();
  this.speech=new LocalSpeech(app);
  this.listener=java.util.Objects.requireNonNull(listener);
 }

 /** A successful admission is not a permission grant. Android may still deny microphone startup. */
 boolean start(LocalSpeech.Model model, boolean streaming){
  return start(model,streaming,DictationStopPolicy.defaults(),false);
 }

 boolean start(LocalSpeech.Model model, boolean streaming,DictationStopPolicy policy,boolean batch){
  synchronized(lock){
   if(closed||current!=null)return false;
   if(model==null||!speech.ready(model))return reject("Сначала загрузи модель распознавания речи.");
   if(app.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
    return reject("Нет разрешения на микрофон.");
   Run run=new Run(model,streaming,policy,batch,DictationMic.load(app));
   if(!MicLease.acquire(run))return reject("Микрофон уже занят диктовкой.");
   generation++;
   current=run;
   main.removeCallbacks(unloadIdleModel);
   try { recorder.execute(()->record(run)); }
   catch(RejectedExecutionException failed){
    current=null;
    scheduleIdleModelRelease();
    MicLease.release(run);
    return reject("Не удалось начать запись.");
   }
   return true;
  }
 }

 boolean isActive(){return current!=null;}

 /** Stop collecting speech and return the final cumulative text if recognition succeeds. */
 void finish(){
  Run run=current;
  if(run!=null){run.disposition.compareAndSet(DictationDelivery.Stop.NONE,DictationDelivery.Stop.USER);run.stop=true;}
 }
 void finishForRecovery(){
  Run run=current;
  if(run!=null){run.disposition.set(DictationDelivery.Stop.RECOVERY);run.stop=true;}
 }

 /** Discard pending audio and results; an already running native decode is allowed to unwind. */
 void cancel(){
  cancel(true);
 }

 private void cancel(boolean notify){
  synchronized(lock){
   Run run=current;
   if(run==null)return;
   current=null;
   long stamp=++generation;
   run.cancelled=true;
   run.stop=true;
   run.queued.forEach(Chunk::wipe);
   if(!closed){
    scheduleIdleModelRelease();
   }
   if(notify&&!closed)main.post(()->{if(isIdle(stamp))listener.onState(State.IDLE);});
  }
 }

 @Override public void close(){
  synchronized(lock){
   if(closed)return;
   closed=true;
   main.removeCallbacks(unloadIdleModel);
   cancel(false);
   recorder.shutdown();
   RECOGNITION.execute(speech::close);
  }
 }

 // Native work is serialized with recognition and never runs on the capture thread.
 private void scheduleIdleModelRelease(){
  modelIdleDeadline=SystemClock.uptimeMillis()+MODEL_IDLE_MS;
  main.removeCallbacks(unloadIdleModel);
  main.postAtTime(unloadIdleModel,modelIdleDeadline);
 }
 private void unloadIfIdle(){
  if(!closed&&current==null&&SystemClock.uptimeMillis()>=modelIdleDeadline)speech.close();
 }

 private boolean active(Run run){return !closed&&!run.cancelled&&current==run;}
 private boolean isIdle(long stamp){synchronized(lock){return !closed&&current==null&&generation==stamp;}}
 private boolean reject(String message){
  long stamp=generation;
  main.post(()->{if(isIdle(stamp))listener.onError(message);});
  return false;
 }
 private void state(Run run,State value){
  main.post(()->{if(active(run))listener.onState(value);});
 }

 private void record(Run run){
  AudioRecord mic=null;
  DictationMusicFocus music=null;
  var segmenter=new DictationSessionAudio();
  short[] frame=new short[DictationSessionAudio.FRAME];
  var held=new ArrayList<float[]>();
  try{
   if(!active(run)||run.stop)return;
   int size=AudioRecord.getMinBufferSize(DictationSessionAudio.RATE,
       AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
   if(size<=0)throw new IllegalStateException("Нет формата записи.");
   mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,DictationSessionAudio.RATE,
       AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(size*2,4096));
   if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException("Микрофон не готов.");
   if(run.stop||!active(run))return;
   var chosen=DictationMic.prefer(app,mic,run.micMode);
   mic.startRecording();
   if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IllegalStateException("Запись не запустилась.");
   if(!DictationMic.awaitRoute(mic,chosen,run.micMode,()->run.stop||!active(run)))return;
   if(!run.stop&&active(run))music=DictationMusicFocus.tryAcquire(app);
   // Start only once Android has opened the mic for a real user gesture.
   // First decode follows this on the same worker; capture never waits for it.
   RECOGNITION.execute(()->{
    if(!active(run)||run.stop)return;
    try{speech.prepare(run.model);}
    catch(RuntimeException|LinkageError unavailable){
     // Preparation is speculative. Normal decode still owns retry/error handling.
    }
   });
   state(run,State.RECORDING);
   long limit=run.policy.limitMs(run.streaming);
   long end=SystemClock.elapsedRealtime()+limit;
   long maxFrames=limit/20, frameCount=0;
   int filled=0;
   while(active(run)&&!run.stop&&frameCount<maxFrames&&SystemClock.elapsedRealtime()<end){
    if(!DictationMic.confirmed(mic,chosen))throw new DictationMic.Unavailable(run.micMode);
    int n=mic.read(frame,filled,frame.length-filled,AudioRecord.READ_NON_BLOCKING);
    if(!DictationMic.confirmed(mic,chosen))throw new DictationMic.Unavailable(run.micMode);
    if(n<0)throw new IllegalStateException("Микрофон перестал отвечать.");
    if(n==0){Thread.sleep(8);continue;}
    filled+=n;
    if(filled==frame.length){
     frameCount++;
     filled=0;
     float[] piece=segmenter.push(frame);
     if(piece!=null){
      if(run.streaming)submit(run,piece);
      else held.add(piece);
     }
     if(run.policy.shouldStopForPause(run.streaming,segmenter.hasSpeech(),segmenter.quietFrames()))break;
    }
   }
   if(run.buffered&&run.policy.mode()==DictationStopPolicy.Mode.MANUAL)run.disposition.compareAndSet(DictationDelivery.Stop.NONE,DictationDelivery.Stop.RECOVERY);
   if(active(run)){
    // Do not discard the final sub-frame on release; pad a few remaining samples with silence.
    if(filled>0){Arrays.fill(frame,filled,frame.length,(short)0);float[] piece=segmenter.push(frame);
     if(piece!=null){if(run.streaming)submit(run,piece);else held.add(piece);}
    }
    float[] ending=segmenter.finish();
    if(ending!=null){if(run.streaming)submit(run,ending);else held.add(ending);}
   }
  }catch(SecurityException denied){run.error.compareAndSet(null,"Android запретил запись с микрофона.");}
  catch(InterruptedException stopped){Thread.currentThread().interrupt();run.error.compareAndSet(null,"Запись прервана.");}
  catch(DictationMic.Unavailable unavailable){run.error.compareAndSet(null,unavailable.getMessage());}
  catch(RuntimeException failure){run.error.compareAndSet(null,"Не удалось записать звук. Проверь микрофон.");}
  finally{
   if(mic!=null){
    try { if(mic.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)mic.stop(); }
    catch(RuntimeException ignored){}
    try {mic.release();}catch(RuntimeException ignored){}
   }
   if(music!=null)music.close();
   segmenter.clear();
   Arrays.fill(frame,(short)0);
   if(active(run)&&run.error.get()==null){
    state(run,State.FINALIZING);
    for(float[] piece:held)submit(run,piece);
   }else for(float[] piece:held)Arrays.fill(piece,0f);
   RECOGNITION.execute(()->{try{if(active(run))complete(run);}finally{MicLease.release(run);}});
  }
 }

 private void submit(Run run,float[] audio){
  Chunk chunk=new Chunk(audio);
  run.queued.add(chunk);
  if(!active(run)||run.error.get()!=null){run.queued.remove(chunk);chunk.wipe();return;}
  RECOGNITION.execute(()->{
   float[] pcm=chunk.take();
   run.queued.remove(chunk);
   if(pcm==null)return;
   try{
    if(!active(run)||run.error.get()!=null)return;
    String part=speech.decode(run.model,pcm).trim();
    if(!active(run)||part.isEmpty())return;
    if(part.length()>2048 || run.text.length()+part.length()>30_000)
     throw new IllegalStateException("Recognizer transcript exceeds limit.");
    DictationDelivery.append(run.text,part,run.buffered);
    if(run.streaming&&!run.buffered){
     String text=run.text.toString();
     main.post(()->{if(active(run))listener.onText(text);});
    }
   }catch(RuntimeException|LinkageError failure){
    run.error.compareAndSet(null,"Не удалось распознать диктовку локально.");
    run.stop=true;
   }
   finally{Arrays.fill(pcm,0f);}
  });
 }

 private void complete(Run run){
  String result=run.text.toString(), error=run.error.get();
  run.text.setLength(0);
  boolean recover=DictationDelivery.recoveryOnly(run.buffered,run.disposition.get(),error!=null,run.policy.mode());
  main.post(()->{
   long stamp;
   synchronized(lock){
    if(!active(run))return;
    current=null;
    stamp=generation;
    scheduleIdleModelRelease();
   }
   try{
    if(recover)listener.onDraft(result,error!=null?error:"Запись остановлена без вставки. Текст можно открыть в «Невставленный текст».");
    else if(error==null)listener.onResult(result);
    else listener.onError(error);
   }finally{
    if(isIdle(stamp))listener.onState(State.IDLE);
   }
  });
 }

 private static final class Run {
  final LocalSpeech.Model model;
  final boolean streaming,buffered;
  final AtomicReference<DictationDelivery.Stop> disposition=new AtomicReference<>(DictationDelivery.Stop.NONE);
  final DictationStopPolicy policy;
  final ConcurrentLinkedQueue<Chunk> queued=new ConcurrentLinkedQueue<>();
  final StringBuilder text=new StringBuilder(); // recognition executor only
  final AtomicReference<String> error=new AtomicReference<>();
  volatile boolean stop,cancelled;
  final DictationMic.Mode micMode;
  Run(LocalSpeech.Model model,boolean streaming,DictationStopPolicy policy,boolean batch,DictationMic.Mode mode){this.micMode=mode;this.model=model;this.streaming=streaming;this.policy=java.util.Objects.requireNonNull(policy);this.buffered=DictationDelivery.buffered(streaming,batch);}
 }
 private static final class Chunk {
  final AtomicReference<float[]> pcm;
  Chunk(float[] value){pcm=new AtomicReference<>(value);}
  float[] take(){return pcm.getAndSet(null);}
  void wipe(){float[] data=take();if(data!=null)Arrays.fill(data,0f);}
 }
}

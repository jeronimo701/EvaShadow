package ru.nanospora.evashadow;

import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import com.govorun.api.v1.IContinuousRecognitionCallback;
import com.govorun.api.v1.IRecognitionCallback;
import com.govorun.api.v1.IRecognitionService;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Audio-only, bound offline service. Never opens the microphone, stores a note, or interprets commands. */
public final class NoteRecognitionService extends Service {
 static final String ACTION="ru.nanospora.evashadow.notebook.RECOGNITION";
 static final String CLIENT="ru.nanospora.evashadow.notebook";
 private static final int MODEL_UNAVAILABLE=3,UNAUTHORIZED=1,BUSY=2,BAD_AUDIO=4,DECODE_FAILED=5,PREEMPTED=9;
 private static final int RATE=LocalSpeech.RATE, BYTES_PER_SECOND=2*RATE, CHUNK=10*BYTES_PER_SECOND;
 private static final long MAX_BYTES=4L*60*60*BYTES_PER_SECOND, MAX_FILE_BYTES=35L*BYTES_PER_SECOND, IDLE_MS=30_000;
 private static final int CAPS=1|8|64; // profiles, reported word times, full-file audio coverage. No remote filters.
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 private final Object lock=new Object();
 private Job active;
 private boolean dead;

 private final IRecognitionService.Stub endpoint=new IRecognitionService.Stub(){
  @Override public int getProtocolVersion(){requireCaller(null);return 1;}
  @Override public int getAuthorizationStatus(String client){return trusted(client)?1:0;}
  @Override public PendingIntent createAuthorizationRequest(String client){requireCaller(client);return null;}
  @Override public int getCapabilities(){requireCaller(null);return CAPS;}
  @Override public boolean supportsContinuousRecognition(){requireCaller(null);return true;}
  @Override public void recognize(String p,String id,ParcelFileDescriptor audio,int hz,int channels,int bits,IRecognitionCallback cb){
   begin(p,id,audio,hz,channels,bits,cb,null,false,0);
  }
  @Override public void recognizeTimed(String p,String id,ParcelFileDescriptor audio,int hz,int channels,int bits,IRecognitionCallback cb){
   begin(p,id,audio,hz,channels,bits,cb,null,true,0);
  }
  @Override public void recognizeContinuous(String p,String id,ParcelFileDescriptor audio,int hz,int channels,int bits,IContinuousRecognitionCallback cb){
   begin(p,id,audio,hz,channels,bits,null,cb,false,0);
  }
  @Override public void recognizeContinuousWithProfile(String p,String id,ParcelFileDescriptor audio,int hz,int channels,int bits,int profile,IContinuousRecognitionCallback cb){
   begin(p,id,audio,hz,channels,bits,null,cb,(profile&(1<<16))!=0,profile);
  }
  @Override public void cancel(String p,String id){
   requireCaller(p);Job job;
   synchronized(lock){job=active;}
   if(job!=null&&job.id.equals(id)&&job.owner.equals(p))job.cancel();
  }
 };

 private boolean trusted(String requested){
  int uid=Binder.getCallingUid();
  var pm=getPackageManager();
  if(pm.checkSignatures(uid,android.os.Process.myUid())!=PackageManager.SIGNATURE_MATCH)return false;
  String[] names=pm.getPackagesForUid(uid);
  if(names!=null)for(String n:names)
   if((CLIENT.equals(n)||(CLIENT+".debug").equals(n))&&(requested==null||n.equals(requested)))return true;
  return false;
 }
 private void requireCaller(String p){if(!trusted(p))throw new SecurityException("Untrusted note client");}
 @Override public IBinder onBind(Intent intent){return intent!=null&&ACTION.equals(intent.getAction())?endpoint:null;}
 @Override public boolean onUnbind(Intent intent){cancelAny();return false;}
 @Override public void onDestroy(){
  synchronized(lock){dead=true;}
  cancelAny();worker.shutdown();super.onDestroy();
 }
 private void cancelAny(){Job j;synchronized(lock){j=active;}if(j!=null)j.cancel();}
 private void begin(String p,String id,ParcelFileDescriptor fd,int hz,int channels,int bits,
                    IRecognitionCallback file,IContinuousRecognitionCallback stream,boolean timed,int profile){
  int error=0;
  if(p==null||!trusted(p))error=UNAUTHORIZED;
  else if(id==null||id.isBlank()||id.length()>96||fd==null||hz!=RATE||channels!=1||bits!=16||
      (file==null)==(stream==null)||(profile&(1<<18))!=0)error=BAD_AUDIO;
  if(error==0){
   synchronized(lock){
    if(dead||active!=null)error=BUSY;
    else{
     Job j=new Job(p,id,fd,file,stream,timed);
     try{
      active=j;j.callback().linkToDeath(j,0);worker.execute(j);
      return;
     }catch(Exception lost){active=null;j.unlink();error=PREEMPTED;}
    }
   }
  }
  close(fd);report(id,file,stream,error);
 }
 private static void report(String id,IRecognitionCallback file,IContinuousRecognitionCallback stream,int code){
  try{
   if(file!=null)file.onError(id,code,"Offline recognition unavailable");
   if(stream!=null)stream.onError(id,code,"Offline recognition unavailable");
  }catch(RemoteException ignored){}
 }
 private static void close(ParcelFileDescriptor fd){try{if(fd!=null)fd.close();}catch(IOException ignored){}}
 private static final class InvalidAudio extends IOException{}

 private final class Job implements Runnable,IBinder.DeathRecipient {
  final String owner,id;final ParcelFileDescriptor fd;final IRecognitionCallback file;
  final IContinuousRecognitionCallback stream;final boolean timed;
  volatile boolean cancelled;
  final StringBuilder text=new StringBuilder();
  final ArrayList<String> words=new ArrayList<>();final ArrayList<Long> starts=new ArrayList<>(),ends=new ArrayList<>();

  Job(String owner,String id,ParcelFileDescriptor fd,IRecognitionCallback file,IContinuousRecognitionCallback stream,boolean timed){
   this.owner=owner;this.id=id;this.fd=fd;this.file=file;this.stream=stream;this.timed=timed;
  }
  IBinder callback(){return file!=null?file.asBinder():stream.asBinder();}
  @Override public void binderDied(){cancel();}
  void cancel(){cancelled=true;close(fd);}
  void unlink(){try{callback().unlinkToDeath(this,0);}catch(Exception ignored){}}
  @Override public void run(){
   LocalSpeech engine=new LocalSpeech(NoteRecognitionService.this);
   try(var input=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
    LocalSpeech.Model model=selectedModel();
    if(!engine.ready(model)){report(id,file,stream,MODEL_UNAVAILABLE);return;}
    if(stream!=null)stream.onReady(id);
    byte[] block=new byte[CHUNK];
    var poll=new StructPollfd();
    poll.fd=fd.getFileDescriptor();poll.events=(short)OsConstants.POLLIN;
    StructPollfd[] polls={poll};
    long bytes=0, consumed=0, seq=0, lastRead=SystemClock.elapsedRealtime();
    int filled=0;
    while(!cancelled){
     if(Os.poll(polls,500)==0){
      if(SystemClock.elapsedRealtime()-lastRead>=IDLE_MS)throw new InvalidAudio();
      continue;
     }
     int n=input.read(block,filled,block.length-filled);
     if(n<0)break;
     if(n==0)continue;
     lastRead=SystemClock.elapsedRealtime();bytes+=n;filled+=n;
     if(bytes>(file==null?MAX_BYTES:MAX_FILE_BYTES))throw new InvalidAudio();
     if(filled<block.length)continue;
     int split=cut(block);
     decode(engine,model,block,split,consumed*1000/BYTES_PER_SECOND,seq++);
     consumed+=split;filled-=split;System.arraycopy(block,split,block,0,filled);
    }
    if(cancelled)return;
    if((filled&1)!=0)throw new InvalidAudio();
    if(filled>0)decode(engine,model,block,filled,consumed*1000/BYTES_PER_SECOND,seq);
    if(cancelled)return;
    if(stream!=null)stream.onStopped(id);
    else if(timed&&!words.isEmpty()){
     file.onFinalResultTimed(id,text.toString(),starts.stream().mapToLong(Long::longValue).toArray(),
      ends.stream().mapToLong(Long::longValue).toArray(),words.toArray(String[]::new));
    }else file.onFinalResult(id,text.toString());
   }catch(InvalidAudio e){if(!cancelled)report(id,file,stream,BAD_AUDIO);}
   catch(Exception|LinkageError e){
    if(!cancelled){
     StackTraceElement[] where=e.getStackTrace();
     android.util.Log.w("ShadowNotes","Recognition failed: "+e.getClass().getSimpleName()+
        (where.length==0?"":" at "+where[0].getClassName()+"."+where[0].getMethodName()+":"+where[0].getLineNumber()));
     report(id,file,stream,DECODE_FAILED);
    }
   }
   finally{
    try{engine.close();}finally{close(fd);unlink();synchronized(lock){if(active==this)active=null;}}
   }
  }
  private void decode(LocalSpeech engine,LocalSpeech.Model model,byte[] pcm,int length,long offset,long seq)throws RemoteException {
   if(cancelled)return;
   float[] audio=new float[length/2];
   int peak=0;
   for(int i=0,j=0;i<audio.length;i++,j+=2){
    int v=sample(pcm,j);audio[i]=v/32768f;peak=Math.max(peak,Math.abs(v));
   }
   if(peak==0)return; // Do not drop soft frames or suppress speech in paused/background audio.
   var answer=engine.decodeDetailed(model,audio);
   if(cancelled)return;
   String phrase=answer.getText().trim();
   if(phrase.isEmpty())return;
   var times=timed?NoteWordTimeline.build(phrase,answer.getTokens(),answer.getTimestamps(),answer.getDurations(),offset,length*1000L/BYTES_PER_SECOND):null;
   if(stream!=null){
    stream.onFinalResult(id,seq,phrase);
    if(times!=null)stream.onFinalResultTimed(id,seq,phrase,times.starts(),times.ends(),times.text());
   }else{
    if(text.length()>0)text.append(' ');
    text.append(phrase);
    if(times!=null){
     words.addAll(Arrays.asList(times.text()));
     for(long s:times.starts())starts.add(s);
     for(long e:times.ends())ends.add(e);
    }
   }
  }
 }

 private LocalSpeech.Model selectedModel(){
  String selected=getSharedPreferences(DictationAppearance.PREFS,MODE_PRIVATE).getString("engine",LocalSpeech.defaultModel().name());
  try{return LocalSpeech.Model.valueOf(selected);}catch(IllegalArgumentException e){return LocalSpeech.defaultModel();}
 }
 private static int sample(byte[] pcm,int at){return (short)((pcm[at]&255)|(pcm[at+1]<<8));}
 // Choose the quietest ~30 ms near the end of the bounded block. No samples are discarded.
 static int cut(byte[] pcm){
  int window=(BYTES_PER_SECOND*30/1000)&~1;
  int end=pcm.length-window;
  int first=Math.max(0,pcm.length-BYTES_PER_SECOND*3/2)&~1;
  if(end<first||window<2)return pcm.length&~1;
  long best=Long.MAX_VALUE;int split=end;
  for(int at=end;at>=first;at-=window){
   long sum=0;for(int j=at;j<at+window;j+=2)sum+=Math.abs(sample(pcm,j));
   if(sum<best){best=sum;split=(at+window/2)&~1;}
  }
  return split;
 }
}

package ru.nanospora.evashadow2;
import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.database.Cursor;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.security.*;
import org.apache.commons.compress.archivers.tar.*;
import org.apache.commons.compress.compressors.bzip2.*;

final class LocalSpeech {
 static final int RATE=16000;
 enum Model {
  GIGA("GigaAM v3","gigaam-v3","sherpa-onnx-nemo-ctc-giga-am-v3-russian-2025-12-16",64,
   new String[]{"model.int8.onnx","tokens.txt"},
   new long[]{224721476L,196L},
   new String[]{"f86ebfa0429ced91be6054fc344827e9c6c2572f3c318416cd974b06f66437ec","17cc514451bcceac9c280068c71502f8448f99e9fb1456b8d0761651fd0392f2"}),
  WHISPER("Whisper Tiny","whisper-tiny","sherpa-onnx-whisper-tiny",80,
   new String[]{"tiny-encoder.int8.onnx","tiny-decoder.int8.onnx","tiny-tokens.txt"},
   new long[]{12937772L,89855401L,816730L},
   new String[]{"d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434","d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925","b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"}),
  GIGA_PUNCT("GigaAM v3 · с пунктуацией","gigaam-v3-punct","sherpa-onnx-nemo-transducer-punct-giga-am-v3-russian-2025-12-16",64,
   new String[]{"encoder.int8.onnx","decoder.onnx","joiner.onnx","tokens.txt"},
   new long[]{224570820L,4600132L,2712896L,13354L},
   new String[]{"369f35a71bf288d3b8e0391fabd8dba5f2314088d440bca474056b7b4b6e66bf","38fc7475443ea2a26f63211ca350f73ac50fff824ab7a3876ee2bd610c53bbc4","602ff7017a93311aad34df1437c8d7f49911353c13d6eae7a6ee7b041339465c","39abae20e692998290c574e606f11a9edef2902a1995463fcff63d1490cf22b7"}),
  GIGA4("GigaAM v4 · русский и английский","gigaam-v4-ru-en","sherpa-onnx-nemo-ctc-gigaam-v4-ru-en-int8",64,
   new String[]{"model.int8.onnx","tokens.txt"},
   new long[]{240292346L,841L},
   new String[]{"17667dcd9f5244a6b58fed7c15882e287ae883b609a03b6b6c2485e7e45560ac","4d2eff5a043cc91a9b42a58640acffd9081465067c300250dd261828b0cb6e86"});
  final String label,dir,asset;final int features;final String[] names,hashes;final long[] sizes;
  Model(String l,String d,String a,int f,String[] n,long[] s,String[] h){label=l;dir=d;asset=a;features=f;names=n;sizes=s;hashes=h;}
  long archiveSize(){
   return switch(this){case GIGA->163286197L;case WHISPER->116204861L;case GIGA_PUNCT->170197019L;case GIGA4->160261337L;};
  }
  String archiveHash(){
   return switch(this){
    case GIGA->"e1291d704460cab4a01716081170c86c12f6b15338a1534f71cc5956922adb52";
    case WHISPER->"c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1";
    case GIGA_PUNCT->"f9620a0099019c6afcee26525ef9ed3297fa50dd5691c1902af0c948fc1a470b";
    case GIGA4->"6191bd6a3f666b4cdeb449d7629b08875de0aaf40afd512426fc27a31b3d064e";
   };
  }
  long installedSize(){long total=0;for(long size:sizes)total+=size;return total;}
  String description(){
   return switch(this){
    case GIGA->"Русские команды и простой текст. Модель не расставляет знаки препинания.";
    case WHISPER->"Компактный вариант распознавания. Команды можно проверить перед выполнением.";
    case GIGA_PUNCT->"Русская диктовка с заглавными буквами и пунктуацией. Работает без интернета.";
    case GIGA4->"Офлайн-диктовка на русском и английском с заглавными буквами и пунктуацией. Не требует сервера.";
   };
  }
  String url(){return (this==GIGA4?"https://github.com/AndyShaman/BYDMate/releases/download/asr-gigaam-v4/":"https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/")+asset+".tar.bz2";}
 }
 private static final Object BUNDLE_LOCK=new Object();
 private static final String BUNDLE_ASSET="assets/sherpa-onnx-nemo-ctc-gigaam-v4-ru-en-int8/";
 static Model defaultModel(){return BuildConfig.BUNDLED_GIGA4?Model.GIGA4:Model.GIGA;}
 static boolean bundled(Model m){return BuildConfig.BUNDLED_GIGA4&&m==Model.GIGA4;}
 private final String apkPath;
 private final File root;
 private final Context app;
 private boolean loadedFromBag;
 private Model failedShared;
 private long retrySharedAt;
 private Model loaded;
 private OfflineRecognizer engine;
 LocalSpeech(Context c){app=c.getApplicationContext();root=c.getNoBackupFilesDir();apkPath=c.getApplicationInfo().sourceDir;}
 private File dir(Model m){return new File(root,m.dir);}
 boolean loadedFromBag(){return engine!=null&&loadedFromBag;}
 boolean ready(Model m){return sharedReady(m)||localReady(m);}
 boolean sharedReady(Model m){return m!=null&&EvaBagModels.ready(app,true).contains(m.dir);}
 Model bagDefault(){
  var ready=EvaBagModels.ready(app,true);
  for(var m:ModelOnboarding.CATALOG)if(ready.contains(m.dir))return m;
  return null;
 }
 Model nearestModel(String saved){
  Model explicit=ModelOnboarding.read(saved);
  if(explicit!=null)return explicit;
  var shared=bagDefault();
  return shared==null?defaultModel():shared;
 }
 boolean localReady(Model m){return m!=null&&(bundled(m)||installed(m));}
 private boolean installed(Model m){
  if(!new File(dir(m),"ready").isFile())return false;
  for(int i=0;i<m.names.length;i++)if(file(m,i).length()!=m.sizes[i])return false;
  return true;
 }
 private File file(Model m,int i){return new File(dir(m),m.names[i]);}
 synchronized void install(Context c,Uri tree,Model m)throws Exception {
  if(localReady(m))return;
  File dir=dir(m);
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать папку");
  var resolver=c.getContentResolver();
  var children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
  Uri[] docs=new Uri[m.names.length];
  try(Cursor cur=resolver.query(children,new String[]{"document_id","_display_name"},null,null,null)){
   if(cur==null)throw new IOException("Папка недоступна");
   while(cur.moveToNext())for(int i=0;i<m.names.length;i++)if(m.names[i].equals(cur.getString(1)))docs[i]=DocumentsContract.buildDocumentUriUsingTree(tree,cur.getString(0));
  }
  for(int i=0;i<docs.length;i++)if(docs[i]==null)throw new IOException("В папке не найден «"+m.names[i]+"».");
  for(int i=0;i<m.names.length;i++){
   File tmp=new File(dir,m.names[i]+".part");
   try{
    MessageDigest digest=MessageDigest.getInstance("SHA-256");long n=0;
    try(InputStream input=resolver.openInputStream(docs[i]); FileOutputStream out=new FileOutputStream(tmp)){
     if(input==null)throw new IOException("Не удалось открыть «"+m.names[i]+"»");
     byte[] b=new byte[128*1024];int k;
     while((k=input.read(b))!=-1){n+=k;if(n>m.sizes[i])throw new IOException("Не та версия файла «"+m.names[i]+"»");digest.update(b,0,k);out.write(b,0,k);}
     out.getFD().sync();
    }
    if(n!=m.sizes[i]||!hex(digest.digest()).equals(m.hashes[i]))throw new IOException("Не совпала контрольная сумма «"+m.names[i]+"»");
    java.nio.file.Files.move(tmp.toPath(),file(m,i).toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
   }finally{if(tmp.isFile())tmp.delete();}
  }
  if(!new File(dir,"ready").createNewFile()&&!localReady(m))throw new IOException("Не удалось сохранить модель");
 }
 /** Model blobs come only from the pinned release. Archive names never become output paths. */
 synchronized void installArchive(Context c,Uri uri,Model m)throws Exception {
  if(localReady(m))return;
  File dir=dir(m);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать папку модели.");
  File archive=new File(dir,"verified-archive.part");
  try{
   MessageDigest sha=MessageDigest.getInstance("SHA-256");long n=0;
   try(InputStream in=c.getContentResolver().openInputStream(uri); FileOutputStream out=new FileOutputStream(archive)){
    if(in==null)throw new IOException("Архив не открывается.");
    byte[] b=new byte[128*1024];int k;
    while((k=in.read(b))!=-1){n+=k;if(n>m.archiveSize())throw new IOException("Архив не той версии.");sha.update(b,0,k);out.write(b,0,k);}
   }
   if(n!=m.archiveSize()||!hex(sha.digest()).equals(m.archiveHash()))throw new IOException("Архив не прошёл проверку. Скачай заново.");
   try(InputStream input=new FileInputStream(archive)){unpackVerified(input,m);}
  }finally{archive.delete();}
 }
 private void unpackVerified(InputStream input,Model m)throws Exception {
   boolean[] found=new boolean[m.names.length];int left=found.length;
   try(TarArchiveInputStream tar=new TarArchiveInputStream(new BZip2CompressorInputStream(new BufferedInputStream(input,128*1024)))){
    TarArchiveEntry ent;
    while(left>0&&(ent=tar.getNextEntry())!=null){
     if(!ent.isFile()||ent.isSymbolicLink()||ent.isLink())continue;
     String path=ent.getName(),name=path.substring(path.lastIndexOf('/')+1);
     for(int i=0;i<m.names.length;i++)if(m.names[i].equals(name)){
      if(found[i]||ent.getSize()!=m.sizes[i])throw new IOException("Архив модели повреждён.");
      copyVerified(tar,m,i);
      found[i]=true;left--;break;
     }
    }
   }
   if(left!=0)throw new IOException("В архиве отсутствуют файлы модели.");
   if(!new File(dir(m),"ready").createNewFile()&&!installed(m))throw new IOException("Не удалось сохранить модель.");
 }
 private void prepareBundled(Model m) {
  if(!bundled(m)||installed(m))return;
  synchronized(BUNDLE_LOCK){
   if(installed(m))return;
   var folder=dir(m);
   try{
    if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Cannot create the model folder");
    // Native ZIP inflation is much faster than expanding BZip2 on a phone.
    // Read one pinned APK entry at a time; don't stage a second model archive.
    try(var apk=new java.util.zip.ZipFile(apkPath)){
     for(int i=0;i<m.names.length;i++){
      var entry=apk.getEntry(BUNDLE_ASSET+m.names[i]);
      if(entry==null||entry.getSize()!=m.sizes[i])throw new IOException("Missing bundled model part");
      try(InputStream input=apk.getInputStream(entry)){copyVerified(input,m,i);}
     }
    }
    if(!new File(folder,"ready").createNewFile()&&!installed(m))throw new IOException("Cannot mark model ready");
   }catch(Exception e){
    throw new IllegalStateException("Не удалось подготовить встроенную модель GigaAM v4. Проверьте свободное место.",e);
   }
  }
 }
 private void copyVerified(InputStream in,Model m,int i)throws Exception{
  File tmp=new File(dir(m),m.names[i]+".part");
  try{
   MessageDigest sha=MessageDigest.getInstance("SHA-256");long n=0;
   try(FileOutputStream out=new FileOutputStream(tmp)){
    byte[] b=new byte[128*1024];int k;
    while((k=in.read(b))!=-1){n+=k;if(n>m.sizes[i])throw new IOException("Размер модели неверный.");sha.update(b,0,k);out.write(b,0,k);}
    out.getFD().sync();
   }
   if(n!=m.sizes[i]||!hex(sha.digest()).equals(m.hashes[i]))throw new IOException("Не совпала контрольная сумма модели.");
   java.nio.file.Files.move(tmp.toPath(),file(m,i).toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
  }finally{if(tmp.isFile())tmp.delete();}
 }
 synchronized void delete(Model m)throws IOException {
  if(bundled(m))throw new IOException("This model is part of the current APK");
  if(loaded==m)close();
  File pack=dir(m);
  // Only remove paths named by the bundled manifest, never walk or delete unrelated files.
  java.nio.file.Files.deleteIfExists(new File(pack,"ready").toPath());
  for(String name:m.names){
   java.nio.file.Files.deleteIfExists(new File(pack,name).toPath());
   java.nio.file.Files.deleteIfExists(new File(pack,name+".part").toPath());
  }
  java.nio.file.Files.deleteIfExists(new File(pack,"verified-archive.part").toPath());
  // A pre-existing unexpected file is left alone.
  pack.delete();
 }
 private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b){s.append(Character.forDigit((v>>>4)&15,16));s.append(Character.forDigit(v&15,16));}return s.toString();}
 String decode(Model m,float[] audio){return decodeDetailed(m,audio).getText().trim();}
 void prepare(Model m){
  boolean shared=sharedReady(m)&&!(failedShared==m&&android.os.SystemClock.elapsedRealtime()<retrySharedAt&&localReady(m));
  if(engine!=null&&loaded==m&&loadedFromBag==shared)return;
  close();
  if(shared){
   var parts=new java.util.ArrayList<android.os.ParcelFileDescriptor>();
   try{
    if(app.getCacheDir().getUsableSpace()<m.installedSize()+32L*1024*1024)throw new IOException("Not enough temporary model space");
    String[] paths=new String[m.names.length];
    for(int i=0;i<m.names.length;i++){
     var fd=EvaBagModels.stageSpeech(app,m.dir,m.names[i],m.sizes[i],m.hashes[i]);
     parts.add(fd);paths[i]="/proc/self/fd/"+fd.getFd();
    }
    initialize(m,paths,true);
    failedShared=null;
    return;
   }catch(IOException|RuntimeException|LinkageError e){
    close();
    if(!localReady(m))throw new IllegalStateException("Модель из Мешочка недоступна.",e);
    failedShared=m;retrySharedAt=android.os.SystemClock.elapsedRealtime()+30_000;
   }finally{
    for(var fd:parts)try{fd.close();}catch(IOException ignored){}
   }
  }
  prepareBundled(m);
  if(!localReady(m))throw new IllegalStateException("Нет модели "+m.label);
  String[] paths=new String[m.names.length];
  for(int i=0;i<paths.length;i++)paths[i]=file(m,i).getAbsolutePath();
  initialize(m,paths,false);
 }
 private void initialize(Model m,String[] paths,boolean shared){
  var model=new OfflineModelConfig();
  if(m==Model.GIGA||m==Model.GIGA4){
   model.getNemo().setModel(paths[0]);model.setModelType("nemo_ctc");
  }else if(m==Model.GIGA_PUNCT){
   var t=model.getTransducer();
   t.setEncoder(paths[0]);t.setDecoder(paths[1]);t.setJoiner(paths[2]);model.setModelType("nemo_transducer");
  }else{
   var w=model.getWhisper();
   w.setEncoder(paths[0]);w.setDecoder(paths[1]);w.setLanguage("ru");w.setTask("transcribe");model.setModelType("whisper");
  }
  model.setTokens(paths[paths.length-1]);model.setProvider("cpu");model.setNumThreads(3);
  var config=new OfflineRecognizerConfig();config.setModelConfig(model);
  config.setFeatConfig(new FeatureConfig(RATE,m.features,0f));config.setDecodingMethod("greedy_search");
  engine=new OfflineRecognizer(null,config);loaded=m;loadedFromBag=shared;
 }
 OfflineRecognizerResult decodeDetailed(Model m,float[] audio){
  prepare(m);
  var stream=engine.createStream();
  try{stream.acceptWaveform(audio,RATE);engine.decode(stream);return engine.getResult(stream);}
  finally{stream.release();}
 }
 void close(){if(engine!=null){engine.release();engine=null;loaded=null;}}
}



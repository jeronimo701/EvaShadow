package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Set;

/** Verify the known signature-bound provider, using only ready immutable entries. */
final class EvaBagModels {
 private static final String PACKAGE="ru.nanospora.evabag", AUTHORITY=PACKAGE+".models";
 private static final String READ_PERMISSION=PACKAGE+".permission.READ_MODELS";
 private static final Uri ROOT=Uri.parse("content://"+AUTHORITY);
 private static final Uri STABLE_APK=Uri.parse("https://github.com/jeronimo701/EvaBag/releases/download/v0.1.0/EvaBag-0.1.0.apk");
 private EvaBagModels(){}
 static boolean openDownload(Context c){
  try{
   c.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,STABLE_APK)
     .addCategory(android.content.Intent.CATEGORY_BROWSABLE).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   return true;
  }catch(android.content.ActivityNotFoundException | SecurityException e){return false;}
 }
 static boolean verified(Context c){
  try {
   var pm=c.getPackageManager();
   var entry=pm.resolveContentProvider(AUTHORITY,0);
   return entry!=null&&PACKAGE.equals(entry.packageName)&&READ_PERMISSION.equals(entry.readPermission)
     &&pm.checkSignatures(c.getPackageName(),PACKAGE)==PackageManager.SIGNATURE_MATCH
     &&c.checkSelfPermission(READ_PERMISSION)==PackageManager.PERMISSION_GRANTED;
  }catch(RuntimeException e){return false;}
 }
 static boolean openBag(Context c){
  if(!verified(c))return false;
  try{
   var intent=c.getPackageManager().getLaunchIntentForPackage(PACKAGE);
   if(intent==null)return false;
   c.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   return true;
  }catch(RuntimeException e){return false;}
 }
 static Set<String> ready(Context c,boolean speech){
  if(!verified(c))return Set.of();
  try {
   var response=c.getContentResolver().call(ROOT,speech?"list_ready_speech_v1":"list_ready_llm_v1",null,null);
   var ids=response==null?null:response.getStringArrayList("ready_ids");
   if(ids!=null&&ids.size()<=30)return Set.copyOf(ids);
  }catch(RuntimeException e){/* Local models are still available. */}
  return Set.of();
 }
 static ParcelFileDescriptor open(Context c,String id,String part,long bytes)throws IOException{
  if(!verified(c))throw new FileNotFoundException("Eva Bag provider unavailable");
  var uri=ROOT.buildUpon().appendPath("v1").appendPath(id).appendPath(part).build();
  var fd=c.getContentResolver().openFileDescriptor(uri,"r");
  if(fd!=null){
   if(fd.getStatSize()==bytes)return fd;
   fd.close();
  }
  throw new FileNotFoundException("Invalid shared model component");
 }
 /** sherpa reopens files by path; temporary isolated files are unlinked before copy. */
 static ParcelFileDescriptor stageSpeech(Context c,String id,String part,long bytes,String sha)throws IOException{
  try(var source=open(c,id,part,bytes)){
   var temporary=File.createTempFile("eva-asr-init-",".part",c.getCacheDir());
   try{
    var output=ParcelFileDescriptor.open(temporary,ParcelFileDescriptor.MODE_READ_WRITE);
    boolean ready=false;
    try{
     Files.delete(temporary.toPath());
     var hash=MessageDigest.getInstance("SHA-256");
     try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(source.getFileDescriptor()));
       var out=new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(output.getFileDescriptor()))){
      byte[] buffer=new byte[256*1024];
      long size=0;
      for(int n;(n=in.read(buffer))!=-1;){
       if(n==0)continue;
       size+=n;
       if(size>bytes)throw new IOException("Unexpected shared model length");
       hash.update(buffer,0,n);out.write(buffer,0,n);
      }
      if(size!=bytes||!sha.equals(hex(hash.digest())))throw new IOException("Shared speech model integrity mismatch");
     }
     ready=true;return output;
    }catch(java.security.NoSuchAlgorithmException broken){
     throw new IOException("SHA-256 unavailable",broken);
    }finally{if(!ready)output.close();}
   }finally{Files.deleteIfExists(temporary.toPath());}
  }
 }
 private static String hex(byte[] value){
  var result=new StringBuilder(value.length*2);
  for(byte b:value)result.append(Character.forDigit((b>>>4)&15,16)).append(Character.forDigit(b&15,16));
  return result.toString();
 }
}

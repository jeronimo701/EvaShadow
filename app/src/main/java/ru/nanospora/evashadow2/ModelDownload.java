package ru.nanospora.evashadow2;
import android.app.DownloadManager;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import java.io.*;
import java.util.UUID;

final class ModelDownload {
 record State(int status, int reason, long bytes, long total) {}
 private final DownloadManager manager;
 private final Context app;
 ModelDownload(Context c){app=c.getApplicationContext();manager=app.getSystemService(DownloadManager.class);}
 long start(LocalSpeech.Model model, boolean mobile){
  if(manager==null)throw new IllegalStateException("Нет системного загрузчика.");
  DownloadManager.Request q=new DownloadManager.Request(Uri.parse(model.url()))
   .setTitle("Тень Евы · "+model.label)
   .setDescription("Модель для работы без интернета")
   .setMimeType("application/x-bzip2")
   .setAllowedOverMetered(mobile).setAllowedOverRoaming(false)
   .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
   .setDestinationInExternalFilesDir(app,Environment.DIRECTORY_DOWNLOADS,model.dir+"-"+UUID.randomUUID()+".tar.bz2");
  if(!mobile)q.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI);
  return manager.enqueue(q);
 }
 State query(long id){
  try(Cursor c=manager.query(new DownloadManager.Query().setFilterById(id))){
   if(c==null||!c.moveToFirst())return null;
   return new State(c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)),
    c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)));
  }
 }
 Uri uri(long id){return manager.getUriForDownloadedFile(id);}
 void remove(long id){try{manager.remove(id);}catch(RuntimeException ignored){}}
 static String explanation(State s){
  if(s==null)return "Загрузка не найдена. Попробуй ещё раз.";
  if(s.status()==DownloadManager.STATUS_PAUSED){
   if(s.reason()==DownloadManager.PAUSED_QUEUED_FOR_WIFI)return "Жду Wi-Fi. Можно отменить и разрешить мобильную сеть.";
   if(s.reason()==DownloadManager.PAUSED_WAITING_FOR_NETWORK)return "Жду подключения к интернету.";
   return "Загрузка приостановлена. Продолжу, когда Android восстановит соединение.";
  }
  if(s.reason()==DownloadManager.ERROR_INSUFFICIENT_SPACE)return "Не хватает места. Освободи место и попробуй снова.";
  return "Не удалось скачать модель. Проверь интернет, попробуй ещё раз или подключи готовый архив.";
 }
}


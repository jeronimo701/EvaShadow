package ru.nanospora.evashadow2;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.OperationCanceledException;
import android.os.Process;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Bounded, explicitly started, local-only metadata index. No scans on boot. */
public final class MediaCatalogService extends Service {
    private static final int ID=9475;
    private static final String CHANNEL="media_catalog";
    private static final Handler MAIN=new Handler(Looper.getMainLooper());
    private static volatile Snapshot snapshot;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private CancellationSignal active;
    private int generation;
    private int percent;
    private static volatile java.util.Map<MediaSourceIndex.Group,MediaSourceIndex.Work> groups=java.util.Map.of();
    static MediaSourceIndex.Work work(MediaSourceIndex.Stamp stamp,MediaSourceIndex.Group group){
        return current(stamp)==null?null:groups.get(group);
    }
    private NotificationManager notifications;

    record Snapshot(MediaSourceIndex.Stamp stamp,MediaSourceIndex.Catalog catalog,String status,boolean running){}
    static Snapshot current(MediaSourceIndex.Stamp stamp){
        var current=snapshot;return current!=null&&current.stamp().equals(stamp)?current:null;
    }
    static void invalidate(){snapshot=null;groups=java.util.Map.of();}

    static boolean begin(Context activity,MediaSourceIndex.Stamp stamp){
        groups=java.util.Map.of();snapshot=new Snapshot(stamp,null,"Готовлю каталог…",true);
        try{
            activity.startForegroundService(new Intent(activity,MediaCatalogService.class));
            return true;
        }catch(RuntimeException denied){
            snapshot=new Snapshot(stamp,null,"Фоновый запуск недоступен. Обнови каталог.",false);return false;
        }
    }

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(active!=null)active.cancel();
        int job=++generation;percent=0;
        notifications=getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"Индексация файлов",NotificationManager.IMPORTANCE_LOW));
        try{startForeground(ID,notification("Готовлю каталог…"));}
        catch(RuntimeException unavailable){
            var prior=snapshot;
            if(prior!=null)snapshot=new Snapshot(prior.stamp(),null,"Фоновый запуск недоступен. Обнови каталог.",false);
            stopSelf(startId);return START_NOT_STICKY;
        }
        var index=new MediaSourceIndex(this,
            status->MAIN.post(()->publishProgress(job,status,-1)),
            progress->MAIN.post(()->publishProgress(job,"Индексирую выбранные папки…",progress)));
        var stamp=index.stamp();
        active=new CancellationSignal();var token=active;
        groups=java.util.Map.of();snapshot=new Snapshot(stamp,null,"Готовлю каталог…",true);
        worker.execute(()->{
            try{
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                var catalog=index.catalog(stamp.settings(),token,work->MAIN.post(()->{
                    if(job!=generation||token.isCanceled())return;
                    var next=new java.util.EnumMap<MediaSourceIndex.Group,MediaSourceIndex.Work>(MediaSourceIndex.Group.class);
                    next.putAll(groups);next.put(work.group(),work);groups=java.util.Map.copyOf(next);
                }));
                MAIN.post(()->{
                    if(job!=generation||token.isCanceled())return;
                    if(!stamp.equals(index.stamp())){
                        finishJob(startId,stamp,null,"Источники или разрешения изменились. Обнови каталог.");
                    }else{
                        finishJob(startId,stamp,catalog,null);
                    }
                });
            }catch(OperationCanceledException stopped){/* New selection or service timeout. */}
            catch(RuntimeException failure){
                MAIN.post(()->{if(job==generation&&!token.isCanceled())
                    finishJob(startId,stamp,null,"Не удалось построить каталог. Попробуй обновить.");});
            }
        });
        return START_NOT_STICKY;
    }
    private void publishProgress(int job,String status,int value){
        if(job!=generation||active==null||active.isCanceled())return;
        var current=snapshot;
        if(current==null||!current.running())return;
        if(value>=0)percent=Math.max(percent,Math.min(99,value));
        snapshot=new Snapshot(current.stamp(),null,status+" "+percent+"%",true);
        notifications.notify(ID,notification(status));
    }
    private void finishJob(int startId,MediaSourceIndex.Stamp stamp,MediaSourceIndex.Catalog catalog,String error){
        active=null;
        snapshot=new Snapshot(stamp,catalog,error,false);
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf(startId);
    }
    private Notification notification(String status){
        var launch=PendingIntent.getActivity(this,ID,new Intent(this,MediaSourceActivity.class),
            PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("Каталог файлов").setContentText(status+" "+percent+"%")
            .setContentIntent(launch).setOnlyAlertOnce(true).setOngoing(true)
            .setProgress(100,percent,false).build();
    }
    @Override public void onTimeout(int startId,int type){
        var current=snapshot;
        if(active!=null)active.cancel();generation++;
        if(current!=null&&current.running())snapshot=new Snapshot(current.stamp(),null,"Индексация остановлена Android. Обнови каталог.",false);
        stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(startId);
    }
    @Override public void onDestroy(){
        if(active!=null){active.cancel(); var current=snapshot;
            if(current!=null&&current.running())snapshot=new Snapshot(current.stamp(),null,"Индексация остановлена. Обнови каталог.",false);}
        generation++;worker.shutdownNow();super.onDestroy();
    }
    @Override public IBinder onBind(Intent ignored){return null;}
}

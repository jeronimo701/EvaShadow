package ru.nanospora.evashadow2;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;

/** Keeps an explicitly initiated local import visible while the library is in the background. */
public final class PersonalIndexService extends Service {
    private static final String CHANNEL="personal_index";
    private static final int RUNNING=9481, COMPLETE=9482;
    private PersonalIndex index;
    private NotificationManager notifications;
    private long updated;
    private String lastState="";
    private int highestPercent;
    private boolean finished;
    private final Runnable listener=this::refresh;

    static void begin(Context context){
        try{
            Intent intent=new Intent(context,PersonalIndexService.class);
            if(Build.VERSION.SDK_INT>=26)context.startForegroundService(intent);
            else context.startService(intent);
        }catch(IllegalStateException | SecurityException unavailable){
            // Foreground start can be blocked by Android; the in-app status still works.
        }
    }

    @Override public int onStartCommand(Intent ignored,int flags,int startId){
        finished=false;highestPercent=0;updated=0;lastState="";
        notifications=getSystemService(NotificationManager.class);
        if(Build.VERSION.SDK_INT>=26){
            var channel=new NotificationChannel(CHANNEL,"Индексация документов",NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Ход импорта и обновления личной базы");
            channel.setShowBadge(false);
            notifications.createNotificationChannel(channel);
        }
        try{
            startForeground(RUNNING,make("Подготовка…",-1,true));
        }catch(IllegalStateException | SecurityException unavailable){
            stopSelf(startId);return START_NOT_STICKY;
        }
        notifications.cancel(COMPLETE);
        if(index==null){index=PersonalIndex.get(this);index.addListener(listener);}
        refresh();
        return START_NOT_STICKY;
    }

    private Notification make(String detail,int percent,boolean running){
        var open=new Intent(this,PersonalLibraryActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        var tap=PendingIntent.getActivity(this,RUNNING,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        var builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle(running?"Личная база: индексация":"Личная база: импорт завершён")
            .setContentText(detail).setContentIntent(tap).setOngoing(running).setAutoCancel(!running)
            .setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setShowWhen(false);
        if(running&&Build.VERSION.SDK_INT>=31)builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        if(running)builder.setProgress(100,Math.max(0,percent),percent<0);
        return builder.build();
    }

    private void refresh(){
        if(finished||index==null)return;
        if(!index.importing()){
            finished=true;
            stopForeground(STOP_FOREGROUND_REMOVE);
            String caption=index.lastImportCaption();
            if(caption!=null&&notifications.areNotificationsEnabled()){
                var note=make(caption,-1,false);
                try{notifications.notify(COMPLETE,note);}catch(SecurityException ignored){}
            }
            stopSelf();return;
        }
        var p=index.progress();
        boolean building=index.preparingImportedIndex();
        int percent=p.total()>0?Math.min(99,building?90+9*p.done()/p.total():90*p.done()/p.total()):building?90:-1;
        if(percent>=0){highestPercent=Math.max(percent,highestPercent);percent=highestPercent;}
        String state=p.state();
        String detail=switch(state){
            case "pdf_hot","hot"->"Пауза: телефон нагрелся";
            case "pdf_voice","voice"->"Пауза на время диктовки";
            case "pdf_paused","paused"->"Индексация на паузе";
            default->building?"Обновляем поиск":p.total()>0?"Читаем PDF, страница "+p.done()+" из "+p.total():"Подготовка файла…";
        };
        long now=SystemClock.elapsedRealtime();
        if(state.equals(lastState)&&now-updated<750)return;
        updated=now;lastState=state;
        if(percent>=0)detail+=" · около "+percent+"%";
        try{notifications.notify(RUNNING,make(detail,percent,true));}catch(SecurityException ignored){}
    }

    @Override public void onTimeout(int startId,int fgsType){
        finished=true;stopForeground(STOP_FOREGROUND_REMOVE);stopSelf(startId);
    }

    @Override public void onDestroy(){
        if(index!=null)index.removeListener(listener);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent){return null;}
}

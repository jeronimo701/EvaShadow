package ru.nanospora.evashadow2;

import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

/** Runs only during user-initiated capture. Never starts recording by itself. */
public final class DictationMicService extends Service {
    static final String TOKEN = "dictationToken";
    private static final String CANCEL = "ru.nanospora.evashadow2.CANCEL_DICTATION";
    private static final String CHANNEL = "manual-dictation";
    private static final int NOTICE = 714;
    private static DictationMicService live;
    private long active;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && CANCEL.equals(intent.getAction())) {
            if (active > 0) DictationOverlayService.micCancelled(active);
            else stopSelfResult(startId);
            return START_NOT_STICKY;
        }
        long token = intent == null ? 0 : intent.getLongExtra(TOKEN, 0);
        boolean valid = DictationOverlayService.awaitingMic(token)
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        // A service created with startForegroundService must promote even if a cancellation
        // raced with delivery, then can synchronously tear down without opening the microphone.
        try {
            NotificationManager nm = getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Ручная диктовка", NotificationManager.IMPORTANCE_LOW));
            PendingIntent cancel = PendingIntent.getService(this, 0,
                    new Intent(this, getClass()).setAction(CANCEL),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.shadow_face)
                    .setContentTitle("Тень Евы: ручная диктовка").setContentText("Нажми × у феи или отмени запись здесь.")
                    .setOnlyAlertOnce(true).setOngoing(true).setVisibility(Notification.VISIBILITY_SECRET)
                    .addAction(new Notification.Action.Builder(null, "Отменить запись", cancel).build()).build();
            startForeground(NOTICE, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            if (valid) {
                live = this;
                active = token;
                DictationOverlayService.micReady(token);
            } else {
                DictationOverlayService.micError(token);
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelfResult(startId);
            }
        } catch (RuntimeException e) {
            DictationOverlayService.micPromotionRejected(token);
            stopSelfResult(startId);
        }
        return START_NOT_STICKY;
    }

    static void stopFor(long token) {
        DictationMicService s = live;
        if (s == null || token == 0 || s.active != token) return;
        live = null;
        s.active = 0;
        s.stopForeground(STOP_FOREGROUND_REMOVE);
        s.stopSelf();
    }

    @Override public void onDestroy() {
        if (live == this) live = null;
        if (active > 0) DictationOverlayService.micCancelled(active);
        active = 0;
        super.onDestroy();
    }
}

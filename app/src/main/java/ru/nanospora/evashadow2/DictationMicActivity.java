package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;

/** Visible, gesture-triggered bridge that grants a typed foreground recording lifecycle. */
public final class DictationMicActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean started;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        setContentView(new android.widget.FrameLayout(this));
    }
    @Override public void onPostResume() {
        super.onPostResume();
        if (started) return;
        started = true;
        long token = getIntent().getLongExtra(DictationMicService.TOKEN, 0);
        ui.postDelayed(() -> {
            if (isFinishing() || !DictationOverlayService.awaitingMic(token)) { finish(); return; }
            try {
                startForegroundService(new Intent(this, DictationMicService.class)
                        .putExtra(DictationMicService.TOKEN, token));
            } catch (RuntimeException e) {
                DictationOverlayService.micError(token);
            }
            ui.postDelayed(this::finish, 140);
        }, 90);
    }
    @Override protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}

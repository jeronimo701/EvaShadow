package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/** Signature-protected, UI-only entry to the host app's common model manager. */
public final class KeyboardModelSettingsActivity extends Activity {
    private static final String TICKET = "ru.nanospora.evashadow2.internalModelSettingsTicket";
    private static final AtomicReference<String> PENDING = new AtomicReference<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            finish();
            return;
        }
        String ticket = UUID.randomUUID().toString();
        PENDING.set(ticket);
        try {
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(TICKET, ticket));
        } catch (RuntimeException ignored) {
            PENDING.compareAndSet(ticket, null);
        } finally {
            finish();
        }
    }

    static boolean consume(Intent intent) {
        String expected = PENDING.get();
        return expected != null && intent != null && expected.equals(intent.getStringExtra(TICKET))
                && PENDING.compareAndSet(expected, null);
    }
}

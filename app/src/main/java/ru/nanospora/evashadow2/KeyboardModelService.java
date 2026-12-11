package ru.nanospora.evashadow2;

import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.os.RemoteException;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Explicit, local, one-shot model requests from the separately installed Fairy keyboard. */
public final class KeyboardModelService extends Service {
    static final String CLIENT = "ru.nanospora.fairykeyboard";
    static final int ASR = 1, STYLE = 2, TRANSLATE = 3, CANCEL = 4, REMEMBER = 5, READINESS = 6, RESULT = 100;
    private static final int MAX_TEXT = 8000, MAX_NOTE = 4000;
    private static final java.util.regex.Pattern NOTE_ID =
            java.util.regex.Pattern.compile("[0-9]{13}-[a-f0-9]{32}");
    private static final int RATE = LocalSpeech.RATE;
    private static final int CHUNK = 10 * RATE * 2;
    private static final long MAX_AUDIO = 120L * RATE * 2;
    private static final long READ_IDLE_MS = 10_000;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Messenger endpoint = new Messenger(new Handler(Looper.getMainLooper(), this::receive));
    private final ExecutorService speechWork = Executors.newSingleThreadExecutor();
    private Job active;

    @Override public IBinder onBind(Intent intent) { return endpoint.getBinder(); }
    @Override public boolean onUnbind(Intent intent) {
        stop(active);
        return false;
    }
    @Override public void onDestroy() {
        stop(active);
        speechWork.shutdownNow();
        super.onDestroy();
    }

    private boolean trusted(int uid) {
        if (uid < 0 || uid == Process.myUid()) return false;
        var pm = getPackageManager();
        if (pm.checkSignatures(uid, Process.myUid()) != PackageManager.SIGNATURE_MATCH) return false;
        String[] packages = pm.getPackagesForUid(uid);
        return packages != null && packages.length == 1 && CLIENT.equals(packages[0]);
    }

    private boolean receive(Message msg) {
        ParcelFileDescriptor audio = null;
        Job accepted = null;
        try {
            Bundle data = msg.getData();
            // Messenger sets sendingUid on the incoming Binder transaction; never trust a payload identity.
            boolean authorized = trusted(msg.sendingUid);
            audio = data.getParcelable("pcm", ParcelFileDescriptor.class);
            if (!authorized) return true;
            String id = data.getString("id");
            if (id == null || id.isBlank() || id.length() > 96) return true;
            if (msg.what == CANCEL) {
                if (active != null && active.uid == msg.sendingUid && active.id.equals(id)
                        && (msg.replyTo == null || active.callback.getBinder().equals(msg.replyTo.getBinder())))
                    stop(active);
                return true;
            }
            Messenger callback = msg.replyTo;
            if (callback == null) return true;
            if (msg.what == READINESS) {
                if (audio != null) {
                    reply(callback, id, "invalid", "");
                    return true;
                }
                var engine = new LocalSpeech(this);
                try {
                    Bundle flags = new Bundle();
                    flags.putBoolean("asr", engine.ready(selectedModel()));
                    flags.putBoolean("textModel", DictationPolish.editorModelInstalled(this));
                    reply(callback, id, "ok", "", flags);
                } finally {
                    engine.close();
                }
                return true;
            }
            if (active != null) {
                reply(callback, id, "busy", "");
                return true;
            }
            String source = data.getString("text"), option = data.getString("option");
            boolean validText = source != null && !source.isBlank() && source.length() <= MAX_TEXT;
            final int operation = msg.what;
            if ((operation == ASR && audio == null)
                    || ((operation == STYLE || operation == TRANSLATE)
                        && (audio != null || !validText || option == null || option.length() > 32))
                    || (operation == REMEMBER
                        && (audio != null || !validText || source.length() > MAX_NOTE
                            || option == null || option.length() != 46 || !NOTE_ID.matcher(option).matches()))
                    || (operation != ASR && operation != STYLE && operation != TRANSLATE && operation != REMEMBER)) {
                reply(callback, id, "invalid", "");
                return true;
            }
            final DictationPolish.Mode mode;
            final DictationTranslation.Direction direction;
            try {
                mode = operation == STYLE ? DictationPolish.Mode.valueOf(option) : null;
                direction = operation == TRANSLATE ? DictationTranslation.Direction.valueOf(option) : null;
            } catch (IllegalArgumentException e) {
                reply(callback, id, "invalid", "");
                return true;
            }
            Job job = new Job(id, msg.sendingUid, callback);
            callback.getBinder().linkToDeath(job, 0);
            active = job;
            accepted = job;
            if (operation == ASR) {
                job.audio = audio;
                audio = null;
                speechWork.execute(() -> decode(job));
            } else if (operation == STYLE) {
                var work = DictationPolish.start(this, mode, source, true, result -> {
                    var status = switch (result.state()) {
                        case LOCAL, DONE -> "ok";
                        case ORIGINAL, SAME, FILTERED -> "unchanged";
                        case TOO_LONG -> "invalid";
                        case MODEL_MISSING, MODEL_UNAVAILABLE, MEMORY_LOW -> "unavailable";
                        case BUSY -> "busy";
                        default -> "failed";
                    };
                    complete(job, status, status.equals("ok") ? result.text() : source);
                });
                job.cancelText = work::cancel;
            } else if (operation == REMEMBER) {
                speechWork.execute(() -> {
                    if (job.cancelled) return;
                    var result = QuickNoteBridge.save(this, source, option);
                    var status = switch (result) {
                        case SAVED -> "ok";
                        case UPDATE_NOTEBOOK, STOPPED, UNTRUSTED -> "unavailable";
                        case TOO_LONG -> "invalid";
                        case FAILED -> "failed";
                    };
                    ui.post(() -> complete(job, status, ""));
                });
            } else {
                var work = DictationTranslation.start(this, direction, source, result -> {
                    var status = switch (result.status()) {
                        case DONE -> "ok";
                        case MODEL_MISSING -> "unavailable";
                        case INVALID -> "invalid";
                        default -> "failed";
                    };
                    complete(job, status, result.text());
                });
                job.cancelText = work::cancel;
            }
        } catch (RemoteException ignored) {
            // Dead client callback.
        } catch (RuntimeException ignored) {
            if (accepted != null) complete(accepted, "failed", "");
        } finally {
            close(audio);
        }
        return true;
    }

    private void decode(Job job) {
        String status = "failed", value = "";
        var model = selectedModel();
        try (var input = new ParcelFileDescriptor.AutoCloseInputStream(job.audio)) {
            if (job.cancelled) return;
            var engine = new LocalSpeech(this);
            try {
                if (!engine.ready(model)) {
                    status = "unavailable";
                } else {
                    var poll = new StructPollfd();
                    poll.fd = job.audio.getFileDescriptor();
                    poll.events = (short) OsConstants.POLLIN;
                    StructPollfd[] polls = {poll};
                    byte[] block = new byte[CHUNK];
                    long total = 0, lastRead = SystemClock.elapsedRealtime();
                    int filled = 0;
                    var output = new StringBuilder();
                    while (!job.cancelled) {
                        if (Os.poll(polls, 250) == 0) {
                            if (SystemClock.elapsedRealtime() - lastRead >= READ_IDLE_MS) throw new BadAudio();
                            continue;
                        }
                        int n = input.read(block, filled, block.length - filled);
                        if (n < 0) break;
                        if (n == 0) continue;
                        lastRead = SystemClock.elapsedRealtime();
                        total += n;
                        if (total > MAX_AUDIO) throw new BadAudio();
                        filled += n;
                        if (filled == block.length) {
                            int split = NoteRecognitionService.cut(block);
                            append(engine, model, block, split, output);
                            filled -= split;
                            System.arraycopy(block, split, block, 0, filled);
                        }
                    }
                    if (job.cancelled) return;
                    if (total == 0 || (total & 1) != 0) throw new BadAudio();
                    if (filled != 0) append(engine, model, block, filled, output);
                    value = output.toString();
                    status = value.isBlank() ? "unchanged" : "ok";
                }
            } finally {
                engine.close();
            }
        } catch (BadAudio e) {
            status = "invalid";
        } catch (Exception | LinkageError ignored) {
            // Never log dictated audio, editor content, or model output.
        }
        if (!job.cancelled) {
            final String resultStatus = status, resultText = value;
            ui.post(() -> complete(job, resultStatus, resultText));
        }
    }

    private static void append(LocalSpeech engine, LocalSpeech.Model model, byte[] pcm, int count,
                               StringBuilder output) throws BadAudio {
        float[] samples = new float[count / 2];
        boolean hasSignal = false;
        for (int i = 0, j = 0; i < samples.length; i++, j += 2) {
            short s = (short) ((pcm[j] & 255) | (pcm[j + 1] << 8));
            hasSignal |= s != 0;
            samples[i] = s / 32768f;
        }
        if (!hasSignal) return;
        String part = engine.decode(model, samples);
        if (part.isBlank()) return;
        if (output.length() + part.length() + 1 > MAX_TEXT) throw new BadAudio();
        if (output.length() > 0) output.append(' ');
        output.append(part);
    }

    private LocalSpeech.Model selectedModel() {
        try {
            String name = getSharedPreferences(DictationAppearance.PREFS, MODE_PRIVATE)
                    .getString("engine",null);
            return new LocalSpeech(this).nearestModel(name);
        } catch (IllegalArgumentException | ClassCastException e) {
            return new LocalSpeech(this).nearestModel(null);
        }
    }

    private void stop(Job job) {
        if (job == null || active != job) return;
        active = null;
        job.cancelled = true;
        close(job.audio);
        if (job.cancelText != null) job.cancelText.run();
        try { job.callback.getBinder().unlinkToDeath(job, 0); } catch (RuntimeException ignored) {}
    }

    private void complete(Job job, String status, String text) {
        if (active != job || job.cancelled) return;
        stop(job);
        reply(job.callback, job.id, status,
                (status.equals("ok") || status.equals("unchanged")) && text != null ? text : "");
    }

    private static void reply(Messenger callback, String id, String status, String text) {
        reply(callback, id, status, text, new Bundle());
    }

    private static void reply(Messenger callback, String id, String status, String text, Bundle data) {
        data.putString("id", id);
        data.putString("status", status);
        data.putString("text", text);
        Message result = Message.obtain(null, RESULT);
        result.setData(data);
        try { callback.send(result); } catch (RemoteException ignored) {}
    }

    private static void close(ParcelFileDescriptor fd) {
        try { if (fd != null) fd.close(); } catch (IOException ignored) {}
    }

    private static final class BadAudio extends IOException {}

    private final class Job implements IBinder.DeathRecipient {
        final String id;
        final int uid;
        final Messenger callback;
        volatile boolean cancelled;
        ParcelFileDescriptor audio;
        Runnable cancelText;
        Job(String id, int uid, Messenger callback) { this.id = id; this.uid = uid; this.callback = callback; }
        @Override public void binderDied() { ui.post(() -> stop(this)); }
    }
}

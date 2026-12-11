package ru.nanospora.evashadow2;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Foreground, opt-in TTS for fixed app responses. All public calls belong to the main thread.
 * Only explicitly verified, already installed Russian offline voices are used.
 */
final class OfflineVoice {
    enum State { INITIALIZING, READY, NO_OFFLINE_RUSSIAN, FAILED }

    private final Handler main = new Handler(Looper.getMainLooper());
    private Consumer<State> onState;
    private State state = State.INITIALIZING;
    private String defaultName;
    private TextToSpeech tts;
    private boolean closed;
    private int sequence;
    private String pending;
    private Consumer<Boolean> completion;
    private final Runnable timeout = () -> {
        if (!closed && state == State.INITIALIZING) {
            shutdownEngine();
            update(State.FAILED);
        }
    };

    OfflineVoice(Context context, Consumer<State> callback) {
        onState = callback;
        // Posting also covers engines that invoke onInit before the constructor returns.
        try {
            tts = new TextToSpeech(context.getApplicationContext(), result ->
                    main.post(() -> initialized(result)));
            main.postDelayed(timeout, 7000);
        } catch (RuntimeException e) {
            main.post(() -> { if (!closed) update(State.FAILED); });
        }
    }

    State state() { return state; }

    private void initialized(int result) {
        if (closed || state != State.INITIALIZING) return;
        main.removeCallbacks(timeout);
        if (result != TextToSpeech.SUCCESS || tts == null) {
            shutdownEngine();
            update(State.FAILED);
            return;
        }
        try {
            for (Voice voice : available()) {
                if (select(voice)) {
                    defaultName = voice.getName();
                    break;
                }
            }
            if (defaultName == null) {
                shutdownEngine();
                update(State.NO_OFFLINE_RUSSIAN);
                return;
            }
            tts.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build());
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { main.post(() -> finish(id, null, true)); }
                @Override public void onStop(String id, boolean interrupted) {
                    main.post(() -> finish(id, null, false));
                }
                @Override public void onError(String id) {
                    main.post(() -> finish(id, State.FAILED, false));
                }
                @Override public void onError(String id, int errorCode) {
                    main.post(() -> finish(id, errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET
                            ? State.NO_OFFLINE_RUSSIAN : State.FAILED, false));
                }
            });
            update(State.READY);
        } catch (RuntimeException e) {
            shutdownEngine();
            update(State.FAILED);
        }
    }

    private List<Voice> available() {
        var voices = new ArrayList<Voice>();
        Set<Voice> listed = tts.getVoices();
        if (listed != null) for (Voice voice : listed) if (eligible(voice)) voices.add(voice);
        voices.sort(Comparator.comparingInt(OfflineVoice::regionPreference)
                .thenComparing(Comparator.comparingInt(Voice::getQuality).reversed())
                .thenComparingInt(Voice::getLatency)
                .thenComparing(Voice::getName));
        return voices;
    }

    List<String> installedVoiceIds() {
        if (state != State.READY || tts == null) return List.of();
        try{
            var ids = new ArrayList<String>();
            for (Voice voice : available()) if (!ids.contains(voice.getName())) ids.add(voice.getName());
            return ids;
        }catch(RuntimeException ignored){return List.of();}
    }

    private boolean select(Voice offline) {
        if (tts.setVoice(offline) != TextToSpeech.SUCCESS) return false;
        Voice actual = tts.getVoice();
        return eligible(actual) && offline.getName().equals(actual.getName());
    }

    private static int regionPreference(Voice voice) {
        return "RU".equals(voice.getLocale().getCountry()) ? 0 : 1;
    }

    private static boolean eligible(Voice voice) {
        if (voice == null || voice.getName() == null || voice.getName().isBlank()
                || voice.getLocale() == null || !"ru".equals(voice.getLocale().getLanguage())
                || voice.isNetworkConnectionRequired()) return false;
        Set<String> features = voice.getFeatures();
        return features != null && !features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
    }

    boolean speak(String text, OfflineVoiceOptions options) {return speak(text,options,null);}

    boolean speak(String text, OfflineVoiceOptions options,Consumer<Boolean> done) {
        if (closed || state != State.READY || tts == null || text == null
                || text.isBlank() || text.length() > 200) return false;
        try {
            // Data may be removed after initialization. Re-check the voice before every utterance.
            String wanted = options.voiceId().isEmpty() ? defaultName : options.voiceId();
            Voice matching = null;
            for (Voice voice : available()) if (voice.getName().equals(wanted)) {
                matching = voice;
                break;
            }
            if (matching == null || !select(matching)) return false;
            if (tts.setPitch(options.preset().pitch) != TextToSpeech.SUCCESS
                    || tts.setSpeechRate(options.preset().rate) != TextToSpeech.SUCCESS) return false;
            // Legacy embedded hint is additional guard; the validated offline Voice is primary.
            Bundle params = new Bundle();
            params.putString(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS, "true");
            pending = "shadow-offline-" + (++sequence);
            completion=done;
            if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, pending) == TextToSpeech.SUCCESS) return true;
            pending = null;completion=null;
            update(State.FAILED);
            return false;
        } catch (RuntimeException e) {
            pending = null;completion=null;
            shutdownEngine();
            update(State.FAILED);
            return false;
        }
    }

    private void finish(String id, State error, boolean completed) {
        if (closed || id == null || !id.equals(pending)) return;
        pending = null;
        Consumer<Boolean> callback=completion;
        completion=null;
        if (error != null) {
            shutdownEngine();
            update(error);
        }
        if(callback!=null)callback.accept(completed&&error==null);
    }

    void stop() {
        pending = null;completion=null;
        if (tts != null) try { tts.stop(); } catch (RuntimeException ignored) { }
    }

    void close() {
        if (closed) return;
        closed = true;
        onState = null;
        main.removeCallbacks(timeout);
        shutdownEngine();
    }

    private void shutdownEngine() {
        TextToSpeech engine = tts;
        tts = null;
        defaultName = null;
        completion=null;
        pending = null;
        if (engine == null) return;
        try { engine.stop(); } catch (RuntimeException ignored) { }
        try { engine.shutdown(); } catch (RuntimeException ignored) { }
    }

    private void update(State next) {
        if (closed || state == next) return;
        state = next;
        if (onState != null) onState.accept(next);
    }
}


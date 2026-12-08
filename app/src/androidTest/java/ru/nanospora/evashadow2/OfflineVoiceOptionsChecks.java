package ru.nanospora.evashadow2;

import android.content.Context;
import java.util.Objects;

final class OfflineVoiceOptionsChecks {
    static void run(Context context) {
        String file = "shadow_voice_instrumentation_" + System.nanoTime();
        var prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE);
        try {
            var eva = OfflineVoiceOptions.load(prefs);
            same(eva.enabled(), false);
            same(eva.preset(), OfflineVoiceOptions.Preset.EVA);
            same(eva.voiceId(), "");
            var calm = new OfflineVoiceOptions(true, OfflineVoiceOptions.Preset.CALM, "test-ru-offline");
            calm.save(prefs);
            same(OfflineVoiceOptions.load(prefs), calm);
            prefs.edit().putString("offlineVoicePreset", "garbled")
                .putBoolean("offlineVoiceId", true).commit();
            same(OfflineVoiceOptions.load(prefs), new OfflineVoiceOptions(true, OfflineVoiceOptions.Preset.EVA, ""));
            var lively = OfflineVoiceOptions.Preset.LIVELY;
            if (calm.preset().rate >= eva.preset().rate || eva.preset().rate >= lively.rate
                    || calm.preset().pitch >= eva.preset().pitch || eva.preset().pitch >= lively.pitch) {
                throw new AssertionError("Presets must have distinct pitch and speed");
            }
        } finally {
            context.deleteSharedPreferences(file);
        }
    }

    private static void same(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(expected + " != " + actual);
    }
}
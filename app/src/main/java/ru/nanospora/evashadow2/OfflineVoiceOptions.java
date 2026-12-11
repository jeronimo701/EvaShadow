package ru.nanospora.evashadow2;

import android.content.SharedPreferences;

record OfflineVoiceOptions(boolean enabled, Preset preset, String voiceId) {
    private static final String ENABLED="offlineVoice", PRESET="offlineVoicePreset", VOICE_ID="offlineVoiceId";

    enum Preset {
        EVA("Ева", "Мягкий голос, чуть выше обычного.", 1.06f, 1.10f),
        CALM("Спокойный", "Неторопливо, с более низким тоном.", 0.88f, 0.94f),
        LIVELY("Живой", "Чуть быстрее и звонче.", 1.16f, 1.18f);

        final String title, description;
        final float rate, pitch;
        Preset(String title, String description, float rate, float pitch){
            this.title=title;this.description=description;this.rate=rate;this.pitch=pitch;
        }
    }

    static OfflineVoiceOptions load(SharedPreferences prefs){
        boolean enabled=false;
        Preset preset=Preset.EVA;
        String voiceId="";
        try{enabled=prefs.getBoolean(ENABLED,false);}catch(ClassCastException ignored){}
        try{preset=Preset.valueOf(prefs.getString(PRESET,Preset.EVA.name()));}
        catch(IllegalArgumentException|ClassCastException ignored){}
        try{voiceId=prefs.getString(VOICE_ID,"");}catch(ClassCastException ignored){}
        return new OfflineVoiceOptions(enabled,preset,voiceId==null?"":voiceId);
    }

    void save(SharedPreferences prefs){
        prefs.edit().putBoolean(ENABLED,enabled).putString(PRESET,preset.name()).putString(VOICE_ID,voiceId).apply();
    }
}
package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.SharedPreferences;

final class DictationDictionaryStore {
    private static final String KEY="rules";
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences("local_dictation_dictionary",Context.MODE_PRIVATE);
    }
    static String text(Context context) { return prefs(context).getString(KEY,""); }
    static void save(Context context,DictationDictionary dictionary) {
        prefs(context).edit().putString(KEY,dictionary.text()).apply();
    }
    // Standalone preference: never serialized into the personal TXT dictionary.
    private static final String MASK="mask_profanity";
    static boolean profanityMasked(Context context){return prefs(context).getBoolean(MASK,false);}
    static void setProfanityMasked(Context context,boolean enabled){prefs(context).edit().putBoolean(MASK,enabled).apply();}
    static String apply(Context context,String fullTranscript) {
        String saved=text(context), result=fullTranscript;
        if(!saved.isEmpty()){
            try { result=DictationDictionary.parse(saved).apply(fullTranscript); }
            catch(IllegalArgumentException invalid) { /* Keep the recognized text if an old import is invalid. */ }
        }
        return DictationProfanity.apply(result,profanityMasked(context));
    }
}

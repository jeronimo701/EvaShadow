package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Switch;

/** Optional keyboard controls; their visibility never rewrites the saved default style. */
final class DictationKeyboardTools {
    static final String STYLES_VISIBLE = "keyboard_style_controls";
    static final String TRANSLATION_VISIBLE = "keyboard_translation_controls";
    static final String REMEMBER_VISIBLE = "keyboard_remember_controls";
    static final String COLLAPSE = "keyboard_collapse_categories";
    static boolean styles(Context c) { return read(c,STYLES_VISIBLE,true); }
    static boolean translation(Context c) { return read(c,TRANSLATION_VISIBLE,false); }
    static boolean remember(Context c) { return read(c,REMEMBER_VISIBLE,true); }
    static boolean any(Context c) { return styles(c)||translation(c)||remember(c); }
    static boolean isKey(String k){return STYLES_VISIBLE.equals(k)||TRANSLATION_VISIBLE.equals(k)||REMEMBER_VISIBLE.equals(k)||COLLAPSE.equals(k);}
    static boolean collapsed(Context c) { return read(c,COLLAPSE,false); }
    static Switch stylesSwitch(Context c) { return toggle(c,STYLES_VISIBLE,"Стили на клавиатуре",true); }
    static Switch translationSwitch(Context c) { return toggle(c,TRANSLATION_VISIBLE,"Переводчик на клавиатуре",false); }
    static Switch rememberSwitch(Context c) { return toggle(c,REMEMBER_VISIBLE,"Запомнить в блокнотик",true); }
    static Switch collapseSwitch(Context c) { return toggle(c,COLLAPSE,"Свернуть кнопки рядом с Феечкой",false); }
    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(DictationOverlayService.PREFS,0);
    }
    private static boolean read(Context c,String key,boolean fallback) { return prefs(c).getBoolean(key,fallback); }
    private static Switch toggle(Context c,String key,String title,boolean fallback) {
        var row=new Switch(c);
        row.setText(title);row.setChecked(read(c,key,fallback));
        row.setOnCheckedChangeListener((view,enabled)->prefs(c).edit().putBoolean(key,enabled).apply());
        return row;
    }
    private DictationKeyboardTools() {}
}

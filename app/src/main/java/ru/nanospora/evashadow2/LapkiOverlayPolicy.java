package ru.nanospora.evashadow2;

/** Exact component from the released Lapki manifest: do not match app labels or package prefixes. */
final class LapkiOverlayPolicy {
    private static final String LAPKI_IME="ru.nanospora.fairykeyboard/ru.govorun.keyboard.KeyboardService";

    private LapkiOverlayPolicy() {}

    static boolean suppress(boolean keyboardVisible,String selectedIme){
        return keyboardVisible&&LAPKI_IME.equals(selectedIme);
    }
}

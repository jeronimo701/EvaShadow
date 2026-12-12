package ru.nanospora.evashadow2;

public final class LapkiOverlayPolicyChecks {
    public static void main(String[] args) {
        String lapki="ru.nanospora.fairykeyboard/ru.govorun.keyboard.KeyboardService";
        String other="com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME";
        check(false,false,lapki);
        check(true,true,lapki);
        check(false,true,other);
        check(true,true,lapki);
        check(false,false,other);
        check(false,true,null);
        check(false,true,"");
        check(false,true,"ru.nanospora.fairykeyboard/.OtherIme");
        check(false,true,"ru.govorun.app/ru.govorun.keyboard.KeyboardService");
        check(false,true,"ru.nanospora.fairykeyboard.other/ru.govorun.keyboard.KeyboardService");
        System.out.println("10 overlay checks passed");
    }

    private static void check(boolean expected,boolean visible,String ime) {
        if(LapkiOverlayPolicy.suppress(visible,ime)!=expected)throw new AssertionError(ime);
    }
}

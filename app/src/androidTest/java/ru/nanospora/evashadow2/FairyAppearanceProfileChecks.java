package ru.nanospora.evashadow2;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

final class FairyAppearanceProfileChecks {
    static void run(android.content.Context context) throws Exception {
        var expectedFactory = new FairyAppearanceProfile.Values(
            new DictationAppearance.Settings(0xffc5a3ff, 100, 56, 49, 1, -107, false, 10),
            DictationFairyGlyph.CLASSIC, 5, new KeyboardButtonAppearance.Settings(80, 60, 80, 95));
        try(var file = context.getResources().openRawResource(R.raw.fairy_factory_appearance_v1)){
            if(!expectedFactory.equals(FairyAppearanceProfile.read(file)))
                throw new AssertionError("Bundled clean-install preset does not match selected appearance");
        }
        if (!DictationAppearance.usesFactoryV1(100L,100L,false)
            || DictationAppearance.usesFactoryV1(100L,110L,false)
            || DictationAppearance.usesFactoryV1(100L,100L,true)
            || DictationAppearance.usesFactoryV1(0L,0L,false))
            throw new AssertionError("Incorrect clean-install or upgrade eligibility");
        var expected = new FairyAppearanceProfile.Values(
            new DictationAppearance.Settings(0xff75dddf, 150, 35, 76, 0, -144, true, 40),
            DictationFairyGlyph.CLASSIC, 50, new KeyboardButtonAppearance.Settings(35, 0, 100, 130));
        byte[] file = FairyAppearanceProfile.encode(expected);
        if (!expected.equals(FairyAppearanceProfile.read(new ByteArrayInputStream(file))))
            throw new AssertionError("Round-trip altered appearance values");

        String json = new String(file, StandardCharsets.UTF_8);
        reject(json.replaceFirst("\"version\"\\s*:\\s*1", "\"version\":2"));
        reject(json.replaceFirst("\"brightness\"\\s*:\\s*150", "\"brightness\":151"));
        reject(json.replaceFirst("\"opacity\"\\s*:\\s*35", "\"opacity\":\"35\""));
        reject(json.replaceFirst("\"riseDp\"\\s*:\\s*-144", "\"riseDp\":-144.0"));
        reject(json.replaceFirst("\"ink\"\\s*:\\s*-\\d+", "\"ink\":0"));
        reject(json.replaceFirst("\"locked\"\\s*:\\s*true", "\"locked\":1"));
        reject(json.replaceFirst(",\\s*\"buttonSize\"\\s*:\\s*130", ""));
        reject(json.substring(0, json.lastIndexOf('}')) + ",\"note\":\"private\"}");
        reject(json.substring(0, json.lastIndexOf('}')) + ",\"insetDp\":40}");
        reject(json + "{}");
        var oversized=Arrays.copyOf(file, 8193);
        Arrays.fill(oversized,file.length,oversized.length,(byte)' ');
        reject(oversized);
        byte[] invalidUtf8 = Arrays.copyOf(file, file.length + 1);
        invalidUtf8[invalidUtf8.length - 1] = (byte) 0xff;
        reject(invalidUtf8);
    }

    private static void reject(String json) throws Exception { reject(json.getBytes(StandardCharsets.UTF_8)); }
    private static void reject(byte[] bytes) throws Exception {
        try {
            FairyAppearanceProfile.read(new ByteArrayInputStream(bytes));
            throw new AssertionError("Invalid profile accepted: " + new String(bytes, StandardCharsets.UTF_8));
        } catch(IOException expected) {
            // Invalid profiles never return a value to the caller.
        }
    }
}

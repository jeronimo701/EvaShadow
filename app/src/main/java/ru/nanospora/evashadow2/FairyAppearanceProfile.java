package ru.nanospora.evashadow2;

import android.util.JsonReader;
import android.util.JsonToken;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

/** Portable, explicitly allowlisted keyboard appearance, never a preferences backup. */
final class FairyAppearanceProfile {
    private static final String FORMAT = "evashadow2.keyboard-appearance";
    private static final int VERSION = 1;
    private static final int MAX_BYTES = 8192;
    record Values(DictationAppearance.Settings fairy, int skin, int growth, KeyboardButtonAppearance.Settings buttons) {}

    private static Values factoryV1;
    static synchronized Values factoryV1(android.content.Context c, Values fallback) {
        if (factoryV1 == null) {
            try (var input = c.getResources().openRawResource(R.raw.fairy_factory_appearance_v1)) {
                factoryV1 = read(input);
            } catch (IOException | android.content.res.Resources.NotFoundException e) {
                android.util.Log.e("FairyAppearanceProfile", "Invalid bundled factory preset", e);
                factoryV1 = fallback;
            }
        }
        return factoryV1;
    }

    static byte[] encode(Values v) throws JSONException {
        var f = v.fairy();
        var b = v.buttons();
        return (new JSONObject().put("format", FORMAT).put("version", VERSION)
            .put("ink", f.ink()).put("brightness", f.brightness()).put("opacity", f.opacity())
            .put("sizeDp", f.sizeDp()).put("side", f.side()).put("riseDp", f.riseDp())
            .put("locked", f.locked()).put("insetDp", f.insetDp()).put("skin", v.skin())
            .put("recordingGrowth", v.growth()).put("buttonOpacity", b.opacity())
            .put("buttonShade", b.shade()).put("buttonMatte", b.matte())
            .put("buttonSize", b.size()).toString(2) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    static Values read(InputStream input) throws IOException {
        if (input == null) throw new IOException("No input");
        var buffer = new ByteArrayOutputStream();
        byte[] bytes = new byte[1024];
        for (int n; (n = input.read(bytes)) != -1;) {
            if (buffer.size() + n > MAX_BYTES) throw new IOException("Profile too large");
            buffer.write(bytes, 0, n);
        }
        String json = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(buffer.toByteArray())).toString();
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            var fields = new HashMap<String, Object>();
            reader.beginObject();
            while (reader.hasNext()) {
                String name = reader.nextName();
                if (fields.containsKey(name)) throw invalid();
                Object value = switch (name) {
                    case "format" -> {
                        if (reader.peek() != JsonToken.STRING) throw invalid();
                        yield reader.nextString();
                    }
                    case "locked" -> {
                        if (reader.peek() != JsonToken.BOOLEAN) throw invalid();
                        yield reader.nextBoolean();
                    }
                    case "version", "ink", "brightness", "opacity", "sizeDp", "side", "riseDp", "insetDp",
                         "skin", "recordingGrowth", "buttonOpacity", "buttonShade", "buttonMatte", "buttonSize" -> {
                        if (reader.peek() != JsonToken.NUMBER) throw invalid();
                        String number = reader.nextString();
                        if (!number.matches("-?(0|[1-9][0-9]*)")) throw invalid();
                        yield Integer.parseInt(number);
                    }
                    default -> throw invalid();
                };
                fields.put(name, value);
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT || fields.size() != 16 ||
                !FORMAT.equals(fields.get("format")) || !Integer.valueOf(VERSION).equals(fields.get("version")))
                throw invalid();
            int ink = intField(fields, "ink", Integer.MIN_VALUE, Integer.MAX_VALUE);
            var fairy = new DictationAppearance.Settings(ink,
                intField(fields, "brightness", DictationAppearance.MIN_BRIGHTNESS, DictationAppearance.MAX_BRIGHTNESS),
                intField(fields, "opacity", DictationAppearance.MIN_OPACITY, 100),
                intField(fields, "sizeDp", DictationAppearance.MIN_SIZE, DictationAppearance.MAX_SIZE),
                intField(fields, "side", 0, 1),
                intField(fields, "riseDp", DictationAppearance.MIN_RISE, DictationAppearance.MAX_RISE),
                Boolean.TRUE.equals(fields.get("locked")),
                intField(fields, "insetDp", DictationAppearance.MIN_INSET, DictationAppearance.MAX_INSET));
            if (fairy.ink() != ink) throw invalid();
            return new Values(fairy, intField(fields, "skin", 0, DictationFairyGlyph.skinCount()-1),
                intField(fields, "recordingGrowth", 0, DictationAppearance.MAX_REC_GAIN),
                new KeyboardButtonAppearance.Settings(
                    intField(fields, "buttonOpacity", KeyboardButtonAppearance.MIN_OPACITY, 100),
                    intField(fields, "buttonShade", 0, 100), intField(fields, "buttonMatte", 0, 100),
                    intField(fields, "buttonSize", KeyboardButtonAppearance.MIN_SIZE, KeyboardButtonAppearance.MAX_SIZE)));
        } catch (IllegalStateException | NumberFormatException malformed) {
            throw invalid();
        }
    }

    private static int intField(HashMap<String, Object> fields, String name, int min, int max) throws IOException {
        if (!(fields.get(name) instanceof Integer n) || n < min || n > max) throw invalid();
        return n;
    }

    private static IOException invalid() { return new IOException("Invalid keyboard appearance profile"); }
}

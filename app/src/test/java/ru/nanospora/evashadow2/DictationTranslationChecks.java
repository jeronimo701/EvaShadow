package ru.nanospora.evashadow2;

/** Standalone guard checks; use the mock or JVM class path, never downloads a model. */
final class DictationTranslationChecks {
    public static void main(String[] args) {
        var en = DictationTranslation.Direction.RU_TO_EN;
        var ru = DictationTranslation.Direction.EN_TO_RU;
        good(en, "Проверь 2 принтера к 14:30.", "Check 2 printers by 14:30.");
        good(ru, "Check 2 printers by 14:30.", "Проверь 2 принтера к 14:30.");
        good(en, "К 14:30 проверь 2 принтера.", "Check 2 printers by 14:30.");
        good(ru, "Open https://example.com/a/2?x=3. Send to work@example.com.",
                "Открой https://example.com/a/2?x=3. Отправь на work@example.com.");
        good(ru, "Connect Wi-Fi on Zebra.", "Подключи Wi-Fi на Zebra.");
        good(en, "Не запускай 2 принтера.", "Do not start 2 printers.");

        bad(en, " Сохрани 2 файла. ", "Save 3 files.");
        bad(en, "Проверь 2 и ещё 2.", "Check 2 items.");
        bad(en, "Проверь 2 принтера.", "Check 2 printers out of 5.");
        bad(en, "Напиши work@example.com.", "Write to new@example.com.");
        bad(en, "Открой https://example.com/path.", "Open https://example.com/other.");
        bad(en, "Привет.", "Привет.");
        bad(ru, "Good morning.", "Have a good morning.");
        bad(en, "Открой отчёт.", "Translation: Open the report.");
        bad(en, "Открой отчёт.", "<|im_start|>assistant Open the report.");
        bad(en, "Открой отчёт.", null);
        bad(ru, "Open the report.", "   ");
        System.out.println("17 DictationTranslation guard checks passed.");
    }

    private static void good(DictationTranslation.Direction direction, String original, String result) {
        var actual = DictationTranslation.evaluate(direction, original, result);
        if (!actual.changed() || !result.equals(actual.text())) throw new AssertionError(actual);
    }
    private static void bad(DictationTranslation.Direction direction, String original, String result) {
        var actual = DictationTranslation.evaluate(direction, original, result);
        if (actual.changed() || actual.status() != DictationTranslation.Status.INVALID || !original.equals(actual.text()))
            throw new AssertionError(actual);
    }
}


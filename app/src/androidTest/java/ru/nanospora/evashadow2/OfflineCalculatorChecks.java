package ru.nanospora.evashadow2;

/** Plain JVM runnable checks, also callable by the Android test harness. */
final class OfflineCalculatorChecks {
    public static void main(String[] args) { parse(); System.out.println("offline calculator: OK"); }

    static void parse() {
        answer("сколько будет 34 разделить на 7,5?", "4,533333333333");
        answer("Привет, феечка! Посчитай мне, пожалуйста, два плюс два.", "4");
        answer("Что?", null);
        answer("Чему равно двадцать четыре разделить на восемь?", "3");
        answer("два плюс три умножить на четыре", "14");
        answer("(2 + 3) × 4", "20");
        answer("открой скобку два плюс три закрой скобку умножить на четыре", "20");
        answer("20% от 150", "30");
        answer("Сколько будет 20 процентов от 150?", "30");
        answer("калькулятор: 7.5 / 2", "3,75");
        answer("посчитай: семь запятая пять поделить на два", "3,75");
        answer("семь целых пять десятых делить", null);
        answer("семь целых пять десятых / два", "3,75");
        answer("семь запятая ноль пять плюс два", "9,05");
        answer("семь запятая двадцать пять плюс два", "9,25");
        answer("ок, сколько будет 2+2", null);
        answer("минус пять плюс 3", "-2");
        answer("(-2) × (-3)", "6");
        answer("3 ÷ 2 − 0,5", "1");
        answer("посчитай тысяча двести тридцать четыре + два миллиона", "2001234");
        answer("вычисли 10 / 4, пожалуйста!", "2,5");
        answer("3/6", "0,5");
        answer("50%", "0,5");
        answer("50", null);
        answer("пять", null);
        answer("8:30", null);
        answer("7,5", null);
        answer("минус пять", null);
        answer("найди в интернете, сколько будет 2 плюс 2", null);
        answer("два слова плюс три символа", null);
        answer("сколько будет длиться таймер?", null);
        answer("поставь будильник на 7:00", null);
        answer("сколько сейчас времени?", null);
        answer("не посчитай 2+2", null);
        answer("просто запись: 2 + 2", null);
        answer("почта foo+bar@example.com", null);
        answer("телефон +7 999 123 45 67", null);
        answer("5 апреля", null);
        reject("вычисли 3 / 0", "На ноль делить нельзя.");
        reject("три поделить на ноль", "На ноль делить нельзя.");
        reject("2/**3", "Не разобрала");
        reject("калькулятор", "Не разобрала");
        reject("посчитай " + "(".repeat(20) + "2" + ")".repeat(20), "Слишком много");
        reject("вычисли 999999999999999999999999999999999999 * 999999", "Слишком большое");
    }

    private static void answer(String input, String expected) {
        var result = OfflineCalculator.tryCalculate(input);
        if (expected == null) {
            if (result != null) throw new AssertionError(input + " should not match: " + result);
        } else if (result == null || !result.success() || !result.text().equals("Ответ: " + expected)) {
            throw new AssertionError(input + " expected " + expected + ", got " + result);
        }
    }

    private static void reject(String input, String expectedPart) {
        var result=OfflineCalculator.tryCalculate(input);
        if (result==null || result.success() || !result.text().startsWith(expectedPart))
            throw new AssertionError(input + " expected failure " + expectedPart + ", got " + result);
    }
}

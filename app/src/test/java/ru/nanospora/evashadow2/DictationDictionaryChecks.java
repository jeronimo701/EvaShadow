package ru.nanospora.evashadow2;

final class DictationDictionaryChecks {
    public static void main(String[] args) {
        DictationDictionary imported=DictationDictionary.parse("\uFEFF# comment\r\nкот, кошка=лиса\r\nкот дома = дома\nслово =\n");
        equals(3,imported.count());
        equals("дома; лиса, котик!",imported.apply("Кот дома; КОШКА, котик!"));
        equals("до  после",imported.apply("до слово после"));
        equals(imported.text(),DictationDictionary.parse(imported.text()).text());
        var base=DictationDictionary.parse("кот, пёс = зверь\nдом → здание\n");
        var merged=base.merge(DictationDictionary.parse("КОТ = ток\nкони = поле\n"));
        equals("ток зверь здание поле",merged.apply("кот пёс дом кони"));
        equals("ток",DictationDictionary.parse("кот = ток\nток = свет\n").apply("кот"));
        equals("А\nБ\tВ",DictationDictionary.parse("перенос = \\n\nтабуляция = \\t\n").apply("А|перенос|Б|табуляция|В").replace("|",""));
        equals("один → два",DictationDictionary.parse("число = один → два\n").apply("число"));
        var filler=DictationDictionary.parse("эм =\n");
        equals("у нас тест",filler.apply("Эм, у нас тест"));
        equals("Значит, пойдём",filler.apply("Значит, эм, пойдём"));
        equals("Говорю.",filler.apply("Говорю эм."));
        equals("Слова, **тест**, ок",filler.apply("Слова, **тест**, ок"));
        equals("Git, текст",DictationDictionary.parse("гит = репозиторий\n").apply("Git, текст"));
        rejects("кот=а\nКОТ=б","Строка 2");
        rejects("строка без разделителя","Строка 1");
        rejects("пусто, =","Строка 1");
        rejects("#"+"x".repeat(DictationDictionary.MAX_BYTES),"64 КБ");
        var generated=DictationDictionary.parse("окдеск, ок деск = Okdesk\nэ =\n");
        equals("У кассы Okdesk.",generated.apply("У кассы ок деск."));
        equals("Okdesk?",generated.apply("э, окдеск?"));
        System.out.println("DictationDictionary checks passed");
    }
    private static void equals(Object expected,Object actual) {
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    private static void rejects(String text,String message) {
        try { DictationDictionary.parse(text); throw new AssertionError("Invalid input accepted"); }
        catch(IllegalArgumentException ex) { if(!ex.getMessage().contains(message))throw ex; }
    }
}

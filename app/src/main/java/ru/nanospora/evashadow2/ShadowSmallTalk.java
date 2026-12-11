package ru.nanospora.evashadow2;

import java.util.regex.Pattern;

/** Exact small replies, only in the explicitly activated assistant. */
final class ShadowSmallTalk {
    enum Kind { HELLO, GOODBYE, IDENTITY, CAPABILITIES, IDENTITY_AND_CAPABILITIES }
    private static final String HI="(?:привет|приветик|здравствуй|здравствуйте|доброе утро|добрый день|добрый вечер)";
    private static final String WHO="(?:кто ты(?: такая)?|ты кто|как тебя зовут|расскажи о себе)";
    private static final String CAN="(?:что ты умеешь|что ты можешь(?: делать)?|что умеешь|что можешь|какие команды ты умеешь)";
    private static final String JOIN="(?: *[,;.!?:] *| +и +| +)";
    private static final Pattern GREETING=Pattern.compile(HI);
    private static final Pattern GOODBYE=Pattern.compile("(?:пока|пока пока|пока-пока|до свидания|до встречи|увидимся|спокойной ночи)");
    private static final Pattern ID=Pattern.compile("(?:"+HI+JOIN+")?"+WHO);
    private static final Pattern ABILITY=Pattern.compile("(?:"+HI+JOIN+")?"+CAN);
    private static final Pattern BOTH=Pattern.compile("(?:"+HI+JOIN+")?(?:"+WHO+JOIN+CAN+"|"+CAN+JOIN+WHO+")");
    private static final Pattern NAME_FIRST=Pattern.compile("^(?:ева|тень евы)(?: *[,.:!] *| +)");
    private static final Pattern NAME_LAST=Pattern.compile("(?: *, *| +)(?:ева|тень евы)$");
    private static final Pattern PLEASE=Pattern.compile("(?: *, *| +)пожалуйста$");
    private static final String ABOUT="Я Тень Евы, твоя феечка-помощница в телефоне.";
    private static final String EXAMPLES="Могу печатать под диктовку, менять громкость, включать фонарик и открывать приложения. Скажи «Покажи команды» для полного списка.";

    private ShadowSmallTalk(){}

    static Kind parse(String input){
        if(input==null||input.length()>160)return null;
        String t=Commands.normalize(input.replace('\u00a0',' ').replace('\u202f',' ').strip());
        t=NAME_FIRST.matcher(t).replaceFirst("");
        t=PLEASE.matcher(t).replaceFirst("");
        t=NAME_LAST.matcher(t).replaceFirst("");
        if(GREETING.matcher(t).matches())return Kind.HELLO;
        if(GOODBYE.matcher(t).matches())return Kind.GOODBYE;
        if(BOTH.matcher(t).matches())return Kind.IDENTITY_AND_CAPABILITIES;
        if(ID.matcher(t).matches())return Kind.IDENTITY;
        if(ABILITY.matcher(t).matches())return Kind.CAPABILITIES;
        return null;
    }

    static String answer(String input){
        Kind kind=parse(input);
        if(kind==null)return null;
        return switch(kind){
            case HELLO->"Привет! Я здесь. Чем помочь?";
            case GOODBYE->"До встречи! Позови, когда понадоблюсь.";
            case IDENTITY->ABOUT;
            case CAPABILITIES->EXAMPLES;
            case IDENTITY_AND_CAPABILITIES->ABOUT+" "+EXAMPLES;
        };
    }
}
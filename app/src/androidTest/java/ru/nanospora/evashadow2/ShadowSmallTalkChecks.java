package ru.nanospora.evashadow2;

final class ShadowSmallTalkChecks {
    public static void main(String[] args){run();System.out.println("ShadowSmallTalkChecks passed");}

    static void run(){
        check("Привет",ShadowSmallTalk.Kind.HELLO);
        check("Ева, привет!",ShadowSmallTalk.Kind.HELLO);
        check("Привет, Ева.",ShadowSmallTalk.Kind.HELLO);
        check("Пока!",ShadowSmallTalk.Kind.GOODBYE);
        check("Кто ты?",ShadowSmallTalk.Kind.IDENTITY);
        check("Что ты умеешь?",ShadowSmallTalk.Kind.CAPABILITIES);
        check("Кто ты, что ты умеешь?",ShadowSmallTalk.Kind.IDENTITY_AND_CAPABILITIES);
        check("Кто ты? Что ты умеешь?",ShadowSmallTalk.Kind.IDENTITY_AND_CAPABILITIES);
        check("Ева, привет! Кто ты и что ты умеешь?",ShadowSmallTalk.Kind.IDENTITY_AND_CAPABILITIES);
        if(!ShadowSmallTalk.answer("Кто ты, что ты умеешь?").contains("Тень Евы")
                ||!ShadowSmallTalk.answer("Что ты умеешь?").contains("Покажи команды"))
            throw new AssertionError("Combined answer or help hint missing");
        for(String command:new String[]{"Привет, включи фонарик","Покажи команды","Привет, открой браузер",
                "Скажи слово привет","Не говори пока","Кто ты и открой браузер","Что ты умеешь и дальше включи звук"})
            if(ShadowSmallTalk.answer(command)!=null)throw new AssertionError(command);
        if(Commands.parse("Привет, включи фонарик").kind()!=Commands.Kind.ON)
            throw new AssertionError("Greeting swallowed real command");
    }
    private static void check(String input,ShadowSmallTalk.Kind expected){
        if(ShadowSmallTalk.parse(input)!=expected)throw new AssertionError(input);
    }
}
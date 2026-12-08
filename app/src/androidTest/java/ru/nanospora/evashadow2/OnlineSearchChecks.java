package ru.nanospora.evashadow2;

final class OnlineSearchChecks {
    public static void main(String[] args){run();System.out.println("OnlineSearchChecks passed");}
    static void run(){
        req("Поищи, как работает GPS",null,"как работает GPS");
        req("Ева, пожалуйста, поищи в сети как работает GPS",null,"как работает GPS");
        req("Загугли сводку погоды",OnlineSearchRoute.Provider.GOOGLE_AI,"сводку погоды");
        req("Посмотри в интернете цены",null,"цены");
        eq(OnlineSearchRoute.parse("поищи в интернете!"),null);
        eq(OnlineSearchRoute.parse("поищи в сети"),null);
        eq(OnlineSearchRoute.parse("поищи в гугле"),null);
        eq(OnlineSearchRoute.parse("найди мои заметки"),null);
        
        req("Поищи как работает GPS",null,"как работает GPS");
        req("Найди в интернете как работает GPS",null,"как работает GPS");
        eq(OnlineSearchRoute.parse("Я попросил, чтобы он поискал GPS"),null);
        req("Ева, найди в интернете: Honor Magic V2?",null,"Honor Magic V2?");
        req("Спроси Google: Как работает GPS?",OnlineSearchRoute.Provider.GOOGLE_AI,"Как работает GPS?");
        req("Спроси GigaChat: Чем отличается C# от C++?",OnlineSearchRoute.Provider.GIGACHAT,"Чем отличается C# от C++?");
        req("Найди в Гигачате информацию о Казани",OnlineSearchRoute.Provider.GIGACHAT,"информацию о Казани");
        eq(OnlineSearchRoute.parse("включи фонарик"),null);
        eq(OnlineSearchRoute.parse("не ищи в интернете: адрес"),null);
        eq(OnlineSearchRoute.parse("найди в интернете: \nадрес"),null);
        eq(OnlineSearchRoute.parse("я хочу купить"),null);
        eq(OnlineSearchRoute.reader("Прочитай ответ из буфера."),true);
        eq(OnlineSearchRoute.reader("Прочитай ответ и выключи фонарь"),false);
        eq(OnlineSearchRoute.answer("https://giga.chat/share/abc"),null);
        eq(OnlineSearchRoute.answer("Метод\r\nработает.\u202e"),"Метод\nработает.");
        eq(OnlineSearchRoute.answer("данные".repeat(2200)),null);
        String split="а".repeat(184)+"🙂"+"б".repeat(110);
        var parts=OnlineSearchRoute.chunks(split);
        eq(String.join("",parts),split);
        for(String s:parts)if(s.length()>185)throw new AssertionError("Oversized TTS chunk");
        OnlineAnswerHandoff.arm("browser.valid",500);
        eq(OnlineAnswerHandoff.consume(null,501),false);
        eq(OnlineAnswerHandoff.consume("bad.app",501),false);
        eq(OnlineAnswerHandoff.consume("browser.valid",502),true);
        eq(OnlineAnswerHandoff.consume("browser.valid",503),false);
        OnlineAnswerHandoff.arm("browser.valid",550);
        eq(OnlineAnswerHandoff.consume("browser.valid",6*60*1000L),false);
        OnlineAnswerHandoff.arm("android",900);
        eq(OnlineAnswerHandoff.consume("android",901),false);
    }
    private static void req(String input,OnlineSearchRoute.Provider expected,String query){
        eq(OnlineSearchRoute.parse(input),new OnlineSearchRoute.Request(expected,query));
    }
    private static void eq(Object a,Object b){if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
}
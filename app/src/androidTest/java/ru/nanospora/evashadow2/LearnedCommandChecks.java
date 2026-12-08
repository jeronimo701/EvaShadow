package ru.nanospora.evashadow2;

import android.content.ComponentName;
import android.content.Context;
import java.util.Objects;

final class LearnedCommandChecks {
    static void run(Context context){
        String name="learned_commands_check_"+System.nanoTime();
        var prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE);
        var store=new LearnedCommands.Store(prefs);
        try{
            eq("открой рабочий чат",LearnedCommands.phrase("Ева, открой рабочий чат, пожалуйста."));
            eq(null,LearnedCommands.phrase("Не открой рабочий чат"));
            eq(null,LearnedCommands.phrase("Открой рабочий чат?"));
            eq(null,LearnedCommands.phrase("Открой рабочий чат, если всё хорошо"));
            eq("",LearnedCommands.training("Ева, новая команда."));
            eq("рабочий чат",LearnedCommands.training("Научи команду: рабочий чат."));
            eq(null,LearnedCommands.training("Не учи новую команду"));
            eq(true,LearnedCommands.builtIn("включи фонарик"));
            eq(true,LearnedCommands.builtIn("привет"));
            eq(true,LearnedCommands.builtIn("открой карты"));
            eq(true,LearnedCommands.builtIn("выключи авиарежим"));
            eq(false,LearnedCommands.builtIn("открой рабочий чат"));
            var app=new ComponentName("example.app","example.app.MainActivity");
            var first=new LearnedCommands.Binding("открой рабочий чат",null,app,"Рабочий чат");
            var second=new LearnedCommands.Binding("рабочий режим",LearnedCommands.Action.TORCH_ON,null,null);
            eq(true,store.save(first,null));
            eq(first,store.find("Ева, открой рабочий чат!"));
            var generic=java.util.List.of(new Commands.Command(Commands.Kind.APP,0,0,"рабочий чат"));
            eq(first,LearnedCommands.resolve(store,"открой рабочий чат",generic,nameValue->false));
            eq(null,LearnedCommands.resolve(store,"открой рабочий чат",generic,nameValue->true));
            eq(null,LearnedCommands.resolve(store,"открой рабочий чат?",
                java.util.Collections.emptyList(),nameValue->false));
            eq(null,LearnedCommands.resolve(store,"открой рабочий чат",
                Commands.parseSequence("включи фонарик"),nameValue->false));
            eq(null,store.find("не открой рабочий чат"));
            eq(null,store.find("открой рабочий чат?"));
            eq(null,store.find("открой люблю рабочий чат"));
            eq(true,store.save(second,first.phrase()));
            eq(null,store.find(first.phrase()));
            eq(second,new LearnedCommands.Store(prefs).find(second.phrase()));
            store.remove(second.phrase());
            eq(0,store.all().size());
            prefs.edit().putString("сломанная команда","{broken").apply();
            eq(null,store.find("сломанная команда"));
            eq(false,store.save(new LearnedCommands.Binding("тест",null,null,"Нет цели"),null));
        }finally{context.deleteSharedPreferences(name);}
    }
    private static void eq(Object want,Object got){
        if(!Objects.equals(want,got))throw new AssertionError("LearnedCommands: expected="+want+", got="+got);
    }
}

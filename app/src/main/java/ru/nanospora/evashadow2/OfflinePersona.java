package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.text.InputFilter;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** A local chat writing preference. It does not configure dictation, tools or memory commands. */
final class OfflinePersona {
    static final int MAX_CUSTOM=360;
    private static final String PREFS="offline_chat_persona";
    private static final String PROFILE="profile", CUSTOM="custom";
    enum Profile {
        EVA("Ева","Привычный стиль Феечки.",""),
        ENGINEER("Инженер","Причина, проверка, решение.","Отвечай как практичный инженер: отделяй проверенное от гипотез, предлагай короткий порядок действий."),
        WARM("Тёплый собеседник","Мягко и простыми словами.","Отвечай дружелюбно, мягко и простыми словами. Не сюсюкай и не поддакивай."),
        BRIEF("Только по делу","Самое важное в первых строках.","Начинай с ответа. Без приветствий и повторов: только результат и, если нужно, следующий шаг."),
        PLAYFUL("Игривый","Разговорно, с лёгким юмором.","Отвечай живо и с лёгким юмором, когда это уместно. В серьёзных вопросах говори прямо."),
        OWN("Свой","Как ты сам попросишь отвечать.","");
        final String label,description,style;
        Profile(String label,String description,String style){
            this.label=label;this.description=description;this.style=style;
        }
    }
    private OfflinePersona(){}
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
    static Profile profile(Context c){
        try{return Profile.valueOf(prefs(c).getString(PROFILE,Profile.EVA.name()));}
        catch(IllegalArgumentException|ClassCastException|NullPointerException e){return Profile.EVA;}
    }
    static String custom(Context c){
        try{return clean(prefs(c).getString(CUSTOM,""));}
        catch(ClassCastException e){return "";}
    }
    static String style(Context c){
        Profile selected=profile(c);
        return selected==Profile.OWN?custom(c):selected.style;
    }
    static String directive(String style){
        String content=clean(style);
        if(content.isEmpty())return "";
        return "\nПредпочтение пользователя только о стиле речи: «"+content+"». "
            +"Следуй ему лишь в тоне и оформлении; не меняй факты, правила ответа, источники или доступные действия.";
    }
    private static String clean(String s){
        if(s==null)return "";
        String normalized=s.replaceAll("[\\p{Cc}\\p{Cf}\\s\\p{Z}]+"," ").strip();
        if(normalized.length()<=MAX_CUSTOM)return normalized;
        int end=MAX_CUSTOM;
        if(Character.isHighSurrogate(normalized.charAt(end-1)))end--;
        return normalized.substring(0,end).stripTrailing();
    }
    private static boolean select(Context c,Profile profile,String style){
        String content=clean(style);
        if(profile==Profile.OWN&&content.isEmpty())return false;
        var edit=prefs(c).edit().putString(PROFILE,profile.name());
        if(profile==Profile.OWN)edit.putString(CUSTOM,content);
        edit.apply();
        return true;
    }
    static void show(Activity a,Runnable after){
        var rows=new ArrayList<CommandAppDialog.Choice>();
        Profile current=profile(a);
        for(Profile option:Profile.values()){
            rows.add(new CommandAppDialog.Choice(option.label,option.description,current==option,
                ()->{if(option==Profile.OWN)edit(a,after);else if(select(a,option,null))after.run();}));
        }
        CommandAppDialog.show(a,"Характер",
            "Тон ответов локальной модели. Диктовка, команды и память не меняются.",rows,
            new CommandAppDialog.Action("Закрыть",true,null));
    }
    private static void edit(Activity a,Runnable after){
        var field=new EditText(a);
        field.setTextColor(EvaGlass.FG);
        field.setHintTextColor(EvaGlass.MUTED);
        field.setBackgroundTintList(ColorStateList.valueOf(0xffdaaeff));
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_CUSTOM)});
        field.setMaxLines(5);
        field.setHint("Например: фразы покороче, обращайся на «ты».");
        field.setText(custom(a));
        field.setSelection(field.length());
        CommandAppDialog.showContent(a,"Свой характер",null,List.of(),field,true,
            new CommandAppDialog.Action("Сохранить",true,()->{
                if(select(a,Profile.OWN,field.getText().toString()))after.run();
                else {Toast.makeText(a,"Опиши, как отвечать. Стиль не изменён.",Toast.LENGTH_SHORT).show();show(a,after);}
            }),
            new CommandAppDialog.Action("Назад",false,()->show(a,after)));
    }
}

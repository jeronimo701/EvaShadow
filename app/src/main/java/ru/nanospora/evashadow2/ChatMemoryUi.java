package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class ChatMemoryUi {
    private ChatMemoryUi(){}
    static void show(Activity a,ChatMemoryStore store){
        try{
            var state=store.read();
            var choices=new ArrayList<CommandAppDialog.Choice>();
            choices.add(new CommandAppDialog.Choice(state.useInAnswers()?"Использование в ответах: включено":"Использование в ответах: выключено",
                "Можно отключить, не удаляя записи.",state.useInAnswers(),()->change(a,store,()->store.use(!state.useInAnswers()))));
            for(var fact:state.facts())
                choices.add(new CommandAppDialog.Choice(fact.text(),"Нажми, чтобы изменить или удалить",false,()->edit(a,store,fact)));
            String desc="Только явно сохранённые факты. Хранятся на телефоне и не отправляются в интернет.";
            if(state.facts().isEmpty())desc+=" Пока нет записей. Например: «Запомни, что меня зовут Дима».";
            var close=new CommandAppDialog.Action("Закрыть",true,null);
            if(state.facts().isEmpty())CommandAppDialog.show(a,"Что я помню",desc,choices,close);
            else CommandAppDialog.show(a,"Что я помню",desc,choices,
                    new CommandAppDialog.Action("Удалить всё",false,()->confirm(a,store,null)),close);
        }catch(IOException failure){toast(a,"Не удалось открыть память на телефоне.");}
    }
    private static void edit(Activity a,ChatMemoryStore store,ChatMemoryStore.Fact fact){
        var field=new EditText(a);
        field.setTextColor(0xfff6edff);field.setHintTextColor(0xffc8b8d8);
        field.setBackgroundTintList(ColorStateList.valueOf(0xffdaaeff));
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ChatMemoryText.MAX_FACT)});
        field.setMaxLines(5);field.setText(fact.text());field.setSelection(field.length());
        var dialog=CommandAppDialog.showContent(a,"Изменить факт",null,List.of(),field,true,
                new CommandAppDialog.Action("Сохранить",true,null,false),
                new CommandAppDialog.Action("Удалить",false,()->confirm(a,store,fact)),
                new CommandAppDialog.Action("Назад",false,()->show(a,store)));
        // Save stays open on failure; targeted wrapper below owns the active dialog reference.
        if(dialog!=null) {
            var root=dialog.getWindow().getDecorView();
            var views=new ArrayList<android.view.View>();
            root.findViewsWithText(views,"Сохранить",android.view.View.FIND_VIEWS_WITH_TEXT);
            for(var v:views)if(v instanceof android.widget.Button b&&"Сохранить".contentEquals(b.getText())){
                b.setOnClickListener(ignored->{
                    if(ChatMemoryText.clean(field.getText().toString()).isBlank()){field.setError("Напиши факт или выбери «Удалить».");return;}
                    try{store.edit(fact.id(),field.getText().toString());dialog.dismiss();show(a,store);}
                    catch(IllegalStateException duplicate){field.setError("Такой факт уже записан.");}
                    catch(IOException|IllegalArgumentException ex){field.setError("Не удалось сохранить факт.");}
                });break;
            }
        }
    }
    private static void confirm(Activity a,ChatMemoryStore store,ChatMemoryStore.Fact fact){
        boolean all=fact==null;
        FairyMenus.alert(a).setTitle(all?"Удалить все факты?":"Удалить этот факт?")
                .setMessage(all?"Память очистится. Уже показанные сообщения останутся без изменений.":fact.text())
                .setNegativeButton("Отмена",(d,w)->show(a,store))
                .setPositiveButton("Удалить",(d,w)->change(a,store,()->{if(all)store.clear();else store.delete(fact.id());}))
                .setOnCancelListener(d->show(a,store)).show();
    }
    private interface Edit {void run()throws IOException;}
    private static void change(Activity a,ChatMemoryStore store,Edit edit){
        try{edit.run();}
        catch(IOException failure){toast(a,"Не удалось изменить память на телефоне.");}
        show(a,store);
    }
    private static void toast(Activity a,String message){Toast.makeText(a,message,Toast.LENGTH_LONG).show();}
}

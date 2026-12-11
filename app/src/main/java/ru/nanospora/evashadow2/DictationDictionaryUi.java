package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

final class DictationDictionaryUi {
    private static final int IMPORT=38121,EXPORT=38122;
    private static final String HELP="Одна строка на правило: вариант, другой вариант = замена. "+
        "Пустая замена удаляет фразу, # в начале строки означает комментарий. "+
        "Совпадения не учитывают регистр и не заменяют части слов. Из совпадений с одинаковым началом выбирается длиннейшее; результаты повторно не обрабатываются. "+
        "Для переноса строки или табуляции укажи \\n или \\t как всю замену. Правила применяются только к диктовке, не к командам.";

    private static final String AI_PROMPT=
        "Составь словарь замен для приложения «Тень Евы» по моим примерам. Верни только содержимое TXT в UTF-8, без Markdown, заголовков и пояснений.\n"+
        "Каждое правило на отдельной строке: ошибочная фраза = правильное написание. Варианты слева разделяй запятой. Сохраняй регистр справа. Один вариант слева может встречаться только один раз.\n"+
        "Для удаления оставь правую часть пустой: э =\n"+
        "Удаляй только явно указанные звуки или фразы. Не удаляй обычные слова и предлоги: например, «у» в «у кассы». Не добавляй правила, которых я не просил.\n"+
        "Примеры формата (не включай их, если я их не указал):\nокдеск, ок деск = Okdesk\nзет пи эл = ZPL\nэ =\n\n"+
        "Мои термины и варианты распознавания: [вставь список]\nЧто удалять: [вставь список]";

    private static final int INK=0xfff6edff,MUTED=0xffc8b8d8;
    private static CommandAppDialog.Choice row(String title,Runnable click){
        return new CommandAppDialog.Choice(title,null,false,click);
    }
    private static CommandAppDialog.Action use(String title,Runnable click) {
        return new CommandAppDialog.Action(title,true,click);
    }
    private static CommandAppDialog.Action secondary(String title,Runnable click) {
        return new CommandAppDialog.Action(title,false,click);
    }
    private static TextView prose(Activity activity,String value) {
        TextView view=CommandAppDialog.text(activity,value,15,INK);
        view.setPadding(0,CommandAppDialog.dp(activity,6),0,CommandAppDialog.dp(activity,6));
        view.setLineSpacing(CommandAppDialog.dp(activity,3),1);
        return view;
    }
    private static void message(Activity activity,String title,String value,CommandAppDialog.Action... actions) {
        CommandAppDialog.showContent(activity,title,null,List.of(),prose(activity,value),true,actions);
    }

    static void show(Activity activity) {
        String current=DictationDictionaryStore.text(activity);
        int count=DictationDictionary.parse(current).count();
        boolean mask=DictationDictionaryStore.profanityMasked(activity);
        CommandAppDialog.show(activity,"Словарь диктовки","Правил: "+count+". Словарь хранится на этом телефоне.",
            List.of(
                row("Экспертные правила",()->DictationExpertSettings.show(activity)),
                new CommandAppDialog.Choice("Маскировать мат: "+(mask?"да":"нет"),
                    "Только при диктовке. Например: блядь → бл#дь. Словарь TXT не меняется.",
                    mask,()->{DictationDictionaryStore.setProfanityMasked(activity,!mask);show(activity);}),
                row("Править правила",()->edit(activity,current)),
                row("Импортировать TXT",()->pick(activity,true)),
                row("Экспортировать TXT",()->pick(activity,false)),
                new CommandAppDialog.Choice("Подсказка для модели",null,false,()->showPrompt(activity),false)
            ),
            new CommandAppDialog.Action("Формат словаря",false,
                ()->message(activity,"Формат словаря",HELP,use("Понятно",null)),false),
            secondary("Закрыть",null));
    }
    private static void showPrompt(Activity activity) {
        message(activity,"Подсказка для модели",AI_PROMPT,use("Копировать",()->{
            ClipboardManager clipboard=activity.getSystemService(ClipboardManager.class);
            if(clipboard==null){notice(activity,"Буфер обмена недоступен.");return;}
            clipboard.setPrimaryClip(ClipData.newPlainText("Словарь Тени Евы",AI_PROMPT));
            if(android.os.Build.VERSION.SDK_INT<33)notice(activity,"Подсказка скопирована.");
        }),secondary("Назад",null));
    }
    private static void edit(Activity activity,String current) {
        EditText rules=new EditText(activity);
        rules.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        rules.setFilters(new InputFilter[]{new InputFilter.LengthFilter(DictationDictionary.MAX_BYTES)});
        rules.setText(current);
        rules.setGravity(Gravity.TOP|Gravity.START);
        rules.setMinLines(4);
        rules.setMaxLines(9);
        rules.setTextSize(15);
        rules.setTextColor(INK);
        rules.setHintTextColor(MUTED);
        rules.setHint("Вариант, другой вариант = замена");
        rules.setContentDescription("Правила словаря");
        int pad=CommandAppDialog.dp(activity,12);
        rules.setPadding(pad,pad,pad,pad);
        rules.setBackground(CommandAppDialog.shape(activity,0xff38294b,13,0xff674e7f));
        Dialog[] editor=new Dialog[1];
        editor[0]=CommandAppDialog.showContent(activity,"Правила словаря",
            "По одному правилу на строку.",List.of(),rules,false,
            new CommandAppDialog.Action("Проверить",true,()->{
                final DictationDictionary parsed;
                try {parsed=DictationDictionary.parse(rules.getText().toString());}
                catch(IllegalArgumentException ex){rules.setError(ex.getMessage());return;}
                CommandAppDialog.showContent(activity,"Сохранить словарь?",null,List.of(),
                    preview(activity,parsed,"Это заменит текущий словарь на телефоне."),true,
                    use("Сохранить",()->{
                        DictationDictionaryStore.save(activity,parsed);
                        if(editor[0]!=null)editor[0].dismiss();
                        notice(activity,"Словарь сохранён.");
                    }),secondary("Назад",null));
            },false),secondary("Отмена",null));
    }
    private static void pick(Activity activity,boolean importFile) {
        Intent intent=new Intent(importFile?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE).setType(importFile?"*/*":"text/plain");
        if(!importFile)intent.putExtra(Intent.EXTRA_TITLE,"EvaShadow-dictionary.txt");
        try { activity.startActivityForResult(intent,importFile?IMPORT:EXPORT); }
        catch(ActivityNotFoundException ex) { notice(activity,"На устройстве нет выбора файлов Android."); }
    }
    static boolean result(Activity activity,int request,int result,Intent data) {
        if(request!=IMPORT&&request!=EXPORT)return false;
        if(result!=Activity.RESULT_OK||data==null||data.getData()==null)return true;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())) { notice(activity,"Выбранный документ недоступен.");return true; }
        String current=DictationDictionaryStore.text(activity);
        new Thread(()->{
            try {
                if(request==IMPORT) {
                    var incoming=DictationDictionary.parse(read(activity,uri));
                    post(activity,()->confirmImport(activity,incoming));
                }else {
                    byte[] bytes=current.getBytes(StandardCharsets.UTF_8);
                    try(OutputStream out=activity.getContentResolver().openOutputStream(uri,"wt")) {
                        if(out==null)throw new IOException();
                        out.write(bytes);
                    }
                    post(activity,()->notice(activity,"Словарь экспортирован."));
                }
            }catch(IllegalArgumentException ex) { post(activity,()->failure(activity,ex.getMessage())); }
            catch(IOException|SecurityException ex) {
                post(activity,()->failure(activity,request==IMPORT
                    ?"Не удалось прочитать документ. Нужен файл UTF‑8 размером до 64 КБ."
                    :"Не удалось записать выбранный документ."));
            }
        },"eva-dictionary-saf").start();
        return true;
    }
    private static String read(Activity activity,Uri uri) throws IOException {
        try(InputStream in=activity.getContentResolver().openInputStream(uri);
            ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            if(in==null)throw new IOException();
            byte[] buf=new byte[4096];
            for(int n;(n=in.read(buf))!=-1;) {
                if(out.size()+n>DictationDictionary.MAX_BYTES)
                    throw new IllegalArgumentException("Словарь больше 64 КБ.");
                out.write(buf,0,n);
            }
            return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(out.toByteArray())).toString();
        }
    }
    private static TextView preview(Activity activity,DictationDictionary dictionary,String description) {
        String raw=dictionary.text();
        int end=0;
        for(int i=0;i<12&&end<raw.length();i++)end=raw.indexOf('\n',end)+1;
        String sample=raw.substring(0,end);
        if(sample.length()>1500)sample=sample.substring(0,Character.isHighSurrogate(sample.charAt(1499))?1499:1500);
        boolean clipped=sample.length()<raw.length();
        return prose(activity,description+"\n\nПравил: "+dictionary.count()+" · вариантов: "+dictionary.aliases()+
            (raw.isEmpty()?"\n\nСловарь пуст.":"\n\n"+sample+(clipped?"…":"")));
    }
    private static void confirmImport(Activity activity,DictationDictionary incoming) {
        CommandAppDialog.showContent(activity,"Предпросмотр импорта",null,List.of(),
            preview(activity,incoming,"Объединить: сохранить свои правила, совпадающий вариант взять из файла. Заменить: оставить только правила из файла."),true,
            use("Объединить",()->{
                try {save(activity,DictationDictionary.parse(DictationDictionaryStore.text(activity)).merge(incoming));}
                catch(IllegalArgumentException ex){failure(activity,ex.getMessage());}
            }),
            secondary("Заменить",()->message(activity,"Заменить весь словарь?",
                incoming.count()==0?"Файл не содержит правил. Текущий словарь будет очищен.":
                    "Текущие правила будут удалены, останутся только правила из файла.",
                use("Заменить",()->save(activity,incoming)),secondary("Отмена",null))),
            secondary("Отмена",null));
    }
    private static void save(Activity activity,DictationDictionary dictionary) {
        DictationDictionaryStore.save(activity,dictionary);notice(activity,"Словарь сохранён.");
    }
    private static void failure(Activity activity,String text) {
        message(activity,"Словарь не изменён",text,use("Понятно",null));
    }
    private static void notice(Activity activity,String text) {
        Toast.makeText(activity,text,Toast.LENGTH_SHORT).show();
    }
    private static void post(Activity activity,Runnable task) {
        activity.runOnUiThread(()->{if(!activity.isFinishing()&&!activity.isDestroyed())task.run();});
    }
}

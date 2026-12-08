package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.PersistableBundle;
import android.os.SystemClock;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Routes explicitly requested searches; the default destination is the inline guest panel. */
final class OnlineSearch {
    private static final String PREF="onlineSearchProvider";
    private static final String CONSENT="onlineSearchAccepted";
    private static final String GIGA_HOME="https://giga.chat/portal#chat";
    private static final String GOOGLE_AI_HOME="https://www.google.com/ai";
    static final String COPIED_QUESTION="Вопрос для онлайн-поиска";

    static OnlineSearchRoute.Provider preferred(SharedPreferences prefs){
        try{return OnlineSearchRoute.Provider.valueOf(prefs.getString(PREF,OnlineSearchRoute.Provider.GOOGLE_AI.name()));}
        catch(RuntimeException invalid){return OnlineSearchRoute.Provider.GOOGLE_AI;}
    }
    static void settings(Activity a,SharedPreferences prefs){
        var current=preferred(prefs);
        CommandAppDialog.show(a,"Поиск в интернете",
            "Явные запросы открываются внутри Тени без входа. На обычную диктовку и заметки настройка не влияет.",
            List.of(
                new CommandAppDialog.Choice("Google AI Mode","Явный поисковый запрос отправляется в раздел Режим ИИ Google. Google может использовать временные файлы cookie отдельного гостевого окна. Если ответ не откроется, можно открыть гостевую страницу вручную.",current==OnlineSearchRoute.Provider.GOOGLE_AI,
                    ()->prefs.edit().putString(PREF,OnlineSearchRoute.Provider.GOOGLE_AI.name()).apply()),
                new CommandAppDialog.Choice("GigaChat","Публичный портал. Выбери вариант без входа и вставь вопрос, если гостевой режим доступен.",current==OnlineSearchRoute.Provider.GIGACHAT,
                    ()->prefs.edit().putString(PREF,OnlineSearchRoute.Provider.GIGACHAT.name()).apply())),
            new CommandAppDialog.Action("Открыть читалку",true,()->reader(a)),
            new CommandAppDialog.Action("Снова показать предупреждение",false,
                ()->prefs.edit().remove(CONSENT).apply()),
            new CommandAppDialog.Action("Закрыть",false,null));
    }
    static void reader(Activity a){a.startActivity(new Intent(a,OnlineAnswerReaderActivity.class));}

    static void confirm(Activity a,SharedPreferences prefs,OnlineSearchRoute.Request request,
                        BiConsumer<OnlineSearchRoute.Provider,String> showInline){
        var provider=request.override()==null?preferred(prefs):request.override();
        if(prefs.getBoolean(CONSENT,false)){showInline.accept(provider,request.query());return;}
        boolean google=provider==OnlineSearchRoute.Provider.GOOGLE_AI;
        String guidance=google?"Вопрос отправится в Google AI Mode через интернет. Открою ответ внутри Тени без входа. Для ответа Google нужны временные файлы cookie отдельного гостевого окна. Если режим недоступен, предложу открыть его гостевую страницу вручную."
            :"Откроется публичный портал GigaChat внутри Тени. Скопируй вопрос кнопкой, выбери вариант без входа и вставь его сама.";
        CommandAppDialog.show(a,google?"Поиск Google внутри Тени?":"GigaChat внутри Тени?",request.query()+"\n\n"+guidance+"\n\nПосле согласия явные онлайн-команды будут открываться без повторного вопроса.",
            List.of(),new CommandAppDialog.Action(google?"Искать внутри Тени":"Открыть внутри Тени",true,
                ()->{prefs.edit().putBoolean(CONSENT,true).apply();showInline.accept(provider,request.query());}),
            new CommandAppDialog.Action("Отмена",false,null));
    }

    static Uri guestUrl(OnlineSearchRoute.Provider provider,String query){
        if(provider!=OnlineSearchRoute.Provider.GOOGLE_AI)return Uri.parse(GIGA_HOME);
        return new Uri.Builder().scheme("https").authority("www.google.com").path("/search")
            .appendQueryParameter("udm","50").appendQueryParameter("q",query).build();
    }

    static Uri googleEntry(){
        return Uri.parse(GOOGLE_AI_HOME);
    }

    /** The only external exit, wired exclusively to the user's visible browser button. */
    static void explicitBrowser(Activity a,Uri initialGuestUrl,Consumer<String> status){
        Intent open=new Intent(Intent.ACTION_VIEW,initialGuestUrl).addCategory(Intent.CATEGORY_BROWSABLE);
        var resolved=a.getPackageManager().resolveActivity(open,PackageManager.MATCH_DEFAULT_ONLY);
        if(resolved==null||resolved.activityInfo==null){status.accept("Не нашла браузер для этой ссылки.");return;}
        OnlineAnswerHandoff.arm(resolved.activityInfo.packageName,SystemClock.elapsedRealtime());
        try{a.startActivity(open);}
        catch(RuntimeException refused){
            OnlineAnswerHandoff.arm(null,SystemClock.elapsedRealtime());
            status.accept("Не удалось открыть браузер.");
        }
    }

    static boolean copyQuery(Activity a,String query){
        var clipboard=a.getSystemService(ClipboardManager.class);
        if(clipboard==null)return false;
        var clip=ClipData.newPlainText(COPIED_QUESTION,query);
        var extras=new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
        clip.getDescription().setExtras(extras);
        try{clipboard.setPrimaryClip(clip);return true;}catch(RuntimeException noClipboard){return false;}
    }
}


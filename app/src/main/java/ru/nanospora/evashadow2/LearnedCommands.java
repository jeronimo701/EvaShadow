package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Typeface;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Exact, local aliases; speech used to teach an alias never reaches the dispatcher. */
final class LearnedCommands {
    static final int MAX_PHRASE=80, LIMIT=40;
    private static final Pattern TRAIN=Pattern.compile("^(?:научи команду|новая команда)(?:[ :]+(.+))?$");
    private static final Pattern WORDS=Pattern.compile("[\\p{L}\\p{N}]+(?:[ -][\\p{L}\\p{N}]+)*");
    private static final Pattern NEGATION=Pattern.compile("(?:^| )(?:не|нет|нельзя|никогда|если|иначе|когда|либо|или|затем|потом)(?: |$)");
    enum Action {
        TORCH_ON("Включить фонарик"), TORCH_OFF("Выключить фонарик"),
        VOLUME_UP("Увеличить громкость"), VOLUME_DOWN("Уменьшить громкость"),
        SHOW_COMMANDS("Показать команды");
        final String label;
        Action(String label){this.label=label;}
    }
    record Binding(String phrase,Action action,ComponentName component,String appName) {
        String label(){return action==null?"Приложение: "+appName:action.label;}
    }
    private record App(String label,ComponentName component) {}
    record CaptureResult(String error,Runnable cancel) {}
    interface Capture { CaptureResult start(BiConsumer<String,String> result); }

    private final Activity activity;
    private final Store store;
    private final Capture capture;
    private final Consumer<Action> execute;
    private final BiFunction<ComponentName,String,Boolean> open;
    private final Consumer<String> status;

    LearnedCommands(Activity a,Capture capture,Consumer<Action> execute,
                    BiFunction<ComponentName,String,Boolean> open,Consumer<String> status){
        activity=a;store=new Store(a.getSharedPreferences("learned_commands",Activity.MODE_PRIVATE));
        this.capture=capture;this.execute=execute;this.open=open;this.status=status;
    }

    static String phrase(String raw){
        if(raw==null||raw.length()>MAX_PHRASE+32||raw.indexOf('\n')>=0||raw.indexOf('\r')>=0
                ||raw.strip().endsWith("?"))return null;
        String value=Commands.stripCourtesy(raw).replace('\u2011','-').replace('\u2010','-');
        if(value.length()<3||value.length()>MAX_PHRASE||!WORDS.matcher(value).matches()
                ||NEGATION.matcher(value).find())return null;
        return value;
    }

    /** Null means no training request; empty means prompt for a phrase. */
    static String training(String raw){
        if(raw==null||raw.length()>180||raw.indexOf('\n')>=0||raw.indexOf('\r')>=0
                ||raw.strip().endsWith("?"))return null;
        var request=TRAIN.matcher(Commands.stripCourtesy(raw));
        if(!request.matches())return null;
        return request.group(1)==null?"":request.group(1).strip();
    }

    static boolean builtIn(String value){
        if(training(value)!=null||PhoneSwitches.parse(value)!=null||PhoneSwitches.containsSwitchChain(value)
                ||OfflinePhoneActions.parse(value)!=null||AppAliases.parse(value)!=null
                ||OnlineSearchRoute.parse(value)!=null||OnlineSearchRoute.reader(value)||WeatherPlaces.command(value)!=null||ShadowSmallTalk.parse(value)!=null)return true;
        return Commands.parseSequence(value).stream().anyMatch(command->command.kind()!=Commands.Kind.APP);
    }

    static Binding resolve(Store store,String raw,List<Commands.Command> parsed,
                           java.util.function.Predicate<String> installedName){
        Binding saved=store.find(raw);
        if(saved==null)return null;
        if(!parsed.isEmpty()&&(parsed.size()!=1||parsed.get(0).kind()!=Commands.Kind.APP
                ||installedName.test(parsed.get(0).name())))return null;
        return saved;
    }

    boolean dispatch(String raw,List<Commands.Command> parsed){
        Binding saved=resolve(store,raw,parsed,this::realAppName);
        if(saved==null)return false;
        if(saved.action()!=null){execute.accept(saved.action());return true;}
        if(!open.apply(saved.component(),saved.appName()))
            status.accept("Это приложение больше недоступно. Выбери другое в «Мои команды».");
        return true;
    }

    void show(){
        var rows=new ArrayList<CommandAppDialog.Choice>();
        for(var binding:store.all())rows.add(row("«"+binding.phrase()+"»",binding.label(),()->edit(binding,binding.phrase())));
        CommandAppDialog.show(activity,"Мои команды",
            rows.isEmpty()?"Сохрани свою фразу и выбери, что Тень по ней сделает.":"Срабатывают только точные сохранённые фразы. Всё хранится на этом телефоне.",
            rows,primary("Новая команда",()->edit(null,"")),secondary("Закрыть",null));
    }

    void teach(String prefill){edit(null,prefill);}

    private void edit(Binding before,String prefill){
        LinearLayout panel=new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        EditText input=new EditText(activity);
        input.setSingleLine(true);
        input.setText(prefill);
        input.setSelection(input.length());
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_PHRASE)});
        input.setHint("Например: открой рабочий чат");
        input.setContentDescription("Фраза команды");
        input.setTextColor(0xfff6edff);input.setHintTextColor(0xffc8b8d8);
        input.setTextSize(16);
        int pad=CommandAppDialog.dp(activity,12);
        input.setPadding(pad,pad,pad,pad);
        input.setBackground(CommandAppDialog.shape(activity,0xff38294b,13,0xff674e7f));
        panel.addView(input,new LinearLayout.LayoutParams(-1,-2));
        TextView note=CommandAppDialog.text(activity,"Фраза для обучения не выполняется.",14,0xffc8b8d8);
        note.setPadding(0,CommandAppDialog.dp(activity,8),0,0);
        panel.addView(note);
        Dialog[] dialog=new Dialog[1];
        Runnable[] stopTraining={null};
        var actions=new ArrayList<CommandAppDialog.Action>();
        actions.add(new CommandAppDialog.Action("Сказать фразу",false,()->{
            if(stopTraining[0]!=null)return;
            CaptureResult captureResult=capture.start((heard,error)->{
                stopTraining[0]=null;
                if(dialog[0]==null||!dialog[0].isShowing())return;
                if(error!=null||heard==null||heard.isBlank()){
                    note.setText(error==null?"Не разобрала фразу. Можно повторить или набрать её.":error);
                    return;
                }
                input.setText(heard);
                input.setSelection(input.length());
                note.setText("Проверь фразу перед сохранением. Я её не выполняла.");
            });
            stopTraining[0]=captureResult.cancel();
            String failure=captureResult.error();
            note.setText(failure==null?"Слушаю фразу для обучения…":failure);
        },false));
        actions.add(new CommandAppDialog.Action("Выбрать действие",true,()->{
            if(stopTraining[0]!=null){note.setText("Дождись, когда фраза появится в поле.");return;}
            String raw=input.getText().toString();
            String value=phrase(raw);
            if(value==null){
                input.setError("Нужна короткая фраза без вопроса, отрицания и дополнительных условий.");
                return;
            }
            var parsed=Commands.parseSequence(value);
            if(builtIn(value)||(!parsed.isEmpty()&&parsed.get(0).kind()==Commands.Kind.APP&&realAppName(parsed.get(0).name()))){
                input.setError("Эту фразу уже использует стандартная команда. Выбери другую.");
                return;
            }
            dialog[0].dismiss();
            choose(value,before);
        },false));
        if(before!=null)actions.add(secondary("Удалить команду",()->confirmDelete(before)));
        actions.add(secondary("Назад",this::show));
        dialog[0]=CommandAppDialog.showContent(activity,before==null?"Новая команда":"Изменить команду",null,
            List.of(),panel,false,actions.toArray(CommandAppDialog.Action[]::new));
        if(dialog[0]!=null){
            Runnable cancelTraining=()->{
                Runnable owned=stopTraining[0];
                stopTraining[0]=null;
                if(owned!=null)owned.run();
            };
            dialog[0].setOnCancelListener(ignored->cancelTraining.run());
            dialog[0].setOnDismissListener(ignored->cancelTraining.run());
        }
    }

    private void choose(String value,Binding before){
        var rows=new ArrayList<CommandAppDialog.Choice>();
        if(before!=null)rows.add(row("Оставить прежнее действие",before.label(),
            ()->confirmSave(new Binding(value,before.action(),before.component(),before.appName()),before)));
        for(Action action:Action.values())rows.add(row(action.label,null,()->confirmSave(new Binding(value,action,null,null),before)));
        CommandAppDialog.show(activity,"Действие для фразы","«"+value+"»",rows,
            primary("Выбрать приложение",()->appPicker(value,before)),
            secondary("Назад",()->edit(before,value)));
    }

    private void appPicker(String value,Binding before){
        var rows=new ArrayList<CommandAppDialog.Choice>();
        for(App app:apps())rows.add(row(app.label(),app.component().getPackageName(),
            ()->confirmSave(new Binding(value,null,app.component(),app.label()),before)));
        CommandAppDialog.show(activity,"Выбрать приложение",
            rows.isEmpty()?"Не нашла доступных приложений.":"Команда только откроет приложение.",
            rows,secondary("Назад",()->choose(value,before)));
    }

    private void confirmSave(Binding next,Binding before){
        var previous=store.find(next.phrase());
        boolean replacement=previous!=null&&(before==null||!before.phrase().equals(next.phrase()));
        String summary="«"+next.phrase()+"»\n"+next.label();
        if(replacement)summary+="\n\nЭта фраза уже сохранена: "+previous.label()+".";
        CommandAppDialog.show(activity,replacement?"Заменить команду?":"Сохранить команду?",summary,List.of(),
            primary(replacement?"Заменить":"Сохранить",()->{
                if(store.save(next,before==null?null:before.phrase())){
                    status.accept("Команда сохранена: «"+next.phrase()+"».");
                    show();
                }else CommandAppDialog.show(activity,"Не удалось сохранить",
                    "Можно сохранить до "+LIMIT+" команд. Удали ненужную и попробуй ещё раз.",List.of(),
                    secondary("Вернуться к списку",this::show));
            }),secondary("Назад",()->choose(next.phrase(),before)));
    }

    private void confirmDelete(Binding before){
        CommandAppDialog.show(activity,"Удалить команду?","«"+before.phrase()+"»",List.of(),
            primary("Удалить",()->{store.remove(before.phrase());show();}),
            secondary("Отмена",()->edit(before,before.phrase())));
    }

    private boolean realAppName(String name){
        if(name==null)return false;
        return apps().stream().anyMatch(app->Commands.normalize(app.label()).equals(name));
    }

    private List<App> apps(){
        var manager=activity.getPackageManager();
        var found=new LinkedHashMap<ComponentName,App>();
        var query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for(var result:manager.queryIntentActivities(query,0)){
            ActivityInfo info=result.activityInfo;
            if(info==null||!info.exported||!info.enabled||info.applicationInfo==null||!info.applicationInfo.enabled
                    ||activity.getPackageName().equals(info.packageName))continue;
            var component=new ComponentName(info.packageName,info.name);
            var raw=result.loadLabel(manager);
            String label=raw==null?"":raw.toString().replaceAll("[\\p{Cntrl}]"," ").strip();
            found.putIfAbsent(component,new App(label.isBlank()?info.packageName:label,component));
        }
        return found.values().stream().sorted(Comparator.comparing(App::label,String.CASE_INSENSITIVE_ORDER)
            .thenComparing(a->a.component().flattenToString())).collect(java.util.stream.Collectors.toList());
    }

    private static CommandAppDialog.Choice row(String title,String detail,Runnable action){
        return new CommandAppDialog.Choice(title,detail,false,action);
    }
    private static CommandAppDialog.Action primary(String title,Runnable action){
        return new CommandAppDialog.Action(title,true,action);
    }
    private static CommandAppDialog.Action secondary(String title,Runnable action){
        return new CommandAppDialog.Action(title,false,action);
    }

    static final class Store {
        private final SharedPreferences prefs;
        Store(SharedPreferences prefs){this.prefs=prefs;}

        Binding find(String raw){
            String key=phrase(raw);
            if(key==null)return null;
            try{
                String saved=prefs.getString(key,null);
                if(saved==null)return null;
                var row=new JSONObject(saved);
                if(row.has("action"))return new Binding(key,Action.valueOf(row.getString("action")),null,null);
                ComponentName component=ComponentName.unflattenFromString(row.getString("component"));
                String name=row.getString("name");
                return component==null||name.isBlank()?null:new Binding(key,null,component,name);
            }catch(Exception invalid){return null;}
        }

        List<Binding> all(){
            var list=new ArrayList<Binding>();
            for(String key:prefs.getAll().keySet()){
                Binding binding=find(key);
                if(binding!=null)list.add(binding);
            }
            list.sort(Comparator.comparing(Binding::phrase));
            return list;
        }

        boolean save(Binding binding,String previous){
            String key=phrase(binding.phrase());
            if(key==null||(binding.action()==null)==(binding.component()==null))return false;
            if(find(key)==null&&(previous==null||find(previous)==null)&&all().size()>=LIMIT)return false;
            try{
                var row=new JSONObject();
                if(binding.action()!=null)row.put("action",binding.action().name());
                else{
                    if(binding.appName()==null||binding.appName().isBlank())return false;
                    row.put("component",binding.component().flattenToString());row.put("name",binding.appName());
                }
                var editor=prefs.edit();
                if(previous!=null&&!key.equals(previous))editor.remove(previous);
                editor.putString(key,row.toString()).apply();
                return true;
            }catch(Exception failure){return false;}
        }

        void remove(String raw){
            String key=phrase(raw);
            if(key!=null)prefs.edit().remove(key).apply();
        }
    }
}

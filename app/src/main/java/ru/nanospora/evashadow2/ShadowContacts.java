package ru.nanospora.evashadow2;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Foreground contact picker. Never places calls, sends texts, stores numbers, or uses the network. */
final class ShadowContacts {
    static final int REQUEST=401;
    private static final long PERMISSION_WAIT_MS=120_000;
    private static final int MAX_MATCHES=32, MAX_PROVIDER_ROWS=120;
    private static final Pattern DIAL=Pattern.compile("^(?:позвони|набери)(?: (?:контакту|контакт))? (.+)$");
    private static final Pattern SMS=Pattern.compile(
            "^(?:(?:тень евы|ева|пожалуйста)[ ,!:]+){0,3}(?:напиши|подготовь|создай|открой) "
            +"(?:смс|sms|смс[- ]сообщение|сообщение смс)(?: (?:контакту|контакт))? +([^:]+?)(?:: *(.*))?$",
            Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    private static final Pattern SMS_BODY=Pattern.compile("^(.+?) (?:с текстом|текст сообщения) (.+)$",
            Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    private static final Pattern WORD=Pattern.compile("[\\p{L}][\\p{L}\\p{M}]*(?:[-'’][\\p{L}][\\p{L}\\p{M}]*)*");
    private static final Set<String> OTHER=Set.of("и","в","на","но","или","если","затем","потом","когда",
            "как","почему","контакту","контакт","мне","ему","ей","кому","номер","телефон","смс","sms",
            "андроид","телефоне","экстренным");
    private static final String[] PROJECTION={Phone.CONTACT_ID,Phone.DISPLAY_NAME,Phone.NUMBER,Phone.TYPE,Phone.LABEL};
    private static final class Ui {static final Handler MAIN=new Handler(Looper.getMainLooper());}
    private static final java.util.concurrent.ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static final Map<Activity,Pending> PENDING=new WeakHashMap<>();
    private static final Map<Activity,Integer> CURRENT=new WeakHashMap<>();
    private static int ticket;
    record Request(boolean sms,String recipient,String body) {}
    private record Pending(Request request,Consumer<String> status,int id) {}
    private record Candidate(String displayName,String type,String displayNumber,String number) {}
    private record Results(List<Candidate> choices,boolean incomplete) {}
    private ShadowContacts(){}

    static Request parse(String raw){
        if(raw==null||raw.length()>240||raw.indexOf('\n')>=0||raw.indexOf('\r')>=0)return null;
        String prepared=raw.replace('\u00a0',' ').replace('\u202f',' ').strip();
        var sms=SMS.matcher(prepared);
        if(sms.matches()){
            String who=sms.group(1),body=sms.group(2);
            if(body==null){
                var withBody=SMS_BODY.matcher(who);
                if(withBody.matches()){who=withBody.group(1);body=withBody.group(2);}
            }
            who=validName(who);
            if(who!=null)return new Request(true,who,body==null?"":body.strip());
            return null;
        }
        var call=DIAL.matcher(Commands.stripCourtesy(prepared));
        if(!call.matches())return null;
        String who=validName(call.group(1));
        return who==null?null:new Request(false,who,"");
    }

    private static String validName(String s){
        String name=Commands.stripCourtesy(s).replaceFirst("^(?:моей|моему) +","");
        if(name.length()<2||name.length()>65)return null;
        String[] tokens=name.split(" +");
        if(tokens.length>4)return null;
        for(String w:tokens)if(w.length()<2||OTHER.contains(w)||!WORD.matcher(w).matches())return null;
        return name;
    }

    private static String fold(String s){
        return s.toLowerCase(Locale.ROOT).replace('ё','е').replace('’','\'').replace('‐','-').replace('‑','-');
    }

    static List<String> forms(String word){
        String exact=fold(word);
        var variants=new LinkedHashSet<String>();
        variants.add(exact);
        int n=exact.length();
        if(n<3)return List.copyOf(variants);
        String stem=exact.substring(0,n-1);
        if(exact.endsWith("ой")&&n>4)variants.add(exact.substring(0,n-2)+"а");
        if(exact.endsWith("ей")&&n>4)variants.add(exact.substring(0,n-2)+"ая");
        if(exact.endsWith("ому")&&n>5)variants.add(exact.substring(0,n-3)+"ый");
        if(exact.endsWith("ему")&&n>5)variants.add(exact.substring(0,n-3)+"ий");
        if(exact.endsWith("е")){
            variants.add(stem+"а");variants.add(stem+"я");
        }
        if(exact.endsWith("у")){variants.add(stem);variants.add(stem+"а");}
        if(exact.endsWith("ю")){variants.add(stem+"й");variants.add(stem+"ь");variants.add(stem+"я");}
        if(exact.endsWith("ии")&&n>3)variants.add(stem+"я");
        return List.copyOf(variants);
    }

    static boolean matches(String requested,String display){
        if(requested==null||display==null)return false;
        var input=requested.split(" +");
        var name=new ArrayList<String>();
        var matcher=WORD.matcher(fold(display));
        while(matcher.find())name.add(matcher.group());
        if(input.length>name.size())return false;
        return matchTokens(input,0,name,new boolean[name.size()]);
    }

    private static boolean matchTokens(String[] input,int i,List<String> display,boolean[] used){
        if(i==input.length)return true;
        var variants=forms(input[i]);
        for(int j=0;j<display.size();j++)if(!used[j]&&variants.contains(display.get(j))){
            used[j]=true;
            if(matchTokens(input,i+1,display,used))return true;
            used[j]=false;
        }
        return false;
    }

    static String dialable(String s){
        if(s==null||!s.matches("\\+?[0-9][0-9\\s().-]{1,28}"))return null;
        String number=s.replaceAll("[\\s().-]","");
        return number.matches("\\+?[0-9]{3,15}")?number:null;
    }

    static boolean handle(Activity a,String raw,Consumer<String> status){
        var request=parse(raw);
        if(request==null)return false;
        int generation=++ticket;
        CURRENT.put(a,generation);
        if(a.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED){
            lookup(a,new Pending(request,status,generation));
            return true;
        }
        CommandAppDialog.show(a,"Разрешить поиск по контактам?",
                "Тень ищет имя только в адресной книге телефона и ничего не отправляет в интернет. Без разрешения можно продиктовать номер.",
                List.of(),
                new CommandAppDialog.Action("Запросить доступ",true,()->{
                    if(!alive(a,generation))return;
                    Pending pending=new Pending(request,status,generation);
                    PENDING.put(a,pending);
                    Ui.MAIN.postDelayed(()->{if(PENDING.get(a)==pending)PENDING.remove(a);},PERMISSION_WAIT_MS);
                    a.requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},REQUEST);
                }),
                new CommandAppDialog.Action("Не сейчас",false,()->status.accept("Доступ не запрошен. Можно продиктовать номер.")));
        return true;
    }

    static boolean permissionResult(Activity a,int code,int[] grants){
        if(code!=REQUEST)return false;
        Pending pending=PENDING.remove(a);
        if(pending==null||!alive(a,pending.id()))return true;
        if(grants!=null&&grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)
            lookup(a,pending);
        else pending.status().accept("Контакты недоступны. Можно продиктовать номер или разрешить доступ в настройках Android.");
        return true;
    }

    private static boolean alive(Activity a,int generation){
        return !a.isDestroyed()&&!a.isFinishing()&&Integer.valueOf(generation).equals(CURRENT.get(a));
    }

    private static void lookup(Activity a,Pending pending){
        pending.status().accept("Ищу в контактах телефона…");
        WORK.execute(()->{
            Results results=null;
            try{results=find(a,pending.request().recipient());}catch(RuntimeException ignored){}
            final Results found=results;
            Ui.MAIN.post(()->present(a,pending,found,0));
        });
    }

    private static void present(Activity a,Pending pending,Results found,int tries){
        if(!alive(a,pending.id()))return;
        if(!a.hasWindowFocus()){
            if(tries<10)Ui.MAIN.postDelayed(()->present(a,pending,found,tries+1),100);
            return;
        }
        if(found==null){pending.status().accept("Не удалось прочитать контакты. Проверь доступ или продиктуй номер.");return;}
        if(found.incomplete()){pending.status().accept("Слишком много совпадений. Назови имя и фамилию.");return;}
        if(found.choices().isEmpty()){pending.status().accept("Не нашла контакт с таким именем и номером. Попробуй полное имя или продиктуй номер.");return;}
        choose(a,pending,found.choices());
    }

    private static Results find(Activity a,String recipient){
        if(a.checkSelfPermission(Manifest.permission.READ_CONTACTS)!=PackageManager.PERMISSION_GRANTED)
            throw new SecurityException();
        var candidates=new LinkedHashMap<String,Candidate>();
        String first=recipient.split(" +",2)[0];
        var searches=new LinkedHashSet<>(forms(first));
        for(String form:List.copyOf(searches)){
            int e=form.indexOf('е');
            if(e>=0)searches.add(form.substring(0,e)+"ё"+form.substring(e+1));
        }
        boolean incomplete=false;
        for(String search:searches){
            Uri uri=Uri.withAppendedPath(Phone.CONTENT_FILTER_URI,Uri.encode(search));
            try(var cursor=a.getContentResolver().query(uri,PROJECTION,null,null,null)){
                if(cursor==null)continue;
                int scanned=0;
                while(cursor.moveToNext()){
                    if(++scanned>MAX_PROVIDER_ROWS){incomplete=true;break;}
                    String name=display(cursor.getString(1),90);
                    if(!matches(recipient,name))continue;
                    String shown=display(cursor.getString(2),32);
                    String number=dialable(shown);
                    if(number==null)continue;
                    String type=display(Phone.getTypeLabel(a.getResources(),cursor.getInt(3),cursor.getString(4)).toString(),35);
                    candidates.putIfAbsent(cursor.getLong(0)+":"+number,new Candidate(name,type,shown,number));
                    if(candidates.size()>MAX_MATCHES)return new Results(List.of(),true);
                }
            }
        }
        return new Results(List.copyOf(candidates.values()),incomplete&&candidates.isEmpty());
    }

    private static String display(String s,int limit){
        if(s==null)return "";
        String clean=s.replaceAll("[\\p{Cntrl}\\p{Cf}]+"," ").strip();
        return clean.length()<=limit?clean:"";
    }

    private static void choose(Activity a,Pending pending,List<Candidate> contacts){
        var choices=new ArrayList<CommandAppDialog.Choice>();
        for(Candidate entry:contacts)choices.add(new CommandAppDialog.Choice(entry.displayName(),
                (entry.type().isEmpty()?"":entry.type()+" · ")+entry.displayNumber(),false,
                ()->confirm(a,pending,entry)));
        boolean sms=pending.request().sms();
        CommandAppDialog.show(a,sms?"Кому написать SMS?":"Кому позвонить?",
                "Выбери контакт и нужный номер. Тень сама не позвонит и не отправит сообщение.",
                choices,new CommandAppDialog.Action("Отмена",false,null));
        pending.status().accept("Выбери контакт и номер.");
    }

    private static void confirm(Activity a,Pending pending,Candidate entry){
        if(!alive(a,pending.id()))return;
        Request request=pending.request();
        String details=entry.displayName()+" · "+entry.displayNumber();
        if(request.sms()&&!request.body().isBlank())details+="\n\n"+request.body();
        details+=request.sms()?"\n\nЧерновик откроется без отправки.":"\n\nЗвонок начнётся только после нажатия в звонилке.";
        CommandAppDialog.show(a,request.sms()?"Открыть черновик SMS?":"Открыть номер в звонилке?",details,List.of(),
                new CommandAppDialog.Action(request.sms()?"Открыть черновик":"Открыть звонилку",true,
                        ()->launch(a,pending,entry.number())),
                new CommandAppDialog.Action("Отмена",false,null));
    }

    private static void launch(Activity a,Pending pending,String number){
        if(!alive(a,pending.id()))return;
        Request request=pending.request();
        Intent intent=request.sms()?new Intent(Intent.ACTION_SENDTO,Uri.fromParts("smsto",number,null))
                :new Intent(Intent.ACTION_DIAL,Uri.fromParts("tel",number,null));
        if(request.sms()&&!request.body().isBlank())intent.putExtra("sms_body",request.body());
        try{
            a.startActivity(intent);
            pending.status().accept(request.sms()?"Открыла черновик. Проверь получателя и текст.":"Открыла номер в звонилке.");
        }catch(ActivityNotFoundException|SecurityException unavailable){
            pending.status().accept(request.sms()?"Не нашла приложение SMS.":"Не нашла звонилку.");
        }
    }
}
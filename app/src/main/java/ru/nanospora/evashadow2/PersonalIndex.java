package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import org.json.JSONObject;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class PersonalIndex {
    static final int MAX_NOTES=400, MAX_TITLE=120, MAX_BODY=12000;
    record Note(String id,String title,String body){}
    record Hit(Note note,String searchable,boolean command){}
    record Progress(String state,int done,int total) {}
    static final List<Note> COMMANDS=List.of(
        new Note("commands","Команды ассистента","Скажи «покажи команды», чтобы открыть справку. Можно создать свои команды."),
        new Note("time","Время и таймер","Скажи «сколько времени» или «таймер на пять минут»."),
        new Note("phone","Управление телефоном","Скажи «включи фонарик» или «громкость на 70 процентов»."),
        new Note("search","Локальный поиск","Искать можно только в своих заметках и памятке по командам. В интернет ничего не отправляется."),
        new Note("apps","Запуск приложений","Скажи «открой браузер» или привяжи фразу к приложению в «Мои команды».")
    );
    private static PersonalIndex instance;
    static synchronized PersonalIndex get(Context context){
        if(instance==null)instance=new PersonalIndex(context.getApplicationContext());
        return instance;
    }
    private final Context app;
    private final PersonalPdfStore pdfs;
    private final java.util.concurrent.ExecutorService imports=Executors.newSingleThreadExecutor();
    private volatile Progress importProgress;
    private volatile boolean preparingImportedIndex;
    private Consumer<String> pendingImportResult;
    private String pendingImportCaption;
    private String lastImportCaption;
    private final java.util.concurrent.atomic.AtomicBoolean importing=new java.util.concurrent.atomic.AtomicBoolean();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Runnable> listeners=new CopyOnWriteArrayList<>();
    private final java.util.concurrent.ExecutorService worker=Executors.newSingleThreadExecutor();
    private final java.util.concurrent.ExecutorService disk=Executors.newSingleThreadExecutor();
    private final java.util.concurrent.atomic.AtomicInteger generation=new java.util.concurrent.atomic.AtomicInteger();
    private volatile List<Hit> index=List.of();
    private volatile int revision;
    private volatile Progress progress=new Progress("pending",0,0);
    private volatile boolean paused;

    private PersonalIndex(Context app){this.app=app;this.pdfs=new PersonalPdfStore(app);rebuild();}
    void addListener(Runnable listener){listeners.add(listener);}
    void removeListener(Runnable listener){listeners.remove(listener);}
    Progress progress(){var current=importProgress;return current==null?progress:current;}
    boolean importing(){return importing.get();}
    private void importReport(String state,int done,int total){
        var previous=importProgress;
        if(previous!=null&&previous.state().equals(state)&&previous.done()==done&&previous.total()==total)return;
        importProgress=new Progress(state,done,total);ui.post(this::notifyListeners);
    }
    private void checkPdfProgress(int done,int total) throws InterruptedException{
        if(done>0&&done<total)Thread.sleep(24);
        while(paused||MicLease.busy()||tooHot()){
            String state=paused?"pdf_paused":MicLease.busy()?"pdf_voice":"pdf_hot";
            importReport(state,done,total);
            Thread.sleep(state.equals("pdf_hot")?1000:120);
        }
        var last=importProgress;
        if(last==null||!last.state().equals("pdf")||done%5==0||done==total)importReport("pdf",done,total);
    }
    private boolean tooHot(){
        if(android.os.Build.VERSION.SDK_INT<29)return false;
        var power=app.getSystemService(android.os.PowerManager.class);
        return power!=null&&power.getCurrentThermalStatus()>=android.os.PowerManager.THERMAL_STATUS_SEVERE;
    }
    int revision(){return revision;}
    boolean paused(){return paused;}
    void pause(boolean value){paused=value;ui.post(this::notifyListeners);}
    String lastImportCaption(){return lastImportCaption;}
    boolean preparingImportedIndex(){return preparingImportedIndex;}
    private void notifyListeners(){
        Consumer<String> completion=null;
        if(pendingImportResult!=null&&(progress.state().equals("done")||progress.state().equals("error"))){
            completion=pendingImportResult;pendingImportResult=null;
            lastImportCaption=progress.state().equals("done")?pendingImportCaption:
                "Файл сохранён, но не удалось обновить поисковый индекс.";
            pendingImportCaption=null;preparingImportedIndex=false;importing.set(false);
        }
        for(Runnable listener:listeners)listener.run();
        if(completion!=null)completion.accept(lastImportCaption);
    }
    private void report(String state,int done,int total){
        progress=new Progress(state,done,total);
        ui.post(this::notifyListeners);
    }
    private SharedPreferences prefs(){return app.getSharedPreferences("eva2_personal_notes",Context.MODE_PRIVATE);}

    private void rebuild(){
        int ticket=generation.incrementAndGet();
        report("pending",0,0);
        worker.execute(()->{
            if(ticket!=generation.get())return;
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            try{
                var docs=new ArrayList<Note>();
                for(var entry:prefs().getAll().entrySet()){
                    if(docs.size()>=MAX_NOTES)break;
                    if(!(entry.getValue() instanceof String raw))continue;
                    try{
                        var item=new JSONObject(raw);
                        String title=item.getString("title"),body=item.getString("body");
                        if(title.length()>MAX_TITLE||body.length()>MAX_BODY)continue;
                        docs.add(new Note(entry.getKey(),title,body));
                    }catch(org.json.JSONException ignored){}
                }
                pdfs.readInto(docs);
                docs.sort(Comparator.comparing(Note::title,String.CASE_INSENSITIVE_ORDER));
                docs.addAll(COMMANDS);
                var built=new ArrayList<Hit>();
                int done=0,total=docs.size();
                report("indexing",done,total);
                for(Note note:docs){
                    if(preparingImportedIndex&&done>0&&done%4==0)Thread.sleep(16);
                    while(paused||MicLease.busy()||(preparingImportedIndex&&tooHot())){
                        if(ticket!=generation.get())return;
                        String state=paused?"paused":MicLease.busy()?"voice":"hot";
                        if(!progress.state().equals(state))report(state,done,total);
                        Thread.sleep(state.equals("hot")?1000:100);
                    }
                    if(ticket!=generation.get())return;
                    built.add(new Hit(note,normalized(note.title()+" "+note.body()),done>=total-COMMANDS.size()));
                    done++;
                    if(done%8==0||!progress.state().equals("indexing"))report("indexing",done,total);
                }
                if(ticket!=generation.get())return;
                index=List.copyOf(built);revision=ticket;report("done",done,total);
            }catch(InterruptedException stopped){Thread.currentThread().interrupt();}
            catch(RuntimeException failure){if(ticket==generation.get())report("error",0,0);}
        });
    }

    List<Hit> search(String query){return search(index,query);}
    static List<Hit> search(List<Hit> records,String query){
        String cleaned=normalized(query);
        String[] parts=cleaned.isEmpty()?new String[0]:cleaned.split(" ");
        var hits=new ArrayList<Hit>();
        for(Hit hit:records){
            boolean matches=true;
            for(String part:parts)if(!hit.searchable().contains(part)){matches=false;break;}
            if(matches){hits.add(hit);if(hits.size()>=40)break;}
        }
        return hits;
    }
    static String normalized(String text){
        return Normalizer.normalize(text,Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace('ё','е')
            .replaceAll("[^\\p{L}\\p{N}]+"," ").strip();
    }

    record Sources(String excerpts,String names){}
    Sources sources(String question){
        var terms=new java.util.LinkedHashSet<String>();
        for(String word:normalized(question).split(" ")){
            if(word.length()>=3&&!java.util.Set.of("что","как","это","для","или","где","при","про","документам").contains(word)){
                terms.add(word);if(terms.size()==15)break;
            }
        }
        record Ranked(Note note,int count,String lead){}
        var ranked=new ArrayList<Ranked>();
        for(var hit:index){
            if(hit.command())continue;
            int matched=0;String lead="";
            for(String term:terms)if(hit.searchable().contains(term)){matched++;if(lead.isEmpty())lead=term;}
            if(matched>0)ranked.add(new Ranked(hit.note(),matched,lead));
        }
        ranked.sort(Comparator.comparingInt(Ranked::count).reversed());
        var texts=new StringBuilder();
        var names=new java.util.LinkedHashSet<String>();
        for(int i=0;i<Math.min(3,ranked.size());i++){
            var row=ranked.get(i);var n=row.note();String body=n.body();
            int at=body.toLowerCase(Locale.ROOT).replace('ё','е').indexOf(row.lead());
            int start=Math.max(0,at-130),end=Math.min(body.length(),start+430);
            texts.append('[').append(n.title()).append("] ").append(body,start,end).append('\n');
            names.add(n.title());
        }
        return new Sources(texts.toString(),String.join("\n",names));
    }

    void importDocument(android.net.Uri source,Consumer<String> result){
        if(!importing.compareAndSet(false,true)){result.accept("Один файл уже импортируется.");return;}
        importReport("pdf",0,0);
        lastImportCaption=null;
        PersonalIndexService.begin(app);
        imports.execute(()->{
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
            try{
                var meta=PersonalDocuments.inspect(app.getContentResolver(),source);
                if(meta.pdf()){
                    var report=pdfs.add(app,source,meta.title(),this::checkPdfProgress);
                    String caption="PDF добавлен. Страниц с текстом: "+report.textPages()+" из "+report.pages()+".";
                    if(report.textPages()<report.pages())caption+=" Остальные страницы пропущены: текст не извлечён.";
                    finishSavedImport(caption,result);
                }else{
                    var docs=PersonalDocuments.readText(app.getContentResolver(),source,meta.title());
                    disk.execute(()->saveTextImport(docs,result));
                }
            }catch(java.nio.charset.CharacterCodingException bad){finishImport("Файл должен быть в кодировке UTF-8.",result);}
            catch(InterruptedException stopped){Thread.currentThread().interrupt();finishImport("Импорт остановлен.",result);}
            catch(SecurityException denied){finishImport("PDF закрыт паролем или доступ к файлу отозван.",result);}
            catch(java.io.IOException error){
                String message=error.getMessage();
                finishImport(message==null||message.matches("^[ -~]+$")?"Не удалось прочитать файл.":message,result);
            }
            catch(Exception failure){finishImport("Не удалось импортировать документ. Прежние записи сохранены.",result);}
        });
    }

    private void saveTextImport(List<PersonalDocuments.Document> docs,Consumer<String> result){
        try{
            var store=prefs();
            if(store.getAll().size()+docs.size()>MAX_NOTES){finishImport("В личной базе закончилось место для заметок.",result);return;}
            var edit=store.edit();
            for(var doc:docs){
                String value=new JSONObject().put("title",doc.title()).put("body",doc.content()).toString();
                edit.putString(UUID.randomUUID().toString(),value);
            }
            if(!edit.commit()){finishImport("Не удалось сохранить текст.",result);return;}
            finishSavedImport("Документ добавлен. Поиск обновлён.",result);
        }catch(Exception failure){finishImport("Не удалось импортировать документ.",result);}
    }

    private void finishSavedImport(String caption,Consumer<String> result){
        ui.post(()->{
            pendingImportResult=result;pendingImportCaption=caption;
            preparingImportedIndex=true;importProgress=null;
            rebuild();
        });
    }

    private void finishImport(String caption,Consumer<String> result){
        ui.post(()->{
            lastImportCaption=caption;
            importProgress=null;importing.set(false);
            notifyListeners();result.accept(caption);
        });
    }

    void save(Note original,String title,String body,Consumer<Boolean> result){
        disk.execute(()->{
            boolean ok=false;
            try{
                if(title.isBlank()||title.length()>MAX_TITLE||body.length()>MAX_BODY||
                    (original==null&&prefs().getAll().size()>=MAX_NOTES)){
                    ui.post(()->result.accept(false));return;
                }
                String id=original==null?UUID.randomUUID().toString():original.id();
                String payload=new JSONObject().put("title",title.strip()).put("body",body.strip()).toString();
                ok=prefs().edit().putString(id,payload).commit();
            }catch(Exception ignored){}
            if(ok)rebuild();
            final boolean saved=ok;ui.post(()->result.accept(saved));
        });
    }
    void delete(Note note,Consumer<Boolean> result){
        disk.execute(()->{
            boolean ok=false;
            try{
                if(PersonalPdfStore.isPdf(note.id()))ok=!importing()&&pdfs.deleteDocument(note.id());
                else ok=prefs().edit().remove(note.id()).commit();
            }catch(RuntimeException ignored){}
            if(ok)rebuild();final boolean deleted=ok;ui.post(()->result.accept(deleted));
        });
    }
}

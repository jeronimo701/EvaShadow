package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ListView;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.os.Process;
import android.provider.DocumentsContract;
import android.text.Editable;
import android.text.TextWatcher;

import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Function;

/** Optional local sources screen. User chooses each kind and each exact folder. */
public final class MediaSourceActivity extends Activity {
    static final String EXTRA_QUERY="query";
    private static final int TREE=5831,AUDIO_PERMISSION=5832,PHOTO_PERMISSION=5833;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private MediaSourceIndex index;
    private TextView status;
    private EditText search;
    private LinearLayout results;
    private List<MediaSourceIndex.Entry> rows=java.util.Collections.emptyList();
    private CancellationSignal active;
    private boolean destroyed, visible;
    private final android.os.Handler screen=new android.os.Handler(android.os.Looper.getMainLooper());
    private volatile int generation;
    private int runningJob;
    private Dialog folderDialog;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(Build.VERSION.SDK_INT<29){FairyMenus.alert(this).setMessage("Источники фото и музыки доступны с Android 10.")
                .setPositiveButton("Закрыть",(d,n)->finish()).setOnCancelListener(d->finish()).show();return;}
        index=new MediaSourceIndex(this,message->{ int job=runningJob; runOnUiThread(()->{if(!destroyed&&job==generation)status.setText(message);}); });
        getWindow().setStatusBarColor(EvaGlass.WALL);getWindow().setNavigationBarColor(EvaGlass.WALL_LOWER);
        var column=column();column.setPadding(dp(16),dp(8),dp(16),dp(12));column.setBackground(EvaGlass.background());
        var heading=new LinearLayout(this);heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        var back=action("‹",this::finish,false);back.setContentDescription("Назад");
        var backSlot=new LinearLayout.LayoutParams(dp(48),dp(48));backSlot.setMarginEnd(dp(10));heading.addView(back,backSlot);
        var title=label("Источники поиска",23,EvaGlass.FG);title.setAccessibilityHeading(true);heading.addView(title);
        space(column,heading,2,8);
        search=field("Найти в добавленных папках");
        space(column,search,0,8);
        shortcutRow(column,action("Фото",()->requestDiscovery(MediaSourceRules.Kind.PHOTO),true),
                action("Музыка",()->requestDiscovery(MediaSourceRules.Kind.AUDIO),true));
        shortcutRow(column,action("Папка через Android",this::pickFolder,false),
                action("Управлять папками",this::removeSources,false));
        var update=new LinearLayout(this);update.setGravity(android.view.Gravity.CENTER_VERTICAL);
        status=label("",13,EvaGlass.MUTED);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        update.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        var refresh=action("↻",this::rebuild,false);refresh.setContentDescription("Обновить каталог");
        var refreshSlot=new LinearLayout.LayoutParams(dp(48),dp(48));refreshSlot.setMarginStart(dp(8));update.addView(refresh,refreshSlot);
        space(column,update,0,6);
        var scroll=new ScrollView(this);results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(results);column.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){showRows(s.toString());}
            public void afterTextChanged(Editable s){}
        });
        column.setFocusableInTouchMode(true);setContentView(column);column.requestFocus();
        final String query=getIntent().getStringExtra(EXTRA_QUERY);
        if(query!=null)search.setText(query);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){
        var c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;
    }
    private TextView label(String value,int size,int color){
        return CommandAppDialog.text(this,value,size,color);
    }
    private TextView add(LinearLayout layout,String value,int size){
        var t=label(value,size,size>=20?EvaGlass.FG:EvaGlass.MUTED);space(layout,t,4,4);return t;
    }
    private EditText field(String hint){
        var input=new EditText(this);input.setHint(hint);input.setContentDescription(hint);input.setSingleLine(true);
        input.setTextColor(EvaGlass.FG);input.setHintTextColor(EvaGlass.MUTED);input.setTextSize(15);
        input.setPadding(dp(13),dp(8),dp(13),dp(8));input.setMinHeight(dp(48));
        input.setBackground(EvaGlass.pane(this,14,false));
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        return input;
    }
    private void space(LinearLayout parent,View child,int above,int below){
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(above);lp.bottomMargin=dp(below);parent.addView(child,lp);
    }
    private Button action(String value,Runnable run,boolean primary){
        var b=new Button(this);b.setText(value);b.setTextSize(14);b.setAllCaps(false);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setTextColor(EvaGlass.FG);b.setGravity(android.view.Gravity.CENTER);b.setPadding(dp(8),dp(4),dp(8),dp(4));
        b.setStateListAnimator(null);b.setBackgroundTintList(null);b.setBackground(EvaGlass.tile(this,14,primary));b.setOnClickListener(v->run.run());return b;
    }
    private void shortcutRow(LinearLayout parent,Button first,Button second){
        var row=new LinearLayout(this);row.setBaselineAligned(false);
        var lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMarginEnd(dp(8));row.addView(first,lp);
        row.addView(second,new LinearLayout.LayoutParams(0,-1,1));space(parent,row,0,6);
    }
    private void button(LinearLayout parent,String value,Runnable run){
        var item=action(value,run,false);item.setGravity(android.view.Gravity.CENTER_VERTICAL|android.view.Gravity.START);
        item.setPadding(dp(12),dp(7),dp(12),dp(7));space(parent,item,0,5);
    }
    private void showRows(String query){
        results.removeAllViews();int count=0;
        for(var row:rows){
            if(!MediaSourceRules.matches(query,row.name(),row.relativePath(),row.detail()))continue;
            if(count++>=100){add(results,"Показаны первые 100 совпадений. Уточни поиск.",14);break;}
            String extra=row.detail().trim().isEmpty()?"":" · "+row.detail();
            button(results,row.name()+"\n"+row.relativePath()+extra,()->validate(row,()->chooseAction(row)));
        }
        if(count==0)add(results,"Ничего не найдено в выбранных источниках.",14);
    }
    private void validate(MediaSourceIndex.Entry entry,Runnable action){
        String before=status.getText().toString();
        background("Проверяю доступ…",token->index.stillMatches(entry,token),valid->{
            if(valid){status.setText(before);action.run();}
            else{MediaCatalogService.invalidate();reload();notice("Файл перемещён, удалён или больше недоступен.");}
        });
    }
    private void chooseAction(MediaSourceIndex.Entry entry){
        
        if(entry.tree()==null){open(entry);return;}
        CommandAppDialog.show(this,entry.name(),
            "В каталоге сохранено имя файла. Можно открыть оригинал или импортировать текст для поиска. Исходный файл останется на месте.",
            List.of(),new CommandAppDialog.Action("Отмена",false,null),
            new CommandAppDialog.Action("Открыть",false,()->validate(entry,()->open(entry))),
            new CommandAppDialog.Action("Импортировать текст",true,()->validate(entry,()->{
                var screen=new java.lang.ref.WeakReference<>(this);
                PersonalIndex.get(this).importDocument(entry.uri(),message->{
                    var activity=screen.get();if(activity!=null)activity.notice(message);
                });
            })));
    }
    private void open(MediaSourceIndex.Entry entry){
        
        var intent=new Intent(Intent.ACTION_VIEW).setDataAndType(entry.uri(),entry.mime())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Выбранный файл",entry.uri()));
        try{startActivity(intent);}catch(ActivityNotFoundException|SecurityException unavailable){
            notice("Не удалось открыть файл. Проверь доступ и приложение для этого формата.");
        }
    }
    private void notice(String text){if(!destroyed&&!isFinishing())Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private <T> void background(String message,Function<CancellationSignal,T> go,Consumer<T> done){
        if(destroyed)return;
        if(active!=null)active.cancel();
        var signal=new CancellationSignal();active=signal;int job=++generation;
        status.setText(message);
        worker.execute(()->{
            try{
                runningJob=job;Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                signal.throwIfCanceled();
                final T data=go.apply(signal);
                runOnUiThread(()->{if(!destroyed&&!isFinishing()&&job==generation&&!signal.isCanceled())done.accept(data);});
            }catch(OperationCanceledException stopped){/* Superseded. */}
            catch(RuntimeException error){runOnUiThread(()->{
                if(!destroyed&&!isFinishing()&&job==generation){rows=java.util.Collections.emptyList();showRows(search.getText().toString());
                    status.setText("Не удалось прочитать список. Проверь доступ или носитель.");
                }
            });}
        });
    }
    private final Runnable inspectService=this::reload;
    private void rebuild(){
        if(!visible||index==null)return;
        if(active!=null){active.cancel();active=null;}
        generation++;rows=java.util.Collections.emptyList();showRows(search.getText().toString());
        var stamp=index.stamp();
        if(stamp.settings().media().isEmpty()&&stamp.settings().documents().isEmpty()){
            MediaCatalogService.invalidate();stopService(new Intent(this,MediaCatalogService.class));reload();return;
        }
        if(MediaCatalogService.begin(this,stamp)){
            reload();
        }else{
            loadOnScreen("Фоновая индексация недоступна. Читаю каталог, пока экран открыт:",stamp.settings());
        }
    }
    private void reload(){
        screen.removeCallbacks(inspectService);
        if(!visible||index==null)return;
        var stamp=index.stamp();
        var saved=MediaCatalogService.current(stamp);
        if(saved!=null&&saved.running()){
            rows=java.util.Collections.emptyList();showRows(search.getText().toString());
            status.setText(saved.status());screen.postDelayed(inspectService,300);return;
        }
        if(saved!=null&&saved.catalog()!=null){showCatalog(stamp.settings(),saved.catalog());return;}
        if(saved!=null&&saved.status()!=null){
            rows=java.util.Collections.emptyList();showRows(search.getText().toString());
            status.setText(saved.status());return;
        }
        if(!stamp.settings().media().isEmpty()||!stamp.settings().documents().isEmpty()){
            if(MediaCatalogService.begin(this,stamp)){
                status.setText("Готовлю каталог…");screen.postDelayed(inspectService,300);return;
            }
        }
        loadOnScreen("Читаю метаданные выбранных источников:",stamp.settings());
    }
    private void loadOnScreen(String message,MediaSourceIndex.Settings settings){

        rows=java.util.Collections.emptyList();showRows(search.getText().toString());
        background(message,token->index.catalog(settings,token),data->showCatalog(settings,data));
    }
    private void showCatalog(MediaSourceIndex.Settings settings,MediaSourceIndex.Catalog data){
            rows=data.entries();showRows(search.getText().toString());
            String text="Выбрано источников: "+(settings.media().size()+settings.documents().size())+". Файлов: "+rows.size()+".";
            if(data.truncated())text+=" Достигнут предел 2 000 результатов.";
            if(data.unavailableSources()>0)text+=" Недоступных источников: "+data.unavailableSources()+".";
            status.setText(text);
    }
    private void requestDiscovery(MediaSourceRules.Kind kind){
        if(MediaSourceIndex.allowed(this,kind)){discover(kind);return;}
        CommandAppDialog.show(this,kind==MediaSourceRules.Kind.AUDIO?"Папки с музыкой":"Папки с фото",
            "Android попросит доступ к этой категории. Феечка покажет имена папок и количество файлов. В поиск попадут только папки, которые ты отметишь.",
            List.of(),new CommandAppDialog.Action("Отмена",false,null),
            new CommandAppDialog.Action("Продолжить",true,()->requestPermissions(MediaSourceIndex.permissions(kind),
                kind==MediaSourceRules.Kind.AUDIO?AUDIO_PERMISSION:PHOTO_PERMISSION)));
    }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(code!=AUDIO_PERMISSION&&code!=PHOTO_PERMISSION)return;
        var kind=code==AUDIO_PERMISSION?MediaSourceRules.Kind.AUDIO:MediaSourceRules.Kind.PHOTO;
        if(MediaSourceIndex.allowed(this,kind))discover(kind);
        else notice("Доступ не выдан. Ничего не добавлено.");
    }
    private void discover(MediaSourceRules.Kind kind){
        screen.removeCallbacks(inspectService);
        background("Ищу названия папок…",token->index.suggest(kind,token),data->{
            status.setText(data.approximate()?"Показана ограниченная выборка папок.":"Готово. Отметь нужные папки.");
            var suggestions=data.folders();
            if(suggestions.isEmpty()){notice("Нет доступных папок в этой категории.");return;}
            var before=index.readSettings();
            var options=new ArrayList<FolderOption>();var marked=new LinkedHashSet<Integer>();
            for(int i=0;i<suggestions.size();i++){
                var row=suggestions.get(i);var folder=row.folder();
                options.add(new FolderOption(folderName(folder.label()),folderPath(folder),Integer.toString(row.examples())));
                if(before.media().contains(folder))marked.add(i);
            }
            chooseFolders(kind==MediaSourceRules.Kind.AUDIO?"Папки с музыкой":"Папки с фото",
                "В поиск попадут только отмеченные папки.",options,marked,"Применить",true,selection->{
                    // Replace only choices represented in this discovery result; preserve other categories,
                    // unavailable folders and the current document grants.
                    var current=index.readSettings();var choices=new LinkedHashSet<>(current.media());
                    for(int i=0;i<suggestions.size();i++){
                        var folder=suggestions.get(i).folder();
                        if(selection.contains(i))choices.add(folder);else choices.remove(folder);
                    }
                    if(index.setSources(choices,current.documents())){rebuild();return true;}
                    notice("Можно выбрать не больше 48 источников.");return false;
                });
        });
    }
    private record FolderOption(String name,String detail,String count){}
    private String folderName(String path){
        if("/".equals(path))return "Корень хранилища";
        int i=Math.max(path.lastIndexOf('/'),path.lastIndexOf(':'));return i>=0&&i+1<path.length()?path.substring(i+1):path;
    }
    private String folderPath(MediaSourceRules.Folder folder){
        return folder.label()+(folder.volume().equals("external_primary")?"":"  ·  "+folder.volume());
    }
    private void chooseFolders(String title,String note,List<FolderOption> options,LinkedHashSet<Integer> selected,
            String applyText,boolean allowEmpty,Function<LinkedHashSet<Integer>,Boolean> apply){
        if(folderDialog!=null)folderDialog.dismiss();
        var dialog=new Dialog(this);folderDialog=dialog;
        var panel=column();panel.setPadding(dp(16),dp(12),dp(16),dp(12));
        panel.setBackground(EvaGlass.matte(this,22,0xff302443,0xff211a31,EvaGlass.RIM));
        var heading=label(title,21,EvaGlass.FG);heading.setAccessibilityHeading(true);space(panel,heading,3,3);
        add(panel,note,13);
        var filter=field("Название или путь");space(panel,filter,4,5);
        var list=new ListView(this);list.setDivider(new ColorDrawable(Color.TRANSPARENT));list.setDividerHeight(dp(5));
        final var visibleOptions=new ArrayList<Integer>();
        var empty=label("Нет папок с таким названием.",14,EvaGlass.MUTED);
        var body=new android.widget.FrameLayout(this);body.addView(list,new android.widget.FrameLayout.LayoutParams(-1,-1));
        var emptySlot=new android.widget.FrameLayout.LayoutParams(-1,-2,android.view.Gravity.CENTER);
        empty.setGravity(android.view.Gravity.CENTER);body.addView(empty,emptySlot);
        panel.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        var count=label("",14,EvaGlass.MUTED);count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        space(panel,count,7,2);
        var saved=new boolean[1];
        var commit=action(applyText,()->{if(apply.apply(new LinkedHashSet<>(selected))){saved[0]=true;dialog.dismiss();}},true);
        shortcutRow(panel,action("Отмена",dialog::dismiss,false),commit);
        Runnable selectionChanged=()->{
            count.setText("Выбрано: "+selected.size());
            commit.setEnabled(allowEmpty||!selected.isEmpty());commit.setAlpha(commit.isEnabled()?1f:.55f);
        };
        var adapter=new BaseAdapter(){
            @Override public int getCount(){return visibleOptions.size();}
            @Override public FolderOption getItem(int at){return options.get(visibleOptions.get(at));}
            @Override public long getItemId(int at){return visibleOptions.get(at);}
            @Override public View getView(int at,View unused,ViewGroup parent){
                int id=visibleOptions.get(at);var opt=getItem(at);
                var row=new LinearLayout(MediaSourceActivity.this);row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(54));row.setPadding(dp(6),dp(4),dp(10),dp(4));
                var check=new CheckBox(MediaSourceActivity.this);
                check.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{0xffd7b6ff,0xffac97c6}));
                check.setContentDescription(opt.name()+" · "+opt.detail()+(opt.count().isEmpty()?"": " · файлов: "+opt.count()));
                check.setChecked(selected.contains(id));check.setMinWidth(dp(46));check.setMinHeight(dp(46));
                row.addView(check,new LinearLayout.LayoutParams(dp(48),dp(48)));
                var labels=column();labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                var name=label(opt.name(),15,EvaGlass.FG);name.setTypeface(name.getTypeface(),Typeface.BOLD);name.setMaxLines(1);
                name.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(name);
                if(!opt.detail().equals(opt.name())){var detail=label(opt.detail(),12,EvaGlass.MUTED);detail.setMaxLines(2);
                    detail.setEllipsize(android.text.TextUtils.TruncateAt.START);labels.addView(detail);}
                row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
                if(!opt.count().isEmpty()){
                    var badge=label(opt.count(),13,EvaGlass.MUTED);badge.setPadding(dp(7),0,0,0);
                    badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);row.addView(badge);
                }
                row.setBackground(EvaGlass.tile(MediaSourceActivity.this,12,check.isChecked()));
                check.setOnCheckedChangeListener((v,on)->{if(on)selected.add(id);else selected.remove(id);
                    row.setBackground(EvaGlass.tile(MediaSourceActivity.this,12,on));selectionChanged.run();});
                row.setOnClickListener(v->check.setChecked(!check.isChecked()));
                return row;
            }
        };
        list.setAdapter(adapter);
        Consumer<String> searchOptions=query->{
            visibleOptions.clear();
            for(int i=0;i<options.size();i++){
                var row=options.get(i);if(MediaSourceRules.matches(query,row.name(),row.detail()))visibleOptions.add(i);
            }
            adapter.notifyDataSetChanged();list.setSelection(0);
            empty.setVisibility(visibleOptions.isEmpty()?View.VISIBLE:View.GONE);
        };
        filter.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int f){}
            public void onTextChanged(CharSequence s,int a,int b,int c){searchOptions.accept(s.toString());}
            public void afterTextChanged(Editable s){}
        });
        dialog.setContentView(panel);panel.setFocusableInTouchMode(true);panel.requestFocus();
        dialog.setOnDismissListener(d->{if(folderDialog==dialog)folderDialog=null;if(!saved[0]&&!destroyed)reload();});
        var window=dialog.getWindow();
        if(window!=null){window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
        selectionChanged.run();searchOptions.accept("");dialog.show();
        if(window!=null){var display=getResources().getDisplayMetrics();
            window.setLayout(Math.min(dp(480),display.widthPixels-dp(24)),Math.min(dp(570),Math.max(dp(280),display.heightPixels-dp(88))));}
    }
    private void pickFolder(){
        var intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).putExtra(Intent.EXTRA_LOCAL_ONLY,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                |Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try{startActivityForResult(intent,TREE);}catch(ActivityNotFoundException unavailable){notice("Не найден системный выбор папок.");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=TREE||result!=RESULT_OK||data==null||data.getData()==null)return;
        var tree=data.getData();
        if(!"content".equals(tree.getScheme())||!DocumentsContract.isTreeUri(tree)
                ||(data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0)return;
        var before=index.readSettings();
        if(before.documents().contains(tree.toString())){notice("Эта папка уже добавлена.");return;}
        if(before.media().size()+before.documents().size()>=MediaSourceIndex.MAX_SOURCES){notice("Лимит источников исчерпан.");return;}
        try{
            getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
            var docs=new LinkedHashSet<>(before.documents());docs.add(tree.toString());
            if(index.setSources(before.media(),docs))rebuild();
        }catch(SecurityException denied){notice("Android не сохранил доступ к папке.");}
    }
    private void removeSources(){
        var before=index.readSettings();
        var folders=new ArrayList<>(before.media());
        folders.sort(Comparator.comparing(MediaSourceRules.Folder::label,String.CASE_INSENSITIVE_ORDER));
        var docs=new ArrayList<>(before.documents());docs.sort(String::compareTo);
        var options=new ArrayList<FolderOption>();
        for(var folder:folders)options.add(new FolderOption(folderName(folder.label()),
                (folder.kind()==MediaSourceRules.Kind.AUDIO?"Музыка · ":"Фото · ")+folderPath(folder),""));
        for(String uri:docs){
            String path;
            try{path=DocumentsContract.getTreeDocumentId(Uri.parse(uri));}catch(IllegalArgumentException e){path=uri;}
            options.add(new FolderOption(folderName(path),"Документы · "+path,""));
        }
        if(options.isEmpty()){notice("Источники ещё не добавлены.");return;}
        chooseFolders("Управлять папками","Убрать из поиска можно без удаления файлов.",options,new LinkedHashSet<>(),
                "Убрать из поиска",false,selected->{
                    var current=index.readSettings();
                    var keepMedia=new LinkedHashSet<>(current.media());var keepDocs=new LinkedHashSet<>(current.documents());
                    for(int i=0;i<folders.size();i++)if(selected.contains(i))keepMedia.remove(folders.get(i));
                    for(int i=0;i<docs.size();i++)if(selected.contains(folders.size()+i))keepDocs.remove(docs.get(i));
                    if(index.setSources(keepMedia,keepDocs)){rebuild();return true;}
                    return false;
                    // Do not revoke Android access; another feature may use the same grant.
                });
    }
        @Override protected void onStart(){
        super.onStart();visible=true;if(index==null)return;
        // The OS may change the individual allowed photos while keeping the same permission flag.
        if(Build.VERSION.SDK_INT>=34&&checkSelfPermission(android.Manifest.permission.READ_MEDIA_IMAGES)
                !=android.content.pm.PackageManager.PERMISSION_GRANTED){
            var saved=MediaCatalogService.current(index.stamp());
            if(saved!=null&&!saved.running()&&saved.catalog()!=null)MediaCatalogService.invalidate();
        }
        reload();
    }
    @Override protected void onStop(){
        super.onStop();visible=false;screen.removeCallbacks(inspectService);
        if(active!=null){active.cancel();active=null;}
        generation++;rows=java.util.Collections.emptyList();
        if(search!=null)showRows(search.getText().toString());
    }
    @Override protected void onDestroy(){
        destroyed=true;if(folderDialog!=null)folderDialog.dismiss();generation++;if(active!=null)active.cancel();worker.shutdownNow();super.onDestroy();
    }
}
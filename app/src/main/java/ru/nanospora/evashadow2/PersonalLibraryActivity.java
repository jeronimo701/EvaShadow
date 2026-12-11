package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.text.Editable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;

public final class PersonalLibraryActivity extends Activity {
    private static final int FG=EvaGlass.FG,MUTED=EvaGlass.MUTED;
    private PersonalIndex index;
    private EditText search;
    private TextView status,mediaStatus,mediaDetails,documentStatus;
    private MediaSourceIndex mediaIndex;
    private final android.os.Handler screen=new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean visible;
    private final Runnable mediaTick=new Runnable(){
        public void run(){if(!visible)return;refreshMedia(false);screen.postDelayed(this,450);}
    };
    private ProgressBar bar;
    private Button pause,addFile;
    private Results adapter;
    private int displayedRevision=-1;
    private final Runnable changed=this::refresh;

    static Intent open(android.content.Context context,String query){
        return new Intent(context,PersonalLibraryActivity.class).putExtra("query",query);
    }
    static String command(String input){
        String text=Commands.stripCourtesy(input);
        if(text.matches("открой (?:локальную базу|базу знаний|мои заметки)"))return "";
        var m=java.util.regex.Pattern.compile("(?:найди|поищи) (?:в (?:локальной )?базе|в моих заметках)(?: ([\\p{L}\\p{N} -]{1,120}))?").matcher(text);
        return m.matches()?(m.group(1)==null?"":m.group(1)) : null;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);index=PersonalIndex.get(this);
        if(android.os.Build.VERSION.SDK_INT>=29)mediaIndex=new MediaSourceIndex(this,msg->{});
        setTitle("Личная база");
        getWindow().setStatusBarColor(EvaGlass.WALL);getWindow().setNavigationBarColor(EvaGlass.WALL_LOWER);
        LinearLayout page=column();page.setBackground(EvaGlass.background());int pad=dp(16);page.setPadding(pad,pad,pad,pad);
        var heading=new LinearLayout(this);heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button back=button("‹",this::finish);back.setContentDescription("Назад");
        var backSlot=new LinearLayout.LayoutParams(dp(48),dp(48));backSlot.setMarginEnd(dp(10));heading.addView(back,backSlot);
        TextView title=label("Личная база",24,FG);title.setAccessibilityHeading(true);heading.addView(title);page.addView(heading);
        page.addView(label("Локальный поиск · данные остаются на телефоне",14,MUTED));
        LinearLayout header=column();
        Button importFile=button("＋  Добавить документ",this::chooseDocument);
        addFile=importFile;addFile.setContentDescription("Добавить документ");
        addFile.setTextSize(16);addFile.setBackground(EvaGlass.tile(this,14,true));
        tileRow(page,addFile);
        page.addView(label("PDF, TXT или Markdown · ищу по тексту. Оригинал не меняется.",13,MUTED));
        documentStatus=label("",13,MUTED);
        documentStatus.setVisibility(View.GONE);
        documentStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(documentStatus);

        search=new EditText(this);search.setSingleLine();search.setTextColor(FG);search.setHintTextColor(MUTED);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        search.setHint("Поиск по локальной базе");search.setContentDescription("Поиск по локальной базе");
        String prefill=getIntent().getStringExtra("query");if(prefill!=null)search.setText(prefill);
        search.setPadding(dp(13),dp(10),dp(13),dp(10));
        search.setBackground(EvaGlass.pane(this,15,false));
        var searchSlot=new LinearLayout.LayoutParams(-1,-2);searchSlot.topMargin=dp(10);searchSlot.bottomMargin=dp(6);
        page.addView(search,searchSlot);
        status=label("",15,MUTED);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);header.addView(status);
        bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setContentDescription("Прогресс локального индекса");
        header.addView(bar,new LinearLayout.LayoutParams(-1,dp(9)));
        pause=button("Пауза",()->index.pause(!index.paused()));
        section(header,"Источники и каталог");
        mediaStatus=label("",14,FG);
        mediaStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(mediaStatus);
        mediaDetails=label("",12,MUTED);header.addView(mediaDetails);
        tileRow(header,button("Папки и медиа",()->startActivity(new Intent(this,MediaSourceActivity.class))),
                     button("Обновить каталог",()->refreshMedia(true)));
        tileRow(header,button("Новая заметка",()->edit(null)),
                     button("Базы Вики",()->startActivity(new Intent(this,WikiLibraryActivity.class))));
        tileRow(header,pause);
        adapter=new Results();
        ListView list=new ListView(this);
        list.addHeaderView(header,null,false);list.setAdapter(adapter);
        list.setDivider(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));list.setDividerHeight(dp(5));
        list.setOnItemClickListener((parent,view,position,id)->{
            if(position==0)return;
            PersonalIndex.Hit hit=adapter.hits.get(position-1);
            if(hit.command())CommandAppDialog.show(this,hit.note().title(),hit.note().body(),List.of(),
                new CommandAppDialog.Action("Закрыть",false,null));
            else if(PersonalPdfStore.isPdf(hit.note().id()))showPdf(hit.note());
            else edit(hit.note());
        });
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher(){
           @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
           @Override public void onTextChanged(CharSequence s,int start,int before,int count){results();}
           @Override public void afterTextChanged(Editable s){}
        });
        page.setFocusableInTouchMode(true);setContentView(page);page.requestFocus();refresh();results();
    }
    private void chooseDocument(){
        Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true);
        try{startActivityForResult(pick,422);}catch(android.content.ActivityNotFoundException e){
            toast("Не найден системный выбор файлов.");
        }
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request!=422||result!=RESULT_OK||data==null||data.getData()==null)return;
        documentStatus.setText("Читаю выбранный файл…");
        documentStatus.setVisibility(View.VISIBLE);
        var screen=new java.lang.ref.WeakReference<>(this);
        index.importDocument(data.getData(),message->{
            var activity=screen.get();
            if(activity!=null&&!activity.isFinishing()&&!activity.isDestroyed())activity.documentStatus.setText(message);
        });
    }
    @Override public void onStart(){
        super.onStart();visible=true;index.addListener(changed);refresh();screen.post(mediaTick);
    }
    @Override public void onStop(){
        visible=false;screen.removeCallbacks(mediaTick);index.removeListener(changed);super.onStop();
    }
    private void refreshMedia(boolean start){
        if(mediaIndex==null){
            mediaStatus.setText("Каталог фото и музыки доступен с Android 10.");
            return;
        }
        var stamp=mediaIndex.stamp();
        int photos=0,music=0;
        for(var f:stamp.settings().media())if(f.kind()==MediaSourceRules.Kind.PHOTO)photos++;else music++;
        int docs=stamp.settings().documents().size(), total=photos+music+docs;
        var snapshot=MediaCatalogService.current(stamp);
        if(start&&total==0){toast("Сначала выбери папки в «Папки и медиа».");return;}
        if(start&&(snapshot==null||!snapshot.running())){
            MediaCatalogService.begin(this,stamp);snapshot=MediaCatalogService.current(stamp);
        }
        String text=mediaLine("Фото",photos,MediaSourceIndex.Group.PHOTO,stamp,snapshot)
            +"\n"+mediaLine("Музыка",music,MediaSourceIndex.Group.AUDIO,stamp,snapshot)
            +"\n"+mediaLine("Папки с документами",docs,MediaSourceIndex.Group.DOCUMENT,stamp,snapshot);
        if(!text.contentEquals(mediaStatus.getText()))mediaStatus.setText(text);
        String detail=total==0?"Выбери папки. Фото и музыка ищутся по имени, музыка также по тегам; не по содержимому."
            : snapshot==null?"Папки сохранены. Нажми «Обновить каталог», чтобы построить его в этой сессии."
            : snapshot.status()!=null?snapshot.status()
            : snapshot.catalog()!=null&&snapshot.catalog().truncated()?"Просмотр ограничен 2 000 файлами. Выбери меньше папок, чтобы охватить все."
            :"Фото и музыка: поиск по имени, музыка также по тегам в «Папки и медиа».";
        if(!detail.contentEquals(mediaDetails.getText()))mediaDetails.setText(detail);
    }
    private String mediaLine(String label,int count,MediaSourceIndex.Group group,MediaSourceIndex.Stamp stamp,MediaCatalogService.Snapshot snapshot){
        if(count==0)return label+": не выбрано";
        var work=MediaCatalogService.work(stamp,group);
        String state="выбрано папок: "+count;
        if(snapshot!=null){
            if(work!=null&&work.finished()){
                String outcome=work.unavailable()==count?"нет доступа"
                    :work.folder()<count?"частично: "+work.files()+" файлов"
                    :"готово · файлов: "+work.files();
                state=outcome+(work.unavailable()>0&&work.unavailable()!=count?" · недоступно папок: "+work.unavailable():"");
            }else if(snapshot.running()){
                state=work==null?"в очереди · папок: "+count
                    :"индексируется · папка "+work.folder()+" из "+work.folders();
            }else if(snapshot.catalog()==null){state="не завершено · можно обновить";}
        }
        return label+": "+state;
    }

    private void refresh(){
        var p=index.progress();
        if(displayedRevision!=index.revision()){displayedRevision=index.revision();results();}
        bar.setVisibility("done".equals(p.state())||"error".equals(p.state())?View.GONE:View.VISIBLE);
        bar.setIndeterminate(p.total()==0);
        if(p.total()>0){bar.setMax(p.total());bar.setProgress(p.done());}
        pause.setText(index.paused()?"Продолжить":"Пауза");
        boolean working=!"done".equals(p.state())&&!"error".equals(p.state());
        pause.setVisibility(working?View.VISIBLE:View.GONE);
        if(pause.getParent() instanceof View row)row.setVisibility(working?View.VISIBLE:View.GONE);
        addFile.setEnabled(!index.importing());
        String count=p.total()==0?"":": "+p.done()+" из "+p.total();
        status.setText(switch(p.state()){
            case "done"->"Индекс готов"+count+" · Найдено: "+adapter.getCount();
            case "paused"->"Индексация на паузе"+count;
            case "voice"->"Индексация ждёт окончания записи"+count;
            case "error"->"Не удалось построить индекс. Заметки не удалены.";
            case "pdf"->p.total()==0?"Открываю выбранный файл…":"Читаю страницы PDF"+count;
            case "pdf_paused"->"Импорт PDF на паузе"+count;
            case "pdf_voice"->"Импорт PDF ждёт окончания записи"+count;
            case "pdf_hot","hot"->"Пауза: телефон нагрелся. Продолжим, когда он остынет"+count;
            case "indexing"->"Индексирую в фоне"+count;
            default->"Подготавливаю локальный индекс…";
        });
    }
    private void results(){
        adapter.hits=index.search(search.getText().toString());
        adapter.notifyDataSetChanged();
        var p=index.progress();
        if("done".equals(p.state()))status.setText("Индекс готов · Найдено: "+adapter.getCount());
    }
    private void showPdf(PersonalIndex.Note note){
        var actions=new java.util.ArrayList<CommandAppDialog.Action>();
        if(!index.importing())actions.add(new CommandAppDialog.Action("Удалить весь PDF из базы",false,()->
            CommandAppDialog.show(this,"Убрать PDF из личной базы?","Удалится только извлечённый текст всех страниц. Исходный файл останется.",
                List.of(),new CommandAppDialog.Action("Удалить из базы",true,()->
                    index.delete(note,ok->toast(ok?"PDF убран из базы.":"Не удалось убрать PDF, попробуй после импорта."))),
                new CommandAppDialog.Action("Отмена",false,null))));
        actions.add(new CommandAppDialog.Action("Закрыть",false,null));
        CommandAppDialog.show(this,note.title(),note.body(),List.of(),actions.toArray(CommandAppDialog.Action[]::new));
    }

    private void edit(PersonalIndex.Note note){
        LinearLayout content=column();
        EditText heading=new EditText(this);heading.setSingleLine();heading.setHint("Название заметки");
        heading.setContentDescription("Название заметки");
        heading.setFilters(new InputFilter[]{new InputFilter.LengthFilter(PersonalIndex.MAX_TITLE)});
        EditText body=new EditText(this);body.setMinLines(3);body.setHint("Текст заметки");
        body.setContentDescription("Текст заметки");
        body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(PersonalIndex.MAX_BODY)});
        if(note!=null){heading.setText(note.title());body.setText(note.body());}
        content.addView(heading);content.addView(body);
        var actions=new java.util.ArrayList<CommandAppDialog.Action>();
        var dialog=new android.app.Dialog[1];
        actions.add(new CommandAppDialog.Action("Сохранить",true,()->{
            String title=heading.getText().toString(),text=body.getText().toString();
            if(title.isBlank()){heading.setError("Нужно название заметки");return;}
            if(dialog[0]!=null)dialog[0].dismiss();
            index.save(note,title,text,ok->toast(ok?"Заметка сохранена.":"Не удалось сохранить заметку."));
        },false));
        if(note!=null)actions.add(new CommandAppDialog.Action("Удалить",false,()->confirmDelete(note)));
        actions.add(new CommandAppDialog.Action("Назад",false,null));
        dialog[0]=CommandAppDialog.showContent(this,note==null?"Новая заметка":"Редактировать заметку",null,
            List.of(),content,true,actions.toArray(CommandAppDialog.Action[]::new));
    }
    private void confirmDelete(PersonalIndex.Note note){
        CommandAppDialog.show(this,"Удалить заметку?",note.title(),List.of(),
            new CommandAppDialog.Action("Удалить",true,()->index.delete(note,ok->toast(ok?"Заметка удалена.":"Не удалось удалить заметку."))),
            new CommandAppDialog.Action("Отмена",false,null));
    }
    private void toast(String text){if(!isFinishing()&&!isDestroyed())Toast.makeText(this,text,Toast.LENGTH_SHORT).show();}
    private LinearLayout column(){LinearLayout lay=new LinearLayout(this);lay.setOrientation(LinearLayout.VERTICAL);return lay;}
    private TextView label(String name,int size,int color){return CommandAppDialog.text(this,name,size,color);}
    private void section(LinearLayout parent,String name){
        var label=label(name,13,MUTED);label.setAccessibilityHeading(true);
        var params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=dp(8);parent.addView(label,params);
    }
    private void tileRow(LinearLayout parent,View... items){
        var row=new LinearLayout(this);row.setBaselineAligned(false);row.setClipChildren(false);
        for(int i=0;i<items.length;i++){
            var item=new LinearLayout.LayoutParams(0,-1,1);if(i+1<items.length)item.setMarginEnd(dp(8));row.addView(items[i],item);
        }
        var params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=dp(4);params.bottomMargin=dp(3);
        parent.addView(row,params);
    }
    private Button button(String text,Runnable action){
        Button button=new Button(this);button.setAllCaps(false);button.setText(text);button.setTextColor(FG);button.setTextSize(14);
        button.setMinHeight(dp(48));button.setMinimumHeight(dp(48));button.setStateListAnimator(null);button.setBackgroundTintList(null);
        button.setPadding(dp(7),dp(3),dp(7),dp(3));button.setBackground(EvaGlass.tile(this,14,false));button.setOnClickListener(v->action.run());return button;
    }
    private int dp(int value){return CommandAppDialog.dp(this,value);}
    private final class Results extends BaseAdapter {
        List<PersonalIndex.Hit> hits=List.of();
        @Override public int getCount(){return hits.size();}
        @Override public PersonalIndex.Hit getItem(int position){return hits.get(position);}
        @Override public long getItemId(int position){return position;}
        @Override public View getView(int position,View reusable,ViewGroup parent){
            TextView row=reusable instanceof TextView text?text:label("",16,FG);
            var hit=getItem(position);
            row.setText(hit.note().title()+(hit.command()?"\nКоманда":PersonalPdfStore.isPdf(hit.note().id())?"\nPDF":"\nЗаметка"));
            int pad=dp(11);row.setPadding(pad,pad,pad,pad);row.setMinHeight(dp(50));
            row.setBackground(EvaGlass.liquid(PersonalLibraryActivity.this,16,false));return row;
        }
    }
}

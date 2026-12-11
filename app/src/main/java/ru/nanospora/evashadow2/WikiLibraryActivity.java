package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.view.Gravity;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.InputFilter;
import android.view.View;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

public final class WikiLibraryActivity extends Activity {
    private static final int FG=0xfff6edff, MUTED=0xffd3c5e3;
    private static final int IMPORT_REQ=531;
    private static final Pattern ASK=Pattern.compile("(?iu)^\\s*(?:(?:эй\\s+)?(?:ева|феечка)[,\\s]+)?(?:по\\s+вики|(?:найди|поищи|найди\\s+статью)\\s+в\\s+(?:википедии|вики))(?![\\p{L}\\p{N}])\\s*[:\\-]?\\s*(.*?)\\s*$");
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService lookupWorker=Executors.newSingleThreadExecutor();
    private final List<Card> cards=new ArrayList<>();
    private final Runnable tick=new Runnable(){
        @Override public void run(){ refresh();handler.postDelayed(this,500); }
    };
    private TextView free,result;
    private EditText query;
    private Button search;
    private Future<?> searchJob;
    private LinearLayout packsPanel;
    private List<Card> visibleOrder=new ArrayList<>();

    static boolean isOfflineRequest(String input) { return wikiQuery(input)!=null; }
    static String wikiQuery(String input) {
        if(input==null||input.length()>260)return null;
        Matcher m=ASK.matcher(input);
        if(!m.matches())return null;
        return clean(m.group(1));
    }
    private static String clean(String s){return s.trim().replaceFirst("(?u)[.?!]+$","").trim();}
    static WikiPacks.Hit lookupOffline(Context c,String articleTitle) throws IOException {
        return WikiPacks.lookup(c,articleTitle);
    }
    static String askOffline(Context c,String input) {
        String title=wikiQuery(input);
        return title==null?null:answer(c,title);
    }
    private static String answer(Context c,String title) {
        if(title.isBlank())return "Укажи название статьи. Например: «По Вики: вода».";
        if(!WikiPacks.hasPacks(c))return "Нет скачанной базы Вики. Открой «Личная база → Базы Вики» и выбери выпуск или импортируй .zim.";
        try {
            WikiPacks.Hit h=lookupOffline(c,title);
            return h!=null?h.display():"Статья «"+title+"» не найдена в скачанных базах. Попробуй точное название или другой выпуск.";
        } catch(IOException | LinkageError e) {
            return "Не удалось прочитать статью из локального архива. Возможно, этот выпуск не поддерживается.";
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout page=column(); int pad=dp(16); page.setPadding(pad,pad,pad,pad);
        page.setBackground(EvaGlass.background()); scroll.addView(page);
        LinearLayout header=row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(header);
        Button back=button("‹",this::finish,false);
        back.setContentDescription("Назад");
        header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=text("Базы Вики",25,FG);
        title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleParams=new LinearLayout.LayoutParams(0,-2,1);
        titleParams.setMarginStart(dp(12));
        header.addView(title,titleParams);
        page.addView(text("Ищите статьи по точному названию. Скачанные базы работают без интернета.",14,MUTED));

        LinearLayout searchBox=column();
        searchBox.setBackground(EvaGlass.liquid(this,17,false));
        searchBox.setPadding(dp(12),dp(10),dp(12),dp(12));
        LinearLayout.LayoutParams searchBoxParams=new LinearLayout.LayoutParams(-1,-2);
        searchBoxParams.topMargin=dp(10);
        page.addView(searchBox,searchBoxParams);
        TextView searchHeading=text("Поиск по статьям",16,FG);
        searchHeading.setAccessibilityHeading(true);
        searchBox.addView(searchHeading);
        query=new EditText(this); query.setSingleLine(true); query.setTextColor(FG); query.setHintTextColor(MUTED);
        query.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});
        query.setHint("Название статьи, например «Вода»");
        query.setTextSize(15); query.setMinHeight(dp(48));
        query.setPadding(dp(12),dp(6),dp(12),dp(6));
        query.setBackground(EvaGlass.pane(this,12,false));
        searchBox.addView(query,new LinearLayout.LayoutParams(-1,-2));
        search=button("Найти офлайн",this::runSearch,true);
        LinearLayout.LayoutParams searchParams=new LinearLayout.LayoutParams(-2,-2);
        searchParams.gravity=Gravity.END; searchParams.topMargin=dp(6);
        searchBox.addView(search,searchParams);
        query.setOnEditorActionListener((v,id,e)->{ if(id==android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH){if(search.isEnabled())runSearch();return true;}return false; });
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        result=text("",16,FG); result.setTextIsSelectable(true); result.setVisibility(View.GONE);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        searchBox.addView(result);

        LinearLayout catalogHeading=column();
        catalogHeading.setPadding(0,dp(15),0,0);
        TextView catalogTitle=text("Каталог баз",19,FG);
        catalogTitle.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        catalogTitle.setAccessibilityHeading(true);
        catalogHeading.addView(catalogTitle);
        free=text("",13,MUTED); catalogHeading.addView(free);
        page.addView(catalogHeading);
        packsPanel=column();
        page.addView(packsPanel,new LinearLayout.LayoutParams(-1,-2));
        for(WikiCatalog.Pack pack:WikiCatalog.PACKS) addCard(pack.id(),pack.label(),pack);
        addCard(WikiPacks.LOCAL,"Свой архив .zim",null);
        visibleOrder=new ArrayList<>(cards);
        TextView tip=text("Если Android прервёт загрузку, нажмите «Продолжить». Ничего не скачивается без вашего выбора.",13,MUTED);
        tip.setPadding(0,dp(12),0,dp(6)); page.addView(tip);
        page.setFocusableInTouchMode(true);
        setContentView(scroll); page.requestFocus(); refresh();
    }
    @Override protected void onStart(){ super.onStart();handler.post(tick); }
    @Override protected void onStop(){ handler.removeCallbacks(tick);super.onStop(); }
    @Override protected void onDestroy(){ lookupWorker.shutdownNow();super.onDestroy(); }
    private void runSearch(){
        String title=clean(query.getText().toString());
        result.setVisibility(View.VISIBLE);
        if(title.isBlank()){ result.setText("Введи название статьи.");return; }
        if(searchJob!=null&&!searchJob.isDone())return;
        search.setEnabled(false); result.setText("Ищу в скачанных базах…");
        searchJob=lookupWorker.submit(()->{
            String text=answer(getApplicationContext(),title);
            runOnUiThread(()->{if(!isDestroyed()){result.setText(text);search.setEnabled(true);}});
        });
    }
    private record Card(String id,String label,WikiCatalog.Pack pack,LinearLayout outer,
                        TextView status,ProgressBar progress,Button main,Button extra){}
    private void addCard(String id,String label,WikiCatalog.Pack pack){
        LinearLayout card=column();
        card.setBackground(EvaGlass.liquid(this,15,false)); card.setPadding(dp(12),dp(6),dp(8),dp(6));
        LinearLayout.LayoutParams box=new LinearLayout.LayoutParams(-1,-2); box.topMargin=dp(7);
        packsPanel.addView(card,box);

        boolean stacked=getResources().getConfiguration().screenWidthDp<355 ||
                        getResources().getConfiguration().fontScale>1.25f;
        LinearLayout heading=stacked?column():row();
        heading.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(heading,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout copy=column();
        heading.addView(copy,stacked?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
        TextView name=text(label,15,FG);
        name.setTypeface(Typeface.DEFAULT,Typeface.BOLD); copy.addView(name);
        TextView status=text("",13,MUTED);
        status.setPadding(0,0,0,dp(2)); copy.addView(status);

        LinearLayout actions=row(); actions.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(stacked?-1:-2,-2);
        actionParams.setMarginStart(dp(4)); heading.addView(actions,actionParams);
        Button main=button("",null,true),extra=button("",null,false);
        actions.addView(main,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout.LayoutParams extraParams=new LinearLayout.LayoutParams(dp(48),dp(48));
        extraParams.setMarginStart(dp(4)); actions.addView(extra,extraParams);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100); bar.setProgressTintList(ColorStateList.valueOf(0xffc4a6f2));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0x55b197cb));
        bar.setIndeterminateTintList(ColorStateList.valueOf(0xffc4a6f2));
        bar.setContentDescription("Прогресс: "+label);
        card.addView(bar,new LinearLayout.LayoutParams(-1,dp(8)));
        if(pack==null){
            card.addView(text("Подходит один файл .zim до 8 ГиБ. Ищи wikipedia_ru или wikipedia_en. Варианты nopic идут без картинок и обычно меньше; проверь размер перед скачиванием.",13,MUTED));
            card.addView(button("Каталог Kiwix ↗",()->{
                try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://download.kiwix.org/zim/wikipedia/")));}
                catch(android.content.ActivityNotFoundException e){toast("Нет браузера для открытия каталога Kiwix");}
            },false),new LinearLayout.LayoutParams(-1,-2));
        }
        cards.add(new Card(id,label,pack,card,status,bar,main,extra));
    }
    private void refresh(){
        set(free,"Свободно: "+bytes(WikiPacks.free(this)));
        boolean busy=WikiPacks.busy();
        List<Card> installed=new ArrayList<>(),active=new ArrayList<>(),available=new ArrayList<>();
        for(Card c:cards){
            WikiPacks.State s=WikiPacks.state(this,c.id);
            (s.installed()?installed:s.busy()||s.partial()>0?active:available).add(c);
            String size=c.pack!=null?bytes(c.pack.bytes()):"Архив с телефона, до 8 ГиБ";
            if(s.busy()){
                boolean stopp=s.status().equals("Остановка…");
                int pct=s.total()>0?(int)Math.min(100,100L*s.done()/s.total()):0;
                set(c.status,size+" · "+s.status()+(s.total()>0?" · "+pct+"%":" · "+bytes(s.done())));
                visible(c.progress,true);
                if(c.progress.isIndeterminate()!=(s.total()<=0))c.progress.setIndeterminate(s.total()<=0);
                if(s.total()>0)c.progress.setProgress(pct);
                visible(c.main,true);
                configure(c.main,c.pack==null?"Отменить":"Пауза",!stopp,()->WikiPacks.stop(c.id,c.pack==null));
                configureExtra(c,"Отменить загрузку",c.pack!=null&&!stopp,()->WikiPacks.stop(c.id,true));
                visible(c.extra,c.pack!=null);
            } else {
                visible(c.progress,false);
                String statusSuffix=s.status().isBlank()?"":" · "+s.status();
                set(c.status,size+(s.installed()?" · Доступно офлайн":s.partial()>0?" · Скачано "+bytes(s.partial()):"")+statusSuffix);
                if(s.installed()) {
                    visible(c.main,false);
                    configureExtra(c,"Удалить базу",!busy,()->confirmRemove(c.id,true));
                    visible(c.extra,true);
                } else {
                    visible(c.main,true);
                    configure(c.main,c.pack==null?"Выбрать .zim":s.partial()>0?"Продолжить":"Скачать",!busy,
                        ()->{ if(c.pack==null)chooseImport(); else start(c.pack,s.partial()); });
                    configureExtra(c,"Удалить скачанную часть",!busy,()->confirmRemove(c.id,false));
                    visible(c.extra,s.partial()>0);
                }
            }
        }
        installed.addAll(active); installed.addAll(available);
        if(!installed.equals(visibleOrder)){
            for(Card card:installed) packsPanel.bringChildToFront(card.outer);
            visibleOrder=installed;
        }
    }
    private void configureExtra(Card c,String action,boolean enabled,Runnable perform){
        configure(c.extra,"⋯",enabled,()->{
            PopupMenu menu=FairyMenus.popup(this,c.extra);
            menu.getMenu().add(action);
            menu.setOnMenuItemClickListener(item->{perform.run();refresh();return true;});
            menu.show();
        });
        c.extra.setContentDescription("Действия: "+c.label+" — "+action);
    }
    private static void visible(View v,boolean show){
        int next=show?View.VISIBLE:View.GONE;
        if(v.getVisibility()!=next)v.setVisibility(next);
    }
    private void start(WikiCatalog.Pack pack,long partial){
        if(pack.bytes()-(partial>0?partial:0)+(128L<<20)>WikiPacks.free(this)){
            toast("Недостаточно свободного места с запасом 128 МиБ");return;
        }
        Runnable go=()->{ if(!WikiPacks.start(this,pack))toast("Подожди завершения другой операции"); refresh(); };
        if(pack.bytes()>256L*1024*1024 && partial==0){
            FairyMenus.alert(this).setTitle("Скачать "+bytes(pack.bytes())+"?")
                .setMessage("Это большой файл. Лучше скачивать по Wi‑Fi.")
                .setNegativeButton("Не сейчас",null).setPositiveButton("Скачать",(d,w)->go.run()).show();
        } else go.run();
    }
    private void confirmRemove(String id,boolean installed){
        FairyMenus.alert(this).setTitle(installed?"Удалить базу?":"Удалить скачанную часть?")
            .setMessage(installed?"После удаления искать в этом выпуске офлайн не получится. Остальные базы останутся.":"При следующей загрузке выпуск начнёт скачиваться заново.")
            .setNegativeButton("Оставить",null).setPositiveButton("Удалить",(d,w)->{if(!WikiPacks.remove(this,id))toast("Не удалось удалить"); refresh();}).show();
    }
    private void chooseImport(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try{startActivityForResult(i,IMPORT_REQ);}catch(android.content.ActivityNotFoundException e){toast("Нет приложения для выбора файла");}
    }
    @Override protected void onActivityResult(int request,int outcome,Intent data){
        super.onActivityResult(request,outcome,data);
        if(request!=IMPORT_REQ||outcome!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        long size=-1L;
        try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))size=c.getLong(0);
        } catch(RuntimeException ignored){}
        if(!WikiPacks.importFile(this,uri,size))toast("Сначала дождись завершения другой операции");
        refresh();
    }
    private static void set(TextView v,String s){if(!s.contentEquals(v.getText()))v.setText(s);}
    private void configure(Button b,String label,boolean enabled,Runnable action){
        set(b,label); if(b.isEnabled()!=enabled){b.setEnabled(enabled);b.setAlpha(enabled?1f:.52f);}
        b.setOnClickListener(v->{action.run();refresh();});
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private int dp(int size){return Math.round(size*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(3),0,dp(4));return t;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);return l;}
    private Button button(String s,Runnable r,boolean primary){
        Button b=new Button(this); b.setAllCaps(false); b.setText(s); b.setTextColor(FG); b.setTextSize(14);
        b.setBackground(EvaGlass.tile(this,12,primary));
        b.setStateListAnimator(null); b.setMinWidth(dp(48)); b.setMinimumWidth(dp(48));
        b.setMinHeight(dp(48)); b.setMinimumHeight(dp(48));
        b.setPadding(dp(10),dp(4),dp(10),dp(4));
        if(r!=null)b.setOnClickListener(v->r.run()); return b;
    }
    private static String bytes(long size) {
        if(size>=1L<<30) return String.format(Locale.getDefault(),"%.2f ГиБ",size/(double)(1L<<30));
        if(size>=1L<<20) return String.format(Locale.getDefault(),"%.1f МиБ",size/(double)(1L<<20));
        return String.format(Locale.getDefault(),"%d КиБ",size/(1L<<10));
    }
}

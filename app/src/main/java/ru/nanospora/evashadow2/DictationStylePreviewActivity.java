package ru.nanospora.evashadow2;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.EnumMap;

public final class DictationStylePreviewActivity extends Activity {
    private static final int RECORD=841, LIMIT=4000;
    private static final int INK=0xfff6edff, MUTED=0xffd0c0e0, ACCENT=0xffedceff;
    private final EnumMap<DictationPolish.Mode,Button> styles=new EnumMap<>(DictationPolish.Mode.class);
    private EditText original;
    private TextView modelHint,speechHint,outcome,result;
    private LinearLayout resultCard;
    private ProgressBar progress;
    private Button qwen,stop;
    private ChatMicButton microphone;
    private DictationSession recorder;
    private DictationSession.State capture=DictationSession.State.IDLE;
    private DictationPolish.PreviewJob working;
    private DictationPolish.Mode selected;
    private int generation;
    private boolean destroyed;
    private boolean sampleOverLimit;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(EvaGlass.WALL);
        getWindow().setNavigationBarColor(EvaGlass.WALL);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        var scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackground(EvaGlass.background());
        var root=column();root.setPadding(dp(13),dp(13),dp(13),dp(18));root.setFocusableInTouchMode(true);
        scroll.addView(root,new ScrollView.LayoutParams(-1,-2));
        var titleLine=row(root);
        var back=tile("‹",this::finish);back.setContentDescription("Назад");
        titleLine.addView(back,new LinearLayout.LayoutParams(dp(46),dp(48)));
        var title=heading("Проверить стили",22);
        var titleSlot=new LinearLayout.LayoutParams(0,-2,1);titleSlot.leftMargin=dp(10);titleLine.addView(title,titleSlot);
        add(root,text("Проба остаётся здесь. Она ничего не вставляет и не меняет стиль диктовки по умолчанию.",14,MUTED));

        var inputCard=card(root);add(inputCard,heading("Оригинал",17));
        add(inputCard,text("Напечатай или надиктуй фразу. Все стили используют один и тот же оригинал.",14,MUTED));
        original=new EditText(this);
        original.setTextColor(INK);original.setHintTextColor(MUTED);original.setHint("Текст для проверки");
        original.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        original.setMinLines(2);original.setMaxLines(5);original.setGravity(Gravity.TOP|Gravity.START);
        original.setPadding(dp(10),dp(8),dp(10),dp(8));original.setTextSize(16);
        original.setSaveEnabled(false);original.setFreezesText(false);original.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        original.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        var lengthFilter=new InputFilter.LengthFilter(LIMIT);
        original.setFilters(new InputFilter[]{(text,start,end,dest,lo,hi)->{
            if(dest.length()-(hi-lo)+(end-start)>LIMIT&&speechHint!=null)
                speechHint.setText("В поле помещается до 4 000 символов. Для длинного текста возьми фрагмент.");
            return lengthFilter.filter(text,start,end,dest,lo,hi);
        }});
        original.setBackground(EvaGlass.pane(this,14,false));
        add(inputCard,original);
        var speechRow=row(inputCard);
        microphone=new ChatMicButton(this);microphone.setContentDescription("Надиктовать оригинал");
        speechRow.addView(microphone,new LinearLayout.LayoutParams(dp(56),dp(48)));
        microphone.setOnClickListener(v->mic());
        speechHint=text("Нажми микрофон, говори и нажми снова для остановки.",14,MUTED);
        var hintSlot=new LinearLayout.LayoutParams(0,-2,1);hintSlot.leftMargin=dp(9);speechRow.addView(speechHint,hintSlot);

        var styleCard=card(root);add(styleCard,heading("Стили",17));
        modelHint=text("",14,MUTED);add(styleCard,modelHint);
        qwen=tile("Открыть модели чата",()->startActivity(new Intent(this,OfflineChatActivity.class)
                .putExtra(OfflineChatActivity.OPEN_MODEL_PANEL,true)));add(styleCard,qwen);
        options(styleCard,DictationPolish.Mode.RAW,DictationPolish.Mode.GRAMMAR);
        options(styleCard,DictationPolish.Mode.BUSINESS,DictationPolish.Mode.SHORT);
        options(styleCard,DictationPolish.Mode.FRIENDLY,DictationPolish.Mode.CLEAN);
        options(styleCard,DictationPolish.Mode.CUSTOM);
        add(styleCard,heading("Шуточные · без Qwen",15));
        options(styleCard,DictationPolish.Mode.BIBLICAL,DictationPolish.Mode.YODA);
        options(styleCard,DictationPolish.Mode.STONE);

        resultCard=card(root);add(resultCard,heading("Результат",17));
        var resultRow=row(resultCard);
        outcome=text("Выбери стиль, чтобы сравнить с оригиналом.",14,ACCENT);
        outcome.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        resultRow.addView(outcome,new LinearLayout.LayoutParams(0,-2,1));
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleSmall);
        progress.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
        resultRow.addView(progress,new LinearLayout.LayoutParams(dp(26),dp(26)));progress.setVisibility(View.GONE);
        stop=tile("Остановить пробу",()->resetResult("Остановлено. Оригинал сохранён на экране."));add(resultCard,stop);stop.setVisibility(View.GONE);
        result=text("",17,INK);result.setTextIsSelectable(true);result.setSaveEnabled(false);add(resultCard,result);

        original.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count){
                sampleOverLimit=false;resetResult("Оригинал изменён. Выбери стиль для сравнения.");
            }
            @Override public void afterTextChanged(Editable s){}
        });
        setContentView(scroll);root.requestFocus();
        refreshControls();
    }

    private void mic(){
        if(capture==DictationSession.State.RECORDING){if(recorder!=null)recorder.finish();return;}
        if(capture==DictationSession.State.FINALIZING||working!=null)return;
        hideKeyboard();
        LocalSpeech speech=new LocalSpeech(this);
        String selectedModel;
        try{selectedModel=getSharedPreferences("shadow_dictation",MODE_PRIVATE).getString("engine",null);}
        catch(ClassCastException invalid){selectedModel=null;}
        var current=ModelOnboarding.active(selectedModel,selectedModel,LocalSpeech.bundled(ModelOnboarding.RECOMMENDED),speech::ready);
        if(current==null||!speech.ready(current)){
            speechHint.setText("Распознавание не настроено. Установи GigaAM в «Настройки → Модели → Распознавание речи» или напечатай текст здесь.");
            return;
        }
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},RECORD);return;
        }
        if(recorder==null)recorder=new DictationSession(this,listener());
        if(!recorder.start(current,false))refreshControls();
    }

    private DictationSession.Listener listener(){
        return new DictationSession.Listener(){
            @Override public void onState(DictationSession.State next){
                if(destroyed)return;capture=next;microphone.showState(next);
                if(next==DictationSession.State.RECORDING)speechHint.setText("Записываю. Нажми ещё раз, чтобы остановить.");
                else if(next==DictationSession.State.FINALIZING)speechHint.setText("Распознаю речь на телефоне…");
                else microphone.setContentDescription("Надиктовать оригинал");
                refreshControls();
            }
            @Override public void onText(String ignored){}
            @Override public void onResult(String text){acceptSpeech(text);}
            @Override public void onDraft(String text,String message){acceptSpeech(text);if(!destroyed&&!sampleOverLimit&&text!=null&&!text.isBlank())speechHint.setText("Распознала часть записи. Поправь оригинал перед проверкой.");}
            @Override public void onError(String message){if(!destroyed)speechHint.setText(message);}
        };
    }

    private void acceptSpeech(String text){
        if(destroyed)return;
        if(text==null||text.isBlank()){speechHint.setText("Не расслышала. Нажми микрофон и попробуй ещё раз.");return;}
        boolean shortened=text.strip().length()>LIMIT;
        original.setText(text.strip());original.setSelection(original.length());
        sampleOverLimit=shortened;
        speechHint.setText(shortened?"В заготовку поместилось 4 000 символов. Сократи пробу или надиктуй фрагмент."
                :"Речь распознана. Оригинал можно поправить и сравнить стили.");
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results){
        super.onRequestPermissionsResult(code,permissions,results);
        if(code!=RECORD||destroyed)return;
        if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)mic();
        else speechHint.setText("Нет доступа к микрофону. Разреши его в карточке приложения Android или напечатай текст.");
    }

    private void compare(DictationPolish.Mode mode){
        String source=original.getText().toString();
        if(source.isBlank()){outcome.setText("Сначала введи или надиктуй оригинал.");return;}
        if(sampleOverLimit){outcome.setText("Сначала поправь длинный оригинал или надиктуй короткий фрагмент.");return;}
        if(working!=null||capture!=DictationSession.State.IDLE)return;
        if(mode==DictationPolish.Mode.CUSTOM&&!DictationPolish.hasCustom(this)){
            outcome.setText("Сначала задай свои правила в «Обработка текста диктовки».");return;
        }
        hideKeyboard();selected=mode;result.setText("");
        final int request=++generation;
        final long started=android.os.SystemClock.elapsedRealtime();
        String modelName=DictationPolish.editorModelLabel(this);
        int waitSeconds=DictationPolish.previewTimeoutSeconds(this);
        boolean inference=!DictationPolish.exceedsLimit(this,mode,source)&&!DictationPolish.playful(mode)&&mode!=DictationPolish.Mode.RAW&&DictationPolish.previewModelInstalled(this);
        outcome.setText(inference?modelName+" обрабатывает: "+DictationPolish.label(mode)+"…":"Проверяю стиль: "+DictationPolish.label(mode)+"…");
        progress.setVisibility(inference?View.VISIBLE:View.GONE);
        stop.setVisibility(inference?View.VISIBLE:View.GONE);
        revealResult();
        working=DictationPolish.preview(this,mode,source,preview->{
            if(destroyed||generation!=request)return;
            working=null;progress.setVisibility(View.GONE);stop.setVisibility(View.GONE);
            String label=preview.state()==DictationPolish.PreviewState.TOO_LONG
                    ?DictationPolish.lengthWarning(this,mode):caption(mode,preview,modelName,waitSeconds);
            if(inference&&switch(preview.state()){
                case DONE,SAME,FILTERED,TIMEOUT,ERROR->true;default->false;
            }){
                double elapsed=(android.os.SystemClock.elapsedRealtime()-started)/1000d;
                label+=" · "+String.format(java.util.Locale.forLanguageTag("ru"),"%.1f с",elapsed);
            }
            outcome.setText(label);
            result.setText(preview.text());
            revealResult();refreshControls();
        });
        refreshControls();
    }

    static String caption(DictationPolish.Mode mode,DictationPolish.PreviewResult preview,String modelName,int waitSeconds){
        String label=DictationPolish.label(mode);
        return switch(preview.state()){
            case ORIGINAL->label+" · исходный текст";
            case LOCAL->label+" · локальное правило, без Qwen";
            case DONE->label+" · ответ "+modelName+" получен";
            case SAME->label+" · "+modelName+" вернула текст без изменений";
            case FILTERED->label+" · вариант "+modelName+" не прошёл проверку, показан безопасный вариант";
            case TOO_LONG->"Текст длиннее выбранного лимита Qwen. Исходник сохранён.";
            case MODEL_MISSING->"Для этого стиля нужна "+modelName+". Открой модели чата или смени модель стилей. Шуточные стили доступны и без неё.";
            case MODEL_UNAVAILABLE->"Модель есть, но движок Qwen недоступен на этом устройстве.";
            case BUSY->"Модель занята другой обработкой. Попробуй через несколько секунд.";
            case MEMORY_LOW->"Телефону не хватает свободной оперативной памяти. Закрой лишние приложения и попробуй снова.";
            case TIMEOUT->modelName+" не ответила за "+waitSeconds+" секунд. Оригинал не изменился.";
            case ERROR->"Не удалось получить вариант от Qwen. Оригинал не изменился.";
        };
    }

    private void revealResult(){
        resultCard.post(()->{if(!destroyed)resultCard.requestRectangleOnScreen(
                new android.graphics.Rect(0,0,resultCard.getWidth(),Math.min(resultCard.getHeight(),dp(128))),false);});
    }

    private void resetResult(String message){
        generation++;
        if(working!=null){working.cancel();working=null;}
        selected=null;progress.setVisibility(View.GONE);stop.setVisibility(View.GONE);result.setText("");
        outcome.setText(message);refreshControls();
    }

    private void refreshControls(){
        if(original==null||qwen==null||destroyed)return;
        boolean installed=DictationPolish.previewModelInstalled(this);
        String modelName=DictationPolish.editorModelLabel(this);
        modelHint.setText(installed?modelName+" найдена на телефоне. Обработка без интернета."
                :modelName+" не найдена. Шуточные стили и оригинал доступны без неё.");
        qwen.setVisibility(installed?View.GONE:View.VISIBLE);
        qwen.setEnabled(working==null&&capture==DictationSession.State.IDLE);
        microphone.setEnabled(working==null&&capture!=DictationSession.State.FINALIZING);
        styles.forEach((mode,button)->{button.setEnabled(working==null&&capture==DictationSession.State.IDLE);
            button.setSelected(mode==selected);button.setBackground(EvaGlass.tile(this,14,mode==selected));});
    }

    @Override protected void onResume(){super.onResume();refreshControls();}
    @Override protected void onPause(){
        if(recorder!=null&&capture!=DictationSession.State.IDLE)recorder.cancel();
        super.onPause();
    }
    @Override protected void onDestroy(){
        destroyed=true;generation++;
        if(working!=null)working.cancel();
        if(recorder!=null)recorder.close();
        super.onDestroy();
    }
    private void hideKeyboard(){
        var keyboard=getSystemService(InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(original.getWindowToken(),0);
    }
    private int dp(int size){return CommandAppDialog.dp(this,size);}
    private LinearLayout column(){var c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;}
    private LinearLayout row(LinearLayout parent){
        var r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);add(parent,r);return r;
    }
    private void add(LinearLayout parent,View child){
        var p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(7);parent.addView(child,p);
    }
    private LinearLayout card(LinearLayout parent){
        var c=column();c.setPadding(dp(12),dp(12),dp(12),dp(10));
        c.setBackground(EvaGlass.liquid(this,20,false));add(parent,c);return c;
    }
    private TextView heading(String label,int size){
        var h=text(label,size,INK);h.setTypeface(null,android.graphics.Typeface.BOLD);h.setAccessibilityHeading(true);return h;
    }
    private TextView text(String label,int size,int color){
        var t=new TextView(this);t.setText(label);t.setTextSize(size);t.setTextColor(color);return t;
    }
    private Button tile(String label,Runnable action){
        var b=new Button(this);b.setText(label);b.setTextSize(14);b.setAllCaps(false);b.setMinHeight(dp(48));
        b.setTextColor(INK);b.setPadding(dp(8),dp(5),dp(8),dp(5));
        b.setStateListAnimator(null);b.setBackground(EvaGlass.tile(this,14,false));b.setOnClickListener(v->action.run());return b;
    }
    private void options(LinearLayout parent,DictationPolish.Mode... modes){
        var line=row(parent);
        for(int i=0;i<modes.length;i++){
            var mode=modes[i];var b=tile(DictationPolish.label(mode),()->compare(mode));styles.put(mode,b);
            var p=new LinearLayout.LayoutParams(0,-2,1);if(i+1<modes.length)p.rightMargin=dp(7);line.addView(b,p);
        }
    }
}

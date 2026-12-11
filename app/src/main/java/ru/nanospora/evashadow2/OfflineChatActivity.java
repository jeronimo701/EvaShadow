package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.ActivityManager;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.os.Bundle;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;


import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/** Local text chat. Chats are intentionally not saved or sent. Other assistant modes are unchanged. */
public final class OfflineChatActivity extends Activity {
    private static final int INK=EvaGlass.WALL;
    private static final int FG=EvaGlass.FG, HINT=EvaGlass.MUTED, ACCENT=0xffe5c8ff;
    private static final int MAX_DRAFT=520;
    static final String OPEN_MODEL_PANEL="ru.nanospora.evashadow2.OPEN_MODEL_PANEL";
    private final ExecutorService jobs=Executors.newSingleThreadExecutor();
    private final AtomicLong cancelled=new AtomicLong();
    private final ArrayList<OfflineLlm.Turn> turns=new ArrayList<>();
 private final ArrayList<String> memoryRecent=new ArrayList<>();
 private ChatMemoryStore chatMemory;
    private OfflineLlmModels models;
    private OfflineLlmModels.Model chosen;
    private volatile OfflineLlm engine;
    private volatile boolean destroyed;
    private long sequence;
    private long running;
    private String stoppedCaption;
    private EditText draft;
    private Button chooseModel, install, delete, stop, reset, importModel, settingsMenu, setupModel;
    private android.widget.ImageButton send;
    private LinearLayout modelPanel;
    private boolean menuOpen;
    private DictationSession dictation;
    private boolean dictating;
    private ChatMicButton mic;
    private DictationSession.State micState=DictationSession.State.IDLE;
    private String pendingVoiceQuestion;
    private boolean voiceSendRequested;
    private ScrollView scroll;
    private FrameLayout conversation;
    private LinearLayout dock;
    private ShadowFlex chatFlex;
    private ShadowFlex.Fold chatFold;
    private boolean splitChat;
    private final Runnable chatFlexLayout=this::layoutChatFlex;
    private LinearLayout transcript;
    private TextView status;
    private EvaChatAvatar avatar;
    private FrameLayout avatarSlot;
    private TextView assistantTitle;
    private ShadowDeck deck;
    private android.animation.ValueAnimator menuMotion;
    private AppTypography typography;
    private final ShadowTabs.Swipe tabSwipe=new ShadowTabs.Swipe();
    private record Speaker(TextView title,FrameLayout portrait,boolean user){}
    private record ChatBubble(LinearLayout cell,TextView message){}
    private record ReplyBubble(long ticket,ChatBubble bubble,LinearLayout indicator,RecordingDots dots,String submittedDraft){}
    private ReplyBubble reply;
    private OnlineSearchPanel webSearch;
    private android.app.Dialog webDialog;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        boolean modelOnly=getIntent().getBooleanExtra(OPEN_MODEL_PANEL,false);
        models=new OfflineLlmModels(this);
        chatMemory=new ChatMemoryStore(this);
        var preferred=recommendation(readPhone());
        chosen=preferred!=null?preferred:OfflineLlmModels.Model.LFM_350M;
        try {
            String saved=getPreferences(MODE_PRIVATE).getString("modelName",null);
            if(saved!=null)chosen=OfflineLlmModels.Model.valueOf(saved);
            else if(!models.present(chosen))for(var item:OfflineLlmModels.DISPLAY_ORDER){
                if(models.present(item)){chosen=item;break;}
            }
        } catch(IllegalArgumentException | ClassCastException invalid) { /* Keep the safe default. */ }
        if(!models.present(chosen)){
            var installed=ChatStartup.installed(this);
            if(installed!=null)chosen=installed;
        }
        getWindow().setStatusBarColor(INK);getWindow().setNavigationBarColor(INK);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                |android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        LinearLayout root=column();
        root.setPadding(dp(12),dp(8),dp(12),dp(8));
        root.setBackground(EvaGlass.background());
        LinearLayout header=row();
        avatar=new EvaChatAvatar(this,true,EvaChatAvatar.Mood.READY);
        avatarSlot=new FrameLayout(this);
        ShadowDeck.shadeAvatar(this,avatarSlot);
        header.addView(avatarSlot,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView title=assistantTitle=label(ShadowIdentity.assistantName(this),22,FG);
        title.setTypeface(null,Typeface.BOLD);title.setAccessibilityHeading(true);
        title.setPadding(dp(10),0,0,0);title.setGravity(Gravity.CENTER_VERTICAL);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        Button gear=button("⚙",()->ShadowTabs.go(this,false,true));
        gear.setTextSize(20);gear.setContentDescription("Общие настройки");
        var gearSlot=new LinearLayout.LayoutParams(dp(48),dp(48));gearSlot.rightMargin=dp(6);
        header.addView(gear,gearSlot);
        settingsMenu=button("⋯",()->setMenuOpen(!menuOpen));
        settingsMenu.setTextSize(24);settingsMenu.setContentDescription("Настройки чата");
        header.addView(settingsMenu,new LinearLayout.LayoutParams(dp(48),dp(48)));
        ShadowDeck.headerAction(this,gear);ShadowDeck.headerAction(this,settingsMenu);
        if(modelOnly){
            header.removeAllViews();
            var back=button("‹",this::finish);back.setContentDescription("Назад");back.setTextSize(24);
            header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
            var modelTitle=label("Модель для чата",21,FG);modelTitle.setPadding(dp(12),0,0,0);
            modelTitle.setGravity(Gravity.CENTER_VERTICAL);modelTitle.setAccessibilityHeading(true);
            header.addView(modelTitle,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        if(modelOnly)root.addView(header,new LinearLayout.LayoutParams(-1,-2));
        refreshIdentity();
        modelPanel=column();modelPanel.setPadding(dp(4),dp(3),dp(4),dp(9));
        TextView modelHeading=label("Модель и диалог",14,HINT);modelHeading.setPadding(dp(3),0,0,dp(2));modelPanel.addView(modelHeading);
        chooseModel=button("",this::showModels);
        install=button("Скачать модель",this::confirmDownload);
        delete=button("Удалить модель",this::confirmRemove);
        importModel=button("Из файла",this::pickModelFile);
        reset=button("Очистить диалог",()->{clearChat();setMenuOpen(false);});
        modelTiles(chooseModel);
        modelTiles(install,delete,importModel);
        if(!modelOnly)modelTiles(button("Что я помню",()->{setMenuOpen(false);ChatMemoryUi.show(this,chatMemory);}),
                button("Характер",()->{setMenuOpen(false);OfflinePersona.show(this,()->{});}),reset);
        if(!modelOnly)modelTiles(button("Личная база",()->{
            setMenuOpen(false);startActivity(PersonalLibraryActivity.open(this,""));
        }));
        status=label("",14,HINT);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(dp(4),dp(5),dp(4),dp(5));
        modelPanel.setVisibility(View.GONE);
        var modelSlot=new LinearLayout.LayoutParams(-1,-2);
        modelSlot.topMargin=dp(6);modelSlot.bottomMargin=dp(3);
        root.addView(modelPanel,modelSlot);
        setupModel=button("Настроить модель",()->setMenuOpen(true));
        root.addView(setupModel,new LinearLayout.LayoutParams(-1,dp(48)));
        root.addView(status,new LinearLayout.LayoutParams(-1,-2));

        conversation=new FrameLayout(this);
        root.addView(conversation,new LinearLayout.LayoutParams(-1,0,1));
        scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setClipToPadding(false);
        scroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        scroll.setVerticalScrollBarEnabled(false);
        transcript=column();transcript.setPadding(0,dp(6),0,dp(6));
        scroll.addView(transcript,new ScrollView.LayoutParams(-1,-2));
        conversation.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        dock=column();dock.setBackground(EvaGlass.dockFade());
        dock.setPadding(0,dp(11),0,0);
        conversation.addView(dock,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        dock.addOnLayoutChangeListener((view,l,top,r,b,ol,ot,or,ob)->{
            int space=splitChat?0:Math.max(0,b-top)+dp(5);
            if(scroll.getPaddingBottom()==space)return;
            boolean pinned=!scroll.canScrollVertically(1);
            scroll.setPadding(0,0,0,space);
            if(pinned)scroll.post(()->scroll.smoothScrollTo(0,transcript.getHeight()));
        });
        bubble("Тень Евы","Привет! Разговор и документы остаются на телефоне. Я использую интернет только для прогноза и явных команд поиска.",false);

        LinearLayout compose=row();
        compose.setBackground(EvaGlass.liquid(this,28,false));
        compose.setPadding(dp(4),dp(4),dp(4),dp(4));
        draft=new EditText(this);draft.setTextColor(FG);draft.setHintTextColor(HINT);
        draft.setTextSize(16);draft.setHint("Напиши вопрос");draft.setMinHeight(dp(48));
        draft.setPadding(dp(12),dp(9),dp(12),dp(9));draft.setMaxLines(3);
        draft.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_DRAFT)});
        draft.setBackground(null);
        int options=EditorInfo.IME_ACTION_SEND;
        if(getSharedPreferences("MainActivity",MODE_PRIVATE).getBoolean("privateCommandKeyboard",false))
            options|=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
        draft.setImeOptions(options);
        draft.setOnEditorActionListener((ignored,action,event)->{
            if(action!=EditorInfo.IME_ACTION_SEND)return false; send();return true;
        });
        compose.addView(draft,new LinearLayout.LayoutParams(0,-2,1));
        mic=new ChatMicButton(this);
        mic.setOnClickListener(vv->toggleDictation());
        var micLayout=new LinearLayout.LayoutParams(dp(72),dp(48));
        micLayout.setMargins(dp(2),0,dp(6),0);
        compose.addView(mic,micLayout);
        send=new android.widget.ImageButton(this);
        send.setImageResource(R.drawable.ic_chat_send);
        send.setColorFilter(FG);
        send.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        send.setPadding(0,0,0,0);
        send.setContentDescription("Отправить");
        send.setTooltipText("Отправить");
        send.setOnClickListener(v->send());
        stop=button("Стоп",this::stop);
        send.setBackground(EvaGlass.tile(this,24,false));
        stop.setBackground(EvaGlass.tile(this,24,false));
        compose.addView(send,new LinearLayout.LayoutParams(dp(48),dp(48)));
        compose.addView(stop,new LinearLayout.LayoutParams(-2,dp(48)));
        dock.addView(compose,new LinearLayout.LayoutParams(-1,-2));
        root.setFocusableInTouchMode(true);
        if(modelOnly)setContentView(root);
        else{deck=new ShadowDeck(this,true,header,root,()->ShadowTabs.go(this,false,false));setContentView(deck);}
        typography=new AppTypography(modelOnly?root:deck);
        if(state==null)receiveDeckMotion(getIntent());
        root.requestFocus();
        if(modelOnly){conversation.setVisibility(View.GONE);setMenuOpen(true);}
        refresh();
        status.setText(idleCaption());
        if(!modelOnly){
            chatFlex=new ShadowFlex(this,feature->{chatFold=feature;queueChatFlex();});
            conversation.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
                if(l!=ol||t!=ot||r!=or||b!=ob)queueChatFlex();
            });
        }
    }

    @Override protected void onStart(){
        super.onStart();
        if(chatFlex!=null){chatFlex.start();queueChatFlex();}
    }

    @Override protected void onStop(){
        if(chatFlex!=null){chatFlex.stop();conversation.removeCallbacks(chatFlexLayout);}
        super.onStop();
    }

    private void queueChatFlex(){
        conversation.removeCallbacks(chatFlexLayout);
        conversation.post(chatFlexLayout);
    }

    private void layoutChatFlex(){
        if(conversation.getWidth()<=0||conversation.getHeight()<=0)return;
        var prefs=getSharedPreferences("MainActivity",MODE_PRIVATE);
        ShadowFlex.Mode mode;
        try{mode=ShadowFlex.Mode.valueOf(prefs.getString("flexMode","AUTO"));}
        catch(IllegalArgumentException|ClassCastException ignored){mode=ShadowFlex.Mode.AUTO;}
        var insets=conversation.getRootWindowInsets();
        boolean ime=insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());
        int[] origin=new int[2];conversation.getLocationInWindow(origin);
        var panes=ime?null:ShadowFlex.panes(mode,chatFold,origin[0],origin[1],
            conversation.getWidth(),conversation.getHeight(),dp(12),dp(160));
        boolean pinned=!scroll.canScrollVertically(1);
        splitChat=panes!=null;
        if(splitChat){
            placeChatPane(scroll,panes.first,false);
            placeChatPane(dock,panes.second,true);
        }else{
            placeChatPane(scroll,null,false);
            placeChatPane(dock,null,true);
        }
        int reserve=splitChat?0:dock.getHeight()+dp(5);
        if(scroll.getPaddingBottom()!=reserve)scroll.setPadding(0,0,0,reserve);
        if(pinned)scroll.post(()->scroll.smoothScrollTo(0,transcript.getHeight()));
    }

    private void placeChatPane(View view,android.graphics.Rect pane,boolean composer){
        int width=pane==null?-1:pane.width(),height=composer?-2:pane==null?-1:pane.height();
        int left=pane==null?0:pane.left, top=pane==null||composer?0:pane.top;
        int bottom=pane==null||!composer?0:conversation.getHeight()-pane.bottom;
        int gravity=Gravity.LEFT|(composer?Gravity.BOTTOM:Gravity.TOP);
        FrameLayout.LayoutParams current=(FrameLayout.LayoutParams)view.getLayoutParams();
        if(current.width==width&&current.height==height&&current.leftMargin==left&&
           current.topMargin==top&&current.bottomMargin==bottom&&current.gravity==gravity)return;
        var next=new FrameLayout.LayoutParams(width,height,gravity);
        next.leftMargin=left;next.topMargin=top;next.bottomMargin=bottom;
        view.setLayoutParams(next);
    }

    private void toggleDictation() {
        if (running != 0) return;
        if (dictating) {
            voiceSendRequested=true;
            if (dictation != null) dictation.finish();
            return;
        }
        LocalSpeech speech = new LocalSpeech(this);
        var prefs = getSharedPreferences("shadow_dictation",MODE_PRIVATE);
        String selected;
        try { selected=prefs.getString("engine",null); } catch (ClassCastException invalid) { selected=null; }
        var model=ModelOnboarding.active(selected,selected,LocalSpeech.bundled(ModelOnboarding.RECOMMENDED),speech::ready);
        if(model==null)model=speech.bagDefault();
        if (model==null || !speech.ready(model)) {
            status.setText("Для диктовки сначала установи модель речи на главном экране.");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},230);
            return;
        }
        if (dictation==null) dictation = new DictationSession(this,chatDictationListener());
        voiceSendRequested=false;
        if (dictation.start(model,false)) {dictating=true;refresh();}
    }

    private DictationSession.Listener chatDictationListener() {
        return new DictationSession.Listener() {
            public void onState(DictationSession.State state) {
                if(destroyed)return;
                micState=state;
                dictating=state!=DictationSession.State.IDLE;
                react(switch(state){
                    case RECORDING->EvaChatAvatar.Mood.LISTENING;
                    case FINALIZING->EvaChatAvatar.Mood.THINKING;
                    default->EvaChatAvatar.Mood.READY;
                });
                mic.showState(state);
                if(state==DictationSession.State.RECORDING)status.setText("Слушаю…");
                else if(state==DictationSession.State.FINALIZING)status.setText("Распознаю речь…");
                if(state==DictationSession.State.IDLE){
                    // Final result is delivered before IDLE; start a query only when capture is finished.
                    String recognized=pendingVoiceQuestion;
                    pendingVoiceQuestion=null;
                    boolean sendNow=voiceSendRequested;
                    voiceSendRequested=false;
                    if(recognized!=null){
                        if(recognized.isBlank())status.setText("Речь не распознана. Попробуй ещё раз.");
                        else if(sendNow)submitQuestion(recognized.strip(),true);
                        else {appendDraft(recognized);status.setText("Запись завершилась. Вопрос сохранён в поле ввода.");}
                    }
                }
                refresh();
            }
            public void onText(String ignored){}
            public void onResult(String result){pendingVoiceQuestion=result;}
            public void onDraft(String result,String message){appendDraft(result);status.setText(message);}
            public void onError(String message){status.setText(message);react(EvaChatAvatar.Mood.SORRY);}
        };
    }

    private void appendDraft(String spoken) {
        if(destroyed||spoken==null||spoken.isBlank())return;
        String prior=draft.getText().toString();
        draft.setText(prior.isBlank()?spoken.strip():prior.stripTrailing()+" "+spoken.strip());
        draft.setSelection(draft.length());
    }

    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] result){
        super.onRequestPermissionsResult(code,permissions,result);
        if(ShadowContacts.permissionResult(this,code,result))return;
        if(code==230)status.setText(result.length>0&&result[0]==PackageManager.PERMISSION_GRANTED
                ?"Микрофон разрешён. Нажми его, чтобы начать диктовку.":"Микрофон не разрешён. Вопрос можно набрать.");
    }

    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        receiveDeckMotion(intent);
    }
    private void receiveDeckMotion(Intent intent){
        if(deck==null)return;
        if(intent.getBooleanExtra(ShadowTabs.FROM_SETTINGS,false))deck.enterScene(false);
        else if(intent.getBooleanExtra(ShadowTabs.TAB_MOTION,false))deck.enterTab(intent.getBooleanExtra(ShadowTabs.TAB_SWIPE,false));
    }

    @Override protected void onResume(){
        super.onResume();if(deck!=null)deck.resumeMotion();if(typography!=null)typography.refresh();refreshIdentity();if(webSearch!=null)webSearch.resumed();
        if(running==0&&!dictating&&status!=null){
            try {
                String saved=getPreferences(MODE_PRIVATE).getString("modelName",null);
                if(saved!=null){
                    var updated=OfflineLlmModels.Model.valueOf(saved);
                    if(updated!=chosen){chosen=updated;status.setText(idleCaption());}
                }
            } catch(IllegalArgumentException | ClassCastException ignored){}
            refresh();
        }
        if(avatar!=null)avatar.active(true);
    }

    @Override protected void onPause(){
        if(deck!=null)deck.pauseMotion();
        if(menuMotion!=null){menuMotion.removeAllListeners();menuMotion.cancel();menuMotion=null;settleMenu(menuOpen);}
        if(avatar!=null)avatar.active(false);
        if(dictating&&dictation!=null){
            pendingVoiceQuestion=null;voiceSendRequested=false;dictation.cancel();dictating=false;
        }
        if(webSearch!=null)webSearch.paused();super.onPause();
    }

    private void react(EvaChatAvatar.Mood mood){
        if(avatar!=null)avatar.mood(mood);
        if(avatarSlot!=null){
            avatarSlot.setContentDescription(mood.label);
            if(avatar.getParent()!=avatarSlot&&android.animation.ValueAnimator.areAnimatorsEnabled()){
                avatarSlot.animate().cancel();avatarSlot.setScaleX(.94f);avatarSlot.setScaleY(.94f);
                avatarSlot.animate().scaleX(1).scaleY(1).setDuration(175).start();
            }
        }
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
        if(!getIntent().getBooleanExtra(OPEN_MODEL_PANEL,false)&&tabSwipe.complete(this,event,true,!dictating&&webDialog==null)){
            var cancel=android.view.MotionEvent.obtain(event);
            cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);cancel.recycle();
            ShadowTabs.go(this,false,false,true);return true;
        }
        return super.dispatchTouchEvent(event);
    }

    private void refreshIdentity(){
        if(deck!=null)deck.refreshName();
        if(assistantTitle!=null){String title=ShadowIdentity.assistantName(this);assistantTitle.setText(title);setTitle(title);}
        if(avatarSlot!=null){
            placeAvatar(avatarSlot,avatar);
            View child=avatarSlot.getChildAt(0);
            child.setOnClickListener(v->{
                if(running==0&&!dictating){
                    if(child==avatar)avatar.tapped();
                    else if(android.animation.ValueAnimator.areAnimatorsEnabled()){
                        child.setScaleX(.93f);child.setScaleY(.93f);child.animate().scaleX(1).scaleY(1).setDuration(230).start();
                    }
                }
            });
        }
        if(transcript==null)return;
        for(int i=0;i<transcript.getChildCount();i++){
            if(transcript.getChildAt(i).getTag() instanceof Speaker s){
                s.title().setText(s.user()?ShadowIdentity.userName(this):ShadowIdentity.assistantName(this));
                if(s.portrait()!=null)placeAvatar(s.portrait(),new EvaChatAvatar(this,false,EvaChatAvatar.Mood.READY));
            }
        }
    }

    private void placeAvatar(FrameLayout slot,View base){
        View picked=ShadowIdentity.avatarView(this,ShadowIdentity.Surface.OFFLINE_CHAT,base);
        if(slot.getChildCount()==1&&slot.getChildAt(0)==picked)return;
        slot.removeAllViews();
        if(picked.getParent() instanceof android.view.ViewGroup old)old.removeView(picked);
        slot.addView(picked,new FrameLayout.LayoutParams(-1,-1));
    }

    private void modelTiles(View... children){
        var group=new SettingsCards.Row(this,children);
        var params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=dp(7);
        modelPanel.addView(group,params);
    }

    private record Phone(DeviceModelAdvice.Profile profile,String summary,boolean hot) {}

    private Phone readPhone() {
        var manager=getSystemService(ActivityManager.class);
        var info=new ActivityManager.MemoryInfo();
        if(manager!=null)manager.getMemoryInfo(info);
        String chip=Build.VERSION.SDK_INT>=31?Build.SOC_MODEL:Build.HARDWARE;
        if(chip==null||chip.isBlank()||Build.UNKNOWN.equalsIgnoreCase(chip))chip="Чип не определён";
        int cores=Runtime.getRuntime().availableProcessors();
        var power=getSystemService(PowerManager.class);
        boolean hot=power!=null&&power.getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE;
        long disk=models.usableSpace();
        var profile=new DeviceModelAdvice.Profile(info.totalMem,info.availMem,disk,cores,chip,
                manager==null||manager.isLowRamDevice()||info.lowMemory,Process.is64Bit()&&OfflineLlm.available());
        return new Phone(profile, chip+" · "+cores+" ядер · ОЗУ "+size(info.totalMem)+" ГиБ, доступно "
                +size(info.availMem)+" ГиБ · свободно "+size(disk)+" ГиБ",hot);
    }

    private static String size(long bytes) {
        return String.format(java.util.Locale.forLanguageTag("ru"),"%.1f",bytes/(double)DeviceModelAdvice.GIB);
    }

    private OfflineLlmModels.Model recommendation(Phone phone) {
        var variants=OfflineLlmModels.DISPLAY_ORDER;
        long[] sizes=new long[variants.length];
        for(int i=0;i<sizes.length;i++)sizes[i]=models.present(variants[i])?0:variants[i].bytes;
        int index=DeviceModelAdvice.recommended(phone.profile,phone.hot,sizes);
        return index<0?null:variants[index];
    }

    private static String useCase(OfflineLlmModels.Model model){
        return switch(model){
            case LFM_350M -> "Минимум нагрузки; для простых запросов";
            case QWEN_08B -> "Лёгкий вариант для русского чата";
            case LFM_12B -> "Компактная альтернатива Qwen";
            case QWEN_2B -> "Баланс скорости и качества ответов";
            case QWEN_4B -> "Эксперимент: больше ОЗУ и дольше ответы";
        };
    }

    private void showModels() {
        if(running!=0)return;
        var phone=readPhone();
        var preferred=recommendation(phone);
        var catalog=new ArrayList<CommandAppDialog.Choice>();
        for(var item:OfflineLlmModels.DISPLAY_ORDER){
            String state=models.sharedPresent(item)?" · из Мешочка Евы":models.localPresent(item)?" · установлена":models.hasSpace(item)?"":" · не хватает места";
            catalog.add(new CommandAppDialog.Choice(item.label+(item==preferred?" · советую":""),
                    useCase(item)+state,item==chosen,()->{
                chosen=item;
                getPreferences(MODE_PRIVATE).edit().putString("modelName",item.name()).apply();
                status.setText(idleCaption());refresh();
            }));
        }
        String advice=!OfflineLlm.available()?"Локальный движок недоступен.":
                preferred==null?"Подходящей модели сейчас нет. Проверь свободное место и ОЗУ.":
                "Рекомендация: "+preferred.label+". Выбор можно изменить.";
        if(phone.hot)advice+=" Телефон нагрет; тяжёлые модели лучше не запускать.";
        CommandAppDialog.show(this,"Модели для офлайн-чата",phone.summary+"\n"+advice,catalog,
                new CommandAppDialog.Action("Закрыть",false,null));
    }

    private String idleCaption() {
        if(!OfflineLlm.available())return "Эта сборка не содержит совместимого локального движка. Загрузка недоступна.";
        return models.present(chosen)?"Модель готова. Обычный чат работает без интернета.":
                "Для ответов нужна модель. Скачивание использует интернет; разговор остаётся офлайн.";
    }

    private void confirmDownload() {
        if(running!=0||!OfflineLlm.available()||models.present(chosen))return;
        final var selected=chosen;
        if(!models.hasSpace(selected)){
            status.setText("Не хватает места для этой модели. Выбери меньшую или освободи память.");
            return;
        }
        var phone=readPhone();
        String warning=DeviceModelAdvice.fitsMemory(phone.profile,selected.ordinal())&&
                !(phone.hot&&selected==OfflineLlmModels.Model.QWEN_4B)?"":"\nНа этом телефоне модель может работать медленно или не поместиться в ОЗУ.";
        if(selected.liquid()){
            CommandAppDialog.show(this,"Скачать "+selected.label+"?",
                    "Лучше использовать Wi-Fi."+warning+"\nМодель Liquid AI распространяется по LFM Open License.",
                    List.of(),new CommandAppDialog.Action("Скачать",true,()->download(selected)),
                    new CommandAppDialog.Action("Лицензия",false,()->openLiquidLicense(selected)),
                    new CommandAppDialog.Action("Не сейчас",false,null));
        }else{
            CommandAppDialog.show(this,"Скачать модель?",selected.label+" · лучше использовать Wi-Fi."+warning,
                    List.of(),new CommandAppDialog.Action("Скачать",true,()->download(selected)),
                    new CommandAppDialog.Action("Не сейчас",false,null));
        }
    }

    private void openLiquidLicense(OfflineLlmModels.Model selected){
        try{
            startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(selected.licenseUrl())));
        }catch(android.content.ActivityNotFoundException ignored){
            status.setText("Лицензия: "+selected.licenseUrl());
        }
    }

    private void pickModelFile(){
        if(running!=0||dictating||models.present(chosen)||!OfflineLlm.available())return;
        try{
            Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
            startActivityForResult(pick,231);
        }catch(android.content.ActivityNotFoundException absent){status.setText("Не найдено приложение для выбора файла.");}
    }

    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=231||result!=RESULT_OK||data==null||data.getData()==null)return;
        final var uri=data.getData(); final var selected=chosen;
        long ticket=begin("Читаю файл модели…","Импорт остановлен");
        if(ticket==0)return;
        jobs.execute(()->{
            String resultText;
            try(var stream=getContentResolver().openInputStream(uri)){
                models.install(selected,stream,()->stopped(ticket),p->runOnUiThread(()->{
                    if(!destroyed&&running==ticket&&!stopped(ticket))status.setText("Проверяю модель: "+p+"%");
                }));
                resultText="Модель проверена. Теперь можно без интернета.";
            }catch(CancellationException ignored){resultText="Импорт остановлен.";}
            catch(IOException|RuntimeException invalid){
                resultText=invalid.getMessage()!=null&&invalid.getMessage().contains("disk space")?
                        "Не хватает места для модели.":"Файл не подходит. Выбери ту же версию и формат GGUF, что указаны в списке моделей.";
            }
            final String message=resultText;
            finishJob(ticket,()->status.setText(message));
        });
    }

    private void download(OfflineLlmModels.Model selected) {
        final long ticket=begin("Подключаюсь к источнику модели…","Скачивание остановлено");
        if(ticket==0)return;
        jobs.execute(()->{
            String message;
            try {
                models.download(selected,()->stopped(ticket),percent->
                        runOnUiThread(()->{if(!destroyed&&running==ticket&&!stopped(ticket))
                            status.setText(percent<100?"Скачиваю модель: "+percent+"%":"Проверяю контрольную сумму…");}));
                message="Модель проверена. Можно писать без интернета.";
            }catch(CancellationException ignored){message="Скачивание остановлено.";}
            catch(IOException e){message=e.getMessage()!=null&&e.getMessage().contains("disk space")?
                    "Не хватает места для модели. Выбери меньшую или освободи память.":
                    "Модель не скачалась или не прошла проверку. Попробуй ещё раз по Wi-Fi.";}
            catch(RuntimeException e){message="Не удалось установить модель.";}
            final String result=message;
            finishJob(ticket,()->status.setText(result));
        });
    }

    private void confirmRemove() {
        if(running!=0||!models.localPresent(chosen))return;
        final var selected=chosen;
        CommandAppDialog.show(this,"Удалить модель?",selected.label+" · настройки диктовки и библиотека не изменятся.",List.of(),
                new CommandAppDialog.Action("Удалить",true,()->{
                    long ticket=begin("Удаляю модель…","Удаление завершится отдельно");
                    if(ticket==0)return;
                    stop.setEnabled(false);
                    jobs.execute(()->{
                        String result;
                        try{releaseEngine();models.remove(selected);result="Модель удалена.";}
                        catch(IOException failure){result="Не получилось удалить модель.";}
                        final String caption=result;
                        finishJob(ticket,()->status.setText(caption));
                    });
                }),
                new CommandAppDialog.Action("Отмена",false,null));
    }

    private void startReply(long ticket,String question,String caption,boolean fromVoice) {
        String submittedDraft=fromVoice?null:draft.getText().toString();
        clearSubmittedDraft(fromVoice);
        bubble("Ты",question,true);
        ChatBubble bubble=bubble("Тень Евы","",false);
        bubble.message().setVisibility(View.GONE);
        LinearLayout indicator=row();
        indicator.setPadding(0,dp(4),0,0);
        indicator.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        indicator.addView(label(caption,16,HINT));
        RecordingDots dots=new RecordingDots(this);
        dots.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        indicator.addView(dots,new LinearLayout.LayoutParams(dp(34),dp(24)));
        bubble.cell().addView(indicator);
        dots.active(true);
        reply=new ReplyBubble(ticket,bubble,indicator,dots,submittedDraft);
    }

    private void finishReply(long ticket,String text,boolean retry) {
        if(reply==null||reply.ticket()!=ticket)return;
        ReplyBubble current=reply;
        reply=null;
        boolean pinned=!scroll.canScrollVertically(1);
        current.dots().active(false);
        current.bubble().cell().removeView(current.indicator());
        if(text!=null){
            current.bubble().message().setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            current.bubble().message().setText(text);
            current.bubble().message().setVisibility(View.VISIBLE);
        }else transcript.removeView(current.bubble().cell());
        if(retry&&current.submittedDraft()!=null&&draft.length()==0){
            draft.setText(current.submittedDraft());draft.setSelection(draft.length());
        }
        if(pinned&&text!=null)scroll.post(()->scroll.smoothScrollTo(0,transcript.getHeight()));
    }

    private void send() {
        if(running!=0||dictating)return;
        submitQuestion(draft.getText().toString().strip(),false);
    }

    private void clearSubmittedDraft(boolean fromVoice) {
        if(!fromVoice)draft.setText("");
    }

    private void submitQuestion(final String question, boolean fromVoice) {
        if(destroyed||running!=0||dictating||question.isBlank())return;
        if(handleMemory(question,fromVoice))return;
        if(tryDeviceCommand(question,fromVoice))return;

        if(WikiLibraryActivity.isOfflineRequest(question)){
            sendWiki(question,fromVoice);return;
        }
        var mediaQuery=java.util.regex.Pattern.compile("(?iu)^(?:по файлам\\s*:\\s*|найди (?:фото|музыку|файл)\\s+)(.{1,120})$").matcher(question);
        if(mediaQuery.matches()){
            startActivity(new Intent(this,MediaSourceActivity.class)
                    .putExtra(MediaSourceActivity.EXTRA_QUERY,mediaQuery.group(1).strip()));
            return;
        }
        var weather=WeatherPlaces.command(question);
        if(weather!=null){sendWeather(question,weather,fromVoice);return;}
        var web=OnlineSearchRoute.parse(question);
        if(web!=null){
            OnlineSearch.confirm(this,getSharedPreferences("MainActivity",MODE_PRIVATE),web,
                    (provider,query)->showOnline(provider,query));
            return;
        }
        final String sourceQuestion=question.regionMatches(true,0,"По документам:",0,14)?question.substring(14).strip():null;
        if(sourceQuestion!=null&&sourceQuestion.isBlank()){
            status.setText("Напиши вопрос после «По документам:».");return;
        }
        if(sourceQuestion==null){
            String meaningful=ChatMemoryText.meaningful(question);
            if(!meaningful.isEmpty()){
                memoryRecent.add(meaningful);
                int chars=0;
                for(String part:memoryRecent)chars+=part.length();
                while(memoryRecent.size()>4||chars>ChatMemoryText.MAX_RECENT_CHARS)
                    chars-=memoryRecent.remove(0).length();
            }
        }
        if(!OfflineLlm.available()||!models.present(chosen)){
            if(fromVoice)appendDraft(question);
            status.setText("Сначала скачай модель для обычного разговора.");return;
        }
        final var selected=chosen;
        final var context=List.copyOf(turns);
        final String personaStyle=OfflinePersona.style(this);
        long ticket=begin("Думаю на телефоне…","Ответ остановлен");
        if(ticket==0)return;
        react(EvaChatAvatar.Mood.THINKING);startReply(ticket,question,"Печатаю…",fromVoice);
        jobs.execute(()->{
            try {
                if(stopped(ticket)){finishJob(ticket,()->{});return;}
                if(engine==null)engine=new OfflineLlm();
                if(stopped(ticket)){finishJob(ticket,()->{});return;}
                PersonalIndex.Sources sources=sourceQuestion==null?null:PersonalIndex.get(this).sources(sourceQuestion);
                if(stopped(ticket)){finishJob(ticket,()->{});return;}
                if(sources!=null&&sources.excerpts().isEmpty()){
                    finishJob(ticket,()->{
                        var state=PersonalIndex.get(this).progress().state();
                        finishReply(ticket,state.equals("done")
                                ?"В личной базе не нашла подходящий текст. Добавь файл или сократи вопрос."
                                :"Индекс личной базы ещё не готов. Проверь его статус в разделе «Личная база».",false);
                        clearSubmittedDraft(fromVoice);status.setText(idleCaption());
                    });
                    return;
                }
                List<String> facts=sources==null?chatMemory.relevant(question):List.of();
                if(stopped(ticket)){finishJob(ticket,()->{});return;}
                String answer=sources==null?engine.answerWithMemory(models.source(selected),ticket,context,question,selected.liquid(),facts,personaStyle):
                        engine.answerFromSources(models.source(selected),ticket,sourceQuestion,sources.excerpts(),selected.liquid(),personaStyle);
                finishJob(ticket,()->{
                    if(answer.isEmpty()){finishReply(ticket,"Модель не вернула ответа. Попробуй переформулировать.",true);status.setText(idleCaption());react(EvaChatAvatar.Mood.SORRY);return;}
                    // Do not feed injected personal facts back into unrelated prompts as chat history.
                    if(sources==null&&facts.isEmpty())turns.add(new OfflineLlm.Turn(question,answer));
                    if(turns.size()>20)turns.remove(0);
                    finishReply(ticket,sources==null?answer:answer+"\n\nФрагменты из:\n"+sources.names(),false);
                    clearSubmittedDraft(fromVoice);status.setText("Ответ получен без интернета.");
                    react(EvaChatAvatar.Mood.HAPPY);
                });
            }catch(IOException|RuntimeException failure){
                finishJob(ticket,()->{
                    finishReply(ticket,"Не удалось ответить. Попробуй короткий запрос или меньшую модель.",true);status.setText(idleCaption());
                    react(EvaChatAvatar.Mood.SORRY);
                });
            }
        });
    }

    private boolean handleMemory(String question,boolean fromVoice){
        var request=ChatMemoryText.request(question);
        switch(request.action()){
            case NONE: return false;
            case SHOW,MANAGE: break;
            case SAVE,LAST: {
                String fact=request.action()==ChatMemoryText.Action.LAST
                        ?(memoryRecent.isEmpty()?"":memoryRecent.get(memoryRecent.size()-1)):request.fact();
                bubble("Ты",question,true);
                bubble("Тень Евы",fact.isBlank()?"Что запомнить? Напиши «Запомни, что …».":saveFact(fact),false);
                clearSubmittedDraft(fromVoice);refresh();return true;
            }
            case SUMMARY: summarizeAndRemember(question,fromVoice);return true;
        }
        clearSubmittedDraft(fromVoice);
        ChatMemoryUi.show(this,chatMemory);return true;
    }

    private String saveFact(String fact){
        if(fact.length()>ChatMemoryText.MAX_FACT)return "Ничего не сохранила: факт длиннее 240 символов. Сократи его или скажи «Сделай выжимку и запомни».";
        try{
            if(chatMemory.add(fact)==ChatMemoryStore.Saved.DUPLICATE)return "Это уже записано: "+fact;
            return "Запомнила: "+fact+"\nИзменить или удалить можно в меню «Что я помню».";
        }catch(IllegalStateException full){
            return "Память заполнена. Удали ненужный факт в «Что я помню». Ничего не сохранила.";
        }catch(IOException|IllegalArgumentException failure){
            return "Не удалось записать факт на телефон. Ничего не сохранила.";
        }
    }

    private void summarizeAndRemember(String question,boolean fromVoice){
        final var recent=ChatMemoryText.summaryStatements(memoryRecent);
        String exact=ChatMemoryText.exactSummary(recent);
        if(!exact.isEmpty()){
            bubble("Ты",question,true);
            bubble("Тень Евы",saveFact(exact),false);
            clearSubmittedDraft(fromVoice);refresh();return;
        }
        if(recent.isEmpty()||!OfflineLlm.available()||!models.present(chosen)){
            bubble("Ты",question,true);
            bubble("Тень Евы",memoryRecent.isEmpty()?"Пока нет твоих сообщений для выжимки. Напиши, что важно запомнить."
                    :"Для выжимки нужна локальная модель. Можно записать факт без неё: «Запомни, что …».",false);
            clearSubmittedDraft(fromVoice);return;
        }
        final var selected=chosen;
        long ticket=begin("Делаю выжимку на телефоне…","Выжимка отменена. Ничего не сохранено.");
        if(ticket==0)return;
        startReply(ticket,question,"Делаю выжимку…",fromVoice);
        jobs.execute(()->{
            try{
                if(stopped(ticket)){finishJob(ticket,()->{});return;}
                if(engine==null)engine=new OfflineLlm();
                if(stopped(ticket)){finishJob(ticket,()->{});return;}
                String output=ChatMemoryText.clean(engine.summarizeMemory(models.source(selected),ticket,recent,selected.liquid()));
                finishJob(ticket,()->{
                    boolean usable=!output.isBlank()&&output.length()<=ChatMemoryText.MAX_FACT
                            &&!output.toUpperCase(java.util.Locale.ROOT).startsWith("НЕТ_ФАКТОВ")&&!output.contains("<|");
                    finishReply(ticket,usable?saveFact(output):"Не получилось выделить короткие факты. Ничего не сохранила.",false);
                    clearSubmittedDraft(fromVoice);status.setText(idleCaption());
                });
            }catch(IOException|RuntimeException failure){
                finishJob(ticket,()->{
                    finishReply(ticket,"Выжимка не удалась. Ничего не сохранила.",true);status.setText(idleCaption());
                });
            }
        });
    }

    private void sendWiki(String question,boolean fromVoice) {
        long ticket=begin("Ищу в локальной базе Вики…","Поиск по Вики остановлен.");
        if(ticket==0)return;
        startReply(ticket,question,"Ищу в Вики…",fromVoice);
        jobs.execute(()->{
            if(stopped(ticket)){finishJob(ticket,()->{});return;}
            String result;
            try{
                result=WikiLibraryActivity.askOffline(this,question);
            }catch(RuntimeException|LinkageError error){
                result="Не удалось прочитать локальную базу Вики. Проверь её в Личной базе.";
            }
            final String answer=result==null||result.isBlank()?"Не нашла статью. Проверь название или скачай базу Вики в Личной базе.":result;
            finishJob(ticket,()->{
                finishReply(ticket,answer,false);
                clearSubmittedDraft(fromVoice);status.setText(idleCaption());react(EvaChatAvatar.Mood.HAPPY);
            });
        });
    }

    private boolean tryDeviceCommand(String input,boolean fromVoice) {
        if(input.length()>180||input.indexOf('\n')>=0||input.indexOf('\r')>=0
                ||input.startsWith("\"")||input.startsWith("«")||input.startsWith("'"))return false;
        var deferred=new ArrayList<String>();
        boolean[] printed={false};
        java.util.function.Consumer<String> publish=text->{
            if(destroyed||isFinishing())return;
            if(!printed[0]){deferred.add(text);return;}
            bubble("Тень Евы",text,false);status.setText(idleCaption());
        };
        boolean handled=OfflinePhoneActions.handleDevice(this,input,publish,ignored->{});
        if(!handled){
            var commands=Commands.parseSequence(input);
            if(commands.isEmpty())return false;
            new DeviceCommandExecution(this,publish).run(commands);
        }
        bubble("Ты",input,true);clearSubmittedDraft(fromVoice);printed[0]=true;
        for(var reply:deferred)publish.accept(reply);
        refresh();return true;
    }

    private void showOnline(OnlineSearchRoute.Provider provider,String query) {
        if(isFinishing()||isDestroyed())return;
        if(webDialog!=null)webDialog.dismiss();
        var dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        var panel=new OnlineSearchPanel(this,provider,query,dialog::dismiss);
        dialog.setContentView(panel);
        dialog.setOnDismissListener(ignored->{panel.close();if(webDialog==dialog){webDialog=null;webSearch=null;}});
        webDialog=dialog;webSearch=panel;dialog.show();
        if(dialog.getWindow()!=null){
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            int height=getWindowManager().getCurrentWindowMetrics().getBounds().height();
            dialog.getWindow().setLayout(-1,Math.max(dp(260),(int)(height*.76)));
        }
    }



    private void sendWeather(String question,WeatherPlaces.Command request,boolean fromVoice) {
        String city=request.city();
        if(city==null||city.isBlank()){
            bubble("Ты",question,true);
            bubble("Тень Евы","Напиши город, например: «Погода на завтра в Москве».",false);
            clearSubmittedDraft(fromVoice);refresh();return;
        }
        long ticket=begin("Получаю прогноз по сети…","Запрос прогноза остановлен.");
        if(ticket==0)return;
        startReply(ticket,question,"Проверяю прогноз…",fromVoice);
        jobs.execute(()->{
            try{
                String answer;
                if("Москва".equalsIgnoreCase(city))answer=WeatherData.summary(WeatherData.City.MOSCOW,request.period());
                else if("Люберцы".equalsIgnoreCase(city))answer=WeatherData.summary(WeatherData.City.LYUBERTSY,request.period());
                else{
                    var place=WeatherPlaces.uniqueExact(city,WeatherPlaces.search(city));
                    answer=place==null?"Не нашла город однозначно. Уточни его название.":WeatherData.summary(place,request.period());
                }
                finishJob(ticket,()->{
                    finishReply(ticket,answer,false);
                    clearSubmittedDraft(fromVoice);status.setText(idleCaption());react(EvaChatAvatar.Mood.HAPPY);
                });
            }catch(IOException|RuntimeException failure){
                finishJob(ticket,()->{
                    finishReply(ticket,"Свежий прогноз недоступен. Проверь подключение и попробуй ещё раз.",true);
                    status.setText(idleCaption());react(EvaChatAvatar.Mood.SORRY);
                });
            }
        });
    }

    private void clearChat() {
        if(running!=0)return;
        turns.clear();memoryRecent.clear();transcript.removeAllViews();
        bubble("Тень Евы","Диалог очищен.",false);
    }

    private long begin(String caption,String onStop) {
        if(destroyed||running!=0||dictating)return 0;
        stoppedCaption=onStop;
        running=++sequence;status.setText(caption);
        react(EvaChatAvatar.Mood.WORKING);refresh();return running;
    }
    private boolean stopped(long ticket) { return destroyed||cancelled.get()>=ticket; }
    private void finishJob(long ticket,Runnable write) {
        runOnUiThread(()->{
            if(destroyed||running!=ticket)return;
            if(stopped(ticket)){
                finishReply(ticket,stoppedCaption,true);
                status.setText(stoppedCaption);react(EvaChatAvatar.Mood.STOPPED);
            }else{
                react(EvaChatAvatar.Mood.READY);write.run();
            }
            running=0;refresh();
        });
    }
    private void stop() {
        if(running==0)return;
        cancelled.accumulateAndGet(running,Math::max);
        finishReply(running,stoppedCaption,true);
        OfflineLlm current=engine;
        if(current!=null)current.cancel(running);
        stop.setEnabled(false);status.setText("Останавливаю…");react(EvaChatAvatar.Mood.STOPPED);
    }

    private void setMenuOpen(boolean value){
        if(value&&draft!=null&&draft.hasFocus()){
            var keyboard=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if(keyboard!=null)keyboard.hideSoftInputFromWindow(draft.getWindowToken(),0);
            draft.clearFocus();
        }
        boolean changed=menuOpen!=value;
        menuOpen=value;
        if(changed)animateMenu(value);else if(menuMotion==null)settleMenu(value);
        settingsMenu.setContentDescription(value?"Скрыть настройки чата":"Настройки чата");
        refresh();
    }

    private void settleMenu(boolean open){
        modelPanel.getLayoutParams().height=android.view.ViewGroup.LayoutParams.WRAP_CONTENT;
        modelPanel.setAlpha(1);modelPanel.setTranslationY(0);modelPanel.setTranslationX(0);
        modelPanel.setVisibility(open?View.VISIBLE:View.GONE);
        modelPanel.setImportantForAccessibility(open?View.IMPORTANT_FOR_ACCESSIBILITY_AUTO:
                View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        modelPanel.requestLayout();
    }
    private void animateMenu(boolean open){
        boolean moving=menuMotion!=null;
        if(moving){menuMotion.removeAllListeners();menuMotion.cancel();menuMotion=null;}
        var parent=(View)modelPanel.getParent();
        if(deck==null||!parent.isLaidOut()||!android.animation.ValueAnimator.areAnimatorsEnabled()){
            settleMenu(open);return;
        }
        int current=modelPanel.getVisibility()==View.VISIBLE?
                (moving?Math.max(0,modelPanel.getLayoutParams().height):modelPanel.getHeight()):0;
        int width=parent.getWidth()-parent.getPaddingLeft()-parent.getPaddingRight();
        modelPanel.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        int full=modelPanel.getMeasuredHeight();
        if(full<=0){settleMenu(open);return;}
        modelPanel.setVisibility(View.VISIBLE);
        modelPanel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        menuMotion=android.animation.ValueAnimator.ofInt(current,open?full:0);
        var curve=new android.view.animation.PathInterpolator(.18f,.68f,.28f,1f);
        menuMotion.setInterpolator(curve);menuMotion.setDuration(ShadowTabs.duration(this,open?285:210));
        java.util.function.IntConsumer frame=size->{
            float show=Math.min(1f,size/(float)full);
            modelPanel.getLayoutParams().height=size;
            modelPanel.setAlpha(show);modelPanel.setTranslationY(-dp(9)*(1-show));
            modelPanel.setTranslationX(dp(8)*(1-show));
            modelPanel.requestLayout();
        };
        frame.accept(current);
        menuMotion.addUpdateListener(a->frame.accept((int)a.getAnimatedValue()));
        menuMotion.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){menuMotion=null;settleMenu(open);}
        });
        menuMotion.start();
    }

    private void refresh() {
        boolean idle=running==0&&!dictating, available=OfflineLlm.available(), present=models.present(chosen);
        if(chatFlex!=null)queueChatFlex();
        setupModel.setVisibility(!menuOpen&&!present?View.VISIBLE:View.GONE);setupModel.setEnabled(idle&&available);chooseModel.setText(chosen.label+"   ▾");chooseModel.setEnabled(idle);
        install.setVisibility(present?View.GONE:View.VISIBLE);
        install.setEnabled(idle&&available&&!present);
        importModel.setVisibility(present?View.GONE:View.VISIBLE);importModel.setEnabled(idle&&available&&!present);
        delete.setVisibility(models.localPresent(chosen)?View.VISIBLE:View.GONE);delete.setEnabled(idle&&models.localPresent(chosen));
        send.setVisibility(idle?View.VISIBLE:View.GONE);send.setEnabled(idle);
        mic.setEnabled(running==0&&micState!=DictationSession.State.FINALIZING);
        stop.setVisibility(running==0?View.GONE:View.VISIBLE);stop.setEnabled(running!=0&&cancelled.get()<running);
        reset.setEnabled(idle&&transcript.getChildCount()>1);
        draft.setEnabled(idle);
    }

    private void releaseEngine(){if(engine!=null){engine.close();engine=null;}}
    @Override protected void onDestroy() {
        destroyed=true;if(webDialog!=null)webDialog.dismiss();
        if(running!=0){
            cancelled.accumulateAndGet(running,Math::max);
            finishReply(running,null,false);
            OfflineLlm current=engine;if(current!=null)current.cancel(running);
        }
        jobs.execute(this::releaseEngine);
        jobs.shutdown();
        if(dictation!=null)dictation.close();
        super.onDestroy();
    }

    private ChatBubble bubble(String name,String body,boolean user) {
        var cell=column();cell.setPadding(dp(12),dp(8),dp(12),dp(10));cell.setBackground(EvaGlass.liquid(this,21,user));
        var title=label(user?ShadowIdentity.userName(this):ShadowIdentity.assistantName(this),13,ACCENT);
        title.setTypeface(null,Typeface.BOLD);
        FrameLayout portrait=null;
        if(user)cell.addView(title);
        else{
            var identity=row();
            portrait=new FrameLayout(this);
            placeAvatar(portrait,new EvaChatAvatar(this,false,EvaChatAvatar.Mood.READY));
            identity.addView(portrait,new LinearLayout.LayoutParams(dp(34),dp(34)));
            title.setPadding(dp(8),0,0,0);
            identity.addView(title,new LinearLayout.LayoutParams(-2,-2));cell.addView(identity);
        }
        cell.setTag(new Speaker(title,portrait,user));
        var message=label(body,16,FG);message.setTextIsSelectable(true);message.setPadding(0,dp(4),0,0);cell.addView(message);
        var line=new LinearLayout.LayoutParams(-1,-2);
        line.setMargins(user?dp(24):0,dp(4),user?0:dp(24),dp(3));
        if(transcript.getChildCount()>=61)transcript.removeViewAt(1);transcript.addView(cell,line);
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
        return new ChatBubble(cell,message);
    }

    private int dp(int measure){return Math.round(getResources().getDisplayMetrics().density*measure);}
    private LinearLayout column(){var view=new LinearLayout(this);view.setOrientation(LinearLayout.VERTICAL);return view;}
    private LinearLayout row(){var view=new LinearLayout(this);view.setGravity(Gravity.CENTER_VERTICAL);return view;}
    private TextView label(String content,int size,int color){
        var v=new TextView(this);v.setText(content);v.setTextSize(size);v.setTextColor(color);return v;
    }
    private Button button(String title,Runnable click){
        var b=new Button(this);b.setText(title);b.setTextSize(14);b.setTextColor(FG);b.setAllCaps(false);
        b.setPadding(dp(9),0,dp(9),0);
        b.setStateListAnimator(null);b.setBackground(EvaGlass.tile(this,17,false));b.setElevation(dp(2));
        b.setOnClickListener(ignored->click.run());
        return b;
    }
}

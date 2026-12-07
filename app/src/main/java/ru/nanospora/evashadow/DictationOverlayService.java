package ru.nanospora.evashadow;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputType;
import android.text.Spanned;
import android.text.style.CharacterStyle;
import android.text.style.ParagraphStyle;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.ArrayDeque;
import java.util.Objects;

/**
 * Dictation touches only the original, proven, active plain text field.
 * No global gestures, screenshots, clipboard, clicks, IME actions, history or logging.
 */
public final class DictationOverlayService extends AccessibilityService {
    static final String PREFS="shadow_dictation";
    private static volatile DictationOverlayService live;
    private static volatile Gate lastGate=Gate.UNOBSERVED;
    private static volatile String lastFailure="";
    private enum Gate {
        UNOBSERVED("Открой обычное текстовое поле и клавиатуру, чтобы проверить феечку."),
        NO_KEYBOARD("Не увидела экранную клавиатуру. Открой её в обычном поле, например в заметках."),
        NO_EDITOR("Android не показал активное текстовое поле. Попробуй поле в другом приложении."),
        PROTECTED("Это защищённое или неподдерживаемое поле. Здесь феечка не появляется."),
        REVIEW_ONLY("Феечка видна, но это поле не даёт безопасно вставить текст. Микрофон не включается."),
        READY("Феечка готова в обычном текстовом поле."),
        KEYBOARD_READY("Поле ввода найдено через подключение Android к клавиатуре."),
        WINDOW_ERROR("Android не показал окно феечки. Перевключи службу диктовки и попробуй снова.");
        final String text;
        Gate(String text){this.text=text;}
    }
    static boolean isConnected(){return live!=null;}
    static String status(){return lastGate.text+(lastFailure.isBlank()?"":"\nПоследняя ошибка диктовки: "+lastFailure);}
    private boolean displayOnly, graceVisible;
    private DictationIdleGrace.Host visibleHost;
    private long lastSafeFrame;
    private final Runnable expireIdleGrace=this::update;
    private ShadowKeyboardBridge keyboard;
    private ShadowKeyboardBridge.Target keyboardTarget;
    private KeyboardWrite keyboardWrite;
    private AccessibilityNodeInfo keyboardNode;
    private boolean keyboardDrainWaiting;
    private static final long[] START_FOCUS_RECHECK_MS={80,160,280,450};
    private StartFocusProbe startFocusProbe;
    private record DeferredEditor(Host host,long epoch,Field fallback){}
    private DeferredEditor deferredEditor;
    private boolean deferredDeliveryInvalid;
    private boolean deferredNative;
    private record StartFocusProbe(Host host,long epoch){}
    private final Runnable cancelPendingStart=()->startFocusProbe=null;
    @Override public android.accessibilityservice.InputMethod onCreateInputMethod(){
        keyboard=new ShadowKeyboardBridge(this,()->{
            scheduleWindowCheck();
        });
        return keyboard;
    }
    private DictationAppearance.Settings style=DictationAppearance.defaults();
    private static String recovery="",recoveryLatest="";
    private static long recoveryTime,recoveryOwner;
    private static boolean recoveryUncertain,recoveryLatestUncertain;
    private static final long RECOVERY_TTL=10*60*1000L;
    private static final int TEXT_LIMIT=16000;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final Runnable expireLastDictation=this::scheduleLastDictationExpiry;
    private void scheduleLastDictationExpiry(){
        ui.removeCallbacks(expireLastDictation);
        var entry=LastDictationStorage.peek(this);
        if(entry!=null)ui.postDelayed(expireLastDictation,LastDictationStorage.remaining(entry)+1);
    }
    private WindowManager wm;
    private LinearLayout overlay;
    private WindowManager.LayoutParams layout;
    private DictationFairyGlyph fairy;
    private FrameLayout fairyHit;
    private TextView x;
    private RecordingDots hint;
    private DictationSession session;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener changed=(sp,key)->{
        if("enabled".equals(key)){if(!enabled())abort(true);settleWindows();}
        else if(DictationFeedback.KEEP.equals(key)&&!DictationFeedback.keepLast(prefs)){
            LastDictationStorage.clear(this);this.lastTake.reset();this.keepTake=false;
        }
        else if(DictationAppearance.isAppearanceKey(key)){
            loadStyle();
            if(!this.down){render();scheduleWindowCheck();}
        }
    };
    private Field target;
    private long token;
    private boolean waiting, capture, finalizing, blocked, hold, released, dragging;
    private boolean down, beganOnDown;
    private float downX,downY;
    private int baseX,baseY, side=1, drift, recordingGain;
    private long settleUntil, captureDeadline; private boolean usedBridge; private int restorationChecks;
    private String previous="";
    private boolean bufferedDelivery, keepTake;
    private final LastDictation.Accumulator lastTake=new LastDictation.Accumulator();
    private DictationExpertRules expert=DictationExpertRules.defaults();
    private final ArrayDeque<String> pending=new ArrayDeque<>();
    private Write write;
    private boolean screenReceiverRegistered;
    private static final long[] WINDOW_RETRY_MS={120,400,1000,1900};
    private final BroadcastReceiver screenChanges=new BroadcastReceiver(){
        @Override public void onReceive(Context ignored,Intent i){
            if(Intent.ACTION_SCREEN_OFF.equals(i.getAction()))checkedUpdate();
            else settleWindows();
        }
    };
    private final Runnable activeCheck=new Runnable(){@Override public void run(){
        if(session==null||token==0)return;
        checkedUpdate();
        if(session!=null&&token!=0)ui.postDelayed(this,120);
    }};
    private final Runnable windowRetry=this::checkedUpdate;
    private void settleWindows(){
        if(session==null)return;
        scheduleWindowCheck();
        ui.removeCallbacks(windowRetry);
        for(long delay:WINDOW_RETRY_MS)ui.postDelayed(windowRetry,delay);
    }
    private void scheduleWindowCheck(){
        // Coalesce bursts without postponing indefinitely while windows animate.
        if(session!=null&&!ui.hasCallbacks(eventUpdate))ui.postDelayed(eventUpdate,36);
    }
    private void checkedUpdate(){
        if(session==null)return;
        try{update();}
        catch(RuntimeException temporary){
            // Treat a transient system window failure as unverifiable. Never keep
            // an input target or leave a stale clickable bubble after such a failure.
            lastGate=Gate.WINDOW_ERROR;
            try{abort(true);}catch(RuntimeException ignored){}
            hide();
        }
    }
    private final Runnable longPress=()->{
        if(down&&!dragging&&!beganOnDown&&token==0){beganOnDown=true;begin(true);}
    };

    static String peekRecovery(){
        if(SystemClock.elapsedRealtime()-recoveryTime>RECOVERY_TTL)resetRecovery();
        return recovery;
    }
    static String peekLatestRecovery(){return peekRecovery().isEmpty()?"":recoveryLatest;}
    static boolean uncertainLatestRecovery(){return !peekLatestRecovery().isEmpty()&&recoveryLatestUncertain;}
    static boolean uncertainRecovery(){return !peekRecovery().isEmpty()&&recoveryUncertain;}
    private static void resetRecovery(){recovery=recoveryLatest="";recoveryTime=0;recoveryOwner=0;recoveryUncertain=recoveryLatestUncertain=false;}
    static void deleteRecovery(String expected){if(Objects.equals(peekRecovery(),expected))resetRecovery();}
    private void saveRecovery(String text){
        if(text==null||text.isBlank()||!unlocked())return;
        String old=peekRecovery();
        if(recoveryOwner!=token){recoveryLatest="";recoveryLatestUncertain=false;recoveryOwner=token;}
        recoveryLatest=recoveryLatest.isEmpty()?text:recoveryLatest+"\n"+text;
        if(recoveryLatest.length()>TEXT_LIMIT)recoveryLatest=recoveryLatest.substring(recoveryLatest.length()-TEXT_LIMIT);
        recovery=(old.isEmpty()?text:old+"\n"+text);
        if(recovery.length()>TEXT_LIMIT)recovery=recovery.substring(recovery.length()-TEXT_LIMIT);
        recoveryTime=SystemClock.elapsedRealtime();
    }
    static boolean awaitingMic(long id){return id>0&&live!=null&&live.token==id&&live.waiting&&live.enabled()&&live.unlocked();}
    static void micReady(long id){if(awaitingMic(id))live.waitForRestoredTarget(id);}
    static void micPromotionRejected(long id){
        if(!awaitingMic(id))return;
        DictationOverlayService service=live;
        if(service.usedBridge){micError(id);return;}
        service.ui.postDelayed(()->{if(awaitingMic(id))service.launchBridge(id);},150);
    }
    static void micError(long id){if(live!=null&&live.token==id){live.note("Android не разрешил начать диктовку.");live.abort(true);}}
    static void micCancelled(long id){if(live!=null&&live.token==id){live.abort(true);live.note("Диктовка отменена.");}}

    @Override public void onServiceConnected(){
        super.onServiceConnected();if(session!=null)shutdown();live=this;
        prefs=getSharedPreferences(PREFS,MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(changed);
        loadStyle();
        wm=getSystemService(WindowManager.class);
        session=new DictationSession(this,new DictationSession.Listener(){
            @Override public void onState(DictationSession.State s){
                if(token==0)return;
                if(s==DictationSession.State.RECORDING&&hold&&down&&fairy!=null)fairy.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                if(s==DictationSession.State.FINALIZING){capture=false;finalizing=true;DictationMicService.stopFor(token);render();}
            }
            @Override public void onText(String text){acceptInterim(text);}
            @Override public void onResult(String text){completeTranscript(text,false,null);}
            @Override public void onDraft(String text,String message){completeTranscript(text,true,message);}
            @Override public void onError(String message){
                if(token==0)return;
                if(!blocked&&message!=null)note(message);
                capture=false;finalizing=false;DictationMicService.stopFor(token);
                if(blocked){flushRecovery();clearFinished();}else drain();
            }
        });
        var filter=new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_USER_PRESENT);
        try{
            registerReceiver(screenChanges,filter,Context.RECEIVER_NOT_EXPORTED);
            screenReceiverRegistered=true;
        }catch(RuntimeException ignored){/* Normal accessibility window events still drive visibility. */}
        settleWindows();
        scheduleLastDictationExpiry();
    }
    @Override public void onInterrupt(){try{abort(true);}finally{settleWindows();}}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(session==null)return;
        hide();
        wm=getSystemService(WindowManager.class);
        settleWindows();
    }
    @Override public boolean onUnbind(Intent intent){shutdown();return super.onUnbind(intent);}
    @Override public void onDestroy(){shutdown();super.onDestroy();}
    private void shutdown(){
        ui.removeCallbacksAndMessages(null);
        if(screenReceiverRegistered){
            try{unregisterReceiver(screenChanges);}catch(IllegalArgumentException ignored){}
            screenReceiverRegistered=false;
        }
        try{abort(true);}catch(RuntimeException ignored){}finally{hide();}
        if(session!=null){session.close();session=null;}
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(changed);
        if(live==this)live=null;
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(session==null||!enabled())return;
        if(!unlocked()){abort(true);hide();return;}
        if(startFocusProbe!=null&&(event.getEventType()==AccessibilityEvent.TYPE_VIEW_FOCUSED
                ||event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)){
            Host first=startFocusProbe.host;
            AccessibilityNodeInfo visible=null;
            try{visible=event.getSource();}catch(RuntimeException ignored){}
            if(event.getWindowId()!=first.window||event.getPackageName()==null
                    ||!first.pkg.contentEquals(event.getPackageName())
                    ||(event.getEventType()==AccessibilityEvent.TYPE_VIEW_FOCUSED&&!Objects.equals(first.node,visible)))
                cancelPendingStart.run();
        }
        if(token!=0&&!waiting&&deferredEditor!=null&&event.getEventType()==AccessibilityEvent.TYPE_VIEW_FOCUSED
                && event.getWindowId()==deferredEditor.host.window
                && event.getPackageName()!=null&&deferredEditor.host.pkg.contentEquals(event.getPackageName())){
            AccessibilityNodeInfo n;
            try{n=event.getSource();}catch(RuntimeException temporary){n=null;}
            var old=deferredEditor.host.node;
            if(old!=null&&n!=null&&n.isEditable()&&!sameKeyboardNode(old,n))deferredDeliveryInvalid=true;
        }
        if(token!=0&&!waiting&&!blocked&&target!=null&&event.getEventType()==AccessibilityEvent.TYPE_VIEW_FOCUSED
                && event.getWindowId()==target.window&&event.getPackageName()!=null
                && target.pkg.contentEquals(event.getPackageName())){
            AccessibilityNodeInfo n;
            try{n=event.getSource();}catch(RuntimeException temporary){settleWindows();return;}
            if(n!=null && !target.sameNode(n))failTarget("Фокус изменился. Остаток не вставлен.");
        }
        int type=event.getEventType();
        if(type==AccessibilityEvent.TYPE_WINDOWS_CHANGED||type==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                ||type==AccessibilityEvent.TYPE_VIEW_FOCUSED)settleWindows();
        else scheduleWindowCheck();
    }
    private final Runnable eventUpdate=this::checkedUpdate;
    private boolean enabled(){return prefs!=null&&prefs.getBoolean("enabled",false);}
    private boolean unlocked(){
        KeyguardManager key=getSystemService(KeyguardManager.class);
        PowerManager power=getSystemService(PowerManager.class);
        return key!=null&&power!=null&&power.isInteractive()&&!key.isKeyguardLocked()&&!key.isDeviceLocked();
    }
    private void loadStyle(){style=DictationAppearance.load(this);recordingGain=DictationAppearance.recordingGrowth(this);side=style.side();drift=-dp(style.riseDp());}
    private int gained(int size){return DictationAppearance.grow(size,capture&&!finalizing?recordingGain:0);}
    private int bubbleHeight(){return gained(style.hitSizeDp())+4;}
    private int anchor(int top){return top-dp(bubbleHeight()+3);}
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    /** Read actual IME windows, never infer a keyboard from the app viewport shrinking. */
    private int keyboardTop(){
        int top=Integer.MAX_VALUE;
        try {
            Rect screen=display();
            for(AccessibilityWindowInfo w:getWindows()){
                if(w.getType()!=AccessibilityWindowInfo.TYPE_INPUT_METHOD)continue;
                Rect b=new Rect();
                Region visible=new Region();
                w.getRegionInScreen(visible);
                if(!visible.isEmpty())b.set(visible.getBounds());
                if(!keyboardRect(b,screen)){
                    w.getBoundsInScreen(b);
                    if(!keyboardRect(b,screen)){
                        AccessibilityNodeInfo ime=w.getRoot();
                        if(ime==null||!ime.isVisibleToUser())continue;
                        ime.getBoundsInScreen(b);
                        if(!keyboardRect(b,screen))continue;
                    }
                }
                // A genuinely floating keyboard may sit very high. Keep the fairy
                // reachable inside the window instead of placing it under the status bar.
                top=Math.min(top,Math.max(screen.top+dp(84),b.top));
            }
            if(top==Integer.MAX_VALUE&&overlay!=null){
                WindowInsets insets=overlay.getRootWindowInsets();
                if(insets!=null&&insets.isVisible(WindowInsets.Type.ime())){
                    int bottom=insets.getInsets(WindowInsets.Type.ime()).bottom;
                    if(bottom>dp(38)&&bottom<screen.height()-dp(48))top=screen.bottom-bottom;
                }
            }
        } catch(RuntimeException ignored){ }
        return top==Integer.MAX_VALUE?-1:top;
    }
    private boolean keyboardRect(Rect b,Rect screen){
        return b.intersect(screen)&&b.width()>dp(35)&&b.height()>dp(35)
                &&(b.top>=screen.top+dp(24)||b.height()<screen.height()-dp(24));
    }
    private record Field(AccessibilityNodeInfo node, String pkg, int window,String id,String type,String unique,
                         String text,int first,int last,int max) {
        boolean sameNode(AccessibilityNodeInfo n){
            if(n==null||n.getWindowId()!=window||n.getPackageName()==null||!pkg.contentEquals(n.getPackageName()))return false;
            if(!Objects.equals(id,n.getViewIdResourceName())||!Objects.equals(type,string(n.getClassName())))return false;
            String candidate=n.getUniqueId();
            return unique!=null?unique.equals(candidate):candidate==null&&node.equals(n);
        }
        boolean sameContents(Field current){
            return current!=null&&sameNode(current.node)&&text.equals(current.text)&&first==current.first&&last==current.last;
        }
    }
    private static String string(CharSequence value){return value==null?null:value.toString();}
    private record Editor(Gate gate,Field writable,boolean internal){}
    private record Host(String pkg,int window,AccessibilityNodeInfo node){}
    private boolean excludedHost(String pkg){
        return pkg.equals(getPackageName())||pkg.equals("com.android.systemui")||pkg.equals("android")
             ||pkg.startsWith("com.android.permissioncontroller")||pkg.startsWith("com.google.android.permissioncontroller");
    }
    private Host keyboardHost(){
        if(keyboard==null||!unlocked())return null;
        try{
            AccessibilityWindowInfo source=null,active=null;
            boolean severalActive=false;
            for(AccessibilityWindowInfo w:getWindows()){
                if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;
                if(w.isFocused()){if(source!=null)return null;source=w;}
                if(w.isActive()){if(active!=null)severalActive=true;active=w;}
            }
            if(source==null&&!severalActive)source=active;
            AccessibilityNodeInfo root=source==null?null:source.getRoot();
            String pkg=root==null?null:string(root.getPackageName());
            if(root==null||pkg==null||excludedHost(pkg)||!keyboard.editableHost(pkg))return null;
            AccessibilityNodeInfo node=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if(node!=null&&(node.isPassword()||(Build.VERSION.SDK_INT>=34&&node.isAccessibilityDataSensitive())
                    ||(node.getInputType()!=0&&!supportedInput(node.getInputType()))))return null;
            return new Host(pkg,source.getId(),node);
        }catch(RuntimeException refused){return null;}
    }
    private static boolean sameKeyboardNode(AccessibilityNodeInfo original,AccessibilityNodeInfo fresh){
        if(original==null||fresh==null||!fresh.isEditable()||!original.equals(fresh))return false;
        String a=original.getUniqueId(),b=fresh.getUniqueId();
        return a==null||b==null||a.equals(b);
    }
    private boolean comparableKeyboardHost(Host host,ShadowKeyboardBridge.Target original){
        if(host==null||original==null||!original.host().equals(host.pkg)||original.window()!=host.window)return false;
        boolean anchor=sameKeyboardNode(keyboardNode,host.node);
        // A newly focused editable node is positive evidence of a field switch even within this window.
        if(keyboardNode!=null&&host.node!=null&&host.node.isEditable()&&!anchor)return false;
        return keyboard.sameSession(host.pkg,original.epoch())||anchor;
    }
    private ShadowKeyboardBridge.Target keyboardSnapshot(int before){
        Host host=keyboardHost();
        if(!comparableKeyboardHost(host,keyboardTarget))return null;
        return keyboard.snapshot(host.pkg,host.window,keyboard.epoch(),before);
    }
    private boolean originalStillFocused(){
        if(keyboardTop()<0)return false;
        if(keyboardTarget!=null){
            Host host=keyboardHost();
            if(!comparableKeyboardHost(host,keyboardTarget))return false;
            if(keyboard.sameSession(host.pkg,keyboardTarget.epoch()))return true;
            return keyboardTarget.samePositionAndContext(keyboardSnapshot(24));
        }
        return target!=null&&target.sameContents(field());
    }

    private Field field(){return editor().writable;}
    private Editor editor(){return editor(false);}
    private Editor editor(boolean readOnly){
        if(!unlocked())return new Editor(Gate.PROTECTED,null,false);
        try {
            AccessibilityWindowInfo source=null, active=null;
            boolean severalActive=false;
            for(AccessibilityWindowInfo window:getWindows()){
                if(window.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION)continue;
                if(window.isFocused()){
                    if(source!=null)return new Editor(Gate.NO_EDITOR,null,false);
                    source=window;
                }
                if(window.isActive()){
                    if(active!=null)severalActive=true;
                    active=window;
                }
            }
            // Some ROMs omit isFocused while showing a floating IME. Their sole
            // active application may display a hint, but may never be written to.
            boolean strict=source!=null;
            if(source==null&&!severalActive)source=active;
            AccessibilityNodeInfo root=source==null?null:source.getRoot();
            if(root==null)return new Editor(Gate.NO_EDITOR,null,false);
            if(getPackageName().contentEquals(root.getPackageName()==null?"":root.getPackageName()))
                return new Editor(Gate.NO_EDITOR,null,true);
            AccessibilityNodeInfo n=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if(n==null||!n.refresh()||!n.isFocused()||!n.isEditable()
                    ||!n.isEnabled()||!n.isVisibleToUser()||n.getPackageName()==null
                    ||n.getWindowId()!=root.getWindowId())return new Editor(Gate.NO_EDITOR,null,false);
            String pkg=n.getPackageName().toString();
            if(pkg.equals(getPackageName()))return new Editor(Gate.NO_EDITOR,null,true);
            if(pkg.equals("com.android.systemui")||pkg.equals("android")
                    ||pkg.startsWith("com.android.permissioncontroller")||pkg.startsWith("com.google.android.permissioncontroller")
                    ||n.isPassword()||(Build.VERSION.SDK_INT>=34&&n.isAccessibilityDataSensitive()))
                return new Editor(Gate.PROTECTED,null,false);
            int input=n.getInputType();
            // Compose/Web frequently omit input type for a verified editable node.
            // Explain the limitation without reading its text, recording or inserting.
            if(input==InputType.TYPE_NULL)return new Editor(Gate.REVIEW_ONLY,null,false);
            if(!supportedInput(input))return new Editor(Gate.PROTECTED,null,false);
            if(!strict||!readOnly&&(!n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_TEXT)
                    ||!n.getActionList().contains(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_SELECTION)))
                return new Editor(Gate.REVIEW_ONLY,null,false);
            CharSequence raw=n.getText();
            if(!readOnly&&raw instanceof Spanned&&hasFormatting((Spanned)raw))return new Editor(Gate.REVIEW_ONLY,null,false);
            String text=n.isShowingHintText()||raw==null?"":raw.toString();
            int a=n.getTextSelectionStart(),b=n.getTextSelectionEnd();
            if(n.isShowingHintText()&&text.isEmpty()&&a<=0&&b<=0)a=b=0;
            // A read-only acknowledgement may lag the text update with an unknown caret.
            // Never use this synthesized caret to write or move the real selection.
            if(readOnly&&(a<0||b<0||a>text.length()||b>text.length()))a=b=text.length();
            // Undefined selection is not a known caret: never guess append or replace.
            if(text.length()>TEXT_LIMIT||Math.min(a,b)<0||Math.max(a,b)>text.length()
                    ||!boundary(text,a)||!boundary(text,b))return new Editor(Gate.REVIEW_ONLY,null,false);
            Field writable=new Field(n,pkg,n.getWindowId(),n.getViewIdResourceName(),string(n.getClassName()),n.getUniqueId(),
                    text,Math.min(a,b),Math.max(a,b),n.getMaxTextLength());
            return new Editor(Gate.READY,writable,false);
        }catch(RuntimeException e){return new Editor(Gate.NO_EDITOR,null,false);}
    }
    private static boolean hasFormatting(Spanned s){
        for(CharacterStyle span:s.getSpans(0,s.length(),CharacterStyle.class)){
            if((s.getSpanFlags(span)&Spanned.SPAN_COMPOSING)==0
                    &&!(span instanceof android.text.style.SuggestionSpan))return true;
        }
        return s.getSpans(0,s.length(),ParagraphStyle.class).length>0;
    }
    static boolean supportedInput(int input){
        if((input&InputType.TYPE_MASK_CLASS)!=InputType.TYPE_CLASS_TEXT)return false;
        int v=input&InputType.TYPE_MASK_VARIATION;
        return switch(v){
            case InputType.TYPE_TEXT_VARIATION_NORMAL,InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE,
                InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE,InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT,
                InputType.TYPE_TEXT_VARIATION_FILTER,InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT,
                InputType.TYPE_TEXT_VARIATION_PERSON_NAME,InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS,
                InputType.TYPE_TEXT_VARIATION_PHONETIC -> true;
            default -> false;
        };
    }
    static boolean boundary(String s,int offset){
        return offset==0||offset==s.length()||!Character.isLowSurrogate(s.charAt(offset))||!Character.isHighSurrogate(s.charAt(offset-1));
    }
    private void update(){
        if(!enabled()||!unlocked()){if(token!=0)abort(true);if(!unlocked()){resetRecovery();LastDictationStorage.clear(this);}hide();return;}
        int top=keyboardTop();
        if(waiting){if(SystemClock.elapsedRealtime()>settleUntil){note("Поле или микрофон недоступны. Ничего не вставлено.");abort(true);}return;}
        Editor current=editor();
        Field f=top<0?null:current.writable;
        Host imeHost=current.gate!=Gate.PROTECTED&&!current.internal?keyboardHost():null;
        boolean inputPath=top>=0&&imeHost!=null;
        if(!current.internal&&unlocked()){
            if(top>=0)lastGate=inputPath?Gate.KEYBOARD_READY:current.gate;
            else if(lastGate==Gate.UNOBSERVED)lastGate=Gate.NO_KEYBOARD;
        }
        if(deferredEditor!=null&&token!=0){
            if(current.gate==Gate.PROTECTED){failTarget("\u041f\u043e\u043b\u0435 \u0437\u0430\u0449\u0438\u0449\u0435\u043d\u043e. \u0422\u0435\u043a\u0441\u0442 \u043d\u0435 \u0432\u0441\u0442\u0430\u0432\u043b\u0435\u043d.");return;}
            if(current.internal||(imeHost!=null&&!sameDeferredHost(imeHost))
                    ||(f!=null&&(!deferredEditor.host.pkg.equals(f.pkg)||deferredEditor.host.window!=f.window
                    ||(deferredEditor.host.node!=null&&!sameKeyboardNode(deferredEditor.host.node,f.node)))))
                deferredDeliveryInvalid=true;
        }
        if(token!=0&&deferredEditor==null&&!blocked&&write==null&&keyboardWrite==null&&!keyboardDrainWaiting
                &&(keyboardTarget!=null?!originalStillFocused():f==null||target==null||!target.sameContents(f)))
            failTarget("Поле или курсор изменились. Остаток не вставлен.");
        // Losing an IME frame is common during UI recomposition. A very short
        // visual-only grace on the same window avoids flicker without making
        // the previous field a valid microphone or insertion target.
        Field visualField=current.writable;
        DictationIdleGrace.Host proof=imeHost!=null
                ?new DictationIdleGrace.Host(imeHost.pkg,imeHost.window)
                :visualField!=null?new DictationIdleGrace.Host(visualField.pkg,visualField.window):null;
        if(top<0||(f==null&&!inputPath&&current.gate!=Gate.REVIEW_ONLY)){
            long now=SystemClock.uptimeMillis();
            if(overlay!=null&&DictationIdleGrace.retain(visibleHost,proof,now-lastSafeFrame,
                    token==0,!down&&!dragging&&!current.internal&&current.gate!=Gate.PROTECTED)){
                visualGrace(true);
                ui.removeCallbacks(expireIdleGrace);
                ui.postAtTime(expireIdleGrace,lastSafeFrame+DictationIdleGrace.MAX_MS);
                return;
            }
            hide();return;
        }
        ui.removeCallbacks(expireIdleGrace);
        visualGrace(false);
        boolean onlyHint=f==null&&!inputPath;
        boolean changedDisplayOnly=displayOnly!=onlyHint;
        displayOnly=onlyHint;
        show(top);
        if(overlay!=null){
            visibleHost=proof;lastSafeFrame=SystemClock.uptimeMillis();
        }
        if(changedDisplayOnly)render();
    }

    private void visualGrace(boolean active){
        if(layout==null||active==graceVisible)return;
        graceVisible=active;
        if(active)layout.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else layout.flags&=~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        relocate();
    }

    private void show(int top){
        if(overlay==null){
            overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.HORIZONTAL);overlay.setGravity(Gravity.CENTER_VERTICAL);
            overlay.setPadding(dp(3),dp(2),dp(3),dp(2));
            fairyHit=new FrameLayout(this);fairyHit.setFocusable(true);
            fairy=new DictationFairyGlyph(this);
            fairyHit.addView(fairy,new FrameLayout.LayoutParams(dp(style.sizeDp()),dp(style.sizeDp()),Gravity.CENTER));
            fairyHit.setOnClickListener(v->{if(token==0)begin(false);else if(capture)finish();});
            fairyHit.setOnTouchListener(this::touch);
            overlay.addView(fairyHit,new LinearLayout.LayoutParams(dp(style.hitSizeDp()),dp(style.hitSizeDp())));
            hint=new RecordingDots(this);overlay.addView(hint,new LinearLayout.LayoutParams(-2,-1));
            x=new TextView(this);x.setText("×");x.setTextSize(23);x.setGravity(Gravity.CENTER);
            x.setTextColor(0xfff4eaff);x.setContentDescription("Отменить диктовку");x.setOnClickListener(v->{abort(true);note("Диктовка остановлена. Уже вставленные части остались в поле.");});
            overlay.addView(x,new LinearLayout.LayoutParams(dp(48),dp(48)));
            layout=new WindowManager.LayoutParams(-2,dp(bubbleHeight()),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            layout.gravity=Gravity.TOP|Gravity.LEFT;layout.setTitle("Тень Евы: ручная диктовка");
            render();
            place(top);
            try{wm.addView(overlay,layout);fairy.awake(true);}catch(RuntimeException e){lastGate=Gate.WINDOW_ERROR;hide();}
        }else if(!dragging&&!down){
            int x=layout.x,y=layout.y,h=layout.height,w=layout.width;
            layout.height=dp(bubbleHeight());place(top);
            if(x!=layout.x||y!=layout.y||h!=layout.height||w!=layout.width)relocate();
        }
    }
    private void render(){
        if(overlay==null)return;
        boolean busy=token!=0;
        boolean controls=busy&&!(hold&&down);
        orderControls(overlay,fairyHit,hint,x,side>0);
        x.setVisibility(controls?View.VISIBLE:View.GONE);
        hint.setVisibility(controls?View.VISIBLE:View.GONE);
        hint.active(capture&&!finalizing);hint.setContentDescription(waiting?"Подготовка":capture?"Идёт запись":"Обработка диктовки");
        fairy.listening(capture&&!finalizing);
        fairyHit.setContentDescription(busy?(capture?"Завершить и вставить текст":"Диктовка обрабатывается"):displayOnly?"В этом поле нет безопасной вставки":
                "Диктовка текста: коснись или удерживай");
        overlay.setAlpha(style.alpha());fairy.style(style,DictationAppearance.skin(this));
        int face=dp(gained(style.sizeDp())),hit=dp(gained(style.hitSizeDp()));
        FrameLayout.LayoutParams art=(FrameLayout.LayoutParams)fairy.getLayoutParams();
        if(art.width!=face||art.height!=face){art.width=face;art.height=face;fairy.setLayoutParams(art);}
        LinearLayout.LayoutParams touch=(LinearLayout.LayoutParams)fairyHit.getLayoutParams();
        if(touch.width!=hit||touch.height!=hit){touch.width=hit;touch.height=hit;fairyHit.setLayoutParams(touch);}
        if(!controls){overlay.setBackground(null);relayoutControls();return;}
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(style.brighten(style.tint(capture?0xed50295a:0xeb24182f)));
        bg.setCornerRadius(dp(25));overlay.setBackground(bg);relayoutControls();
    }
    private Rect display(){return wm.getCurrentWindowMetrics().getBounds();}
    // Physical screen edges must not depend on locale direction or supportsRtl.
    static void orderControls(LinearLayout row,View primary,View status,View cancel,boolean right){
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        if(row.getChildAt(0)==(right?cancel:primary))return;
        row.bringChildToFront(status);
        row.bringChildToFront(right?primary:cancel);
    }
    static int anchoredX(int screen,int panel,int inset,boolean right){
        return right?Math.max(0,screen-panel-inset):inset;
    }
    static int dotSpace(int available,int fixed){return Math.max(0,available-fixed);}
    private int edgeInset(int screen){
        return Math.min(dp(style.insetDp()),Math.max(0,(screen-dp(style.hitSizeDp())-overlay.getPaddingLeft()-overlay.getPaddingRight())/2));
    }
    private int width(){
        int screen=display().width();
        int available=Math.max(1,screen-edgeInset(screen));
        int fixed=dp(gained(style.hitSizeDp()))+dp(48)+overlay.getPaddingLeft()+overlay.getPaddingRight();
        hint.setMaxWidth(dotSpace(available,fixed));
        overlay.measure(View.MeasureSpec.makeMeasureSpec(available,View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(dp(bubbleHeight()),View.MeasureSpec.EXACTLY));
        return overlay.getMeasuredWidth();
    }
    private void place(int top){
        int screen=display().width();
        layout.width=width();
        layout.x=anchoredX(screen,layout.width,edgeInset(screen),side>0);
        layout.y=clampY(top,anchor(top)+drift);
    }
    private void relayoutControls(){
        if(layout==null||!overlay.isAttachedToWindow()||dragging||(down&&!hold))return;
        int top=keyboardTop();
        if(top>=0){
            int x=layout.x,y=layout.y,w=layout.width,h=layout.height;
            layout.height=dp(bubbleHeight());place(top);
            if(x!=layout.x||y!=layout.y||w!=layout.width||h!=layout.height)relocate();
        }
    }
    private int clampY(int top,int y){
        int bottom=Math.min(anchor(top)+dp(144),display().height()-dp(bubbleHeight()+8));
        return Math.max(dp(24),Math.min(y,bottom));
    }
    private void relocate(){try{wm.updateViewLayout(overlay,layout);}catch(RuntimeException e){hide();}}
    private void hide(){
        cancelPendingStart.run();
        ui.removeCallbacks(expireIdleGrace);ui.removeCallbacks(longPress);
        visibleHost=null;graceVisible=false;down=dragging=beganOnDown=false;
        if(overlay!=null){try{fairy.awake(false);wm.removeViewImmediate(overlay);}catch(RuntimeException ignored){}}
        overlay=null;fairy=null;fairyHit=null;layout=null;
    }
    private boolean touch(View v,MotionEvent e){
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                cancelPendingStart.run();
                down=true;dragging=false;beganOnDown=false;downX=e.getRawX();downY=e.getRawY();baseX=layout.x;baseY=layout.y;
                v.setPressed(true);
                if(token==0)ui.postDelayed(longPress,310);
                return true;
            case MotionEvent.ACTION_MOVE:
                if(!down)return true;
                float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
                if(token==0&&!beganOnDown&&(dragging||Math.abs(dx)>dp(12)||Math.abs(dy)>dp(12))){
                    dragging=true;ui.removeCallbacks(longPress);
                    if(style.locked())return true;
                    int top=keyboardTop();if(top<0)return true;
                    layout.x=Math.max(0,Math.min(baseX+(int)dx,display().width()-width()));
                    layout.y=clampY(top,baseY+(int)dy);relocate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                if(!down)return true;
                down=false;v.setPressed(false);ui.removeCallbacks(longPress);
                if(dragging){
                    dragging=false;
                    if(!style.locked()&&layout!=null){
                        side=layout.x+width()/2<display().width()/2?0:1;
                        int top=keyboardTop(), px=top<0?0:anchor(top)-layout.y;
                        float density=getResources().getDisplayMetrics().density;
                        int rise=Math.round(px/density);
                        int x=side==0?layout.x:Math.max(0,display().width()-width()-layout.x);
                        DictationAppearance.savePosition(this,side,rise,Math.round(x/density));
                        loadStyle();
                    }
                    render();update();
                }else if(beganOnDown){released=true;if(capture)finish();}
                else v.performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                down=false;dragging=false;v.setPressed(false);ui.removeCallbacks(longPress);
                if(beganOnDown&&hold){abort(true);}return true;
            default:return true;
        }
    }
    private void note(String text){
        if(DictationFeedback.showPopups(prefs))Toast.makeText(this,text,Toast.LENGTH_SHORT).show();
    }
    private void startFocusFailed(){
        lastFailure="Android не подтвердил активное текстовое поле. Коснись строки ввода и нажми феечку ещё раз.";
        note(lastFailure);
    }
    private void begin(boolean held){
        cancelPendingStart.run();
        if(!enabled()||token!=0||graceVisible||keyboardTop()<0)return;
        Editor chosenEditor=editor();
        Field field=chosenEditor.writable;
        Host host=chosenEditor.gate!=Gate.PROTECTED&&!chosenEditor.internal?keyboardHost():null;
        if(!DictationStopSettings.verifyFirst(prefs)&&chosenEditor.gate!=Gate.PROTECTED&&!chosenEditor.internal){
            if(host!=null){
                // A non-editable accessibility focus is not an editor anchor. In that
                // case track the exact Android IME session, not the containing UI node.
                var n=host.node;
                Host anchor=new Host(host.pkg,host.window,n!=null&&n.isEditable()?n:null);
                startWithEditor(held,null,null,null,new DeferredEditor(anchor,keyboard.epoch(),field));return;
            }
            if(field!=null){
                startWithEditor(held,null,null,null,new DeferredEditor(new Host(field.pkg,field.window,field.node),-1,field));return;
            }
        }
        ShadowKeyboardBridge.Target keyTarget=host==null?null:keyboard.snapshot(host.pkg,host.window);
        if(field!=null||keyTarget!=null){
            startWithEditor(held,field,keyTarget,host==null?null:host.node);return;
        }
        // A quick tap can land before the app and IME have settled after insertion.
        // Never start from a remembered target, a protected field, or a new window.
        if(!held&&host!=null&&visibleHost!=null&&visibleHost.equals(new DictationIdleGrace.Host(host.pkg,host.window))){
            var probe=new StartFocusProbe(host,keyboard.epoch());startFocusProbe=probe;
            long clicked=SystemClock.uptimeMillis();
            for(int i=0;i<START_FOCUS_RECHECK_MS.length;i++){
                boolean last=i==START_FOCUS_RECHECK_MS.length-1;
                ui.postAtTime(()->recheckStartFocus(probe,last),clicked+START_FOCUS_RECHECK_MS[i]);
            }
        }else startFocusFailed();
    }
    private void recheckStartFocus(StartFocusProbe probe,boolean last){
        if(startFocusProbe!=probe)return;
        if(!enabled()||!unlocked()||token!=0||graceVisible||keyboardTop()<0||overlay==null){
            cancelPendingStart.run();return;
        }
        Editor check=editor();
        if(check.gate==Gate.PROTECTED||check.internal){cancelPendingStart.run();return;}
        Host now=keyboardHost(),original=probe.host;
        if(now!=null){
            if(!original.pkg.equals(now.pkg)||original.window!=now.window
                    ||!keyboard.sameSession(now.pkg,probe.epoch)
                    ||(original.node!=null&&!original.node.equals(now.node))){
                cancelPendingStart.run();return;
            }
            var keyTarget=keyboard.snapshot(now.pkg,now.window);
            if(keyTarget!=null&&keyTarget.epoch()==probe.epoch){
                cancelPendingStart.run();startWithEditor(false,null,keyTarget,now.node);return;
            }
        }
        if(last){cancelPendingStart.run();startFocusFailed();}
    }
    private void startWithEditor(boolean held,Field f,ShadowKeyboardBridge.Target keyTarget,AccessibilityNodeInfo keyNode){
        startWithEditor(held,f,keyTarget,keyNode,null);
    }
    private void startWithEditor(boolean held,Field f,ShadowKeyboardBridge.Target keyTarget,AccessibilityNodeInfo keyNode,DeferredEditor deferred){
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            note("Выдай доступ к микрофону в настройках диктовки Тени.");return;
        }
        LocalSpeech.Model model;
        try{model=LocalSpeech.Model.valueOf(prefs.getString("engine",LocalSpeech.defaultModel().name()));}
        catch(IllegalArgumentException ex){model=LocalSpeech.defaultModel();}
        LocalSpeech probe=new LocalSpeech(this);
        if(!probe.ready(model)){note("Сначала загрузи модель речи в Тени Евы.");return;}
        lastFailure="";target=f;keyboardTarget=keyTarget;keyboardNode=keyTarget!=null&&keyNode!=null&&keyNode.isEditable()?keyNode:null;keyboardWrite=null;keyboardDrainWaiting=false;hold=held;released=false;blocked=false;waiting=true;previous="";
        deferredEditor=deferred;deferredDeliveryInvalid=false;deferredNative=deferred!=null;
        pending.clear();write=null;
        token=Math.max(1,SystemClock.elapsedRealtimeNanos());
        settleUntil=SystemClock.elapsedRealtime()+2400;
        ui.removeCallbacks(activeCheck);ui.postDelayed(activeCheck,120);
        render();
        usedBridge=false;restorationChecks=0;
        try{
            // A visible, user-touched accessibility overlay may qualify for standard typed FGS.
            startForegroundService(new Intent(this,DictationMicService.class).putExtra(DictationMicService.TOKEN,token));
        }catch(RuntimeException refused){launchBridge(token);}
    }
    private void launchBridge(long id){
        if(!awaitingMic(id))return;
        if(usedBridge||(hold&&!down)||!captureHostReady()){
            micError(id);return;
        }
        usedBridge=true;restorationChecks=0;
        settleUntil=SystemClock.elapsedRealtime()+2400;
        ui.removeCallbacks(activeCheck);ui.postDelayed(activeCheck,120);
        try{
            startActivity(new Intent(this,DictationMicActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
                    .putExtra(DictationMicService.TOKEN,id));
        }catch(RuntimeException e){note("Android не разрешил открыть диктовку.");abort(true);}
    }
    private void waitForRestoredTarget(long id){
        if(!awaitingMic(id))return;
        ui.postDelayed(()->{
            if(!awaitingMic(id))return;
            boolean stable=captureHostReady();
            if(stable&&keyboardTarget!=null){
                var restored=keyboardSnapshot(24);
                stable=!keyboard.composing()&&keyboardTarget.samePositionAndContext(restored);
                if(stable)keyboardTarget=restored;
            }
            if(!stable){
                restorationChecks=0;
                if(SystemClock.elapsedRealtime()<settleUntil)waitForRestoredTarget(id);
                else{note("Поле изменилось перед записью. Микрофон не включён.");abort(true);}
                return;
            }
            if(hold&&(released||!down)){abort(true);return;}
            if(usedBridge&&++restorationChecks<5){waitForRestoredTarget(id);return;}
            LocalSpeech.Model model;
            try{model=LocalSpeech.Model.valueOf(prefs.getString("engine",LocalSpeech.defaultModel().name()));}
            catch(IllegalArgumentException ex){model=LocalSpeech.defaultModel();}
            var stopPolicy=DictationStopSettings.load(prefs);
            expert=DictationExpertSettings.load(this);
            lastTake.reset();keepTake=DictationFeedback.keepLast(prefs);
            bufferedDelivery=deferredEditor!=null||DictationDelivery.buffered(!hold,DictationStopSettings.loadBatch(prefs));
            waiting=false;capture=true;captureDeadline=SystemClock.elapsedRealtime()+180000;
            if(!session.start(model,!hold,stopPolicy,bufferedDelivery)){note("Микрофон или модель недоступны.");abort(true);return;}
            render();ui.postDelayed(()->{if(token==id&&capture&&SystemClock.elapsedRealtime()>=captureDeadline)finish(bufferedDelivery&&stopPolicy.mode()==DictationStopPolicy.Mode.MANUAL);},180000);
        },95);
    }
    private boolean sameDeferredHost(Host host){
        var start=deferredEditor;
        if(start==null||host==null||!start.host.pkg.equals(host.pkg)||start.host.window!=host.window)return false;
        if(start.host.node!=null&&host.node!=null&&host.node.isEditable())
            return sameKeyboardNode(start.host.node,host.node);
        return start.epoch>=0&&keyboard.sameSession(host.pkg,start.epoch);
    }
    private boolean captureHostReady(){
        if(deferredEditor==null)return originalStillFocused();
        if(deferredDeliveryInvalid||keyboardTop()<0)return false;
        var current=editor();
        if(current.internal||current.gate==Gate.PROTECTED)return false;
        if(sameDeferredHost(keyboardHost()))return true;
        return deferredEditor.fallback!=null&&current.writable!=null
                &&deferredEditor.fallback.sameNode(current.writable.node);
    }
    private void finish(){finish(false);}
    private void finish(boolean forRecovery){
        if(waiting){abort(true);return;}
        if(!capture||session==null)return;
        capture=false;finalizing=true;
        if(forRecovery)session.finishForRecovery();else session.finish();
        render();
    }
    private void failTarget(String reason){
        if(blocked)return;blocked=true;lastFailure=reason;
        if(write!=null){
            // A write was attempted; present only for review, never retry it.
            saveRecovery(write.segment);recoveryUncertain=recoveryLatestUncertain=true;write=null;
            note("Не удалось подтвердить вставку. Сверь исходное поле; сомнительный блок не вставляю повторно.");
        }else if(keyboardWrite!=null){
            saveRecovery(keyboardWrite.segment);recoveryUncertain=recoveryLatestUncertain=true;keyboardWrite=null;
            note("Не удалось подтвердить вставку. Проверь исходное поле; сомнительный текст не вставлен повторно.");
        }else note(reason);
        flushRecovery();
        if(capture)finish(bufferedDelivery);else if(!finalizing)clearFinished();
    }
    private void flushRecovery(){while(!pending.isEmpty())saveRecovery(pending.removeFirst());}
    private void abort(boolean discard){
        long id=token;token=0;waiting=capture=finalizing=blocked=hold=released=bufferedDelivery=false;
        deferredEditor=null;deferredDeliveryInvalid=false;
        lastTake.reset();keepTake=false;previous="";target=null;write=null;keyboardTarget=null;keyboardNode=null;keyboardWrite=null;keyboardDrainWaiting=false;
        if(discard)pending.clear();else flushRecovery();
        if(session!=null&&session.isActive())session.cancel();
        DictationMicService.stopFor(id);render();
    }
    private void clearFinished(){
        long id=token;token=0;waiting=capture=finalizing=blocked=hold=released=bufferedDelivery=false;
        deferredEditor=null;deferredDeliveryInvalid=false;
        lastTake.reset();keepTake=false;previous="";target=null;write=null;keyboardTarget=null;keyboardNode=null;keyboardWrite=null;keyboardDrainWaiting=false;pending.clear();
        DictationMicService.stopFor(id);render();
    }
    private void acceptInterim(String transcript){
        if(!bufferedDelivery)accept(transcript);
    }
    private void completeTranscript(String text,boolean draft,String message){
        if(token==0)return;
        boolean permissionLost=bufferedDelivery&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED;
        if(draft||permissionLost){
            boolean alreadyBlocked=blocked;
            blocked=true;
            if(!alreadyBlocked&&text!=null&&!text.isBlank()){
                note(permissionLost?"Доступ к микрофону отозван. Черновик остался в «Невставленный текст»."
                    :message!=null?message:"Текст остался в черновике.");
            }else if(!alreadyBlocked&&draft&&message!=null&&
                    !message.startsWith("Запись остановлена без вставки."))note(message);
        }
        finalizing=true; // The last delivery may fail synchronously; keep this take until its result is recorded.
        boolean whole=!draft&&!permissionLost&&(bufferedDelivery||hold);
        boolean valid=accept(text,whole);
        if(!draft&&!permissionLost&&keepTake&&unlocked()&&DictationFeedback.keepLast(prefs)){
            // If the recognizer revised an already written prefix, do not touch the editor.
            // History is separate and can still show the actual final formatted utterance.
            if(!valid&&text!=null&&!text.isBlank()){
                lastTake.reset();
                lastTake.append(expert.finish(DictationDictionaryStore.apply(this,text.strip()),whole),expert);
            }
            LastDictationStorage.complete(this,lastTake);
            scheduleLastDictationExpiry();
        }
        lastTake.reset();keepTake=false;
        capture=false;finalizing=false;DictationMicService.stopFor(token);
        if(blocked){flushRecovery();clearFinished();}else drain();
    }
    private void accept(String transcript){accept(transcript,false);}
    private boolean accept(String transcript,boolean wholeResult){
        if(token==0||transcript==null||!unlocked())return false;
        String all=transcript.strip();
        if(all.equals(previous))return true;
        if(all.isEmpty())return false;
        if(!previous.isEmpty()&&(!all.startsWith(previous)||all.length()<=previous.length()
                ||!Character.isWhitespace(all.charAt(previous.length())))){
            failTarget("Модель уточнила уже обработанный фрагмент. Ничего повторно не вставлено.");
            return false;
        }
        String suffix=all.substring(previous.length()).strip();previous=all;
        if(suffix.isEmpty())return true;
        String segment=expert.finish(DictationDictionaryStore.apply(this,suffix),wholeResult);
        if(segment.isEmpty())return true;
        if(keepTake)lastTake.append(segment,expert);
        if(blocked){saveRecovery(segment);return true;}
        if(pending.size()>=16){saveRecovery(segment);failTarget("Слишком много фрагментов для безопасной вставки.");return true;}
        pending.addLast(segment);drain();
        return true;
    }
    record Plan(String text,int caret){}
    static Plan plan(String text,int first,int last,String segment){
        return plan(text,first,last,segment,DictationExpertRules.defaults());
    }
    static Plan plan(String text,int first,int last,String segment,DictationExpertRules expert){
        String left=text.substring(0,first),right=text.substring(last);
        String leading=expert.spaceBetween(left,segment)?" ":"";
        String trailing=expert.spaceBetween(segment,right)?" ":"";
        return new Plan(left+leading+segment+trailing+right,left.length()+leading.length()+segment.length());
    }
    private record Write(long token,Plan plan,String segment){}
    private void drain(){
        if(token==0||blocked||write!=null||keyboardWrite!=null)return;
        if(pending.isEmpty()){if(!capture&&!waiting&&!finalizing)clearFinished();return;}
        if(deferredEditor!=null){
            if(!keyboardDrainWaiting)resolveDeferredEditor(0);
            return;
        }
        if(keyboardTarget!=null){drainKeyboard();return;}
        Field f=keyboardTop()>=0?field():null;
        if(!target.sameContents(f)){failTarget("Поле или курсор изменились. Остаток не вставлен.");return;}
        String segment=pending.peekFirst();
        Plan plan=plan(f.text,f.first,f.last,segment,expert);
        if(plan.text.length()>TEXT_LIMIT||f.max>0&&plan.text.length()>f.max){
            failTarget("Текст не помещается. Ничего не обрезано.");return;
        }
        Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,plan.text);
        // Consider the call uncertain from this point forward; do not retry an attempted write.
        pending.removeFirst();
        Write job=new Write(token,plan,segment);write=job;
        boolean accepted;
        try{accepted=f.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);}
        catch(RuntimeException e){accepted=false;}
        if(!accepted&&!deferredNative){failTarget("Не удалось подтвердить вставку.");return;}
        verifyWrite(job,0,false);
    }
    private static final long[] DEFERRED_FOCUS_RECHECK_MS={80,120,170,240,340};
    private void resolveDeferredEditor(int retry){
        if(token==0||blocked||deferredEditor==null||pending.isEmpty())return;
        var current=editor();
        if(!deferredDeliveryInvalid&&!current.internal&&current.gate!=Gate.PROTECTED&&keyboardTop()>=0){
            Host host=keyboardHost();
            if(sameDeferredHost(host)&&(deferredEditor.host.node==null
                    ||sameKeyboardNode(deferredEditor.host.node,host.node))){
                var fresh=keyboard.snapshot(host.pkg,host.window,keyboard.epoch(),24);
                if(fresh!=null&&fresh.first()==fresh.last()){
                    keyboardTarget=fresh;
                    keyboardNode=host.node!=null&&host.node.isEditable()?host.node:null;
                    deferredEditor=null;
                    drain();return;
                }
            }else if(host==null&&deferredEditor.epoch<0&&deferredEditor.fallback!=null
                    &&deferredEditor.fallback.sameContents(current.writable)
                    &&current.writable.first==current.writable.last){
                target=current.writable;deferredEditor=null;
                drain();return;
            }
            // commitText would replace an active composing region. If the IME
            // cannot provide an insertion target, use only the original plain,
            // fully readable editor with identical text and a collapsed caret.
            if(retry>=2&&stablePlainDeferredField(current.writable,host)){
                target=current.writable;deferredEditor=null;
                drain();return;
            }
            if(retry<DEFERRED_FOCUS_RECHECK_MS.length){
                long id=token;keyboardDrainWaiting=true;
                ui.postDelayed(()->{
                    if(id!=token)return;
                    keyboardDrainWaiting=false;resolveDeferredEditor(retry+1);
                },DEFERRED_FOCUS_RECHECK_MS[retry]);
                return;
            }
        }
        failTarget("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u044c \u0442\u043e \u0436\u0435 \u043f\u043e\u043b\u0435. \u0422\u0435\u043a\u0441\u0442 \u0441\u043e\u0445\u0440\u0430\u043d\u0451\u043d \u0434\u043b\u044f \u0432\u043e\u0441\u0441\u0442\u0430\u043d\u043e\u0432\u043b\u0435\u043d\u0438\u044f.");
    }
    private boolean stablePlainDeferredField(Field fresh,Host host){
        var start=deferredEditor;
        if(start==null||start.host.node==null||start.fallback==null||fresh==null
                ||fresh.first!=fresh.last||!start.fallback.sameContents(fresh)
                ||!sameKeyboardNode(start.host.node,fresh.node))return false;
        if(host==null)return true;
        if(!sameDeferredHost(host)||(host.node!=null&&host.node.isEditable()
                &&!sameKeyboardNode(start.host.node,host.node)))return false;
        // Independent, fresh plain-node proof is the fallback when the
        // InputConnection does not give a cursor snapshot, including SwiftKey.
        return true;
    }
    private record KeyboardWrite(long token,ShadowKeyboardBridge.Target target,String segment,String insert,Field baseline){}
    private static String expectedText(Field old,String insert){
        return old.text.substring(0,old.first)+insert+old.text.substring(old.last);
    }
    private static boolean showsExactCommit(Field baseline,Field seen,String insert){
        return baseline!=null&&seen!=null&&baseline.sameNode(seen.node)
            &&!baseline.text.equals(seen.text)&&expectedText(baseline,insert).equals(seen.text);
    }
    private Field readVerifiedBaseline(ShadowKeyboardBridge.Target current){
        // A styled ChatGPT/Telegram draft may be safe to observe, even when replacing
        // all of its text would strip formatting. A fallback write checks field() again.
        Field f=editor(true).writable;
        if(f==null||!f.pkg.equals(current.host())||f.window!=current.window()
                ||!sameKeyboardNode(keyboardNode,f.node)||f.first!=current.first()||f.last!=current.last()
                ||!f.text.substring(0,f.first).endsWith(current.before())
                ||!f.text.substring(f.last).startsWith(current.after())
                ||!f.text.substring(f.first,f.last).equals(current.selection()))return null;
        return f;
    }
    private static final int KEYBOARD_VERIFY_RETRIES=8;
    private void drainKeyboard(){drainKeyboard(0);}
    private void drainKeyboard(int retry){
        if(keyboardDrainWaiting)return;
        var f=keyboardTop()>=0?keyboardSnapshot(24):null;
        if(f==null||(!deferredNative&&keyboard.composing())){
            if(retry<KEYBOARD_VERIFY_RETRIES&&pendingKeyboardHost()) {
                long run=token;keyboardDrainWaiting=true;
                ui.postDelayed(()->{
                    if(run!=token)return;
                    keyboardDrainWaiting=false;
                    if(!blocked&&keyboardWrite==null&&!pending.isEmpty())drainKeyboard(retry+1);
                },70);
                return;
            }
            failTarget("Поле или курсор изменились. Остаток не вставлен.");return;
        }
        if(!keyboardTarget.samePositionAndContext(f)){
            failTarget("Поле или курсор изменились. Остаток не вставлен.");return;
        }
        String segment=pending.peekFirst(), insert=ShadowKeyboardBridge.prepared(f,segment,expert);
        if(insert.isEmpty()||insert.length()>8000){failTarget("Текст не помещается. Ничего не перезаписано.");return;}
        pending.removeFirst();
        var job=new KeyboardWrite(token,f,segment,insert,deferredNative?readVerifiedBaseline(f):null);keyboardWrite=job;
        if(!keyboard.submit(f,insert,deferredNative)){failTarget("Android не подтвердил вставку.");return;}
        verifyKeyboard(job,0);
    }
    private boolean pendingKeyboardHost(){
        Host host=keyboardHost();
        // No editor may be reported briefly while IME restarts. A reported different field may never be followed.
        return host==null||comparableKeyboardHost(host,keyboardTarget);
    }
    private void verifyKeyboard(KeyboardWrite job,int retry){
        ui.postDelayed(()->{
            if(job!=keyboardWrite||job.token!=token||blocked)return;
            Host host=keyboardHost();
            if(host!=null&&!comparableKeyboardHost(host,job.target)){
                failTarget("Поле изменилось во время вставки.");return;
            }
            var state=host==null?null:keyboard.snapshot(host.pkg,host.window,keyboard.epoch(),24+job.insert.length());
            boolean anchor=host!=null&&sameKeyboardNode(keyboardNode,host.node);
            if(ShadowKeyboardBridge.verified(job.target,state,job.insert,anchor)){
                // Keep the exact single verified snapshot; querying again can race SwiftKey composing updates.
                keyboardTarget=state.compact();keyboardWrite=null;render();drain();return;
            }
            if(deferredNative&&showsExactCommit(job.baseline,editor(true).writable,job.insert)){
                // Some IMEs leave a stale or freshly composing cursor. The exact
                // edit already visible in the original field is stronger proof.
                keyboardWrite=null;
                if(pending.isEmpty()){clearFinished();update();return;}
                failTarget("Текст вставлен, но клавиатура не обновила курсор. Остаток сохранён.");return;
            }
            if(retry<KEYBOARD_VERIFY_RETRIES){verifyKeyboard(job,retry+1);return;}
            // A same-session query has run after commitText on Android's input thread.
            // Only try the refreshed plain editor when BOTH readers prove no edit landed.
            if(deferredNative&&state!=null&&job.target.sameEditor(state)
                    &&job.target.samePositionAndContext(state.compact())&&job.baseline!=null){
                Field still=field();
                if(job.baseline.sameContents(still)){
                    String expected=expectedText(still,job.insert);
                    if(expected.length()<=TEXT_LIMIT&&(still.max<=0||expected.length()<=still.max)){
                        var next=new Write(token,new Plan(expected,still.first+job.insert.length()),job.segment);
                        target=still;keyboardTarget=null;keyboardWrite=null;write=next;
                        Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,expected);
                        try{still.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);}
                        catch(RuntimeException refused){}
                        // Even a false platform return can race a visible edit; read only now.
                        verifyWrite(next,0,false);return;
                    }
                }
            }
            failTarget("Не удалось подтвердить текст в поле после вставки.");
        },70);
    }

    private void verifyWrite(Write job,int retry,boolean selectionSent){
        ui.postDelayed(()->{
            if(job!=write||token!=job.token||blocked)return;
            try{
                Field f=keyboardTop()>=0?(deferredNative?editor(true).writable:field()):null;
                if(f==null||!target.sameNode(f.node)){
                    if(deferredNative&&retry<7){verifyWrite(job,retry+1,selectionSent);return;}
                    failTarget("Поле изменилось во время вставки.");return;
                }
                if(deferredNative&&job.plan.text.equals(f.text)&&!target.text.equals(f.text)&&pending.isEmpty()
                        &&(job.plan.caret==f.text.length()||f.first!=f.text.length()||f.last!=f.text.length())){
                    // Don't move a cursor the keyboard or the user already changed.
                    write=null;clearFinished();update();return;
                }
                if(!job.plan.text.equals(f.text)){
                    if(!target.text.equals(f.text)||retry>=7){failTarget("Не удалось подтвердить текст в целевом поле.");return;}
                    verifyWrite(job,retry+1,selectionSent);return;
                }
                if(f.first==job.plan.caret&&f.last==job.plan.caret){
                    target=f;write=null;render();drain();return;
                }
                if(!selectionSent){
                    // SET_TEXT on the native editor moves the caret to the end. Any other unexpected
                    // location may be the user's own movement; do not fight it by restoring our caret.
                    if(f.first!=job.plan.text.length()||f.last!=job.plan.text.length()){
                        failTarget("Курсор был перемещён. Не меняю его повторно.");return;
                    }
                    Bundle args=new Bundle();args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,job.plan.caret);
                    args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,job.plan.caret);
                    if(!f.node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,args)){failTarget("Курсор не подтверждён.");return;}
                    verifyWrite(job,0,true);return;
                }
                if(retry>=7){failTarget("Курсор изменился во время вставки.");return;}
                verifyWrite(job,retry+1,true);
            }catch(RuntimeException e){failTarget("Не удалось подтвердить вставку.");}
        },40);
    }
}


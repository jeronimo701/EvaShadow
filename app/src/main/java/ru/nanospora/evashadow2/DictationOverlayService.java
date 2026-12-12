package ru.nanospora.evashadow2;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.provider.Settings;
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
    private KeyboardButtonAppearance.Settings buttons=KeyboardButtonAppearance.defaults();
    private static String recovery="",recoveryLatest="";
    private static long recoveryTime,recoveryOwner;
    private static boolean recoveryUncertain,recoveryLatestUncertain;
    private static final long RECOVERY_TTL=10*60*1000L;
    private static final int TEXT_LIMIT=16000;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private boolean selectedImeObserverRegistered;
    private final ContentObserver selectedImeObserver=new ContentObserver(ui){
        @Override public void onChange(boolean selfChange){settleWindows();}
    };
    private final Runnable expireLastDictation=this::scheduleLastDictationExpiry;
    private void scheduleLastDictationExpiry(){
        ui.removeCallbacks(expireLastDictation);
        var entry=LastDictationStorage.peek(this);
        if(entry!=null)ui.postDelayed(expireLastDictation,LastDictationStorage.remaining(entry)+1);
    }
    private WindowManager wm;
    private ThoughtBubble thought;
    private final Runnable expireThought=this::clearThought;
    private final Runnable positionThought=()->positionThought();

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
        else if(DictationKeyboardTools.isKey(key)){
            if(!DictationKeyboardTools.remember(this))rememberCurrentTake=false;
            if(!this.down){render();scheduleWindowCheck();}
        }
        else if(DictationAppearance.isAppearanceKey(key)||KeyboardButtonAppearance.isKey(key)){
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
    private boolean bufferedDelivery, keepTake, receiptStoppedContinuation;
    private final LastDictation.Accumulator lastTake=new LastDictation.Accumulator();
    private DictationExpertRules expert=DictationExpertRules.defaults();
    private DictationPolish.Mode polishMode=DictationPolish.Mode.RAW;

    private static final String REMEMBER = "\u0417\u0430\u043f\u043e\u043c\u043d\u0438\u0442\u044c";
    private TextView takeStylesChip,takeStyleBusyLabel,takeRememberChip,takeCategoriesChip;
    private PopupWindow takeCategoriesPopup;
    private LinearLayout inlineTools;
    private TextView inlineStyle,inlineTranslation,inlineRemember;
    private boolean categoriesExpanded;
    private DictationTranslation.Direction takeTranslation;
    private DictationTranslation.Job translationJob;
    private boolean translating;
    private boolean rememberCurrentTake;
    private boolean takeStyleRunning;
    private PopupWindow takeStylesPopup;
    private Field takeStyleField;
    private ShadowKeyboardBridge.Target takeStyleKeyboard;
    private AccessibilityNodeInfo takeStyleNode;
    private DictationPolish.Mode takeStyleSelected;
    private String takeStyleOriginal;
    private static final String STYLE_FIELD_CHANGED="Поле ввода изменилось. Исходный текст сохранён в «Не вставленный текст».";
    private static final String STYLE_NOT_INSERTED="Исходный текст сохранён в «Не вставленный текст».";
    private boolean captureTakeStyleTarget(){
        // These are additional proofs, not replacements for the default insertion path.
        Editor read=editor();
        if(read.internal||read.gate==Gate.PROTECTED)return false;
        Host host=keyboardHost();
        if(host!=null&&(host.node==null||!host.node.isEditable())&&deferredEditor!=null
                &&deferredEditor.host.node!=null)return false;
        Field field=read.writable;
        if(field!=null&&field.first==field.last)takeStyleField=field;
        if(host!=null&&host.node!=null&&host.node.isEditable()&&!keyboard.composing()){
            var snapshot=keyboard.snapshot(host.pkg,host.window,keyboard.epoch(),24);
            if(snapshot!=null&&snapshot.first()==snapshot.last()){
                takeStyleKeyboard=snapshot;
                takeStyleNode=host.node;
            }
        }
        return takeStyleField!=null||takeStyleKeyboard!=null;
    }
    private boolean takeStyleContextStillValid(){
        if(token==0||blocked||deferredDeliveryInvalid||!unlocked()||keyboardTop()<0)return false;
        Editor now=editor();
        if(now.internal||now.gate==Gate.PROTECTED)return false;
        if(takeStyleField!=null&&!takeStyleField.sameContents(now.writable))return false;
        if(takeStyleKeyboard==null)return takeStyleField!=null;
        Host host=keyboardHost();
        if(host==null||!takeStyleKeyboard.host().equals(host.pkg)||takeStyleKeyboard.window()!=host.window
                ||!sameKeyboardNode(takeStyleNode,host.node)||keyboard.composing())return false;
        return takeStyleKeyboard.samePositionAndContext(keyboard.snapshot(host.pkg,host.window,keyboard.epoch(),24));
    }
    private void dismissTakeStylesChip(){
        dismissTakeRememberChip();
        dismissPencilOnly();
        dismissCategoriesChip();
    }
    private void dismissPencilOnly(){
        TextView chip=takeStylesChip;takeStylesChip=null;
        if(chip!=null)try{wm.removeViewImmediate(chip);}catch(RuntimeException ignored){}
    }
    private void resetTakeStyles(){
        dismissTakeStylesChip();closeHeldStyles();
        PopupWindow popup=takeStylesPopup;takeStylesPopup=null;
        if(popup!=null){popup.setOnDismissListener(null);popup.dismiss();}
        takeStyleField=null;takeStyleKeyboard=null;takeStyleNode=null;
        closeCategoriesPopup();
        if(translationJob!=null){translationJob.cancel();translationJob=null;}
        takeTranslation=null;translating=false;markedFinalNote=null;
        takeStyleSelected=null;takeStyleOriginal=null;takeStyleRunning=false;rememberCurrentTake=false;
    }
    private DictationGlass glass(int radius,boolean selected){
        int tint=style.brighten(style.tint(capture?0xff74429a:0xff594870));
        return new DictationGlass(getResources().getDisplayMetrics().density,radius,tint,selected);
    }
    private record ChipMaterial(KeyboardButtonAppearance.Settings settings,boolean night,boolean selected){}
    private void applyChipGlass(View v,boolean selected){
        var key=new ChipMaterial(buttons,nightGlass(),selected);
        if(key.equals(v.getTag())&&v.getBackground()!=null)return;
        v.setBackground(buttons.chip(getResources().getDisplayMetrics().density,key.night(),selected));
        v.setTag(key);
    }
    private boolean lightButtonInk(){
        if(nightGlass())return true;
        int tint=buttons.tint(false);
        float tone=(.2126f*android.graphics.Color.red(tint)+.7152f*android.graphics.Color.green(tint)
                +.0722f*android.graphics.Color.blue(tint));
        float coverage=(.02f+.93f*buttons.matte()/100f)*buttons.alpha();
        return 248+(tone-248)*coverage<128;
    }
    private void actionInk(TextView v){
        if(lightButtonInk()){
            v.setTextColor(0xfffcf5ff);
            v.setShadowLayer(dp(1)*1.25f,0,dp(1)*.5f,0xe4191028);
        }else glassInk(v);
    }
    private int chipHit(){return dp(buttons.hit());
    }
    private int layoutButton(int size){return dp(Math.max(48,buttons.scaled(size)));
    }
    private boolean nightGlass(){
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    private void glassInk(TextView v){
        v.setTextColor(nightGlass()?0xfffcf5ff:0xff291c43);
        v.setShadowLayer(dp(1)*1.25f,0,dp(1)*.5f,nightGlass()?0xe4191028:0xeafffaff);
    }
    private GradientDrawable takeStyleBackground(boolean hot){
        var bg=new GradientDrawable();
        bg.setColor(nightGlass()?0xc320152f:0xcafaf4ff);bg.setCornerRadius(dp(18));bg.setStroke(dp(1),0xa6ac8bdf);
        return bg;
    }
    // Only custom glass/glyphs paint these transparent surfaces.
    private static void plainOverlaySurface(View view){
        view.setOutlineProvider(null);
        view.setElevation(0);
        view.setDefaultFocusHighlightEnabled(false);
    }
    private void syncTakeStylesChip(){
        boolean eligible=token!=0&&capture&&!finalizing&&!blocked&&(hold?down:bufferedDelivery)
                &&(takeStyleField!=null||takeStyleKeyboard!=null)&&overlay!=null&&overlay.isAttachedToWindow();
        if(!eligible){dismissTakeStylesChip();return;}
        if(!hold&&DictationKeyboardTools.collapsed(this)){
            dismissTakeRememberChip();dismissPencilOnly();
            if(DictationKeyboardTools.any(this))syncCategoriesChip(true);else dismissCategoriesChip();
            return;
        }
        if(!hold&&DictationKeyboardTools.translation(this))syncCategoriesChip(false);
        else dismissCategoriesChip();
        if(!DictationKeyboardTools.styles(this)){
            dismissPencilOnly();closeHeldStyles();closeLiveStyleChooser();
            if(takeStyleOriginal==null)takeStyleSelected=null;
            if(!DictationKeyboardTools.remember(this)){dismissTakeRememberChip();return;}
            int flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
            if(hold)flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
            int[] at=new int[2];fairyHit.getLocationOnScreen(at);
            Rect screen=display();
            int w=chipHit(),h=chipHit();
            int near=layout.x-dp(8)-w;
            int right=layout.x+layout.width+dp(8);
            int left=near>=screen.left+dp(4)?near:right;
            int top=at[1]+(fairyHit.getHeight()-h)/2;
            if(hold){left=at[0]+(fairyHit.getWidth()-w)/2;top=at[1]+fairyHit.getHeight()+dp(6);}
            else if(left+w>screen.right-dp(4)){left=at[0]+(fairyHit.getWidth()-w)/2;top=at[1]-h-dp(8);}
            try { placeTakeRememberChip(left,top,flags,screen); }
            catch (RuntimeException refused) { dismissTakeRememberChip(); }
            return;
        }
        if(hold&&heldStylePanel!=null){
            int ime=keyboardTop();
            if(ime>0&&heldStylePanel.safeBottom<=ime)return;
            closeHeldStyles();
        }
        boolean adding=takeStylesChip==null;
        if(adding){
            var chip=new TextView(this);chip.setText("✎");glassInk(chip);
            chip.setTextSize(15);chip.setGravity(Gravity.CENTER);chip.setPadding(dp(4),0,dp(4),0);
            chip.setMaxLines(2);chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
            applyChipGlass(chip,false);plainOverlaySurface(chip);
            if(!hold){
                chip.setContentDescription("Стили этой диктовки");
                chip.setOnClickListener(v->{if(capture&&!hold)showLiveStyleChooser();});
            }else chip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            takeStylesChip=chip;
        }
        takeStylesChip.setAlpha(buttons.alpha());
        applyChipGlass(takeStylesChip,false);actionInk(takeStylesChip);
        if(!hold){
            takeStylesChip.setTextSize(buttons.scale()*(takeStyleSelected==null?16:11));
            takeStylesChip.setText(takeStyleSelected==null?"✎":"✓ "+DictationPolish.label(takeStyleSelected));
            takeStylesChip.setContentDescription(takeStyleSelected==null?"Стили этой диктовки":
                    "Стиль этой диктовки: "+DictationPolish.label(takeStyleSelected));
        }else{takeStylesChip.setText("✎");takeStylesChip.setTextSize(15*buttons.scale());}
        int[] p=new int[2];fairyHit.getLocationOnScreen(p);
        int center=p[0]+fairyHit.getWidth()/2;
        int chipWidth=!hold&&takeStyleSelected!=null?dp(Math.max(78,buttons.scaled(105))):chipHit(),chipHeight=chipHit();
        // The tap version lies beyond the whole status row; the hold version has only the Fairy.
        Rect screen=display();
        int preferredLeft=layout.x-dp(8)-chipWidth;
        int left=preferredLeft>=screen.left+dp(4)?preferredLeft:layout.x+layout.width+dp(8);
        int top=p[1]+(fairyHit.getHeight()-chipHeight)/2;
        if(left<screen.left+dp(4)||left+chipWidth>screen.right-dp(4)){
            left=Math.min(screen.right-chipWidth-dp(4),Math.max(screen.left+dp(4),center-chipWidth/2));
            top=p[1]-chipHeight-dp(8);
        }
        int flags=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN;
        if(hold)flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        var params=new WindowManager.LayoutParams(chipWidth,chipHeight,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                flags,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;params.x=left;params.y=top;params.setTitle("Стили диктовки");
        try{
            if(adding)wm.addView(takeStylesChip,params);else wm.updateViewLayout(takeStylesChip,params);
            syncTakeRememberChip(left,top,chipWidth,chipHeight,flags,screen);
        }
        catch(RuntimeException refused){dismissTakeStylesChip();}
    }
    private void dismissCategoriesChip(){
        categoriesExpanded=false;removeInlineTools();
        closeCategoriesPopup();
        TextView chip=takeCategoriesChip;takeCategoriesChip=null;
        if(chip!=null)try{wm.removeViewImmediate(chip);}catch(RuntimeException ignored){}
    }
    private void closeCategoriesPopup(){
        var popup=takeCategoriesPopup;takeCategoriesPopup=null;
        if(popup!=null){popup.setOnDismissListener(null);popup.dismiss();}
    }
    private void syncCategoriesChip(boolean collapsed){
        Rect screen=display();
        int w=chipHit(),h=chipHit();
        int[] at=new int[2];fairyHit.getLocationOnScreen(at);
        int left=layout.x-dp(8)-w,top=at[1]+(fairyHit.getHeight()-h)/2;
        var pill=new Rect();
        if(collapsed&&recordingPillBounds(pill)){
            float density=getResources().getDisplayMetrics().density;
            int chipInset=Math.round((.9f+(buttons.hit()-buttons.visualChip())/2f)*density);
            int fairyLeft=fairyHit.getLeft()+fairy.getLeft();
            int fairyRight=fairyLeft+fairy.getWidth();
            int gap=Math.max(dp(2),side>0?fairyLeft-pill.right:pill.left-fairyRight);
            left=matchingCategoryX(layout.x,pill,gap,w,chipInset,side>0);
            top=layout.y+pill.centerY()-h/2;
        }else if(left<screen.left+dp(4))left=layout.x+layout.width+dp(8);
        if(!collapsed||left<screen.left+dp(4)||left+w>screen.right-dp(4)){
            left=at[0]+(fairyHit.getWidth()-w)/2;
            top=at[1]-h-dp(8);
        }
        left=Math.max(screen.left+dp(4),Math.min(screen.right-w-dp(4),left));
        if(top<screen.top+dp(24)){dismissCategoriesChip();return;}
        boolean add=takeCategoriesChip==null;
        if(add){
            var chip=new TranslateGlyph();chip.setTextSize(17);chip.setGravity(Gravity.CENTER);
            applyChipGlass(chip,false);plainOverlaySurface(chip);takeCategoriesChip=chip;
        }
        var chip=takeCategoriesChip;
        boolean selected=rememberCurrentTake||takeTranslation!=null||takeStyleSelected!=null;
        chip.setText(collapsed?(categoriesExpanded?"›":selected?"‹ •":"‹"):translationLabel());
        chip.setContentDescription(collapsed?(categoriesExpanded?"Свернуть инструменты диктовки":
                selected?"Инструменты диктовки, есть выбранное действие":"Инструменты диктовки"):
                translationDescription());
        chip.setOnClickListener(v->{
            if(!capture||hold||!unlocked())return;
            if(collapsed)toggleInlineTools();else showTranslationMenu();
        });
        actionInk(chip);chip.setTextSize(17*buttons.scale());
        chip.setAlpha(buttons.alpha());applyChipGlass(chip,false);
        var params=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;params.x=left;params.y=top;params.setTitle("Инструменты диктовки");
        try{
            if(add)wm.addView(chip,params);else wm.updateViewLayout(chip,params);
            if(collapsed&&categoriesExpanded)positionInlineTools(params,screen);
            else if(!collapsed){categoriesExpanded=false;removeInlineTools();}
        }
        catch(RuntimeException refused){android.util.Log.w("EvaKeyboard", "Inline window refused",refused);dismissCategoriesChip();}
    }
    private boolean inlineAllowed(long take){
        return categoriesExpanded&&take==token&&capture&&!hold&&!finalizing&&!blocked
                &&unlocked()&&DictationKeyboardTools.collapsed(this);
    }
    private void toggleInlineTools(){
        if(categoriesExpanded){
            categoriesExpanded=false;closeCategoriesPopup();closeLiveStyleChooser();
            LinearLayout row=inlineTools;
            if(row!=null&&android.animation.ValueAnimator.areAnimatorsEnabled()){
                row.animate().cancel();
                row.animate().translationX(dp(18)).alpha(0).setDuration(120)
                        .withEndAction(()->{if(inlineTools==row&&!categoriesExpanded)removeInlineTools();}).start();
            }else removeInlineTools();
        }else{
            removeInlineTools();categoriesExpanded=true;
        }
        syncTakeStylesChip();
    }
    private void removeInlineTools(){
        LinearLayout row=inlineTools;inlineTools=null;inlineStyle=inlineTranslation=inlineRemember=null;
        if(row!=null){
            row.animate().cancel();
            for(int i=0;i<row.getChildCount();i++)row.getChildAt(i).animate().cancel();
            try{wm.removeViewImmediate(row);}catch(RuntimeException ignored){}
        }
    }
    private TextView inlineText(){
        TextView v=new TextView(this);v.setGravity(Gravity.CENTER);plainOverlaySurface(v);return v;
    }
    private void positionInlineTools(WindowManager.LayoutParams anchor,Rect screen){
        boolean showStyle=DictationKeyboardTools.styles(this),showTranslation=DictationKeyboardTools.translation(this),
                showRemember=DictationKeyboardTools.remember(this);
        if(inlineTools!=null&&((inlineStyle!=null)!=showStyle||(inlineTranslation!=null)!=showTranslation||
                (inlineRemember!=null)!=showRemember))removeInlineTools();
        boolean add=inlineTools==null;
        int n=(showStyle?1:0)+(showTranslation?1:0)+(showRemember?1:0),w=chipHit(),h=w;
        Insets bars=wm.getCurrentWindowMetrics().getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        int minX=screen.left+bars.left+dp(4),maxX=screen.right-bars.right-dp(4),width=w*n;
        if(n==0||width>maxX-minX){categoriesExpanded=false;removeInlineTools();return;}
        // Open away from the status pill: leftwards for a right-hand Fairy,
        // rightwards for a left-hand Fairy. Never put a short row over cancel.
        boolean left=side>0;
        int x=left?anchor.x-width-dp(4):anchor.x+anchor.width+dp(4),y=anchor.y;
        if(x<minX||x+width>maxX){
            x=Math.max(minX,Math.min(maxX-width,left?anchor.x+anchor.width-width:anchor.x));
            y=Math.max(screen.top+bars.top,anchor.y-h-dp(4));
        }
        if(add){
            inlineTools=new LinearLayout(this);
            inlineTools.setOrientation(LinearLayout.HORIZONTAL);inlineTools.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            // The bookmark is drawn on a TextView with no text. Text baseline
            // alignment would offset it against the two labeled neighbors.
            inlineTools.setBaselineAligned(false);inlineTools.setGravity(Gravity.CENTER_VERTICAL);
            inlineTools.setClipChildren(true);plainOverlaySurface(inlineTools);
            long take=token;
            if(showRemember){
                inlineRemember=new RememberGlyph();plainOverlaySurface(inlineRemember);
                inlineRemember.setOnClickListener(v->{
                    if(!inlineAllowed(take)||!DictationKeyboardTools.remember(this))return;
                    rememberCurrentTake=!rememberCurrentTake;syncTakeStylesChip();
                });
                inlineTools.addView(inlineRemember,new LinearLayout.LayoutParams(w,h));
            }
            if(showTranslation){
                inlineTranslation=new TranslateGlyph();plainOverlaySurface(inlineTranslation);
                inlineTranslation.setOnClickListener(v->{if(inlineAllowed(take))showTranslationMenu();});
                inlineTools.addView(inlineTranslation,new LinearLayout.LayoutParams(w,h));
            }
            if(showStyle){
                inlineStyle=inlineText();
                inlineStyle.setOnClickListener(v->{
                    if(inlineAllowed(take)){closeCategoriesPopup();showLiveStyleChooser();}
                });
                inlineTools.addView(inlineStyle,new LinearLayout.LayoutParams(w,h));
            }
        }
        // Keep the pencil nearest to the arrow on either side; retain the same
        // controls, listeners and outward animation with a mirrored visual order.
        for(View v:left?new View[]{inlineRemember,inlineTranslation,inlineStyle}
                :new View[]{inlineStyle,inlineTranslation,inlineRemember})
            if(v!=null)inlineTools.bringChildToFront(v);
        if(inlineStyle!=null){
            inlineStyle.setText(takeStyleSelected==null?"✎":"✎✓");
            inlineStyle.setContentDescription(takeStyleSelected==null?"Стили этой диктовки":
                    "Стиль этой диктовки: "+DictationPolish.label(takeStyleSelected));
        }
        if(inlineTranslation!=null){
            inlineTranslation.setText(translationLabel());
            inlineTranslation.setContentDescription(translationDescription());
        }
        if(inlineRemember!=null){
            inlineRemember.setSelected(rememberCurrentTake);
            inlineRemember.setContentDescription(rememberCurrentTake?"Запомнить в блокнотик, выбрано":"Запомнить в блокнотик");
        }
        for(int i=0;i<n;i++){
            TextView v=(TextView)inlineTools.getChildAt(i);
            actionInk(v);v.setTextSize(17*buttons.scale());v.setAlpha(buttons.alpha());
            applyChipGlass(v,v==inlineRemember&&rememberCurrentTake);
            var lp=v.getLayoutParams();
            if(lp.width!=w||lp.height!=h){lp.width=w;lp.height=h;v.setLayoutParams(lp);}
            if(add&&android.animation.ValueAnimator.areAnimatorsEnabled())v.setTranslationX(dp(left?24:-24));
        }
        var p=new WindowManager.LayoutParams(width,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                |WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.LEFT;p.x=x;p.y=y;p.setTitle("Кнопки этой диктовки");
        if(add){
            wm.addView(inlineTools,p);
            if(android.animation.ValueAnimator.areAnimatorsEnabled())for(int i=0;i<n;i++){
                View v=inlineTools.getChildAt(i);
                v.animate().translationX(0).setStartDelay((left?n-i-1:i)*26L).setDuration(170).start();
            }
        }else{
            WindowManager.LayoutParams prev=(WindowManager.LayoutParams)inlineTools.getLayoutParams();
            if(prev.x!=x||prev.y!=y||prev.width!=width||prev.height!=h)wm.updateViewLayout(inlineTools,p);
        }
    }
    private LinearLayout categoriesRows(){
        var rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(6),dp(5),dp(6),dp(5));return rows;
    }
    private void showTranslationMenu(){
        if(takeCategoriesPopup!=null){closeCategoriesPopup();return;}
        if(!DictationKeyboardTools.translation(this)||!capture||hold)return;
        closeLiveStyleChooser();
        long take=token;
        var rows=categoriesRows();
        addRevisionLabel(rows,"Офлайн-перевод · на эту диктовку");
        translationRow(rows,take,DictationTranslation.Direction.RU_TO_EN,"Русский → Английский");
        translationRow(rows,take,DictationTranslation.Direction.EN_TO_RU,"Английский → Русский");
        if(takeTranslation!=null)addRevisionAction(rows,"Не переводить",v->{takeTranslation=null;closeCategoriesPopup();syncTakeStylesChip();});
        showCategoriesRows(rows);
    }
    private void translationRow(LinearLayout rows,long take,DictationTranslation.Direction direction,String label){
        addRevisionAction(rows,(direction==takeTranslation?"✓ ":"")+label,v->{
            if(token!=take||!capture||hold)return;
            takeTranslation=direction;takeStyleSelected=null;closeCategoriesPopup();closeLiveStyleChooser();syncTakeStylesChip();
        });
    }
    private void showCategoriesRows(LinearLayout rows){
        if(overlay==null||layout==null||takeCategoriesChip==null)return;
        int width=Math.min(dp(278),display().width()-dp(20));
        int height=Math.min(dp(220),Math.max(dp(94),layout.y-dp(28)));
        var scroll=new ScrollView(this);scroll.addView(rows);
        var popup=new PopupWindow(scroll,width,-2,false);
        scroll.setLayoutParams(new android.view.ViewGroup.LayoutParams(-1,-2));
        popup.setBackgroundDrawable(takeStyleBackground(false));popup.setElevation(dp(5));
        popup.setOutsideTouchable(true);popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setOnDismissListener(()->{if(takeCategoriesPopup==popup)takeCategoriesPopup=null;});
        takeCategoriesPopup=popup;
        rows.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        height=Math.min(height,rows.getMeasuredHeight());
        popup.setHeight(height);
        try{popup.showAsDropDown(overlay,side>0?-dp(9):dp(9),-height-overlay.getHeight()-dp(7),side>0?Gravity.RIGHT:Gravity.LEFT);}
        catch(RuntimeException refused){closeCategoriesPopup();}
    }
    private void dismissTakeRememberChip(){
        TextView chip=takeRememberChip;takeRememberChip=null;
        if(chip!=null)try{wm.removeViewImmediate(chip);}catch(RuntimeException ignored){}
    }
    private void syncTakeRememberChip(int pencilLeft,int pencilTop,int pencilWidth,int pencilHeight,int flags,Rect screen){
        if(!DictationKeyboardTools.remember(this)){dismissTakeRememberChip();return;}
        int gap=dp(6),w=chipHit(),h=chipHit();
        Insets bars=wm.getCurrentWindowMetrics().getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        int minX=screen.left+bars.left+dp(4),maxX=screen.right-bars.right-w-dp(4);
        if(maxX<minX){dismissTakeRememberChip();return;}
        // Keep the bookmark beyond the pencil, away from the live status/cancel row.
        boolean pencilOnRight=pencilLeft>=layout.x+layout.width;
        int left=pencilOnRight?pencilLeft+pencilWidth+gap:pencilLeft-w-gap;
        int top=pencilTop+(pencilHeight-h)/2;
        if(hold){
            left=Math.max(minX,Math.min(maxX,pencilLeft+(pencilWidth-w)/2));
            top=pencilTop+pencilHeight+gap;
            if(top+h>screen.bottom-bars.bottom)top=pencilTop-h-gap;
        }else if(left<minX||left>maxX){
            int right=layout.x+layout.width+dp(8);
            if(left<minX&&right+w<=screen.right-bars.right-dp(4)&&pencilLeft<layout.x)left=right;
            else{left=Math.max(minX,Math.min(maxX,pencilLeft));top=pencilTop-h-gap;}
        }
        placeTakeRememberChip(left,top,flags,screen);
    }
    private void placeTakeRememberChip(int left,int top,int flags,Rect screen){
        int w=chipHit(),h=chipHit();
        Insets bars=wm.getCurrentWindowMetrics().getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        int minX=screen.left+bars.left+dp(4),maxX=screen.right-bars.right-w-dp(4);
        if(maxX<minX){dismissTakeRememberChip();return;}
        left=Math.max(minX,Math.min(maxX,left));
        if(top+h>screen.bottom-bars.bottom)top=screen.bottom-bars.bottom-h;
        if(top<screen.top+bars.top){dismissTakeRememberChip();return;}
        boolean add=takeRememberChip==null;
        if(add){
            takeRememberChip=new RememberGlyph();
            plainOverlaySurface(takeRememberChip);
            if(hold)takeRememberChip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            else takeRememberChip.setOnClickListener(v->{
                if(token==0||!capture||hold||finalizing||blocked||!unlocked()||!DictationKeyboardTools.remember(this))return;
                rememberCurrentTake=!rememberCurrentTake;
                updateTakeRememberLabel(rememberCurrentTake);
            });
        }
        updateTakeRememberLabel(rememberCurrentTake);
        var params=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,flags,PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;params.x=left;params.y=top;params.setTitle(REMEMBER);
        if(add)wm.addView(takeRememberChip,params);else wm.updateViewLayout(takeRememberChip,params);
    }
    private void updateTakeRememberLabel(boolean selected){
        if(takeRememberChip==null)return;
        takeRememberChip.setAlpha(buttons.alpha());
        takeRememberChip.setContentDescription(REMEMBER);
        takeRememberChip.setSelected(selected);
        applyChipGlass(takeRememberChip,selected);
        takeRememberChip.invalidate();
    }
    private CharSequence translationLabel(){
        return takeTranslation==null?"":takeTranslation==DictationTranslation.Direction.RU_TO_EN?"EN":"RU";
    }
    private String translationDescription(){
        if(takeTranslation==null)return "Переводчик диктовки";
        return takeTranslation==DictationTranslation.Direction.RU_TO_EN
                ?"Переводчик диктовки: на английский":"Переводчик диктовки: на русский";
    }
    /** Two speech bubbles with exchange arrows; matches the bookmark's glass ink. */
    private final class TranslateGlyph extends TextView {
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mark=new Path();
        TranslateGlyph(){
            super(DictationOverlayService.this);
            setGravity(Gravity.CENTER);
            mark.moveTo(4.5f,3.3f);mark.lineTo(15.5f,3.3f);mark.quadTo(17.5f,3.3f,17.5f,5.3f);
            mark.lineTo(17.5f,9.5f);mark.quadTo(17.5f,11.3f,15.5f,11.3f);
            mark.lineTo(7.3f,11.3f);mark.lineTo(3.4f,14.1f);mark.lineTo(3.4f,5.3f);
            mark.quadTo(3.4f,3.3f,4.5f,3.3f);mark.close();
            mark.moveTo(7,7.4f);mark.lineTo(13.9f,7.4f);
            mark.moveTo(12.1f,5.7f);mark.lineTo(13.9f,7.4f);mark.lineTo(12.1f,9.0f);
            mark.moveTo(19.8f,9.2f);mark.quadTo(21,9.7f,21,11.3f);mark.lineTo(21,21.1f);
            mark.lineTo(17.0f,18.4f);mark.lineTo(10.2f,18.4f);mark.quadTo(8.4f,18.4f,8.4f,16.5f);
            mark.lineTo(8.4f,13.6f);
            mark.moveTo(17.6f,15.3f);mark.lineTo(11.8f,15.3f);
            mark.moveTo(13.5f,13.7f);mark.lineTo(11.8f,15.3f);mark.lineTo(13.5f,16.8f);
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            if(length()!=0)return;
            float size=Math.min(dp(buttons.scaled(24)),.73f*Math.min(getWidth(),getHeight()));
            if(size<=0)return;
            int state=canvas.save();canvas.translate((getWidth()-size)/2,(getHeight()-size)/2);
            canvas.scale(size/24f,size/24f);
            boolean light=lightButtonInk();
            pen.setStrokeWidth(2.55f);pen.setColor(light?0x8539254c:0xa8fffaff);
            canvas.drawPath(mark,pen);
            pen.setStrokeWidth(1.57f);pen.setColor(getCurrentTextColor());canvas.drawPath(mark,pen);
            canvas.restoreToCount(state);
        }
    }
    private final class RememberGlyph extends TextView {
        private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path bookmark=new Path(),check=new Path();
        RememberGlyph(){
            super(DictationOverlayService.this);
            bookmark.moveTo(6,3.25f);bookmark.lineTo(18,3.25f);bookmark.lineTo(18,20.5f);
            bookmark.lineTo(12,16.6f);bookmark.lineTo(6,20.5f);bookmark.close();
            check.moveTo(9.3f,10);check.lineTo(11.35f,12);check.lineTo(15.1f,8.25f);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float size=dp(buttons.scaled(24));
            int saved=canvas.save();
            canvas.translate((getWidth()-size)/2f,(getHeight()-size)/2f);
            canvas.scale(size/24f,size/24f);
            pen.setStrokeWidth(1.7f);
            pen.setStrokeJoin(Paint.Join.ROUND);
            pen.setStrokeCap(Paint.Cap.ROUND);
            boolean lit=this==takeRememberChip||this==inlineRemember?lightButtonInk():nightGlass();
            pen.setColor(lit?0x9039254c:0xd8fffaff);pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(2.7f);
            pen.setShadowLayer(.9f,0f,.55f,0xb5261832);
            canvas.drawPath(bookmark,pen);pen.clearShadowLayer();
            pen.setStrokeWidth(1.8f);pen.setColor(lit?0xfffbf4ff:0xff302049);
            pen.setStyle(isSelected()?Paint.Style.FILL_AND_STROKE:Paint.Style.STROKE);
            canvas.drawPath(bookmark,pen);
            if(isSelected()){
                pen.setStyle(Paint.Style.STROKE);pen.setColor(lit?0xff39234b:0xfffbf4ff);
                canvas.drawPath(check,pen);
            }
            canvas.restoreToCount(saved);
        }
    }
    private HeldStyleFanLayout.Tile takeRememberBounds(){return touchBounds(takeRememberChip);}
    private HeldStyleFanLayout.Tile touchBounds(View chip){
        if(chip==null||!chip.isAttachedToWindow()||chip.getWidth()==0)return null;
        int[] p=new int[2];chip.getLocationOnScreen(p);
        return new HeldStyleFanLayout.Tile(p[0],p[1],chip.getWidth(),chip.getHeight());
    }
    private boolean releasedOnTakeRemember(float x,float y){
        var b=takeRememberBounds();
        return b!=null&&x>=b.left()&&x<b.right()&&y>=b.top()&&y<b.bottom();
    }
    private boolean releasedOnTakeStyles(float x,float y){
        if(takeStylesChip==null||!takeStylesChip.isAttachedToWindow())return false;
        int[] p=new int[2];takeStylesChip.getLocationOnScreen(p);
        return x>=p[0]&&x<p[0]+takeStylesChip.getWidth()&&y>=p[1]&&y<p[1]+takeStylesChip.getHeight();
    }
    private void saveTakeStyleDraft(String reason){
        String original=takeStyleOriginal;takeStyleOriginal=null;
        if(original!=null&&!original.isBlank()){saveRecovery(original.strip());note(reason);}
        clearFinished();
    }
    private void submitTakeStyle(long take,DictationPolish.Mode mode){
        if(token!=take||takeStyleOriginal==null)return;
        var popup=takeStylesPopup;takeStylesPopup=null;
        if(popup!=null){popup.setOnDismissListener(null);popup.dismiss();}
        if(!takeStyleContextStillValid()){saveTakeStyleDraft(STYLE_FIELD_CHANGED);return;}
        String original=takeStyleOriginal;
        if(mode==DictationPolish.Mode.RAW){commitTakeStyle(take,original);return;}
        takeStyleRunning=true;render();
        styleJob=DictationPolish.start(this,mode,original,true,result->{
            if(take!=token||takeStyleOriginal==null)return;
            styleJob=null;
            if(result.state()!=DictationPolish.PreviewState.DONE)note(DictationPolish.warning(this,mode,result.state(),true));
            commitTakeStyle(take,result.changed()?result.text():original);
        });
    }
    private DictationPolish.PreviewJob styleJob, revisionJob;
    private void commitTakeStyle(long take,String result){
        if(take!=token||takeStyleOriginal==null)return;
        if(!takeStyleContextStillValid()){saveTakeStyleDraft(STYLE_FIELD_CHANGED);return;}
        String original=takeStyleOriginal;takeStyleOriginal=null;takeStyleRunning=false;
        // Pin the exact original field/context instead of reacquiring an arbitrary
        // current caret in deferred delivery. Existing write/acknowledgment stays in use.
        if(takeStyleKeyboard!=null){
            keyboardTarget=takeStyleKeyboard;keyboardNode=takeStyleNode;target=null;
        }else{target=takeStyleField;keyboardTarget=null;keyboardNode=null;}
        deferredEditor=null;
        completeTranscript(result==null||result.isBlank()?original:result,false,null);
    }
    private void addTakeStyle(LinearLayout rows,DictationPolish.Mode mode,long take){
        TextView v=new TextView(this);
        v.setText(mode==DictationPolish.Mode.RAW?"Вставить без изменений":DictationPolish.label(mode));
        glassInk(v);v.setTextSize(15);v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(10),0,dp(10),0);v.setBackgroundResource(android.R.drawable.list_selector_background);
        v.setOnClickListener(x->{if(capture&&!hold)chooseLiveStyle(take,mode);else submitTakeStyle(take,mode);});v.setFocusable(true);
        rows.addView(v,new LinearLayout.LayoutParams(-1,dp(46)));
    }
    private final java.util.LinkedHashMap<View,DictationPolish.Mode> heldStyleCells=new java.util.LinkedHashMap<>();

    private HeldStyleFanPanel heldStylePanel;
    private final class HeldStyleFanPanel extends FrameLayout {
        final int centerX,centerY,safeBottom;
        HeldStyleFanPanel(int x,int y,int bottom){
            super(DictationOverlayService.this);centerX=x;centerY=y;safeBottom=bottom;
            plainOverlaySurface(this);
        }
    }
    private void showHeldStyles(){
        if(!capture||!hold||!down||overlay==null||layout==null||takeStylesChip==null||heldStylePanel!=null)return;
        int[] p=new int[2];takeStylesChip.getLocationOnScreen(p);
        int cx=p[0]+takeStylesChip.getWidth()/2,cy=p[1]+takeStylesChip.getHeight()/2;
        Rect screen=display();
        Insets bars=wm.getCurrentWindowMetrics().getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        int safeLeft=screen.left+bars.left+dp(6),safeRight=screen.right-bars.right-dp(6);
        int safeTop=screen.top+bars.top+dp(5),safeBottom=screen.bottom-bars.bottom-dp(5);
        var modes=new java.util.ArrayList<DictationPolish.Mode>();
        modes.add(DictationPolish.Mode.RAW);modes.add(DictationPolish.Mode.GRAMMAR);
        modes.addAll(java.util.List.of(DictationPolish.STYLES));
        if(DictationPolish.hasCustom(this))modes.add(DictationPolish.Mode.CUSTOM);
        modes.addAll(java.util.List.of(DictationPolish.PLAYFUL));
        java.util.List<HeldStyleFanLayout.Tile> tiles=java.util.List.of();
        int imeTop=keyboardTop();
        if(imeTop<=safeTop)return;
        int aboveIme=Math.min(safeBottom,imeTop-dp(5));
        double best=Double.POSITIVE_INFINITY;
        for(int w:new int[]{77,68,62,57,52,48}){
            int faceW=Math.max(46,buttons.scaled(w));
            int faceH=Math.max(36,buttons.scaled(w>=62?43:38));
            var candidate=HeldStyleFanLayout.place(safeLeft,safeTop,safeRight,aboveIme,
                    cx,cy,dp(faceW),dp(faceH),dp(5),modes.size(),takeRememberBounds(),touchBounds(fairyHit));
            if(candidate.size()!=modes.size())continue;
            double radius=0;
            for(var tile:candidate)radius=Math.max(radius,Math.hypot(tile.cx()-cx,tile.cy()-cy));
            double score=radius+dp(77-w)*1.65;
            if(score<best){best=score;tiles=candidate;}
        }
        if(tiles.size()!=modes.size()){
            // Very short keyboards can leave only a narrow strip; pack the
            // same clouds above the IME rather than covering the keys.
            tiles=HeldStyleFanLayout.strip(safeLeft,safeTop,safeRight,aboveIme,cx,cy,
                    dp(Math.max(48,buttons.scaled(57))),dp(Math.max(36,buttons.scaled(40))),dp(5),
                    modes.size(),touchBounds(takeStylesChip),takeRememberBounds(),touchBounds(fairyHit));
        }
        if(tiles.size()!=modes.size())return;
        var first=tiles.get(0);
        int l=first.left(),r=first.right(),t=first.top(),b=first.bottom();
        for(var tile:tiles){l=Math.min(l,tile.left());r=Math.max(r,tile.right());t=Math.min(t,tile.top());b=Math.max(b,tile.bottom());}
        int left=l,top=t,width=r-l,height=b-t;
        var panel=new HeldStyleFanPanel(cx-left,cy-top,b);
        for(int i=0;i<tiles.size();i++){
            var tile=tiles.get(i);var mode=modes.get(i);var cell=new TextView(this);
            cell.setContentDescription(mode==DictationPolish.Mode.RAW?"Без изменений":DictationPolish.label(mode));
            cell.setText(switch(mode){
                case RAW -> "Без правок";
                case GRAMMAR -> "Грам.";
                case BIBLICAL -> "Библия";
                case FRIENDLY -> "Дружески";
                case CLEAN -> "Без слов-\nпаразитов";
                default -> DictationPolish.label(mode);
            });
            actionInk(cell);cell.setTextSize(Math.min(12f*buttons.scale(),tile.width()/getResources().getDisplayMetrics().density/4.8f));cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(4),0,dp(4),0);
            cell.setMaxLines(2);cell.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.setAlpha(buttons.alpha());plainOverlaySurface(cell);
            cell.setBackground(fanTileBackground(false));
            var lp=new FrameLayout.LayoutParams(tile.width(),tile.height(),Gravity.LEFT|Gravity.TOP);
            lp.leftMargin=tile.left()-left;lp.topMargin=tile.top()-top;
            panel.addView(cell,lp);heldStyleCells.put(cell,mode);
        }

        var params=new WindowManager.LayoutParams(width,height,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        |WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;
        var pencilLayout=(WindowManager.LayoutParams)takeStylesChip.getLayoutParams();
        // WindowManager coordinates can be relative to bars/insets. The existing
        // pencil, in the same overlay window type, gives us its actual origin.
        params.x=left-(p[0]-pencilLayout.x);
        params.y=top-(p[1]-pencilLayout.y);
        params.setTitle("Веер стилей");
        heldStylePanel=panel;
        try{wm.addView(panel,params);}
        catch(RuntimeException refused){closeHeldStyles();}
    }
    private void closeHeldStyles(){
        HeldStyleFanPanel panel=heldStylePanel;heldStylePanel=null;heldStyleCells.clear();
        if(panel!=null)try{wm.removeViewImmediate(panel);}catch(RuntimeException ignored){}
    }
    private DictationGlass fanTileBackground(boolean selected){
        return new DictationGlass(getResources().getDisplayMetrics().density,18*buttons.scale(),
                buttons.tint(nightGlass()),selected,1,1,buttons.matte());
    }
    private DictationPolish.Mode trackHeldStyle(float x,float y){
        DictationPolish.Mode selected=null;
        int[] physical=new int[2];
        for(var row:heldStyleCells.entrySet()){
            View v=row.getKey();
            v.getLocationOnScreen(physical);
            boolean inside=v.isShown()&&x>=physical[0]&&x<physical[0]+v.getWidth()&&y>=physical[1]&&y<physical[1]+v.getHeight();
            if(v.isSelected()!=inside){
                v.setSelected(inside);
                v.setBackground(fanTileBackground(inside));
                if(heldStylePanel!=null)heldStylePanel.invalidate();
            }
            if(inside)selected=row.getValue();
        }
        return selected;
    }
    private void closeLiveStyleChooser(){
        if(takeStyleOriginal!=null)return;
        closeHeldStyles();
        var popup=takeStylesPopup;takeStylesPopup=null;
        if(popup!=null){popup.setOnDismissListener(null);popup.dismiss();}
    }
    private void chooseLiveStyle(long take,DictationPolish.Mode mode){
        if(take!=token||!capture||hold)return;
        takeTranslation=null;takeStyleSelected=mode;closeLiveStyleChooser();syncTakeStylesChip();
    }
    private void showLiveStyleChooser(){
        if(!DictationKeyboardTools.styles(this)||!capture||hold||overlay==null||layout==null
                ||(takeStylesChip==null&&takeCategoriesChip==null))return;
        if(takeStylesPopup!=null){closeLiveStyleChooser();return;}
        long take=token;
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(9),dp(6),dp(9),dp(8));
        addRevisionLabel(rows,"Стиль для этой диктовки · микрофон включён");
        TextView preset=new TextView(this);preset.setText("Настройка по умолчанию");
        glassInk(preset);preset.setTextSize(15);preset.setGravity(Gravity.CENTER_VERTICAL);
        preset.setPadding(dp(10),0,dp(10),0);preset.setBackgroundResource(android.R.drawable.list_selector_background);
        preset.setOnClickListener(v->chooseLiveStyle(take,null));preset.setFocusable(true);
        rows.addView(preset,new LinearLayout.LayoutParams(-1,dp(46)));
        addTakeStyle(rows,DictationPolish.Mode.RAW,take);
        addTakeStyle(rows,DictationPolish.Mode.GRAMMAR,take);
        for(var mode:DictationPolish.STYLES)addTakeStyle(rows,mode,take);
        if(DictationPolish.hasCustom(this))addTakeStyle(rows,DictationPolish.Mode.CUSTOM,take);
        addRevisionLabel(rows,"Для прикола");
        for(var mode:DictationPolish.PLAYFUL)addTakeStyle(rows,mode,take);
        ScrollView scroll=new ScrollView(this);scroll.addView(rows);
        int width=Math.min(dp(272),display().width()-dp(20)),height=Math.min(dp(390),Math.max(dp(120),layout.y-dp(32)));
        var popup=new PopupWindow(scroll,width,height,false);
        popup.setBackgroundDrawable(takeStyleBackground(false));popup.setElevation(dp(8));
        popup.setOutsideTouchable(true);popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setOnDismissListener(()->{if(takeStylesPopup==popup)takeStylesPopup=null;});
        takeStylesPopup=popup;
        try{popup.showAsDropDown(overlay,side>0?-dp(9):dp(9),-height-overlay.getHeight()-dp(7),side>0?Gravity.RIGHT:Gravity.LEFT);}
        catch(RuntimeException refused){closeLiveStyleChooser();}
    }
    private void finalDictation(String original){
        long take=token;
        if(take==0)return;
        if(takeTranslation!=null&&DictationKeyboardTools.translation(this)&&original!=null&&!original.isBlank()){
            if(!takeStyleContextStillValid()){takeStyleOriginal=original;saveTakeStyleDraft(STYLE_FIELD_CHANGED);return;}
            takeStyleOriginal=original;translating=true;takeStyleRunning=true;
            closeCategoriesPopup();render();
            translationJob=DictationTranslation.start(this,takeTranslation,original,result->{
                if(take!=token||takeStyleOriginal==null)return;
                translationJob=null;translating=false;
                if(!result.changed())note(switch(result.status()){
                    case MODEL_MISSING -> "Для перевода скачай модель обработки текста. Вставляю исходный текст.";
                    case TIMEOUT -> "Перевод не успел. Вставляю исходный текст.";
                    case INVALID -> "Не удалось проверить перевод. Вставляю исходный текст.";
                    default -> "Перевод не получился. Вставляю исходный текст.";
                });
                commitTakeStyle(take,result.changed()?result.text():original);
            });
            return;
        }
        if(takeStyleSelected!=null){
            if(original==null||original.isBlank()){clearFinished();return;}
            takeStyleOriginal=original;submitTakeStyle(take,takeStyleSelected);return;
        }
        if(polishMode==DictationPolish.Mode.RAW||blocked||!unlocked()
                ||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            completeTranscript(original,false,null);return;
        }
        finalizing=true;capture=false;DictationMicService.stopFor(take);
        render();
        styleJob=DictationPolish.start(this,polishMode,original,false,result->{
            if(token!=take)return;
            styleJob=null;
            if(result.state()!=DictationPolish.PreviewState.DONE&&result.state()!=DictationPolish.PreviewState.ORIGINAL)
                note(DictationPolish.warning(this,polishMode,result.state(),false));
            completeTranscript(result.changed()?result.text():original,false,null);
        });
    }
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
                if(s==DictationSession.State.FINALIZING){closeLiveStyleChooser();capture=false;finalizing=true;DictationMicService.stopFor(token);render();}
            }
            @Override public void onText(String text){acceptInterim(text);}
            @Override public void onResult(String text){finalDictation(text);}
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
        try{
            getContentResolver().registerContentObserver(
                    Settings.Secure.getUriFor(Settings.Secure.DEFAULT_INPUT_METHOD),false,selectedImeObserver);
            selectedImeObserverRegistered=true;
        }catch(RuntimeException ignored){/* Window events still drive visibility. */}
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
        if(selectedImeObserverRegistered){
            try{getContentResolver().unregisterContentObserver(selectedImeObserver);}catch(RuntimeException ignored){}
            selectedImeObserverRegistered=false;
        }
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
    private void loadStyle(){style=DictationAppearance.load(this);buttons=KeyboardButtonAppearance.load(this);recordingGain=DictationAppearance.recordingGrowth(this);side=style.side();drift=-dp(style.riseDp());}
    private int gained(int size){return DictationAppearance.grow(size,capture&&!finalizing?recordingGain:0);}
    private int bubbleHeight(){return Math.max(gained(style.hitSizeDp()),Math.max(48,buttons.scaled(48)))+4;}
    private int anchor(int top){return top-dp(bubbleHeight()+3);}
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    private boolean lapkiOverlaySuppressed(int keyboardTop){
        if(keyboardTop<0)return false;
        try{
            return LapkiOverlayPolicy.suppress(true,
                    Settings.Secure.getString(getContentResolver(),Settings.Secure.DEFAULT_INPUT_METHOD));
        }catch(RuntimeException ignored){return false;}
    }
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
                         String text,int first,int last,int max,boolean selectionKnown) {
        boolean sameNode(AccessibilityNodeInfo n){
            if(n==null||n.getWindowId()!=window||n.getPackageName()==null||!pkg.contentEquals(n.getPackageName()))return false;
            if(!Objects.equals(id,n.getViewIdResourceName())||!Objects.equals(type,string(n.getClassName())))return false;
            String candidate=n.getUniqueId();
            return unique!=null?unique.equals(candidate):candidate==null&&node.equals(n);
        }
        boolean sameContents(Field current){
            return current!=null&&selectionKnown&&current.selectionKnown&&sameNode(current.node)&&text.equals(current.text)&&first==current.first&&last==current.last;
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
            boolean selectionKnown=a>=0&&b>=0&&a<=text.length()&&b<=text.length()
                    &&boundary(text,a)&&boundary(text,b);
            if(readOnly&&!selectionKnown)a=b=text.length();
            // Undefined or synthesized selection can never authorize writing, an undo range or another chunk.
            if(text.length()>TEXT_LIMIT||(!readOnly&&!selectionKnown))return new Editor(Gate.REVIEW_ONLY,null,false);
            Field writable=new Field(n,pkg,n.getWindowId(),n.getViewIdResourceName(),string(n.getClassName()),n.getUniqueId(),
                    text,Math.min(a,b),Math.max(a,b),n.getMaxTextLength(),selectionKnown);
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
        if(lapkiOverlaySuppressed(top)){
            // Never leave an invisible overlay recording over a newly selected keyboard.
            // Keep any recoverable text; this does not touch the standalone assistant.
            if(token!=0)abort(false);
            if(overlay!=null)hide();
            return;
        }
        if(waiting){if(SystemClock.elapsedRealtime()>settleUntil){note("Поле или микрофон недоступны. Ничего не вставлено.");abort(true);}return;}
        if(takeStyleOriginal!=null&&!takeStyleContextStillValid()){saveTakeStyleDraft(STYLE_FIELD_CHANGED);return;}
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


    private static final long EDIT_TTL=120_000L;
    private Field revisionEnd;
    private int revisionStart=-1;
    private String revisionOriginal;
    private long revisionUntil;
    private boolean revisionFailed,revisionBusy,revisionMenu,revisionApplied;
    private TextView revisionButton,revisionGrammar,revisionBusiness,revisionUndo,revisionRemember;
    private boolean quickSaveBusy;
    private String quickSavedText,quickRequestId,quickRequestText;
    private String markedFinalNote;

    private void discardRevision(){
        if(revisionJob!=null){revisionJob.cancel();revisionJob=null;}
        closeRevisionStyles();
        revisionStart=-1;revisionEnd=null;revisionOriginal=null;revisionUntil=0;
        quickSavedText=null;quickRequestId=null;quickRequestText=null;
        revisionMenu=revisionBusy=revisionApplied=false;
        ui.removeCallbacks(revisionExpiry);
    }
    private final Runnable revisionExpiry=()->{if(token!=0)revisionFailed=true;discardRevision();render();};
    private boolean revisionAvailable(){
        return token==0&&revisionEnd!=null&&SystemClock.elapsedRealtime()<revisionUntil;
    }
    private void rememberRevision(Field before,Field observed,String insert,int end){
        if(revisionFailed)return;
        if(!showsExactCommit(before,observed,insert)||!observed.selectionKnown
                ||observed.first!=end||observed.last!=end
                ||(revisionEnd!=null&&!revisionEnd.sameContents(before))){
            discardRevision();revisionFailed=true;return;
        }
        int start=revisionEnd==null?before.first:revisionStart;
        String original=observed.text.substring(start,end);
        if(DictationPolish.exceedsRevisionLimit(original)){discardRevision();revisionFailed=true;return;}
        revisionStart=start;revisionEnd=observed;revisionOriginal=original;
        armRevisionExpiry();
    }
    private void armRevisionExpiry(){
        revisionUntil=SystemClock.elapsedRealtime()+EDIT_TTL;
        ui.removeCallbacks(revisionExpiry);ui.postDelayed(revisionExpiry,EDIT_TTL);
    }
    private TextView revisionControl(String glyph,String title,View.OnClickListener call){
        TextView v=new TextView(this);v.setText(glyph);v.setTextSize(glyph.length()>2?13:17);v.setGravity(Gravity.CENTER);
        glassInk(v);plainOverlaySurface(v);v.setContentDescription(title);v.setOnClickListener(call);
        overlay.addView(v,new LinearLayout.LayoutParams(dp(glyph.length()>2?76:42),dp(44)));
        return v;
    }
    private void quickRemember(){
        if(!DictationKeyboardTools.remember(this)||!revisionAvailable()||revisionBusy||quickSaveBusy)return;
        Field anchor=revisionEnd;
        Field active=keyboardTop()>=0&&!keyboard.composing()?field():null;
        if(!unlocked()||!anchor.sameContents(active)){
            discardRevision();render();note("Поле изменилось. Ничего не сохранено.");return;
        }
        String text=anchor.text.substring(revisionStart,anchor.first).strip();
        saveQuickNote(text,anchor);
    }
    private void saveQuickNote(String text,Field anchor){
        if(text.isEmpty())return;
        if(text.equals(quickSavedText)){note("Эта диктовка уже сохранена в Память Тени.");return;}
        if(!text.equals(quickRequestText)){
            quickRequestText=text;
            quickRequestId=System.currentTimeMillis()+"-"+java.util.UUID.randomUUID().toString().replace("-","");
        }
        String request=quickRequestId;
        quickSaveBusy=true;
        closeRevisionStyles();revisionMenu=false;render();
        new Thread(()->{
            var result=QuickNoteBridge.save(this,text,request);
            ui.post(()->{
                quickSaveBusy=false;
                if(revisionEnd==anchor&&result==QuickNoteBridge.Result.SAVED)quickSavedText=text;
                render();
                String retained=anchor==null?" Проверь «Не вставленный текст».":" Текст остался в поле.";
                note(switch(result){
                    case SAVED -> "Сохранено в Память Тени.";
                    case UPDATE_NOTEBOOK -> "Установи или обнови Память Тени."+retained;
                    case UNTRUSTED -> "Не удалось подтвердить Память Тени."+retained;
                    case TOO_LONG -> "Заметка длиннее 4000 символов. В Блокнот не отправлена."+retained;
                    case STOPPED -> "Блокнот остановлен. Сначала открой Память Тени."+retained;
                    case FAILED -> "Блокнот не подтвердил сохранение."+retained;
                });
            });
        },"FairyQuickNote").start();
    }
    private void rewriteRevision(DictationPolish.Mode mode){
        if(!DictationKeyboardTools.styles(this)||!revisionAvailable()||revisionBusy)return;
        Field anchor=revisionEnd;
        if(keyboardTop()<0||keyboard.composing()||!anchor.sameContents(field())){
            discardRevision();render();note("\u041f\u043e\u043b\u0435 \u0438\u043b\u0438 \u0442\u0435\u043a\u0441\u0442 \u0438\u0437\u043c\u0435\u043d\u0438\u043b\u0438\u0441\u044c. \u041d\u0438\u0447\u0435\u0433\u043e \u043d\u0435 \u0437\u0430\u043c\u0435\u043d\u0435\u043d\u043e.");return;
        }
        if(mode==DictationPolish.Mode.RAW){
            if(revisionApplied)applyRevision(anchor,revisionOriginal,true);
            return;
        }
        String inserted=anchor.text.substring(revisionStart,anchor.first);
        String clean=inserted.strip();
        if(clean.isEmpty())return;
        int offset=inserted.indexOf(clean);
        String leading=inserted.substring(0,offset),trailing=inserted.substring(offset+clean.length());
        revisionBusy=true;revisionMenu=false;render();
        revisionJob=DictationPolish.start(this,mode,revisionOriginal.strip(),true,result->{
            revisionJob=null;
            if(anchor!=revisionEnd||!revisionAvailable()||!revisionBusy)return;
            if(!result.changed()||result.text().strip().equals(clean)){
                revisionBusy=false;render();
                note(DictationPolish.warning(this,mode,result.changed()?DictationPolish.PreviewState.SAME:result.state(),true));
                return;
            }
            if(result.state()==DictationPolish.PreviewState.LOCAL)note(DictationPolish.warning(this,mode,result.state(),true));
            applyRevision(anchor,leading+result.text().strip()+trailing,false);
        });
    }
    private void applyRevision(Field anchor,String replacement,boolean undo){
        Field f=keyboardTop()>=0&&!keyboard.composing()?field():null;
        if(!revisionAvailable()||anchor!=revisionEnd||!anchor.sameContents(f)){
            discardRevision();render();note("\u041f\u043e\u043b\u0435 \u0438\u043b\u0438 \u0442\u0435\u043a\u0441\u0442 \u0438\u0437\u043c\u0435\u043d\u0438\u043b\u0438\u0441\u044c. \u041d\u0438\u0447\u0435\u0433\u043e \u043d\u0435 \u0437\u0430\u043c\u0435\u043d\u0435\u043d\u043e.");return;
        }
        String expected=f.text.substring(0,revisionStart)+replacement+f.text.substring(f.first);
        int caret=revisionStart+replacement.length();
        if(expected.length()>TEXT_LIMIT||(f.max>0&&expected.length()>f.max)){
            revisionBusy=false;render();note("\u0422\u0435\u043a\u0441\u0442 \u043d\u0435 \u043f\u043e\u043c\u0435\u0449\u0430\u0435\u0442\u0441\u044f. \u041d\u0438\u0447\u0435\u0433\u043e \u043d\u0435 \u0437\u0430\u043c\u0435\u043d\u0435\u043d\u043e.");return;
        }
        revisionBusy=true;revisionMenu=false;render();
        Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,expected);
        try{f.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);}
        catch(RuntimeException ignored){}
        verifyRevision(anchor,expected,caret,undo,0,false);
    }
    private void verifyRevision(Field anchor,String expected,int caret,boolean undo,int retries,boolean selected){
        ui.postDelayed(()->{
            if(anchor!=revisionEnd||!revisionBusy)return;
            Field f=keyboardTop()>=0?field():null;
            if(f!=null&&anchor.sameNode(f.node)&&expected.equals(f.text)){
                if(f.first==caret&&f.last==caret){
                    revisionEnd=f;revisionApplied=!undo;revisionBusy=false;armRevisionExpiry();render();return;
                }
                if(!selected&&f.first==f.text.length()&&f.last==f.text.length()){
                    Bundle b=new Bundle();b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,caret);
                    b.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,caret);
                    try{f.node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,b);}catch(RuntimeException ignored){}
                    verifyRevision(anchor,expected,caret,undo,retries+1,true);return;
                }
            }
            if(retries<6&&(f==null||anchor.sameNode(f.node)&&(anchor.text.equals(f.text)||expected.equals(f.text)))){
                verifyRevision(anchor,expected,caret,undo,retries+1,selected);return;
            }
            discardRevision();render();note("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043f\u043e\u0434\u0442\u0432\u0435\u0440\u0434\u0438\u0442\u044c \u043f\u0440\u0430\u0432\u043a\u0443. \u041f\u0440\u043e\u0432\u0435\u0440\u044c \u0442\u0435\u043a\u0441\u0442 \u0432 \u043f\u043e\u043b\u0435.");
        },55);
    }


    private PopupWindow revisionStyles;
    private void closeRevisionStyles(){
        PopupWindow window=revisionStyles;revisionStyles=null;
        if(window!=null&&window.isShowing())window.dismiss();
    }
    private void showRevisionStyles(){
        if(!DictationKeyboardTools.styles(this)||!revisionAvailable()||revisionBusy||overlay==null||layout==null)return;
        if(revisionStyles!=null){closeRevisionStyles();return;}
        Field f=field();
        if(!revisionEnd.sameContents(f)){discardRevision();render();return;}
        LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(dp(9),dp(6),dp(9),dp(8));
        addRevisionLabel(rows,"\u0421\u0442\u0438\u043b\u0438");
        if(DictationKeyboardTools.remember(this)&&!quickSaveBusy)addRevisionAction(rows,"\u0417\u0430\u043f\u043e\u043c\u043d\u0438\u0442\u044c",v->{closeRevisionStyles();quickRemember();});
        for(var mode:DictationPolish.STYLES)addRevisionStyle(rows,mode);
        if(DictationPolish.hasCustom(this))addRevisionStyle(rows,DictationPolish.Mode.CUSTOM);
        addRevisionLabel(rows,"\u0414\u043b\u044f \u043f\u0440\u0438\u043a\u043e\u043b\u0430");
        for(var mode:DictationPolish.PLAYFUL)addRevisionStyle(rows,mode);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.addView(rows);
        int width=Math.min(dp(254),display().width()-dp(20)),height=Math.min(dp(370),Math.max(dp(112),layout.y-dp(33)));
        var popup=new PopupWindow(scroll,width,height,false);
        GradientDrawable bg=takeStyleBackground(false);
        bg.setCornerRadius(dp(18));popup.setBackgroundDrawable(bg);popup.setElevation(dp(8));
        popup.setOutsideTouchable(true);popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        popup.setOnDismissListener(()->{if(revisionStyles==popup)revisionStyles=null;});
        revisionStyles=popup;
        popup.setOverlapAnchor(false);
        try{popup.showAsDropDown(overlay,side>0?-dp(10):dp(10),-height-overlay.getHeight()-dp(7),side>0?Gravity.RIGHT:Gravity.LEFT);}
        catch(RuntimeException refused){closeRevisionStyles();note("\u041d\u0435 \u0443\u0434\u0430\u043b\u043e\u0441\u044c \u043e\u0442\u043a\u0440\u044b\u0442\u044c \u0441\u0442\u0438\u043b\u0438.");}
    }
    private void addRevisionLabel(LinearLayout rows,String title){
        TextView v=new TextView(this);v.setText(title);v.setTextColor(nightGlass()?0xffcfb6e7:0xff594172);v.setTextSize(12);
        v.setPadding(dp(10),dp(6),0,dp(4));rows.addView(v);
    }
    private void addRevisionStyle(LinearLayout rows,DictationPolish.Mode mode){
        addRevisionAction(rows,DictationPolish.label(mode),t->{closeRevisionStyles();rewriteRevision(mode);});
    }
    private void addRevisionAction(LinearLayout rows,String label,View.OnClickListener action){
        TextView v=new TextView(this);v.setText(label);glassInk(v);v.setTextSize(15);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(10),0,dp(10),0);
        v.setBackgroundResource(android.R.drawable.list_selector_background);
        v.setOnClickListener(action);v.setFocusable(true);
        rows.addView(v,new LinearLayout.LayoutParams(-1,dp(42)));
    }

    private void show(int top){
        if(overlay==null){
            overlay=new LinearLayout(this){
                @Override protected void dispatchDraw(Canvas canvas){
                    drawRecordingPill(canvas);super.dispatchDraw(canvas);
                }
            };
            overlay.setOrientation(LinearLayout.HORIZONTAL);overlay.setGravity(Gravity.CENTER_VERTICAL);
            overlay.setPadding(dp(3),dp(2),dp(3),dp(2));
            overlay.addOnLayoutChangeListener((view,l,t,r,b,oldL,oldT,oldR,oldB)->{
                queueThoughtPosition();
                if(takeCategoriesChip!=null&&capture&&!hold&&DictationKeyboardTools.collapsed(this))
                    view.post(()->{
                        if(overlay==view&&view.isAttachedToWindow()&&capture&&!hold&&takeCategoriesChip!=null
                                &&DictationKeyboardTools.collapsed(this))syncCategoriesChip(true);
                    });
            });
            fairyHit=new FrameLayout(this);fairyHit.setFocusable(true);plainOverlaySurface(fairyHit);plainOverlaySurface(overlay);
            fairy=new DictationFairyGlyph(this);
            fairyHit.addView(fairy,new FrameLayout.LayoutParams(dp(style.sizeDp()),dp(style.sizeDp()),Gravity.CENTER));
            fairyHit.setOnClickListener(v->{if(token==0)begin(false);else if(capture)finish();});
            fairyHit.setOnTouchListener(this::touch);
            overlay.addView(fairyHit,new LinearLayout.LayoutParams(dp(style.hitSizeDp()),dp(style.hitSizeDp())));
            hint=new RecordingDots(this);overlay.addView(hint,new LinearLayout.LayoutParams(-2,-1));
            takeStyleBusyLabel=new TextView(this);takeStyleBusyLabel.setText("Правлю текст…");
            glassInk(takeStyleBusyLabel);takeStyleBusyLabel.setTextSize(13);
            takeStyleBusyLabel.setGravity(Gravity.CENTER_VERTICAL);takeStyleBusyLabel.setPadding(dp(2),0,dp(4),0);
            takeStyleBusyLabel.setVisibility(View.GONE);
            overlay.addView(takeStyleBusyLabel,new LinearLayout.LayoutParams(-2,-1));
            x=new TextView(this);x.setText("×");x.setTextSize(23);x.setGravity(Gravity.CENTER);
            glassInk(x);x.setContentDescription("Отменить диктовку");x.setOnClickListener(v->{if(takeStyleOriginal!=null){saveTakeStyleDraft(STYLE_NOT_INSERTED);return;}abort(true);note("Диктовка остановлена. Уже вставленные части остались в поле.");});
            overlay.addView(x,new LinearLayout.LayoutParams(dp(48),dp(48)));
            revisionButton=revisionControl("\u270e","\u041f\u0440\u0430\u0432\u043a\u0430 \u043f\u043e\u0441\u043b\u0435\u0434\u043d\u0435\u0439 \u0434\u0438\u043a\u0442\u043e\u0432\u043a\u0438",v->{if(revisionAvailable()&&!revisionBusy){revisionMenu=!revisionMenu;render();}});
            revisionGrammar=revisionControl("\u0418\u0441\u043f\u0440\u0430\u0432\u0438\u0442\u044c","\u0418\u0441\u043f\u0440\u0430\u0432\u0438\u0442\u044c \u0433\u0440\u0430\u043c\u043c\u0430\u0442\u0438\u043a\u0443",v->rewriteRevision(DictationPolish.Mode.GRAMMAR));
            revisionBusiness=revisionControl("\u0421\u0442\u0438\u043b\u0438","\u0412\u044b\u0431\u0440\u0430\u0442\u044c \u0441\u0442\u0438\u043b\u044c",v->showRevisionStyles());
            revisionRemember=new RememberGlyph();plainOverlaySurface(revisionRemember);
            revisionRemember.setContentDescription("Запомнить в Память Тени");
            revisionRemember.setOnClickListener(v->quickRemember());
            overlay.addView(revisionRemember,new LinearLayout.LayoutParams(dp(48),dp(44)));
            revisionUndo=revisionControl("\u21b6","\u041e\u0442\u043c\u0435\u043d\u0438\u0442\u044c \u043f\u0440\u0430\u0432\u043a\u0443",v->rewriteRevision(DictationPolish.Mode.RAW));
            layout=new WindowManager.LayoutParams(-2,dp(bubbleHeight()),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            layout.gravity=Gravity.TOP|Gravity.LEFT;layout.setTitle(getString(R.string.shadow_dictation_name));
            render();
            place(top);
            try{wm.addView(overlay,layout);fairy.awake(true);}catch(RuntimeException e){lastGate=Gate.WINDOW_ERROR;hide();}
        }else if(!dragging&&!down){
            int x=layout.x,y=layout.y,h=layout.height,w=layout.width;
            layout.height=dp(bubbleHeight());place(top);
            if(x!=layout.x||y!=layout.y||h!=layout.height||w!=layout.width)relocate();
        }
        if(takeStylesChip!=null||takeRememberChip!=null||takeCategoriesChip!=null)syncTakeStylesChip();
    }
    private DictationGlass recordingPill;
    private final Rect pillForDraw=new Rect();
    private void drawRecordingPill(Canvas canvas){
        if(!recordingPillBounds(pillForDraw))return;
        recordingPill.setBounds(pillForDraw);
        recordingPill.draw(canvas);
    }
    static int matchingCategoryX(int overlayX,Rect pill,int gap,int chipWidth,int inset,boolean fairyRight){
        return fairyRight?overlayX+pill.left-gap-chipWidth+inset:overlayX+pill.right+gap-inset;
    }
    private boolean recordingPillBounds(Rect out){
        if(recordingPill==null||fairyHit==null||fairy==null||fairy.getWidth()==0)return false;
        int left=Integer.MAX_VALUE,right=Integer.MIN_VALUE;
        for(View view:new View[]{hint,x,takeStyleBusyLabel}){
            if(view!=null && view.getVisibility()==View.VISIBLE && view.getWidth()>0){
                left=Math.min(left,view.getLeft());right=Math.max(right,view.getRight());
            }
        }
        if(left>=right)return false;
        // The control pill is distinct from the Fairy and should not paint behind her.
        if(fairyHit.getLeft()<left)left=Math.max(left,fairyHit.getRight()+dp(2));
        if(fairyHit.getRight()>right)right=Math.min(right,fairyHit.getLeft()-dp(2));
        if(right<=left)return false;
        int free=Math.max(0,right-left-dp(28));
        // The hopping dots need more breathing room than the 48 dp cancel key.
        int roomy=Math.min(dp(1),free/2),tight=Math.min(dp(8),free/2);
        int bodyH=Math.min(dp(buttons.scaled(34)),overlay.getHeight());
        int top=(overlay.getHeight()-bodyH)/2;
        out.set(left+(side>0?tight:roomy),top,right-(side>0?roomy:tight),top+bodyH);
        return !out.isEmpty();
    }
    private boolean lastGlassCapture;
    private KeyboardButtonAppearance.Settings lastGlassStyle;
    private void render(){
        if(overlay==null)return;
        boolean busy=token!=0;
        boolean controls=busy&&!(hold&&down);
        orderControls(overlay,fairyHit,hint,x,side>0);
        if(revisionButton!=null){
            boolean edit=revisionAvailable(), styleTools=DictationKeyboardTools.styles(this);
            boolean menu=edit&&styleTools&&revisionMenu&&!revisionBusy;
            if(!styleTools){revisionMenu=false;closeRevisionStyles();}
            overlay.bringChildToFront(revisionButton);overlay.bringChildToFront(revisionGrammar);
            overlay.bringChildToFront(revisionBusiness);overlay.bringChildToFront(revisionRemember);overlay.bringChildToFront(revisionUndo);
            revisionButton.setText(revisionBusy?"\u041f\u0440\u0430\u0432\u043b\u044e\u2026":"\u270e");
            revisionButton.setTextSize(buttons.scale()*(revisionBusy?13:17));
            var revisedParams=revisionButton.getLayoutParams();
            int progressWidth=layoutButton(revisionBusy?70:42);
            if(revisedParams.width!=progressWidth){revisedParams.width=progressWidth;revisionButton.setLayoutParams(revisedParams);}
            revisionButton.setContentDescription(revisionBusy?"\u0418\u0434\u0451\u0442 \u043f\u0440\u0430\u0432\u043a\u0430 \u0442\u0435\u043a\u0441\u0442\u0430":"\u041f\u0440\u0430\u0432\u043a\u0430 \u043f\u043e\u0441\u043b\u0435\u0434\u043d\u0435\u0439 \u0434\u0438\u043a\u0442\u043e\u0432\u043a\u0438");
            revisionButton.setVisibility(edit&&styleTools?View.VISIBLE:View.GONE);
            revisionGrammar.setVisibility(menu?View.VISIBLE:View.GONE);
            revisionBusiness.setVisibility(menu?View.VISIBLE:View.GONE);
            revisionRemember.setVisibility(DictationKeyboardTools.remember(this)&&(menu||edit&&!styleTools)&&!quickSaveBusy&&!revisionBusy?View.VISIBLE:View.GONE);
            revisionUndo.setVisibility(menu&&revisionApplied?View.VISIBLE:View.GONE);
        }
        x.setVisibility(controls?View.VISIBLE:View.GONE);
        takeStyleBusyLabel.setText(translating?"Перевожу…":"Правлю текст…");
        takeStyleBusyLabel.setVisibility(takeStyleRunning?View.VISIBLE:View.GONE);
        if(takeStyleRunning){overlay.bringChildToFront(takeStyleBusyLabel);overlay.bringChildToFront(side>0?fairyHit:x);}
        hint.setVisibility((controls||revisionBusy)?View.VISIBLE:View.GONE);
        hint.active(controls||revisionBusy||takeStyleRunning);
        hint.setContentDescription(translating?"Перевожу текст":revisionBusy||takeStyleRunning?"Правлю текст":
                waiting?"Подготовка":capture&&!finalizing?"Идёт запись":"Обработка диктовки");
        fairy.listening(capture&&!finalizing);
        fairyHit.setContentDescription(busy?(capture?"Завершить и вставить текст":"Диктовка обрабатывается"):displayOnly?"В этом поле нет безопасной вставки":
                "Диктовка текста: коснись или удерживай");
        fairyHit.setAlpha(style.alpha());fairy.style(style,DictationAppearance.skin(this));
        hint.buttonStyle(buttons.scale(),controls||takeStyleRunning?lightButtonInk():nightGlass());
        // Balance the visible dots between the glass edge and the cancel glyph.
        // Translation leaves the 48 dp cancel hit area and pill/arrow geometry intact.
        hint.setTranslationX((side>0?-1:1)*dp(buttons.scaled(12)));
        actionInk(x);actionInk(takeStyleBusyLabel);
        x.setTextSize(23*buttons.scale());takeStyleBusyLabel.setTextSize(13*buttons.scale());
        for(View v:new View[]{hint,x,takeStyleBusyLabel,revisionButton,revisionGrammar,revisionBusiness,revisionRemember,revisionUndo})
            v.setAlpha(buttons.alpha());
        sizeAction(x,48);sizeAction(revisionGrammar,76);sizeAction(revisionBusiness,76);
        sizeAction(revisionRemember,48);sizeAction(revisionUndo,42);
        revisionGrammar.setTextSize(13*buttons.scale());revisionBusiness.setTextSize(13*buttons.scale());
        revisionUndo.setTextSize(17*buttons.scale());
        int face=dp(gained(style.sizeDp())),hit=dp(gained(style.hitSizeDp()));
        FrameLayout.LayoutParams art=(FrameLayout.LayoutParams)fairy.getLayoutParams();
        if(art.width!=face||art.height!=face){art.width=face;art.height=face;fairy.setLayoutParams(art);}
        LinearLayout.LayoutParams touch=(LinearLayout.LayoutParams)fairyHit.getLayoutParams();
        if(touch.width!=hit||touch.height!=hit){touch.width=hit;touch.height=hit;fairyHit.setLayoutParams(touch);}
        // Only the live status/cancel controls get glass. After insertion the
        // Fairy and revision pencil are separate foreground glyphs, with no rim.
        if(overlay.getBackground()!=null)overlay.setBackground(null);
        if(controls||takeStyleRunning){
            if(recordingPill==null||capture!=lastGlassCapture||!buttons.equals(lastGlassStyle))
                recordingPill=buttons.pill(getResources().getDisplayMetrics().density,nightGlass());
            recordingPill.setAlpha(Math.round(255*buttons.alpha()));
        }else recordingPill=null;
        lastGlassCapture=capture;lastGlassStyle=buttons;overlay.invalidate();
        relayoutControls();syncTakeStylesChip();
    }
    private void sizeAction(View v,int width){
        var lp=v.getLayoutParams();int w=layoutButton(width),h=layoutButton(48);
        if(lp.width!=w||lp.height!=h){lp.width=w;lp.height=h;v.setLayoutParams(lp);}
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
        int fixed=dp(gained(style.hitSizeDp()))+layoutButton(48)+overlay.getPaddingLeft()+overlay.getPaddingRight();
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
    private void relocate(){try{wm.updateViewLayout(overlay,layout);queueThoughtPosition();}catch(RuntimeException e){hide();}}
    private void hide(){
        dismissTakeStylesChip();closeLiveStyleChooser();
        if(takeStyleOriginal!=null)saveTakeStyleDraft(STYLE_FIELD_CHANGED);
        clearThought();
        discardRevision();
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
                if(beganOnDown&&hold&&capture){
                    if(heldStylePanel==null&&releasedOnTakeStyles(e.getRawX(),e.getRawY()))showHeldStyles();
                    boolean remembering=releasedOnTakeRemember(e.getRawX(),e.getRawY());
                    updateTakeRememberLabel(remembering);
                    if(heldStylePanel!=null)trackHeldStyle(e.getRawX(),e.getRawY());
                    return true;
                }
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
                boolean heldRemember=beganOnDown&&hold&&capture&&releasedOnTakeRemember(e.getRawX(),e.getRawY());
                DictationPolish.Mode heldStyle=beganOnDown&&hold&&capture&&!heldRemember?trackHeldStyle(e.getRawX(),e.getRawY()):null;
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
                }else if(beganOnDown){released=true;if(capture){rememberCurrentTake=heldRemember;takeStyleSelected=heldStyle;finish();}}
                else v.performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
                down=false;dragging=false;v.setPressed(false);ui.removeCallbacks(longPress);
                if(beganOnDown&&hold){abort(true);}return true;
            default:return true;
        }
    }
    private void note(String text){
        if(!DictationFeedback.showPopups(prefs)||text==null||text.isBlank()||overlay==null||wm==null)return;
        if(thought==null)thought=new ThoughtBubble();
        thought.label.setText(text);
        queueThoughtPosition();
        ui.removeCallbacks(expireThought);
        ui.postDelayed(expireThought,Math.max(4200,Math.min(9000,2200L+40L*text.length())));
    }
    private void queueThoughtPosition(){
        if(thought==null)return;
        ui.removeCallbacks(positionThought);ui.post(positionThought);
    }
    private void clearThought(){
        ui.removeCallbacks(expireThought);ui.removeCallbacks(positionThought);
        ThoughtBubble old=thought;thought=null;
        if(old!=null&&old.getParent()!=null)try{wm.removeViewImmediate(old);}catch(RuntimeException ignored){}
    }
    private void positionThought(){
        if(thought==null)return;
        if(!enabled()||!unlocked()||overlay==null||!overlay.isAttachedToWindow()||keyboardTop()<0){clearThought();return;}
        if(fairyHit==null||fairyHit.getWidth()==0)return;
        var metrics=wm.getCurrentWindowMetrics();
        Rect safe=new Rect(metrics.getBounds());
        var bars=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
        safe.left+=bars.left+dp(8);safe.top+=bars.top+dp(6);safe.right-=bars.right+dp(8);safe.bottom-=bars.bottom+dp(6);
        int[] hostPos=new int[2],icon=new int[2];
        overlay.getLocationOnScreen(hostPos);fairyHit.getLocationOnScreen(icon);
        int w=Math.min(dp(280),safe.width());
        if(w<dp(100)){clearThought();return;}
        boolean above=true;
        thought.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(safe.height(),View.MeasureSpec.AT_MOST));
        int h=thought.getMeasuredHeight(), center=icon[0]+fairyHit.getWidth()/2;
        int x=Math.max(safe.left,Math.min(center-w/2,safe.right-w)), y=icon[1]-h;
        if(y<safe.top){above=false;y=icon[1]+fairyHit.getHeight();}
        if(y+h>safe.bottom||y<safe.top){clearThought();return;}
        thought.pointAt(center-x,above);
        var params=new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        |WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        params.gravity=Gravity.TOP|Gravity.LEFT;
        params.x=x-(hostPos[0]-layout.x);params.y=y-(hostPos[1]-layout.y);
        params.setTitle("EvaDictationThought");
        try{
            if(thought.getParent()==null)wm.addView(thought,params);
            else{
                var shown=(WindowManager.LayoutParams)thought.getLayoutParams();
                if(shown.x!=params.x||shown.y!=params.y||shown.width!=w||shown.height!=h)wm.updateViewLayout(thought,params);
            }
        }catch(RuntimeException refused){clearThought();}
    }
    private final class ThoughtBubble extends FrameLayout {
        final TextView label;
        final Paint dot=new Paint(Paint.ANTI_ALIAS_FLAG);
        int tip;
        boolean above=true;
        ThoughtBubble(){
            super(DictationOverlayService.this);
            setWillNotDraw(false);setPadding(0,0,0,dp(19));
            label=new TextView(DictationOverlayService.this);
            label.setTextColor(0xfffcf5ff);label.setTextSize(14);label.setGravity(Gravity.CENTER_VERTICAL);
            label.setPadding(dp(14),dp(10),dp(14),dp(10));
            label.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            var glass=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xe3332344,0xe51c152c});
            glass.setCornerRadius(dp(19));glass.setStroke(dp(1),0xb9ae8bdd);
            label.setBackground(glass);addView(label,new FrameLayout.LayoutParams(-1,-2));
        }
        void pointAt(int tip,boolean above){
            this.tip=tip;
            if(this.above!=above){this.above=above;setPadding(0,above?0:dp(19),0,above?dp(19):0);}
            invalidate();
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);dot.setColor(0xdb503964);
            int x=Math.max(dp(10),Math.min(tip,getWidth()-dp(10)));
            int offset=x<getWidth()/2?dp(5):-dp(5);
            float edge=above?getHeight()-dp(19):dp(19), dir=above?1f:-1f;
            canvas.drawCircle(x+offset,edge+dir*dp(5),dp(4),dot);
            canvas.drawCircle(x,edge+dir*dp(13),dp(2),dot);
        }
    }
    private void startFocusFailed(){
        lastFailure="Android не подтвердил активное текстовое поле. Коснись строки ввода и нажми феечку ещё раз.";
        note(lastFailure);
    }
    private void begin(boolean held){
        cancelPendingStart.run();
        int top=keyboardTop();
        if(!enabled()||token!=0||graceVisible||top<0||lapkiOverlaySuppressed(top))return;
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
        int top=keyboardTop();
        if(!enabled()||!unlocked()||token!=0||graceVisible||top<0||lapkiOverlaySuppressed(top)||overlay==null){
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
        try{model=new LocalSpeech(this).nearestModel(prefs.getString("engine",null));}
            catch(ClassCastException ex){model=new LocalSpeech(this).nearestModel(null);}
        LocalSpeech probe=new LocalSpeech(this);
        if(!probe.ready(model)){note("Сначала загрузи модель речи в Тени Евы.");return;}
        discardRevision();revisionFailed=false;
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
            try{model=new LocalSpeech(this).nearestModel(prefs.getString("engine",null));}
            catch(ClassCastException ex){model=new LocalSpeech(this).nearestModel(null);}
            var stopPolicy=DictationStopSettings.load(prefs);
            expert=DictationExpertSettings.load(this);
            lastTake.reset();keepTake=DictationFeedback.keepLast(prefs);
            polishMode=DictationKeyboardTools.styles(this)?DictationPolish.mode(this):DictationPolish.Mode.RAW;
            bufferedDelivery=polishMode!=DictationPolish.Mode.RAW||deferredEditor!=null
                    ||!hold&&DictationKeyboardTools.translation(this)
                    ||DictationDelivery.buffered(!hold,DictationStopSettings.loadBatch(prefs));
            if(hold||bufferedDelivery)captureTakeStyleTarget();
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
        closeLiveStyleChooser();capture=false;finalizing=true;
        if(forRecovery){rememberCurrentTake=false;session.finishForRecovery();}else session.finish();
        render();
    }
    private void noticeReceiptRemainder(){
        if(!receiptStoppedContinuation)return;
        receiptStoppedContinuation=false;
        note("Текст уже вставлен. Остаток сохранён в «Не вставленный текст».");
    }
    private void finishReceiptWithoutAnchor(){
        // Remove only the proven operation; none of that text belongs in a draft
        // and it must not be replayed. Without an exact caret, do not issue another
        // write for this recording. Normal next dictation reacquires a fresh field.
        write=null;keyboardWrite=null;
        discardRevision();revisionFailed=true;
        if(!capture&&!waiting&&!finalizing&&pending.isEmpty()){
            clearFinished();update();return;
        }
        blocked=true;receiptStoppedContinuation=true;
        if(!pending.isEmpty()){noticeReceiptRemainder();flushRecovery();}
        if(capture)finish(bufferedDelivery);
        else if(!waiting&&!finalizing){clearFinished();update();}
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
        if(styleJob!=null){styleJob.cancel();styleJob=null;}
        resetTakeStyles();
        discardRevision();
        long id=token;token=0;waiting=capture=finalizing=blocked=hold=released=bufferedDelivery=false;
        deferredEditor=null;deferredDeliveryInvalid=false;receiptStoppedContinuation=false;
        lastTake.reset();keepTake=false;previous="";target=null;write=null;keyboardTarget=null;keyboardNode=null;keyboardWrite=null;keyboardDrainWaiting=false;
        if(discard)pending.clear();else flushRecovery();
        if(session!=null&&session.isActive())session.cancel();
        DictationMicService.stopFor(id);render();
    }
    private void clearFinished(){
        if(styleJob!=null){styleJob.cancel();styleJob=null;}
        boolean remember=rememberCurrentTake&&DictationKeyboardTools.remember(this);
        String marked=markedFinalNote;
        resetTakeStyles();
        if(blocked)discardRevision();
        long id=token;token=0;waiting=capture=finalizing=blocked=hold=released=bufferedDelivery=false;
        deferredEditor=null;deferredDeliveryInvalid=false;receiptStoppedContinuation=false;
        lastTake.reset();keepTake=false;previous="";target=null;write=null;keyboardTarget=null;keyboardNode=null;keyboardWrite=null;keyboardDrainWaiting=false;pending.clear();
        DictationMicService.stopFor(id);render();
        if(remember){
            if(revisionAvailable())quickRemember();
            else if(marked!=null&&!quickSaveBusy&&unlocked()&&editor().gate!=Gate.PROTECTED)
                saveQuickNote(marked,null);
            else if(marked!=null&&!quickSaveBusy)
                note("Заметка не отправлена: поле стало недоступно.");
        }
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
        if(!draft&&!permissionLost&&rememberCurrentTake&&DictationKeyboardTools.remember(this)
                &&text!=null&&!text.isBlank()&&unlocked()){
            Editor current=editor();
            if(!current.internal&&(current.gate==Gate.READY||current.gate==Gate.KEYBOARD_READY))
                markedFinalNote=expert.finish(DictationDictionaryStore.apply(this,text.strip()),whole).strip();
        }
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
        if(blocked){saveRecovery(segment);noticeReceiptRemainder();return true;}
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
        try{f.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);}
        catch(RuntimeException e){/* Verify the same editor; no second SET_TEXT. */}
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
        if(f==null||!f.selectionKnown||!f.pkg.equals(current.host())||f.window!=current.window()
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
        var job=new KeyboardWrite(token,f,segment,insert,readVerifiedBaseline(f));keyboardWrite=job;
        if(!keyboard.submit(f,insert,deferredNative)){failTarget("Android не подтвердил вставку.");return;}
        verifyKeyboard(job,0);
    }
    private boolean pendingKeyboardHost(){
        Host host=keyboardHost();
        // No editor may be reported briefly while IME restarts. A reported different field may never be followed.
        return host==null||comparableKeyboardHost(host,keyboardTarget);
    }
    private void verifyKeyboard(KeyboardWrite job,int retry){
        verifyKeyboard(job,retry,false);
    }
    private void verifyKeyboard(KeyboardWrite job,int retry,boolean earlierContradiction){
        ui.postDelayed(()->{
            if(job!=keyboardWrite||job.token!=token||blocked)return;
            Host host=keyboardHost();
            if(host!=null&&!comparableKeyboardHost(host,job.target)){
                failTarget("Поле изменилось во время вставки.");return;
            }
            var state=host==null?null:keyboard.snapshot(host.pkg,host.window,keyboard.epoch(),24+job.insert.length());
            boolean anchor=host!=null&&sameKeyboardNode(keyboardNode,host.node);
            Field observed=editor(true).writable;
            if(ShadowKeyboardBridge.verified(job.target,state,job.insert,anchor)){
                // Keep the exact single verified snapshot; querying again can race SwiftKey composing updates.
                rememberRevision(job.baseline,observed,job.insert,job.target.first()+job.insert.length());
                keyboardTarget=state.compact();keyboardWrite=null;render();drain();return;
            }
            if(showsExactCommit(job.baseline,observed,job.insert)){
                // A stale IME cursor does not prevent the independently verified
                // plain field from providing a real pencil anchor.
                rememberRevision(job.baseline,observed,job.insert,job.target.first()+job.insert.length());
                if(revisionEnd!=null&&!capture&&!waiting&&!finalizing&&pending.isEmpty()){
                    keyboardWrite=null;clearFinished();update();return;
                }
                finishReceiptWithoutAnchor();return;
            }
            boolean contradiction=earlierContradiction
                    ||(job.baseline!=null&&observed!=null&&job.baseline.sameNode(observed.node)
                        &&(!job.baseline.text.equals(observed.text)||(observed.selectionKnown&&!job.baseline.sameContents(observed))))
                    ||(state!=null&&job.target.sameEditor(state)&&!job.target.samePositionAndContext(state.compact()));
            if(retry<KEYBOARD_VERIFY_RETRIES){verifyKeyboard(job,retry+1,contradiction);return;}
            // A same-session query has run after commitText on Android's input thread.
            // Only try the refreshed plain editor when BOTH readers prove no edit landed.
            boolean experimental=DictationStopSettings.experimentalInsertFallback(prefs)
                    &&anchor&&!keyboard.composing()&&!contradiction;
            if((deferredNative||experimental)&&state!=null&&job.target.sameEditor(state)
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
        verifyWrite(job,retry,selectionSent,false);
    }
    private void verifyWrite(Write job,int retry,boolean selectionSent,boolean receiptSeen){
        ui.postDelayed(()->{
            if(job!=write||token!=job.token||blocked)return;
            boolean receipt=receiptSeen;
            try{
                Field f=keyboardTop()>=0?editor(true).writable:null;
                if(f==null||!target.sameNode(f.node)){
                    if(receipt){finishReceiptWithoutAnchor();return;}
                    if(deferredNative&&retry<7){verifyWrite(job,retry+1,selectionSent,false);return;}
                    failTarget("Поле изменилось во время вставки.");return;
                }
                boolean exact=job.plan.text.equals(f.text)&&!target.text.equals(f.text);
                if(!exact){
                    if(receipt){finishReceiptWithoutAnchor();return;}
                    if(!target.text.equals(f.text)||retry>=7){
                        failTarget("Не удалось подтвердить текст в целевом поле.");return;
                    }
                    verifyWrite(job,retry+1,selectionSent,false);return;
                }
                // Exact same-field text is a receipt, even if a follow-up read loses
                // the editor/caret or Android declines to position the selection.
                receipt=true;
                Field writable=field();
                if(!f.sameContents(writable)){
                    finishReceiptWithoutAnchor();return;
                }
                if(f.first==job.plan.caret&&f.last==job.plan.caret){
                    rememberRevision(target,f,job.plan.text.substring(target.first,job.plan.text.length()-(target.text.length()-target.last)),job.plan.caret);
                    target=f;write=null;render();drain();return;
                }
                // A platform SET_TEXT can move the caret to the end. Preserve the
                // normal caret restoration but never fight any other user movement.
                if(f.first!=f.text.length()||f.last!=f.text.length()){
                    finishReceiptWithoutAnchor();return;
                }
                if(!selectionSent){
                    Bundle args=new Bundle();args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,job.plan.caret);
                    args.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,job.plan.caret);
                    if(!writable.node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,args)){
                        finishReceiptWithoutAnchor();return;
                    }
                    verifyWrite(job,0,true,true);return;
                }
                if(retry>=7){finishReceiptWithoutAnchor();return;}
                verifyWrite(job,retry+1,true,true);
            }catch(RuntimeException e){
                if(receipt)finishReceiptWithoutAnchor();
                else failTarget("Не удалось подтвердить вставку.");
            }
        },40);
    }
}

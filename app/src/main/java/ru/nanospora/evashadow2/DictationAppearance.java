package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Local, shared appearance settings for the keyboard fairy. */
final class DictationAppearance {
 private static final String GLYPH_SKIN="bubbleGlyphSkin", REC_GAIN="bubbleRecordingGrowth";
 static final int DEFAULT_REC_GAIN=10, MAX_REC_GAIN=50;
 static int recordingGrowth(Context c){return clamp(readInt(prefs(c),REC_GAIN,factory(c).growth()),0,MAX_REC_GAIN);}
 static int grow(int size,int percent){return Math.round(size*(100+clamp(percent,0,MAX_REC_GAIN))/100f);}
 static int skin(Context c){return clamp(readInt(prefs(c),GLYPH_SKIN,factory(c).skin()),0,DictationFairyGlyph.skinCount()-1);}
 static final String PREFS="shadow_dictation";
 static final int DEFAULT_COLOR=0xffc5a3ff, DEFAULT_SIZE=54, MIN_SIZE=28, MAX_SIZE=76, MIN_HIT=48;
 static final int MIN_RISE=-144, MAX_RISE=240, KEYBOARD_PRESET_RISE=-72;
 static final int DEFAULT_INSET=4, MIN_INSET=0, MAX_INSET=40;
 static final int MIN_BRIGHTNESS=50, MAX_BRIGHTNESS=150, MIN_OPACITY=35;
 private static final String COLOR="bubbleColor", BRIGHT="bubbleBrightness", ALPHA="bubbleOpacity",
    SIZE="bubbleSizeDp", SIDE="bubbleSide", RISE="bubbleRiseDp", PIXELS="bubbleOffset", LOCK="bubblePositionLock", INSET="bubbleEdgeInsetDp";
 private static final int[] COLORS={DEFAULT_COLOR,0xfffc8fb4,0xfffda486,0xfff5cc7e,0xff9ce5a2,0xff75dddf,0xff93b8ff,0xfffff1f8};
 private static final String[] NAMES={"Лиловый","Розовый","Коралловый","Янтарный","Мятный","Бирюзовый","Небесный","Жемчужный"};
 private static final int BG=0xff251d34, FIELD=0xff352647, FG=0xfff7f0ff, MUTED=0xffc7b9d8;
 record Settings(int ink,int brightness,int opacity,int sizeDp,int side,int riseDp,boolean locked,int insetDp) {
  Settings(int ink,int brightness,int opacity,int sizeDp,int side,int riseDp,boolean locked){
   this(ink,brightness,opacity,sizeDp,side,riseDp,locked,DEFAULT_INSET);
  }
  Settings {
   if(!knownColor(ink))ink=DEFAULT_COLOR;
   brightness=clamp(brightness,MIN_BRIGHTNESS,MAX_BRIGHTNESS);
   opacity=clamp(opacity,MIN_OPACITY,100);
   sizeDp=clamp(sizeDp,MIN_SIZE,MAX_SIZE);
   side=side<=0?0:1;
   riseDp=clamp(riseDp,MIN_RISE,MAX_RISE);
   insetDp=clamp(insetDp,MIN_INSET,MAX_INSET);
  }
  int hitSizeDp(){return Math.max(MIN_HIT,sizeDp);}
  float alpha(){return opacity/100f;}
  int tint(int base){
   if(ink==DEFAULT_COLOR)return base;
   return Color.argb(Color.alpha(base),
    channel(Color.red(base)*Color.red(ink)/(float)Color.red(DEFAULT_COLOR)),
    channel(Color.green(base)*Color.green(ink)/(float)Color.green(DEFAULT_COLOR)),
    channel(Color.blue(base)*Color.blue(ink)/(float)Color.blue(DEFAULT_COLOR)));
  }
  int brighten(int color){
   if(brightness==100)return color;
   float f=brightness/100f;
   return Color.argb(Color.alpha(color),channel(Color.red(color)*f),channel(Color.green(color)*f),channel(Color.blue(color)*f));
  }
  RenderEffect faceEffect(){
   ColorMatrixColorFilter filter=faceColorFilter();
   return filter==null?null:RenderEffect.createColorFilterEffect(filter);
  }
  ColorMatrixColorFilter faceColorFilter(){
   if(brightness==100&&ink==DEFAULT_COLOR)return null;
   float f=brightness/100f;
   // Small tint shift keeps the skin, eyes and hair recognizable without idle chrome.
   float r=f*(0.68f+0.32f*Color.red(ink)/Color.red(DEFAULT_COLOR));
   float g=f*(0.68f+0.32f*Color.green(ink)/Color.green(DEFAULT_COLOR));
   float b=f*(0.68f+0.32f*Color.blue(ink)/Color.blue(DEFAULT_COLOR));
   return new ColorMatrixColorFilter(new float[]{
    r,0,0,0,0, 0,g,0,0,0, 0,0,b,0,0, 0,0,0,1,0
   });
  }
 }
 static Settings defaults(){return new Settings(DEFAULT_COLOR,100,100,DEFAULT_SIZE,1,0,false);}
 private static int clamp(int n,int min,int max){return Math.max(min,Math.min(max,n));}
 private static int channel(float f){return clamp(Math.round(f),0,255);}
 private static boolean knownColor(int color){for(int c:COLORS)if(color==c)return true;return false;}
 static boolean isAppearanceKey(String key){
  return GLYPH_SKIN.equals(key)||REC_GAIN.equals(key)||COLOR.equals(key)||BRIGHT.equals(key)||ALPHA.equals(key)||SIZE.equals(key)
    ||SIDE.equals(key)||RISE.equals(key)||PIXELS.equals(key)||LOCK.equals(key)||INSET.equals(key);
 }
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREFS,Context.MODE_PRIVATE);}
 private static int readInt(SharedPreferences p,String key,int fallback){
  try{return p.getInt(key,fallback);}catch(ClassCastException invalid){return fallback;}
 }
 private static boolean readLock(SharedPreferences p){
  try{return p.getBoolean(LOCK,false);}catch(ClassCastException invalid){return false;}
 }
 static int legacyRiseDp(int offsetPixels,float density){
  if(offsetPixels>=0||density<=0||!Float.isFinite(density))return 0;
  return clamp(Math.round(-(float)offsetPixels/density),0,MAX_RISE);
 }
 static Settings load(Context c){
  SharedPreferences p=prefs(c);
  Settings d=factory(c).fairy();
  int oldRise=p.contains(PIXELS)?legacyRiseDp(readInt(p,PIXELS,0),c.getResources().getDisplayMetrics().density):d.riseDp();
  return new Settings(readInt(p,COLOR,d.ink()),readInt(p,BRIGHT,d.brightness()),readInt(p,ALPHA,d.opacity()),
    readInt(p,SIZE,d.sizeDp()),readInt(p,SIDE,d.side()),readInt(p,RISE,oldRise),readLock(p),readInt(p,INSET,d.insetDp()));
 }
 private static final String FACTORY_BASELINE="keyboardAppearanceFactoryBaseline";
 private static final FairyAppearanceProfile.Values LEGACY_BASELINE=new FairyAppearanceProfile.Values(
    defaults(),DictationFairyGlyph.CLASSIC,DEFAULT_REC_GAIN,KeyboardButtonAppearance.defaults());
 static synchronized FairyAppearanceProfile.Values factory(Context c){
  SharedPreferences p=prefs(c);
  int cohort=readInt(p,FACTORY_BASELINE,-1);
  if(cohort<0){
   cohort=0;
   try{
    var info=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
    // A store/adb update retains firstInstallTime but changes lastUpdateTime.
    // A freshly installed app with restored appearance data is not a clean slate.
    boolean hasExisting=p.getAll().keySet().stream().anyMatch(k->isAppearanceKey(k)||KeyboardButtonAppearance.isKey(k));
    if(usesFactoryV1(info.firstInstallTime,info.lastUpdateTime,hasExisting))cohort=1;
   }catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
   p.edit().putInt(FACTORY_BASELINE,cohort).apply();
  }
  return cohort==1?FairyAppearanceProfile.factoryV1(c,LEGACY_BASELINE):LEGACY_BASELINE;
 }
 static boolean usesFactoryV1(long firstInstall,long lastUpdate,boolean hasExistingAppearance){
  return firstInstall>0&&firstInstall==lastUpdate&&!hasExistingAppearance;
 }
 static void savePosition(Context c,int side,int riseDp){
  prefs(c).edit().putInt(SIDE,side<=0?0:1).putInt(RISE,clamp(riseDp,MIN_RISE,MAX_RISE)).remove(PIXELS).apply();
 }
 static void savePosition(Context c,int side,int riseDp,int insetDp){
  prefs(c).edit().putInt(SIDE,side<=0?0:1).putInt(RISE,clamp(riseDp,MIN_RISE,MAX_RISE))
    .putInt(INSET,clamp(insetDp,MIN_INSET,MAX_INSET)).remove(PIXELS).apply();
 }
 private static void save(Context c,Settings s,int skin,int gain,KeyboardButtonAppearance.Settings buttons){
    ShadowIdentity.seedLegacyFairy(c);
  Settings prior=load(c);int oldSkin=skin(c);
   var editor=prefs(c).edit().putInt(GLYPH_SKIN,skin).putInt(REC_GAIN,gain).putInt(COLOR,s.ink()).putInt(BRIGHT,s.brightness()).putInt(ALPHA,s.opacity())
     .putInt(SIZE,s.sizeDp()).putInt(SIDE,s.side()).putInt(RISE,s.riseDp()).putBoolean(LOCK,s.locked()).putInt(INSET,s.insetDp())
     .remove(PIXELS);
   KeyboardButtonAppearance.put(editor,buttons);editor.apply();
  if(oldSkin!=skin||prior.ink()!=s.ink()||prior.brightness()!=s.brightness())ShadowWidget.refreshFollowingAppearance(c);
 }
 private static final int PROFILE_EXPORT=7731, PROFILE_IMPORT=7732;
 private static java.lang.ref.WeakReference<Editor> activeEditor=new java.lang.ref.WeakReference<>(null);
 static void show(Activity a){Editor editor=new Editor(a);activeEditor=new java.lang.ref.WeakReference<>(editor);editor.show();}
 static boolean onProfileResult(Activity activity,int request,int result,Intent data){
  if(request!=PROFILE_EXPORT&&request!=PROFILE_IMPORT)return false;
  Editor editor=activeEditor.get();
  if(editor!=null&&editor.activity==activity&&editor.isShowing())editor.profileResult(request,result,data);
  return true;
 }

 private static final class Editor extends Dialog {
  final Activity activity;
  private boolean profileBusy;
  private TextView profileStatus;
  private FairyAppearanceProfile.Values exportSnapshot;
  private Mock preview;
  private final Button[] swatches=new Button[COLORS.length], sides=new Button[2], heights=new Button[4];
  private static final int[] HEIGHTS={0,KEYBOARD_PRESET_RISE,56,128};
  private SeekBar bright,opacity,size,edge,vertical,gain;
  private TextView brightText,opacityText,sizeText,positionText,edgeText,gainText;
  private Switch lock;
   private Settings draft;
   private KeyboardButtonAppearance.Settings buttonDraft;
   private final SeekBar[] buttonSliders=new SeekBar[4];
   private final TextView[] buttonTitles=new TextView[4];
   private final String[] buttonLabels={"Непрозрачность кнопок","Затемнение стекла","Матовость стекла","Размер кнопок"};
   private final int[] buttonMins={KeyboardButtonAppearance.MIN_OPACITY,0,0,KeyboardButtonAppearance.MIN_SIZE};
  private boolean rebinding,previewRecording; private int draftSkin,draftGain;
  private final Button[] skins=new Button[DictationFairyGlyph.skinCount()];
  Editor(Activity a){super(a);activity=a;draft=load(a);buttonDraft=KeyboardButtonAppearance.load(a);draftSkin=skin(a);draftGain=recordingGrowth(a);}
  int dp(int n){return Math.round(getContext().getResources().getDisplayMetrics().density*n);}
  @Override protected void onCreate(Bundle state){
   super.onCreate(state);requestWindowFeature(Window.FEATURE_NO_TITLE);
   LinearLayout shell=col();shell.setBackground(round(BG,22,0xff503e64));
   shell.setPadding(dp(16),dp(10),dp(16),dp(10));
   // On a regular phone keep the preview visible while any slider is moved.
   // In a short landscape/fold window, let the header and preview scroll too.
   boolean pin=getContext().getResources().getConfiguration().screenHeightDp>=520;
   ScrollView scroll=new ScrollView(getContext());
   scroll.setClipToPadding(false);scroll.setFillViewport(false);
   LinearLayout content=col();content.setPadding(dp(2),dp(2),dp(2),dp(8));scroll.addView(content);
   LinearLayout header=pin?col():content;
   if(pin){header.setPadding(dp(2),dp(2),dp(2),dp(4));shell.addView(header);}
   shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
   TextView title=label("Внешний вид феи",23,FG);title.setTypeface(null,Typeface.BOLD);title.setAccessibilityHeading(true);header.addView(title);
   TextView help=label("Предпросмотр. Микрофон не включается.",13,MUTED);help.setPadding(0,dp(4),0,dp(8));header.addView(help);
   preview=new Mock(getContext());header.addView(preview,new LinearLayout.LayoutParams(-1,dp(148)));

   heading(content,"Стиль феечки");

   for(int row=0;row<(skins.length+1)/2;row++){
    LinearLayout skinRow=new LinearLayout(getContext());content.addView(skinRow);
    for(int col=0;col<2;col++){
     int index=row*2+col;
     if(index>=skins.length){skinRow.addView(new View(getContext()),cell());break;}
     final int skin=index==0?DictationFairyGlyph.CLASSIC:index-1;
     Button b=chip(DictationFairyGlyph.skinLabel(skin));skins[skin]=b;skinRow.addView(b,cell());
     b.setOnClickListener(v->{draftSkin=skin;set(draft);});
    }
   }
   Button tryRecording=chip("Показать запись");
   content.addView(tryRecording);
   tryRecording.setOnClickListener(v->{
    previewRecording=!previewRecording;
    preview.recording(previewRecording);set(draft);
    tryRecording.setText(previewRecording?"Показать покой":"Показать запись");
   });
   heading(content,"Цвет");
   for(int row=0;row<2;row++){
    LinearLayout group=new LinearLayout(getContext());content.addView(group);
    for(int col=0;col<4;col++){
     int i=row*4+col;
     Button b=chip("●");swatches[i]=b;b.setTextSize(25);b.setContentDescription(NAMES[i]);
     group.addView(b,cell());
     b.setOnClickListener(v->set(new Settings(COLORS[i],draft.brightness(),draft.opacity(),draft.sizeDp(),draft.side(),draft.riseDp(),draft.locked(),draft.insetDp())));
    }
   }
   brightText=heading(content,"Яркость");
   bright=slider(content,"Яркость",MIN_BRIGHTNESS,MAX_BRIGHTNESS,n->new Settings(draft.ink(),n,draft.opacity(),draft.sizeDp(),draft.side(),draft.riseDp(),draft.locked(),draft.insetDp()));
   opacityText=heading(content,"Непрозрачность");
   content.addView(label("Прозрачность только самой Феечки. Кнопки настраиваются отдельно ниже.",13,MUTED));
   opacity=slider(content,"Непрозрачность",MIN_OPACITY,100,n->new Settings(draft.ink(),draft.brightness(),n,draft.sizeDp(),draft.side(),draft.riseDp(),draft.locked(),draft.insetDp()));
   sizeText=heading(content,"Размер");
   size=slider(content,"Размер",MIN_SIZE,MAX_SIZE,n->new Settings(draft.ink(),draft.brightness(),draft.opacity(),n,draft.side(),draft.riseDp(),draft.locked(),draft.insetDp()));
   gainText=heading(content,"Увеличение при записи");
   gain=slider(content,"Увеличение при записи",0,MAX_REC_GAIN,n->{draftGain=n;return draft;});
   heading(content,"Кнопки рядом с феей");
   String[] notes={"Меняет прозрачность кнопки целиком, вместе со значком.",
     "Делает стекло темнее, не меняя размеры и цвет самой Феечки.",
     "При высокой матовости текст клавиатуры слабее виден сквозь стекло.",
     "Меняет стекло и иконки. Зона нажатия не сжимается меньше 48."};
   for(int i=0;i<buttonSliders.length;i++){
    final int index=i;buttonTitles[i]=heading(content,buttonLabels[i]);
    content.addView(label(notes[i],13,MUTED));
    int max=i==3?KeyboardButtonAppearance.MAX_SIZE:100;
    buttonSliders[i]=slider(content,buttonLabels[i],buttonMins[i],max,n->{
     setButtonValue(index,n);return draft;
    });
   }
   heading(content,"Сторона");
   LinearLayout sideRow=new LinearLayout(getContext());content.addView(sideRow);
   String[] sideLabels={"Слева","Справа"};
   for(int i=0;i<2;i++){
    final int side=i;
    Button b=chip(sideLabels[i]);sides[i]=b;sideRow.addView(b,cell());
    b.setOnClickListener(v->set(new Settings(draft.ink(),draft.brightness(),draft.opacity(),draft.sizeDp(),side,draft.riseDp(),draft.locked(),draft.insetDp())));
   }
   edgeText=heading(content,"Отступ от края");
   edge=slider(content,"Отступ от края",MIN_INSET,MAX_INSET,n->new Settings(draft.ink(),draft.brightness(),
    draft.opacity(),draft.sizeDp(),draft.side(),draft.riseDp(),draft.locked(),n));
   positionText=heading(content,"Высота");
   String[] heightLabels={"У клавиатуры","На панели клавиатуры","Чуть выше","Высоко"};
   for(int row=0;row<2;row++){
    LinearLayout heightRow=new LinearLayout(getContext());content.addView(heightRow);
    for(int col=0;col<2;col++){
     int i=row*2+col, rise=HEIGHTS[i];
     Button b=chip(heightLabels[i]);heights[i]=b;heightRow.addView(b,cell());
     b.setOnClickListener(v->set(atRise(rise)));
    }
   }
   vertical=slider(content,"Высота над клавиатурой",MIN_RISE,MAX_RISE,this::atRise);
   LinearLayout stepRow=new LinearLayout(getContext());content.addView(stepRow);
   Button lower=chip("Ниже −4"),higher=chip("Выше +4");
   lower.setContentDescription("Опустить на 4");higher.setContentDescription("Поднять на 4");
   stepRow.addView(lower,cell());stepRow.addView(higher,cell());
   lower.setOnClickListener(v->set(atRise(draft.riseDp()-4)));
   higher.setOnClickListener(v->set(atRise(draft.riseDp()+4)));
   lock=new Switch(getContext());lock.setText("Зафиксировать положение");lock.setTextColor(FG);lock.setMinHeight(dp(52));content.addView(lock);
   lock.setOnCheckedChangeListener((b,on)->{if(!rebinding)set(new Settings(draft.ink(),draft.brightness(),draft.opacity(),draft.sizeDp(),draft.side(),draft.riseDp(),on,draft.insetDp()));});
   content.addView(label("Без фиксации фею можно перетаскивать над клавиатурой.",13,MUTED));
   Button reset=chip("Вернуть по умолчанию");
   LinearLayout.LayoutParams resetLp=new LinearLayout.LayoutParams(-1,-2);resetLp.topMargin=dp(8);content.addView(reset,resetLp);
   reset.setOnClickListener(v->{
    var base=factory(activity);
    draftSkin=base.skin();draftGain=base.growth();buttonDraft=base.buttons();set(base.fairy());
   });
   heading(content,"Перенос настроек");
   content.addView(label("Файл JSON хранит только внешний вид, положение феечки и оформление соседних кнопок. Можно отправить его как файл. Загрузка меняет только предпросмотр до нажатия «Сохранить».",13,MUTED));
   LinearLayout profileRow=new LinearLayout(getContext());content.addView(profileRow);
   Button exportProfile=chip("Выгрузить профиль"),importProfile=chip("Загрузить профиль");
   profileRow.addView(exportProfile,cell());profileRow.addView(importProfile,cell());
   exportProfile.setOnClickListener(v->pickProfile(true));importProfile.setOnClickListener(v->pickProfile(false));
   profileStatus=label("Выгружаются значения из предпросмотра.",13,MUTED);
   profileStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);content.addView(profileStatus);
   LinearLayout footer=new LinearLayout(getContext());footer.setPadding(0,dp(4),0,0);shell.addView(footer);
   Button cancel=chip("Отмена");footer.addView(cancel,cell());cancel.setOnClickListener(v->dismiss());
   Button apply=chip("Сохранить");apply.setTextColor(0xff291639);apply.setBackground(round(0xffe6ceff,13,0));footer.addView(apply,cell());
   apply.setOnClickListener(v->{save(activity,draft,draftSkin,draftGain,buttonDraft);dismiss();});
   setContentView(shell);
   set(draft);
  }
  private void pickProfile(boolean write){
   if(profileBusy)return;
   try{
    profileBusy=true;
    exportSnapshot=write?new FairyAppearanceProfile.Values(draft,draftSkin,draftGain,buttonDraft):null;
    Intent file=new Intent(write?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
    file.addCategory(Intent.CATEGORY_OPENABLE);
    file.setType(write?"application/json":"*/*");
    if(write)file.putExtra(Intent.EXTRA_TITLE,"eva-fairy-appearance.json");
    activity.startActivityForResult(file,write?PROFILE_EXPORT:PROFILE_IMPORT);
   }catch(RuntimeException e){profileBusy=false;exportSnapshot=null;profileStatus.setText("Не удалось открыть выбор файла.");}
  }
  private void profileResult(int request,int result,Intent data){
   if(!profileBusy)return;
   if(result!=Activity.RESULT_OK||data==null||data.getData()==null){
    profileBusy=false;exportSnapshot=null;return;
   }
   boolean write=request==PROFILE_EXPORT;
   var snapshot=exportSnapshot;exportSnapshot=null;
   var uri=data.getData();
   var resolver=activity.getContentResolver();
   profileStatus.setText(write?"Сохраняю файл…":"Проверяю файл…");
   new Thread(()->{
    FairyAppearanceProfile.Values imported=null;
    String status;
    try{
     if(write){
      byte[] bytes=FairyAppearanceProfile.encode(snapshot);
      try(var out=resolver.openOutputStream(uri,"wt")){
       if(out==null)throw new java.io.IOException("No output");
       out.write(bytes);
      }
      status="Файл настроек сохранён.";
     }else{
      try(var in=resolver.openInputStream(uri)){imported=FairyAppearanceProfile.read(in);}
      status="Профиль загружен в предпросмотр. Нажмите «Сохранить», чтобы применить.";
     }
    }catch(Exception e){
     status=write?"Не удалось записать файл.":"Не удалось загрузить профиль: файл недоступен, повреждён или не поддерживается.";
    }
    var values=imported;
    String message=status;
    activity.runOnUiThread(()->{
     profileBusy=false;
     if(!isShowing())return;
     if(values!=null){
      draftSkin=values.skin();draftGain=values.growth();buttonDraft=values.buttons();set(values.fairy());
     }
     profileStatus.setText(message);
    });
   },"fairy-appearance-profile").start();
  }
  @Override protected void onStart(){
   super.onStart();Window w=getWindow();if(w==null)return;
   w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(Gravity.CENTER);
   View decor=activity.getWindow().getDecorView();
   int width=decor.getWidth()>0?decor.getWidth():getContext().getResources().getDisplayMetrics().widthPixels;
   int height=decor.getHeight()>0?decor.getHeight():getContext().getResources().getDisplayMetrics().heightPixels;
   w.setLayout(Math.min(dp(448),Math.max(dp(210),width-dp(20))),Math.min(dp(760),Math.max(dp(160),height-dp(90))));
  }
  private LinearLayout col(){LinearLayout l=new LinearLayout(getContext());l.setOrientation(LinearLayout.VERTICAL);return l;}
  private LinearLayout.LayoutParams cell(){
   LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),dp(2),dp(2),dp(2));return p;
  }
  private TextView label(String t,int sp,int color){TextView v=new TextView(getContext());v.setText(t);v.setTextColor(color);v.setTextSize(sp);return v;}
  private TextView heading(LinearLayout parent,String name){
   TextView v=label(name,16,FG);v.setTypeface(null,Typeface.BOLD);v.setPadding(0,dp(10),0,dp(2));parent.addView(v);return v;
  }
  private Button chip(String text){
   Button b=new Button(getContext());b.setText(text);b.setTextSize(14);b.setAllCaps(false);b.setTextColor(FG);
   b.setPadding(dp(5),dp(5),dp(5),dp(5));b.setMinimumWidth(0);b.setMinWidth(0);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
   b.setBackground(round(FIELD,13,0));return b;
  }
  private GradientDrawable round(int fill,int radius,int border){
   GradientDrawable bg=new GradientDrawable();bg.setColor(fill);bg.setCornerRadius(dp(radius));if(border!=0)bg.setStroke(dp(1),border);return bg;
  }
  private Settings atRise(int n){
   return new Settings(draft.ink(),draft.brightness(),draft.opacity(),draft.sizeDp(),draft.side(),n,draft.locked(),draft.insetDp());
  }
  private SeekBar slider(LinearLayout parent,String title,int min,int max,java.util.function.IntFunction<Settings> update){
   SeekBar s=new SeekBar(getContext());s.setMax(max-min);s.setKeyProgressIncrement(1);s.setContentDescription(title);s.setMinimumHeight(dp(48));
   s.setThumbTintList(ColorStateList.valueOf(0xffe6ceff));s.setProgressTintList(ColorStateList.valueOf(0xffc5a3ff));
   parent.addView(s,new LinearLayout.LayoutParams(-1,dp(48)));
   s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    @Override public void onStartTrackingTouch(SeekBar bar){}
    @Override public void onStopTrackingTouch(SeekBar bar){}
    @Override public void onProgressChanged(SeekBar bar,int value,boolean user){if(user&&!rebinding)set(update.apply(min+value));}
   });
   return s;
  }
  private void applySelected(Button b,boolean selected){
   b.setSelected(selected);b.setStateDescription(selected?"Выбрано":null);
   b.setBackground(round(selected?0xff51396d:FIELD,13,selected?0xffe6ceff:0));
  }
   private void setButtonValue(int index,int value){
    var a=buttonDraft;
    int[] n={a.opacity(),a.shade(),a.matte(),a.size()};n[index]=value;
    buttonDraft=new KeyboardButtonAppearance.Settings(n[0],n[1],n[2],n[3]);
   }
   private void set(Settings s){
    draft=s;rebinding=true;
    var a=buttonDraft;int[] current={a.opacity(),a.shade(),a.matte(),a.size()};
    for(int i=0;i<current.length;i++){
     buttonTitles[i].setText(buttonLabels[i]+": "+current[i]+"%");
     buttonSliders[i].setProgress(current[i]-buttonMins[i]);
     buttonSliders[i].setStateDescription(current[i]+" процентов");
    }
    preview.bind(s,draftSkin,previewRecording?draftGain:0,a); for(int i=0;i<skins.length;i++)applySelected(skins[i],i==draftSkin);
   for(int i=0;i<swatches.length;i++){applySelected(swatches[i],COLORS[i]==s.ink());swatches[i].setTextColor(COLORS[i]);}
   for(int i=0;i<sides.length;i++)applySelected(sides[i],i==s.side());
   for(int i=0;i<heights.length;i++)applySelected(heights[i],HEIGHTS[i]==s.riseDp());
   String shift=s.riseDp()==0?"У клавиатуры":s.riseDp()==KEYBOARD_PRESET_RISE?"На панели клавиатуры":
    (s.riseDp()>0?"Выше на ":"Ниже на ")+Math.abs(s.riseDp());
   positionText.setText("Высота: "+shift);vertical.setProgress(s.riseDp()-MIN_RISE);vertical.setStateDescription(shift);
   edgeText.setText("Отступ от края: "+s.insetDp());edge.setProgress(s.insetDp()-MIN_INSET);edge.setStateDescription(String.valueOf(s.insetDp()));
   brightText.setText("Яркость: "+s.brightness()+"%");bright.setProgress(s.brightness()-MIN_BRIGHTNESS);bright.setStateDescription(s.brightness()+" процентов");
   opacityText.setText("Непрозрачность: "+s.opacity()+"%");opacity.setProgress(s.opacity()-MIN_OPACITY);opacity.setStateDescription(s.opacity()+" процентов");
   sizeText.setText("Размер: "+s.sizeDp());size.setProgress(s.sizeDp()-MIN_SIZE);size.setStateDescription(String.valueOf(s.sizeDp()));
   gainText.setText("Увеличение при записи: +"+draftGain+"%");gain.setProgress(draftGain);gain.setStateDescription(draftGain+" процентов");
   lock.setChecked(s.locked());rebinding=false;
  }
  private final class Mock extends FrameLayout {
   private final DictationFairyGlyph face;
   private final FrameLayout bubble;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private KeyboardButtonAppearance.Settings mockButtons;
    private DictationGlass mockGlass;
    private int mockSide;
    Mock(Context c){
    super(c);setWillNotDraw(false);setBackground(round(0xff181321,14,0xff49385a));
    setContentDescription("Предпросмотр феи над клавиатурой");setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    bubble=new FrameLayout(c);face=new DictationFairyGlyph(c);face.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    bubble.addView(face,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
    addView(bubble);
   }
   void recording(boolean on){face.awake(on);face.listening(on);}
   void bind(Settings s,int skin,int growth,KeyboardButtonAppearance.Settings a){
     mockButtons=a;mockSide=s.side();
     mockGlass=a.pill(getResources().getDisplayMetrics().density,true);
     mockGlass.setAlpha(Math.round(a.alpha()*255));invalidate();
    int size=dp(grow(s.sizeDp(),growth)),hit=dp(grow(s.hitSizeDp(),growth));
    int gravity=Gravity.BOTTOM|(s.side()==0?Gravity.LEFT:Gravity.RIGHT);
    LayoutParams place=new LayoutParams(hit+dp(6),hit+dp(4),gravity);
    place.leftMargin=place.rightMargin=dp(6)+dp(s.insetDp());
    float lift=s.riseDp()<0?40f*s.riseDp()/-MIN_RISE:15f*s.riseDp()/MAX_RISE;
    place.bottomMargin=dp(43)+dp(Math.round(lift));bubble.setLayoutParams(place);
    face.setLayoutParams(new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
    bubble.setAlpha(s.alpha());face.style(s,skin);
   }
   @Override protected void onDraw(Canvas c){
    super.onDraw(c);float left=dp(9),right=getWidth()-left,top=getHeight()-dp(38),step=(right-left)/10;
    p.setColor(0xff30263d);c.drawRoundRect(left,top,right,getHeight()-dp(6),dp(8),dp(8),p);
    p.setColor(0xff635272);
    for(int row=0;row<2;row++)for(int col=0;col<10;col++){
     float x=left+dp(3)+col*step,y=top+dp(5)+row*dp(12);
      if(step>dp(6))c.drawRoundRect(x,y,x+step-dp(6),y+dp(7),dp(2),dp(2),p);
     }
     if(mockButtons!=null&&bubble.getWidth()>0){
      int w=dp(mockButtons.scaled(68)),h=dp(mockButtons.scaled(34));
      int x=mockSide==0?bubble.getRight()+dp(5):bubble.getLeft()-w-dp(5);
      x=Math.max(dp(8),Math.min(getWidth()-w-dp(8),x));
      int y=(bubble.getTop()+bubble.getBottom()-h)/2;
      p.setTextSize(dp(12));p.setTextAlign(Paint.Align.CENTER);p.setColor(0xff847891);
      c.drawText("Панель клавиатуры",x+w/2f,y+h*.64f,p);
      mockGlass.setBounds(x,y,x+w,y+h);mockGlass.draw(c);
      p.setTextSize(dp(mockButtons.scaled(17)));p.setColor(0xfffcf5ff);
      p.setAlpha(Math.round(mockButtons.alpha()*255));c.drawText("•••  ×",x+w/2f,y+h*.68f,p);
      p.setTextAlign(Paint.Align.LEFT);
     }
    }
  }
 }
}


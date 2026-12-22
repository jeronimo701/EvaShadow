package ru.nanospora.evashadow2;
import android.Manifest;
import android.app.*;
import android.app.role.RoleManager;
import android.content.*;
import android.content.pm.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.media.*;
import android.os.*;
import android.provider.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

public class MainActivity extends Activity {
 private boolean compactWidget(){return this instanceof WidgetAssistantActivity;}
 private boolean widgetUnlocked(){
  var keyguard=getSystemService(KeyguardManager.class);
  return keyguard!=null&&!keyguard.isKeyguardLocked()&&!keyguard.isDeviceLocked();
 }
 static final int MIC=3, ROLE=4, PACK=5, DICT_MIC=6, ACCESS_MIC=7;
 private static final int SETUP_PERMISSION=760;
  private static final String SETUP_STAGE="quickSetupStageV2";
  private static final String[] SETUP_TITLES={"Офлайн-распознавание","Разрешения Android","Феечка у клавиатуры"};
 private record SetupPermission(String permission,String label,String purpose) {}
 private static final List<SetupPermission> SETUP_PERMISSIONS=List.of(
  new SetupPermission(Manifest.permission.RECORD_AUDIO,"микрофон","запись диктовки и команд"),
  new SetupPermission(Manifest.permission.READ_CONTACTS,"контакты","поиск номера по имени для звонка или SMS"),
  new SetupPermission(Manifest.permission.POST_NOTIFICATIONS,"уведомления","индикатор фоновой диктовки и загрузки модели")
 );
 static final int BG=0xff171321, FG=0xfff7f0ff, MUTED=0xffc7b9d8, ACCENT=0xffe6ceff;
 private final ExecutorService io=Executors.newSingleThreadExecutor();
 private final AtomicInteger generation=new AtomicInteger();
 private volatile Voice current;
 private Voice pressStarted,pressExisting;
 private long pressedAt;
 private int pointer=-1;
 private LocalSpeech speech;
 private AppAliases aliases;
 private LearnedCommands learnedCommands;
 private OfflineVoice voice;
 private Button voiceButton;
 private Runnable refreshVoiceOptions;
 private final ExecutorService network=Executors.newSingleThreadExecutor();
 private int weatherTicket;
 private LinearLayout weatherChat,statusReply,onlineChat;
 private OnlineSearchPanel onlinePanel;
 private android.graphics.Rect lastDockPane,lastSplitOnlinePane;
 private Voice weatherVoice;
 private boolean weatherLoading;
 private ShadowAvatar face;
 private FrameLayout fairyPortrait, fairyReplyPortrait;
 private ShadowAvatar fairyReplyDefault;
 private TextView assistantTitle;
 private boolean settingsFromChat;
 private ShadowDeck deck;
 private AppTypography typography;
 private Button typographyButton, tabMotionButton, tabSpeedButton;
 private boolean closeChatSettingsOnResume;
 private final ShadowTabs.Swipe tabSwipe=new ShadowTabs.Swipe();
 private TalkButton mic;
 private Button install, cancel, modelSwitch, download, cancelDownload;
 private ProgressBar progress;
 private LinearLayout composer,composerRow,composerDraft;
 private boolean preparing;
 private final Handler ui=new Handler(Looper.getMainLooper());
 private final Runnable monitor=new Runnable(){@Override public void run(){if(active){pollDownload();ui.postDelayed(this,850);}}};
 private ModelDownload transfer;
 private LocalSpeech.Model chosen=ModelOnboarding.RECOMMENDED, firstModel=ModelOnboarding.RECOMMENDED, importModel;
 private boolean activeModelSelected;
 private Button firstModelPicker;
 private EditText input;
 private TextView status,model;
 private boolean active;
 private static final String TALK="Говорить";
 private static final int PANEL=0xff251d34, SOFT=0xffae8bd8, CTA=0xffe7ccff, CTA_TEXT=0xff2b1640;
 private FrameLayout pages;
 private ScrollView homePage,controlsPage,settingsPage;
 private LinearLayout homeContent,homeControls;
 private View homeAir;
 private Button flexButton;
 private ShadowFlex flex;
 private ShadowFlex.Mode flexMode=ShadowFlex.Mode.AUTO;
 private ShadowFlex.Fold fold;
 private boolean splitHome;
 private final Runnable flexLayout=this::applyFlexLayout;
 private enum SettingsSection {
  DICTATION("Диктовка"), KEYBOARD("Кнопки у клавиатуры"), MODELS("Модели и голос"),
  LOOK("Оформление и экран"), COMMANDS("Команды и поиск"), ACCESS("Разрешения и помощь");
  final String title;
  SettingsSection(String title){this.title=title;}
 }
 private final EnumMap<SettingsSection,LinearLayout> settingsSections=new EnumMap<>(SettingsSection.class);
 private SettingsSection settingsSection;
 private LinearLayout settingsBody,settingsHub;
 private TextView settingsTitle,settingsNote,downloadModelHint;
 private Button settingsEntry,settingsDownload,sendText,keyboardToggleShortcut,chatModelButton,keyboardModelButton,bagModelButton;
 private final SharedPreferences.OnSharedPreferenceChangeListener quickSettingsListener=(prefs,key)->refreshKeyboardShortcuts();
 private boolean settingsOpen,whisperConfirm;
 private WidgetLaunchGate.Action widgetAction;
 private TextView widgetDictationHint;
 private Dialog firstSetup;
 private CheckBox commandPrivacySetting;
 private TextView setupModelDetail,setupKeyboardState,setupTransferStatus,setupAssistantState;
 private ProgressBar setupTransferProgress;
 private Button setupTransferCancel;
 private String modelTransferStatus="";
 private int modelTransferPercent=-1;
 private boolean modelTransferBusy;
 private Button setupModelAction,setupKeyboard,setupNext,setupBack;
  private final LinearLayout[] setupPanels=new LinearLayout[3];
  private TextView setupStepTitle,setupMicState,setupContactState,setupNotificationState;
  private CheckBox setupContacts,setupNotifications;
  private ScrollView setupScroll;
  private int setupStep;
  private List<SetupPermission> setupRequests=List.of();
 private Button setupAllPermissions;
 private TextView setupPermissionStatus;
 private int setupPermissionIndex=-1;
 private String setupPermissionMessage="";
 private WidgetDictationDraft widgetDraft;
 private int dp(int x){return Math.round(getResources().getDisplayMetrics().density*x);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);speech=new LocalSpeech(getApplicationContext());transfer=new ModelDownload(this);aliases=new AppAliases(this);
  LocalSpeech.Model activeModel=storedActiveModel();
  activeModelSelected=activeModel!=null;
  if(activeModelSelected){chosen=activeModel;persistActiveModel(chosen);}
  else{var fromBag=speech.bagDefault();if(fromBag!=null){chosen=fromBag;activeModelSelected=true;}}
  firstModel=ModelOnboarding.initialChoice(b==null?null:ModelOnboarding.read(b.getString("firstModel")),speech::ready);
  if(b!=null)importModel=ModelOnboarding.read(b.getString("importModel"));
  getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
  getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
  pages=new FrameLayout(this);pages.setBackground(EvaGlass.background());
  if(compactWidget()){pages.setBackground(bubble(BG,24));pages.setClipToOutline(true);}
  homePage=page();controlsPage=page();settingsPage=page();
  controlsPage.setVisibility(View.GONE);
  LinearLayout home=homeContent=pageContent(homePage);
  LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
  if(compactWidget())home.addView(header,new LinearLayout.LayoutParams(-1,-2));
  TextView title=assistantTitle=label(ShadowIdentity.assistantName(this),26,FG);setTitle(ShadowBranding.name(this));title.setTypeface(null,Typeface.BOLD);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  settingsEntry=button(header,"⚙",this::openSettingsAnimated);
  settingsEntry.setContentDescription("Настройки");settingsEntry.setTextSize(26);settingsEntry.setPadding(0,0,0,0);
  settingsEntry.setLayoutParams(new LinearLayout.LayoutParams(dp(48),dp(48)));
  if(!compactWidget())ShadowDeck.headerAction(this,settingsEntry);
  if(compactWidget()){
   title.setTextSize(19);
   settingsEntry.setText("×");settingsEntry.setContentDescription("Закрыть быстрый диалог");
   settingsEntry.setOnClickListener(v->finishAndRemoveTask());
   settingsEntry.setLayoutParams(new LinearLayout.LayoutParams(dp(46),dp(44)));
  }

  int portraitDp=portraitSize(getResources().getConfiguration());
  face=new ShadowAvatar(this,true);
  LinearLayout.LayoutParams portrait=new LinearLayout.LayoutParams(dp(portraitDp),dp(portraitDp));
  portrait.gravity=Gravity.CENTER_HORIZONTAL;portrait.topMargin=dp(12);portrait.bottomMargin=dp(6);
  face.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  fairyPortrait=new FrameLayout(this);home.addView(fairyPortrait,portrait);refreshIdentity();
  TextView mode=label("МИКРОПОМОЩНИЦА",12,SOFT);mode.setLetterSpacing(0.10f);mode.setGravity(Gravity.CENTER);
  home.addView(mode,new LinearLayout.LayoutParams(-1,-2));
  if(compactWidget()){fairyPortrait.setVisibility(View.GONE);mode.setVisibility(View.GONE);}
  status=label(modelReady()?"Микрофон выключен. Нажми или удерживай кнопку микрофона.":"Для голоса выбери модель. Текстовые команды уже работают.",16,FG);
  status.setGravity(Gravity.CENTER);status.setPadding(dp(8),dp(12),dp(8),dp(8));
  status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  statusReply=new LinearLayout(this);statusReply.setGravity(Gravity.TOP);
  statusReply.setPadding(0,dp(10),0,dp(6));
  var statusAvatar=fairyReplyDefault=new ShadowAvatar(this,false);
  statusAvatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  var avatarParams=new LinearLayout.LayoutParams(dp(40),dp(40));avatarParams.rightMargin=dp(8);
  fairyReplyPortrait=new FrameLayout(this);statusReply.addView(fairyReplyPortrait,avatarParams);refreshIdentity();
  status.setBackground(EvaGlass.pane(this,18,false));status.setGravity(Gravity.START);
  status.setPadding(dp(14),dp(11),dp(14),dp(12));status.setLineSpacing(dp(3),1f);
  statusReply.addView(status,new LinearLayout.LayoutParams(0,-2,1));
  home.addView(statusReply,new LinearLayout.LayoutParams(-1,-2));
  weatherChat=new LinearLayout(this);
  weatherChat.setOrientation(LinearLayout.VERTICAL);weatherChat.setVisibility(View.GONE);
  home.addView(weatherChat,new LinearLayout.LayoutParams(-1,-2));
  onlineChat=new LinearLayout(this);
  onlineChat.setOrientation(LinearLayout.VERTICAL);onlineChat.setVisibility(View.GONE);
  onlineChat.setClickable(true);
  homeAir=new View(this);home.addView(homeAir,new LinearLayout.LayoutParams(-1,dp(9),1));
  if(compactWidget())homeAir.setVisibility(View.GONE);
  homeControls=new LinearLayout(this);homeControls.setOrientation(LinearLayout.VERTICAL);
  home.addView(homeControls,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout controls=homeControls;
  model=label("",15,MUTED);model.setGravity(Gravity.CENTER);model.setPadding(dp(8),dp(4),dp(8),dp(7));controls.addView(model);
  firstModelPicker=button(controls,"Выбрать офлайн-модель ▾",this::pickFirstModel);
  download=button(controls,"Скачать модель",this::confirmDownload);primary(download,74);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);
  progress.setProgressTintList(ColorStateList.valueOf(ACCENT));
  progress.setProgressBackgroundTintList(ColorStateList.valueOf(0xff3f2d53));
  progress.setContentDescription("Загрузка модели");
  controls.addView(progress,new LinearLayout.LayoutParams(-1,dp(10)));
  cancelDownload=button(controls,"Отменить загрузку",this::cancelDownload);
  buildComposer();
  pages.addView(onlineChat,new FrameLayout.LayoutParams(-1,0,Gravity.TOP));
  TextView privacy=label("Запись только по нажатию",13,MUTED);privacy.setGravity(Gravity.CENTER);privacy.setPadding(0,dp(9),0,0);controls.addView(privacy);

  LinearLayout settings=pageContent(settingsPage);
  settings.setPadding(dp(12),dp(7),dp(12),dp(20));
  LinearLayout settingHeader=new LinearLayout(this);settingHeader.setGravity(Gravity.CENTER_VERTICAL);
  settings.addView(settingHeader,new LinearLayout.LayoutParams(-1,-2));
  Button back=SettingsCards.card(this,"‹",null,null,this::backSettings);
  back.setTextSize(28);back.setPadding(0,0,0,0);back.setGravity(Gravity.CENTER);
  back.setMinimumHeight(0);back.setContentDescription("Назад");
  LinearLayout.LayoutParams backSlot=new LinearLayout.LayoutParams(dp(48),dp(48));backSlot.setMarginEnd(dp(12));
  settingHeader.addView(back,backSlot);
  settingsTitle=label("Настройки",27,FG);settingsTitle.setTypeface(null,Typeface.BOLD);settingsTitle.setAccessibilityHeading(true);
  settingHeader.addView(settingsTitle,new LinearLayout.LayoutParams(0,-2,1));
  settingsNote=label("",14,ACCENT);settingsNote.setPadding(0,dp(6),0,0);settings.addView(settingsNote);
  settingsNote.setVisibility(View.GONE);
  status.addTextChangedListener(new android.text.TextWatcher(){
   @Override public void beforeTextChanged(CharSequence value,int start,int count,int after){}
   @Override public void onTextChanged(CharSequence value,int start,int before,int count){
    if(settingsOpen){settingsNote.setText(value);settingsNote.setVisibility(View.VISIBLE);}
   }
   @Override public void afterTextChanged(android.text.Editable e){}
  });
  settingsBody=new LinearLayout(this);settingsBody.setOrientation(LinearLayout.VERTICAL);
  settings.addView(settingsBody,new LinearLayout.LayoutParams(-1,-2));
  settingsHub=settingsPanel();
  keyboardToggleShortcut=setting("Показывать Феечку у клавиатуры",this::toggleDictation);
  keyboardToggleShortcut.setCompoundDrawablesRelative(null,null,null,null);
  settingsRow(settingsHub,keyboardToggleShortcut,
   category(SettingsSection.DICTATION,"Запись, вставка, стили и история текста",SettingsCards.Icon.TYPE),
   category(SettingsSection.KEYBOARD,"Какие кнопки видны, как выглядят и где стоят",SettingsCards.Icon.FAIRY),
   category(SettingsSection.MODELS,"Распознавание речи, Qwen, офлайн-чат и озвучка",SettingsCards.Icon.MODEL),
   category(SettingsSection.LOOK,"Персонажи, ярлык, экран и виджеты",SettingsCards.Icon.FAIRY),
   category(SettingsSection.COMMANDS,"Команды телефона, поиск и приватность ввода",SettingsCards.Icon.COMMAND),
   category(SettingsSection.ACCESS,"Системные разрешения и быстрая настройка",SettingsCards.Icon.DEVICE));
  settingsHint(settingsHub,"Микрофон включается только по нажатию.");

  LinearLayout dictation=detail(SettingsSection.DICTATION,"Диктовка печатает в выбранном поле и не выполняет команды телефона.");
  sectionLabel(dictation,"Запись и вставка");
  settingsRow(dictation,setting("Остановка диктовки","Пауза, жесты, проверка поля и способ вставки",()->DictationStopSettings.show(this)));
  settingsRow(dictation,setting("Микрофон диктовки","Авто, телефон или гарнитура",()->DictationMic.show(this)));
  settingsOptions(dictation,DictationMusicFocus.checkbox(this));
  sectionLabel(dictation,"Стили и перевод");
  settingsRow(dictation,setting("Обработка текста","Стиль по умолчанию, свои правила, лимит и проверка стилей",()->DictationPolish.settings(this)));
  sectionLabel(dictation,"Словарь и пунктуация");
  settingsRow(dictation,setting("Словарь диктовки","Имена, замены, пробелы и точка в конце",()->DictationDictionaryUi.show(this)));
  sectionLabel(dictation,"Подсказки");
  settingsOptions(dictation,DictationFeedback.checkbox(this));
  sectionLabel(dictation,"История диктовки");
  settingsOptions(dictation,DictationFeedback.keepCheckbox(this));
  settingsRow(dictation,setting("Последняя диктовка и невставленный текст","Посмотреть или скопировать текст",()->safeStart(new Intent(this,DictationRecoveryActivity.class))));

  LinearLayout keyboard=detail(SettingsSection.KEYBOARD,"Настрой саму Феечку и кнопки рядом с ней.");
  sectionLabel(keyboard,"Оформление и положение");
  settingsRow(keyboard,setting("Предпросмотр и оформление","Стекло, размер, положение и перенос профиля",()->DictationAppearance.show(this)));
  sectionLabel(keyboard,"Какие кнопки показывать");
  settingsOptions(keyboard,DictationKeyboardTools.stylesSwitch(this));
  settingsHint(keyboard,"Показывает карандаш. Без него вставляется исходный текст, сохранённый стиль не сбрасывается.");
  settingsOptions(keyboard,DictationKeyboardTools.translationSwitch(this));
  settingsHint(keyboard,"Русский ↔ английский. Для перевода нужен файл из «Модели и голос». Текст не уходит в интернет.");
  settingsOptions(keyboard,DictationKeyboardTools.rememberSwitch(this));
  settingsHint(keyboard,"Показывает закладку для сохранения текста в Память Тени. Выключение не удаляет заметки.");
  settingsOptions(keyboard,DictationKeyboardTools.collapseSwitch(this));
  settingsHint(keyboard,"Стрелка ‹ выдвигает только включённые кнопки, без отдельного меню.");

  LinearLayout models=detail(SettingsSection.MODELS,"Модели работают на телефоне после скачивания.");
  sectionLabel(models,"Модели из Мешочка Евы");
  settingsHint(models,"Если модель уже скачана в Мешочек, Феечка использует её. Если Мешочка нет, скачай модель здесь.");
  bagModelButton=button(models,"",this::openBagModels);
  refreshBagModelsButton();
  sectionLabel(models,"Распознавание речи");
  settingsHint(models,"Движок превращает голос в текст. Для простой диктовки модель чата не нужна.");
  downloadModelHint=settingsHint(models,"");
  modelSwitch=setting("Выбрать движок",this::chooseModel);settingsRow(models,modelSwitch);
  settingsDownload=setting("Скачать модель",()->{showSettings(false);confirmDownload();});
  install=setting("Архив модели…",()->{
   if(current!=null||downloadId()>0||preparing)return;importModel=activeModelSelected?chosen:firstModel;
   Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
   startActivityForResult(pick,PACK);
  });
  settingsRow(models,settingsDownload,install);
  sectionLabel(models,"Стили и перевод");
  keyboardModelButton=setting("Модель для стилей и перевода",()->DictationPolish.keyboardModels(this));
  settingsRow(models,keyboardModelButton);
  sectionLabel(models,"Офлайн-чат");
  settingsHint(models,"Эта модель отвечает в чате. Для клавиатуры модель выбирается отдельно.");
  chatModelButton=setting("Модель для чата",()->safeStart(new Intent(this,OfflineChatActivity.class)
    .putExtra(OfflineChatActivity.OPEN_MODEL_PANEL,true)));
  settingsRow(models,chatModelButton);
  sectionLabel(models,"Озвучка");
  settingsHint(models,"Голос читает ответы вслух. На распознавание речи и перевод не влияет.");
  voiceButton=setting("Офлайн-голос: выключен",this::voiceMenu);
  settingsRow(models,voiceButton,setting("Читалка ответа",()->OnlineSearch.reader(this)));

  LinearLayout looks=detail(SettingsSection.LOOK,"Можно менять каждый облик отдельно.");
  sectionLabel(looks,"Значок и персонажи");
  settingsRow(looks,setting("Персонаж · Феечка",()->ShadowIdentity.showAvatar(this,ShadowIdentity.Surface.FAIRY,this::refreshIdentity)));
  sectionLabel(looks,"Офлайн-чат");
  settingsRow(looks,setting("Аватар · Чат",()->ShadowIdentity.showAvatar(this,ShadowIdentity.Surface.OFFLINE_CHAT,this::refreshIdentity)),
   setting("Мой ник",()->ShadowIdentity.showNickname(this,this::refreshIdentity)));
  sectionLabel(looks,"Значок и ярлык");
  settingsRow(looks,setting("Значок приложения",()->LauncherAppearance.show(this)),
   setting("Ярлык на рабочем столе",()->ShadowBranding.showShortcut(this)));
  sectionLabel(looks,"Шрифт");
  typographyButton=setting("Шрифт приложения",this::chooseTypography);settingsRow(looks,typographyButton);
  refreshTypographyButton();
  sectionLabel(looks,"Экран и виджеты");
  tabMotionButton=setting("Переход между вкладками",this::chooseTabMotion);
  tabSpeedButton=setting("Скорость анимаций",this::chooseTabSpeed);
  settingsRow(looks,tabMotionButton,tabSpeedButton);refreshTabMotionButton();
  flexButton=setting("",this::chooseFlex);
  try{flexMode=ShadowFlex.Mode.valueOf(getPreferences(MODE_PRIVATE).getString("flexMode","AUTO"));}
  catch(IllegalArgumentException ignored){}
  paintFlex();
  settingsRow(looks,setting("Экран при открытии",this::pickStartupScreen),flexButton,
   setting("Настройка виджетов",()->WidgetConfigureActivity.showPlaced(this)),setting("Добавить феечку",this::pinFairy));

  LinearLayout commands=detail(SettingsSection.COMMANDS,"Что Феечка делает по голосовой команде и где ищет ответы.");
  sectionLabel(commands,"Команды телефона");
  settingsRow(commands,setting("Мои команды",()->learned().show()),setting("Все команды",()->OfflinePhoneActions.showHelp(this)),
   setting("Приложения для команд",this::aliasSettings),setting("Проверить погоду",()->weather(null)));
  sectionLabel(commands,"Поиск и ввод");
  settingsRow(commands,setting("Поиск в интернете",()->OnlineSearch.settings(this,getPreferences(MODE_PRIVATE))));
  commandPrivacySetting=commandKeyboardPrivacyCheckbox();settingsOptions(commands,commandPrivacySetting);
  LinearLayout access=detail(SettingsSection.ACCESS,"Проверь, какие возможности Android уже разрешил.");
  widgetDictationHint=label("",14,ACCENT);widgetDictationHint.setPadding(dp(2),dp(3),dp(2),dp(5));
  widgetDictationHint.setVisibility(View.GONE);access.addView(widgetDictationHint);
  sectionLabel(access,"Доступы");
  settingsRow(access,setting("Проверка доступов",()->ShadowAccessChecks.show(this,settingsPage,()->modelReady(),
      ()->requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},ACCESS_MIC),
      this::askRole,()->{showSettings(false);confirmDownload();},this::toggleDictation)),
   setting("Разрешения команд",()->PhonePermissionSettings.show(this)),
   setting("Спецвозможности Android",this::openDictationAccessibility),setting("Помощница по умолчанию",this::askRole),
   setting("Карточка приложения",()->safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    android.net.Uri.fromParts("package",getPackageName(),null)))));
  sectionLabel(access,"Помощь");
  settingsRow(access,setting("Быстрая настройка",this::showFirstSetup),
   setting("О приложении",()->ShadowAbout.show(this,settingsPage)));
  flex=new ShadowFlex(this,feature->{fold=feature;queueFlexLayout();});
  pages.addOnLayoutChangeListener((v,l,t,r,bottom,ol,ot,oright,ob)->{
   if(l!=ol||t!=ot||r!=oright||bottom!=ob)queueFlexLayout();
  });
  if(compactWidget())setContentView(pages);
  else{
   deck=new ShadowDeck(this,false,header,pages,()->ShadowTabs.go(this,true,false));setContentView(deck);
   typography=new AppTypography(deck);
  }
  settingsFromChat=!compactWidget()&&getIntent().getBooleanExtra(ShadowTabs.FROM_CHAT_SETTINGS,false);
  boolean fromKeyboardModels=!compactWidget()&&KeyboardModelSettingsActivity.consume(getIntent());
  showSettings(fromKeyboardModels||settingsFromChat||(!compactWidget()&&b!=null&&b.getBoolean("settingsOpen")));
  if(fromKeyboardModels)selectSettings(SettingsSection.MODELS);
  if(deck!=null&&b==null){
   if(settingsFromChat)deck.enterScene(true);
   else if(getIntent().getBooleanExtra(ShadowTabs.TAB_MOTION,false))deck.enterTab(getIntent().getBooleanExtra(ShadowTabs.TAB_SWIPE,false));
  }
  if(!fromKeyboardModels&&settingsOpen&&b!=null&&b.getString("settingsSection")!=null){
   try{String saved=b.getString("settingsSection");selectSettings("VOICE".equals(saved)?SettingsSection.MODELS:"SYSTEM".equals(saved)?SettingsSection.ACCESS:SettingsSection.valueOf(saved));}catch(IllegalArgumentException ignored){}
  }
  updateModel();pages.setFocusableInTouchMode(true);pages.requestFocus();
  receiveWidgetAction(getIntent());
  if(!fromKeyboardModels&&!settingsFromChat&&b==null&&!compactWidget()&&widgetAction==null&&Intent.ACTION_MAIN.equals(getIntent().getAction())
      &&ChatStartup.shouldOpen(this))
   pages.post(()->{if(!isFinishing()&&!isDestroyed()&&widgetAction==null)safeStart(new Intent(this,OfflineChatActivity.class));});
  else if(!fromKeyboardModels&&!settingsFromChat&&!compactWidget()&&widgetAction==null&&(b!=null?b.getBoolean("firstSetupOpen"):shouldOfferFirstSetup()))
   pages.post(()->{if(!isFinishing()&&!isDestroyed()&&widgetAction==null)showFirstSetup();});
 }
 @Override public android.content.SharedPreferences getPreferences(int mode){
  return getClass()==MainActivity.class ? getSharedPreferences("MainActivity",mode) : super.getPreferences(mode);
 }

 @Override protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);
  if(!compactWidget()&&KeyboardModelSettingsActivity.consume(intent)){
   closeChatSettingsOnResume=false;settingsFromChat=false;showSettings(true);selectSettings(SettingsSection.MODELS);
   return;
  }
  if(!compactWidget()&&intent.getBooleanExtra(ShadowTabs.FROM_CHAT_SETTINGS,false)){
   closeChatSettingsOnResume=false;settingsFromChat=true;showSettings(true);
   if(deck!=null)deck.enterScene(true);
   return;
  }
  if(deck!=null&&intent.getBooleanExtra(ShadowTabs.TAB_MOTION,false)){
   if(settingsOpen){closeChatSettingsOnResume=false;settingsFromChat=false;showSettings(false);}
   deck.enterTab(intent.getBooleanExtra(ShadowTabs.TAB_SWIPE,false));return;
  }
  receiveWidgetAction(intent);
 }
 @Override public boolean dispatchTouchEvent(android.view.MotionEvent event){
  if(tabSwipe.complete(this,event,false,!compactWidget()&&!settingsOpen&&current==null&&onlinePanel==null)){
   var cancel=android.view.MotionEvent.obtain(event);
   cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
   super.dispatchTouchEvent(cancel);cancel.recycle();
   ShadowTabs.go(this,true,false,true);return true;
  }
  return super.dispatchTouchEvent(event);
 }
 private void chooseTabSpeed(){
  var choices=new java.util.ArrayList<CommandAppDialog.Choice>();
  var selected=ShadowTabs.speed(this);
  for(var option:ShadowTabs.Speed.values()){
   choices.add(new CommandAppDialog.Choice(option.label,null,option==selected,()->{
    ShadowTabs.selectSpeed(this,option);refreshTabMotionButton();
   }));
  }
  CommandAppDialog.show(this,"Скорость анимаций","Для вкладок, настроек и меню чата.",choices,
   new CommandAppDialog.Action("Закрыть",false,null));
 }
 private void refreshTabMotionButton(){
  if(tabSpeedButton!=null)settingsRowText(tabSpeedButton,"Скорость анимаций",ShadowTabs.speed(this).label);
  if(tabMotionButton!=null)settingsRowText(tabMotionButton,"Переход между вкладками",ShadowTabs.motion(this).title);
 }
 private void chooseTabMotion(){
  var choices=new java.util.ArrayList<CommandAppDialog.Choice>();
  var currentMotion=ShadowTabs.motion(this);
  for(var option:ShadowTabs.Motion.values()){
   choices.add(new CommandAppDialog.Choice(option.title,option.description,option==currentMotion,()->{
    ShadowTabs.select(this,option);refreshTabMotionButton();
   }));
  }
  CommandAppDialog.show(this,"Переход между вкладками","Как переключаются Феечка и офлайн-чат.",choices,
   new CommandAppDialog.Action("Закрыть",false,null));
 }
 private void refreshTypographyButton(){
  if(typographyButton!=null)settingsRowText(typographyButton,"Шрифт приложения",AppTypography.selected(this).label);
 }
 private void chooseTypography(){
  var selected=AppTypography.selected(this);
  var choices=new java.util.ArrayList<CommandAppDialog.Choice>();
  for(var option:AppTypography.Option.values())choices.add(new CommandAppDialog.Choice(option.label,"Съешь ещё этих мягких булок",option==selected,()->setTypography(option),option.styled(this,Typeface.NORMAL)));
  CommandAppDialog.show(this,"Шрифт приложения","Применяется к Феечке, чату и настройкам.",choices,
   new CommandAppDialog.Action("Отмена",false,null));
 }
 private void setTypography(AppTypography.Option option){
  AppTypography.select(this,option);refreshTypographyButton();
  if(typography!=null)typography.refresh();
  if(deck!=null)deck.refreshName();
 }
 private void refreshIdentity(){
  if(assistantTitle!=null){String name=ShadowIdentity.assistantName(this);assistantTitle.setText(name);setTitle(name);}
  if(fairyPortrait!=null)showAvatar(fairyPortrait,face);
  if(fairyReplyPortrait!=null)showAvatar(fairyReplyPortrait,fairyReplyDefault);
 }
 private void showAvatar(FrameLayout slot,ShadowAvatar base){
  if(base==null)return;
  View picked=ShadowIdentity.avatarView(this,ShadowIdentity.Surface.FAIRY,base);
  if(slot.getChildCount()==1&&slot.getChildAt(0)==picked)return;
  slot.removeAllViews();
  if(picked.getParent() instanceof android.view.ViewGroup old)old.removeView(picked);
  picked.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  slot.addView(picked,new FrameLayout.LayoutParams(-1,-1));
 }
 @Override public void onWindowFocusChanged(boolean focused){
  super.onWindowFocusChanged(focused);
  if(focused)tryWidgetAction();
  else if(compactWidget()&&current!=null)abandon();
 }
 private void receiveWidgetAction(Intent intent){
  var admitted=ShadowWidgetEntryActivity.consume(intent);
  if(admitted==null)return;
  widgetAction=admitted;
  ui.post(this::tryWidgetAction);
 }
 private void tryWidgetAction(){
  if(widgetAction==null)return;
  if(!widgetAction.fresh(SystemClock.elapsedRealtime())){widgetAction=null;return;}
  if(!active||!hasWindowFocus()||isFinishing()||isDestroyed())return;
  var action=widgetAction;
  widgetAction=null;
  if(!widgetUnlocked())return;
  boolean quick=action.mode()==WidgetLaunchGate.Mode.COMPACT_ASSISTANT;
  if(quick!=compactWidget())return;
  if(action.mode()==WidgetLaunchGate.Mode.DICTATION){
   openWidgetDictation();
   return;
  }
  if(current!=null)return;
  closeWeather();
  showSettings(false);
  if(!modelReady()){
   status.setText("Чтобы говорить, сначала скачай офлайн-модель.");
   return;
  }
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
   if(compactWidget())status.setText("Нажми кнопку микрофона, чтобы выдать разрешение.");
   else requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
   return; // Permission alone does not start the microphone.
  }
  startVoice(true);
 }
 private void openWidgetDictation(){
  boolean micAllowed=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
  boolean enabled=dictationPrefs().getBoolean("enabled",false);
  if(enabled&&micAllowed&&modelReady()&&DictationOverlayService.isConnected()){
   openWidgetDraft();return;
  }
  showSettings(true);
  if(!modelReady()){
   selectSettings(SettingsSection.MODELS);
   settingsNote.setText("Сначала скачай офлайн-модель для диктовки.");
   settingsNote.setVisibility(View.VISIBLE);return;
  }
  selectSettings(!enabled?null:SettingsSection.ACCESS);
  String message;
  if(!enabled||!micAllowed)message="Включи феечку и разреши микрофон. Виджет запись не запускает.";
  else if(!DictationOverlayService.isConnected())message="Нажми «Настроить доступ к вставке» и включи диктовку в настройках Android.";
  else message="Диктовка готова. Открой обычное поле ввода и нажми феечку рядом с клавиатурой.";
   if(!enabled){settingsNote.setText(message);settingsNote.setVisibility(View.VISIBLE);}
   else{widgetDictationHint.setText(message);widgetDictationHint.setVisibility(View.VISIBLE);}
 }
 private void openWidgetDraft(){
  if(widgetDraft!=null&&widgetDraft.isShowing())return;
  closeWeather();showSettings(false);
  Voice[] owned={null};
  widgetDraft=WidgetDictationDraft.open(this,new WidgetDictationDraft.Capture(){
   public String start(java.util.function.BiConsumer<String,String> done){
    if(!active||isDestroyed())return "Открой черновик, чтобы записать текст.";
    if(!modelReady())return "Сначала скачай офлайн-модель.";
    if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)
     return "Микрофон недоступен. Разреши его в настройках Android.";
    if(current!=null)return "Микрофон уже используется.";
    owned[0]=startVoice(true,(text,error)->{
     owned[0]=null;
     status.setText("Готова слушать.");
     done.accept(text,error);
    });
    return owned[0]==null?"Микрофон занят или недоступен.":null;
   }
   public void finish(){if(owned[0]!=null&&owned[0]==current)stopVoice(owned[0]);}
   public void cancel(){
    if(owned[0]!=null&&owned[0]==current){abandon();status.setText("Готова слушать.");}
    owned[0]=null;
   }
  });
 }
 private SharedPreferences dictationPrefs(){return getSharedPreferences("shadow_dictation",MODE_PRIVATE);}
 private void refreshDictationToggle(){
  refreshKeyboardShortcuts();
 }
 private void refreshKeyboardShortcuts(){
  if(keyboardToggleShortcut!=null){
   boolean allowed=dictationPrefs().getBoolean("enabled",false);
   settingsRowText(keyboardToggleShortcut,"Показывать Феечку у клавиатуры",allowed?
    (ShadowAccessChecks.serviceEnabled(this)?"Включена · нажми, чтобы выключить":"Включена в приложении · проверь доступы"):
    "Выключена · нажми, чтобы включить");
  }
  if(keyboardModelButton!=null)
   settingsRowText(keyboardModelButton,"Модель для стилей и перевода",DictationPolish.editorModelLabel(this));
 }
 private void openDictationAccessibility(){
  if(!safeStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))status.setText("Открой в настройках Android «Специальные возможности» → «Диктовка Тени Евы».");
 }
 private void toggleDictation(){
  if(dictationPrefs().getBoolean("enabled",false)){
   dictationPrefs().edit().putBoolean("enabled",false).apply();refreshDictationToggle();
   return;
  }
  if(ShadowAccessChecks.serviceEnabled(this)&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED){
   enableDictation();return;
  }
  FairyMenus.alert(this).setTitle("Феечка возле клавиатуры")
   .setMessage("Для вставки текста Android попросит включить службу в «Специальных возможностях». Она используется только для диктовки: микрофон включается по нажатию. Настройка голосового ассистента от этого не меняется.")
   .setNegativeButton("Не сейчас",null).setPositiveButton("Продолжить",(d,w)->{
    if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
     requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},DICT_MIC);
    }else enableDictation();
   }).show();
 }
 private void enableDictation(){
  dictationPrefs().edit().putBoolean("enabled",true).apply();refreshDictationToggle();
  if(!ShadowAccessChecks.serviceEnabled(this))openDictationAccessibility();
 }
 private int portraitSize(android.content.res.Configuration c){
  if(c.screenHeightDp>0&&c.screenHeightDp<450)return 104;
  return c.screenHeightDp>0&&c.screenHeightDp<600?136:166;
 }
 @Override public void onConfigurationChanged(android.content.res.Configuration config){
  super.onConfigurationChanged(config);
  queueFlexLayout();
 }
 private static final String[] FLEX_NAMES={"Авто","Выкл.","Сверху и снизу","Слева и справа"};
 private void paintFlex(){flexButton.setText("Режим Flex: "+FLEX_NAMES[flexMode.ordinal()]);}
 private void chooseFlex(){
  var choices=new java.util.ArrayList<CommandAppDialog.Choice>();
  for(var mode:ShadowFlex.Mode.values()){
   choices.add(new CommandAppDialog.Choice(FLEX_NAMES[mode.ordinal()],null,mode==flexMode,()->{
    flexMode=mode;getPreferences(MODE_PRIVATE).edit().putString("flexMode",mode.name()).apply();
    paintFlex();queueFlexLayout();
   }));
  }
  CommandAppDialog.show(this,"Режим Flex",null,choices,new CommandAppDialog.Action("Отмена",false,null));
 }
 private void queueFlexLayout(){
  if(pages==null)return;
  pages.removeCallbacks(flexLayout);pages.post(flexLayout);
 }
 private void applyFlexLayout(){
  if(face==null||pages.getWidth()==0||pages.getHeight()==0)return;
  if(pointer!=-1){
   // During a held microphone gesture preserve the pane/row geometry. Only adjust
   // the reserved cancel strip; the microphone itself keeps its screen position.
   if(onlinePanel!=null&&lastDockPane!=null){
    int dockHeight=positionComposer(lastDockPane);
    placeOnlineCard(lastDockPane,lastSplitOnlinePane,dockHeight);
   }
   return;
  }
  int[] origin=new int[2];pages.getLocationInWindow(origin);
  ShadowFlex.Panes pane=ShadowFlex.panes(flexMode,fold,origin[0],origin[1],
   pages.getWidth(),pages.getHeight(),dp(12),dp(92));
  boolean split=!compactWidget()&&pane!=null;
  if(splitHome!=split){
   boolean focused=input.hasFocus();
   splitHome=split;
   ((ViewGroup)homeControls.getParent()).removeView(homeControls);
   homeAir.setVisibility(split?View.GONE:View.VISIBLE);
   homeControls.setPadding(split?dp(20):0,split?dp(12):0,split?dp(20):0,split?dp(18):0);
   if(split)controlsPage.addView(homeControls,new ScrollView.LayoutParams(-1,-2));
   else homeContent.addView(homeControls,new LinearLayout.LayoutParams(-1,-2));
   if(focused)input.requestFocus();
  }
  android.graphics.Rect full=new android.graphics.Rect(0,0,pages.getWidth(),pages.getHeight());
  android.graphics.Rect dockPane=split?pane.second:full;
  lastDockPane=new android.graphics.Rect(dockPane);
  lastSplitOnlinePane=split?new android.graphics.Rect(pane.first):null;
  int dockHeight=positionComposer(dockPane);
  android.graphics.Rect aboveDock=new android.graphics.Rect(dockPane.left,dockPane.top,dockPane.right,dockPane.bottom-dockHeight);
  flexPlace(homePage,split?pane.first:(compactWidget()?aboveDock:full));
  int homeInset=!split&&!compactWidget()?dockHeight:0;
  if(homePage.getPaddingBottom()!=homeInset)homePage.setPadding(0,0,0,homeInset);
  placeOnlineCard(dockPane,lastSplitOnlinePane,dockHeight);
  flexPlace(controlsPage,split?dockPane:null);
  int controlsInset=split?dockHeight:0;
  if(controlsPage.getPaddingBottom()!=controlsInset)controlsPage.setPadding(0,0,0,controlsInset);
  // Settings stay on one side of the hinge, even when opened from Home.
  flexPlace(settingsPage,split?((long)pane.second.width()*pane.second.height()>=(long)pane.first.width()*pane.first.height()
   ?pane.second:pane.first):null);
  controlsPage.setVisibility(split&&!settingsOpen?View.VISIBLE:View.GONE);
  int portrait=dp(portraitSize(getResources().getConfiguration()));
  if(split)portrait=Math.min(portrait,Math.min(pane.first.width()-dp(40),Math.max(dp(72),pane.first.height()/2)));
  portrait=Math.max(dp(48),portrait);
  ViewGroup.LayoutParams lp=fairyPortrait.getLayoutParams();
  if(lp.width!=portrait||lp.height!=portrait){lp.width=lp.height=portrait;fairyPortrait.setLayoutParams(lp);}
 }
 private void placeOnlineCard(android.graphics.Rect dock,android.graphics.Rect separate,int dockHeight){
  if(onlinePanel==null)return;
  var area=separate!=null?separate:new android.graphics.Rect(dock.left,dock.top,dock.right,dock.bottom-dockHeight);
  var card=OnlineViewport.bounds(area,compactWidget(),getResources().getDisplayMetrics().density);
  flexPlace(onlineChat,card);
  onlinePanel.fitHeight(card.height());
 }
 private void updateRecordingCancel(boolean recording){
  cancel.setVisibility(recording?View.VISIBLE:(onlinePanel==null?View.INVISIBLE:View.GONE));
  if(onlinePanel!=null)queueFlexLayout();
 }
 private void flexPlace(View v,android.graphics.Rect rect){
  int w=rect==null?-1:rect.width(),h=rect==null?-1:rect.height(),x=rect==null?0:rect.left,y=rect==null?0:rect.top;
  FrameLayout.LayoutParams old=(FrameLayout.LayoutParams)v.getLayoutParams();
  if(old.width==w&&old.height==h&&old.leftMargin==x&&old.topMargin==y)return;
  FrameLayout.LayoutParams next=new FrameLayout.LayoutParams(w,h,Gravity.TOP|Gravity.LEFT);
  next.leftMargin=x;next.topMargin=y;v.setLayoutParams(next);
 }
 @Override protected void onStart(){super.onStart();flex.start();queueFlexLayout();}
 @Override protected void onStop(){flex.stop();super.onStop();}
 private ScrollView page(){
  ScrollView s=new ScrollView(this);s.setFillViewport(true);s.setClipToPadding(false);
  pages.addView(s,new FrameLayout.LayoutParams(-1,-1));return s;
 }
 private LinearLayout pageContent(ScrollView s){
  LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(compactWidget()?12:20),dp(compactWidget()?7:12),dp(compactWidget()?12:20),dp(compactWidget()?10:18));
  s.addView(l,new ScrollView.LayoutParams(-1,-2));return l;
 }
 private void section(LinearLayout l,String title,String description){
  TextView h=label(title,20,FG);h.setTypeface(null,Typeface.BOLD);h.setPadding(0,dp(19),0,dp(4));l.addView(h);
  l.addView(label(description,14,MUTED));
 }
 private GradientDrawable bubble(int fill,int radius){
  GradientDrawable g=new GradientDrawable();g.setColor(fill);g.setCornerRadius(dp(radius));return g;
 }
 private void primary(Button b,int height){
  b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x302b1640),bubble(CTA,26),null));
  b.setTextColor(CTA_TEXT);b.setTextSize(24);b.setTypeface(null,Typeface.BOLD);
  b.setMinimumHeight(dp(height));b.setPadding(dp(16),dp(10),dp(16),dp(10));
 }
 private void buildComposer(){
  composer=new LinearLayout(this);composer.setOrientation(LinearLayout.VERTICAL);
  if(compactWidget())composer.setBackgroundColor(BG);else composer.setBackground(EvaGlass.dockFade());
  composer.setPadding(dp(12),0,dp(12),dp(2));
  pages.addView(composer,new FrameLayout.LayoutParams(-1,dp(154),Gravity.BOTTOM));
  cancel=button(composer,"Отменить запись",()->{abandon();status.setText("Запись отменена.");});
  cancel.setMinHeight(0);cancel.setMinimumHeight(0);cancel.setPadding(dp(14),0,dp(14),0);
  LinearLayout.LayoutParams cancelSlot=new LinearLayout.LayoutParams(-2,dp(44));
  cancelSlot.gravity=Gravity.END;cancel.setLayoutParams(cancelSlot);cancel.setVisibility(View.INVISIBLE);
  composerRow=new LinearLayout(this);composerRow.setGravity(Gravity.CENTER_VERTICAL);
  composer.addView(composerRow,new LinearLayout.LayoutParams(-1,0,1));

  LinearLayout draft=composerDraft=new LinearLayout(this);draft.setGravity(Gravity.CENTER_VERTICAL);
  draft.setBackground(null);composerRow.addView(draft,new LinearLayout.LayoutParams(0,dp(54),1));
  input=new EditText(this);input.setSingleLine(true);input.setHint("Напиши команду");input.setTextColor(FG);input.setHintTextColor(MUTED);
  input.setContentDescription("Команда помощнику");
  applyCommandKeyboardPrivacy();
  input.setPadding(dp(12),0,dp(6),0);input.setBackgroundColor(android.graphics.Color.TRANSPARENT);
  input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(180)});
  draft.addView(input,new LinearLayout.LayoutParams(0,-1,1));
  input.setOnEditorActionListener((a,action,event)->{
   boolean enter=event!=null&&event.getKeyCode()==KeyEvent.KEYCODE_ENTER&&event.getAction()==KeyEvent.ACTION_UP;
   if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEND&&action!=android.view.inputmethod.EditorInfo.IME_ACTION_DONE&&!enter)return false;
   submitText();return true;
  });
  sendText=button(draft,"↑",this::submitText);sendText.setPadding(0,0,0,0);
  sendText.setMinWidth(0);sendText.setMinimumWidth(0);sendText.setMinHeight(0);sendText.setMinimumHeight(0);
  sendText.setTextColor(CTA_TEXT);sendText.setTextSize(22);sendText.setBackground(bubble(CTA,16));
  LinearLayout.LayoutParams sendSlot=new LinearLayout.LayoutParams(dp(46),dp(48));sendSlot.rightMargin=dp(3);
  sendText.setLayoutParams(sendSlot);
  input.addTextChangedListener(new android.text.TextWatcher(){
   @Override public void beforeTextChanged(CharSequence value,int start,int count,int after){}
   @Override public void onTextChanged(CharSequence value,int start,int before,int count){updateSendAction();}
   @Override public void afterTextChanged(android.text.Editable value){}
  });
  mic=new TalkButton(this,TALK);mic.setOnClickListener(v->microphone());
  mic.setTooltipText("Коснись или удерживай");mic.setOnTouchListener(this::micTouch);
  LinearLayout.LayoutParams micSlot=new LinearLayout.LayoutParams(dp(112),dp(112));micSlot.leftMargin=dp(5);
  composerRow.addView(mic,micSlot);
  updateSendAction();
 }
 private void updateSendAction(){
  String label=whisperConfirm?"Подтвердить распознанную команду":"Выполнить команду";
  if(!label.equals(sendText.getContentDescription())){
   sendText.setContentDescription(label);sendText.setTooltipText(label);
   input.setHint(whisperConfirm?"Проверь распознавание":"Напиши команду");
  }
  boolean ready=current==null&&!input.getText().toString().isBlank();
  sendText.setEnabled(ready);sendText.setAlpha(ready?1f:.52f);
 }
 private int positionComposer(android.graphics.Rect pane){
  int available=pane.height(),width=pane.width();
  int height=Math.max(1, Math.min(dp(compactWidget()?105:154),Math.min(available,Math.max(dp(82),available/2))));
  int cancelHeight=Math.min(dp(compactWidget()?36:44),Math.max(dp(32),height/3));
  int rowHeight=Math.max(1,height-cancelHeight-dp(2));
  if(cancel.getVisibility()!=View.VISIBLE){
   if(onlinePanel==null){
    if(cancel.getVisibility()!=View.INVISIBLE)cancel.setVisibility(View.INVISIBLE);
   }else{
    if(cancel.getVisibility()!=View.GONE)cancel.setVisibility(View.GONE);
    height=Math.max(1,height-cancelHeight);
   }
  }
  int fieldHeight=Math.min(dp(54),rowHeight);
  LinearLayout.LayoutParams card=(LinearLayout.LayoutParams)composerDraft.getLayoutParams();
  if(card.height!=fieldHeight){card.height=fieldHeight;composerDraft.setLayoutParams(card);}
  LinearLayout.LayoutParams confirm=(LinearLayout.LayoutParams)sendText.getLayoutParams();
  int confirmHeight=Math.max(1,Math.min(dp(48),fieldHeight-dp(4)));
  if(confirm.height!=confirmHeight){confirm.height=confirmHeight;sendText.setLayoutParams(confirm);}
  int micSize=Math.max(1,Math.min(rowHeight,Math.min(dp(112),Math.round(width*.36f))));
  LinearLayout.LayoutParams micSlot=(LinearLayout.LayoutParams)mic.getLayoutParams();
  if(micSlot.width!=micSize||micSlot.height!=micSize){micSlot.width=micSize;micSlot.height=micSize;mic.setLayoutParams(micSlot);}
  LinearLayout.LayoutParams cancelSlot=(LinearLayout.LayoutParams)cancel.getLayoutParams();
  if(cancelSlot.height!=cancelHeight){cancelSlot.height=cancelHeight;cancel.setLayoutParams(cancelSlot);}
  int sendVisibility=width-micSize>=dp(132)?View.VISIBLE:View.GONE;
  if(sendText.getVisibility()!=sendVisibility)sendText.setVisibility(sendVisibility);
  flexPlace(composer,new android.graphics.Rect(pane.left,pane.bottom-height,pane.right,pane.bottom));
  return height;
 }

 private void hideKeyboard(){
  if(input==null)return;
  getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
  input.clearFocus();
 }
 private LinearLayout settingsPanel(){
  LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
  settingsBody.addView(panel,new LinearLayout.LayoutParams(-1,-2));return panel;
 }
 private LinearLayout detail(SettingsSection s,String text){
  LinearLayout panel=settingsPanel();settingsSections.put(s,panel);
  panel.setVisibility(View.GONE);settingsHint(panel,text);return panel;
 }
 private TextView settingsHint(LinearLayout panel,String text){
  TextView hint=label(text,14,MUTED);hint.setPadding(dp(2),dp(9),dp(2),dp(3));panel.addView(hint);return hint;
 }
 private Button setting(String title,Runnable action){return setting(title,null,action);}
 private Button setting(String title,String summary,Runnable action){
  return settingsListButton(title,summary,null,action);
 }
 private Button category(SettingsSection s,String hint,SettingsCards.Icon icon){
  return settingsListButton(s.title,hint,icon,()->selectSettings(s));
 }
 private void settingsRowText(Button button,String title,String summary){
  if(summary==null||summary.isEmpty()){button.setText(title);return;}
  var text=new android.text.SpannableString(title+"\n"+summary);
  int flags=android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
  text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,title.length(),flags);
  text.setSpan(new android.text.style.RelativeSizeSpan(.83f),title.length()+1,text.length(),flags);
  text.setSpan(new android.text.style.ForegroundColorSpan(MUTED),title.length()+1,text.length(),flags);
  button.setText(text);
 }
 private Button settingsListButton(String title,String summary,SettingsCards.Icon icon,Runnable action){
  Button row=SettingsCards.card(this,title,null,icon,action);
  var art=row.getCompoundDrawablesRelative()[1];
  var arrow=new android.graphics.drawable.Drawable(){
   private final android.graphics.Paint pen=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
   @Override public void draw(android.graphics.Canvas c){
    var b=getBounds();
    pen.setColor(MUTED);pen.setStrokeWidth(dp(2));pen.setStrokeCap(android.graphics.Paint.Cap.ROUND);
    float mid=b.exactCenterX(),y=b.exactCenterY(),size=dp(4);
    float dir=row.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-1:1;
    c.drawLine(mid-dir*size,y-size,mid,y,pen);
    c.drawLine(mid,y,mid-dir*size,y+size,pen);
   }
   @Override public void setAlpha(int alpha){}
   @Override public void setColorFilter(android.graphics.ColorFilter filter){}
   @Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
  };
  int size=dp(20);arrow.setBounds(0,0,size,size);
  row.setCompoundDrawablesRelative(art,null,arrow,null);
  row.setCompoundDrawablePadding(dp(13));
  row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  row.setTextSize(16);row.setElevation(0);
  row.setMinHeight(0);row.setMinimumHeight(dp(54));
  row.setPaddingRelative(dp(13),dp(10),dp(10),dp(10));
  row.setBackground(new android.graphics.drawable.RippleDrawable(
    ColorStateList.valueOf(0x29c3a3f1),bubble(0x0cfff4ff,10),null));
  settingsRowText(row,title,summary);
  return row;
 }
 private void sectionLabel(LinearLayout panel,String text){
  TextView heading=label(text,13,ACCENT);heading.setTypeface(null,Typeface.BOLD);
  heading.setAccessibilityHeading(true);heading.setPadding(dp(13),dp(16),dp(10),dp(5));panel.addView(heading);
 }
 private void settingsOptions(LinearLayout panel,View... controls){
  for(View control:controls){
   control.setMinimumHeight(dp(52));
   control.setPaddingRelative(dp(13),control.getPaddingTop(),dp(13),control.getPaddingBottom());
  }
  settingsRow(panel,controls);
 }
 private void settingsRow(LinearLayout panel,View... items){
  for(View item:items){
   LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
   params.topMargin=dp(2);panel.addView(item,params);
  }
 }
 private void selectSettings(SettingsSection section){
  settingsSection=section;
  settingsHub.setVisibility(section==null?View.VISIBLE:View.GONE);
  for(var entry:settingsSections.entrySet())entry.getValue().setVisibility(entry.getKey()==section?View.VISIBLE:View.GONE);
  settingsTitle.setText(section==null?"Настройки":section.title);
  if(section==null)refreshKeyboardShortcuts();
  if(section==SettingsSection.MODELS&&chatModelButton!=null){
   var installed=ChatStartup.installed(this);
   settingsRowText(chatModelButton,"Модель для чата",installed==null?"Ни одной модели на телефоне":"На телефоне: "+installed.label);
  }
  settingsNote.setVisibility(View.GONE);
  settingsPage.scrollTo(0,0);
  if(settingsOpen)settingsTitle.announceForAccessibility(settingsTitle.getText());
 }
 private void openSettingsAnimated(){
  if(settingsOpen||(deck!=null&&deck.changingScene()))return;
  if(deck==null){showSettings(true);return;}
  deck.exitScene(true,false,()->{showSettings(true);deck.enterScene(true);});
 }
 private void backSettings(){
  if(deck!=null&&deck.changingScene())return;
  if(settingsSection!=null){selectSettings(null);return;}
  if(settingsFromChat){
   if(deck==null){showSettings(false);settingsFromChat=false;ShadowTabs.returnFromSettings(this);}
   else deck.exitScene(false,true,()->{
    closeChatSettingsOnResume=true;
    getIntent().removeExtra(ShadowTabs.FROM_CHAT_SETTINGS);
    ShadowTabs.returnFromSettings(this);
   });
   return;
  }
  if(deck==null){showSettings(false);return;}
  deck.exitScene(false,false,()->{showSettings(false);deck.enterScene(false);});
 }
 private void refreshBagModelsButton(){
  if(bagModelButton!=null)bagModelButton.setText(EvaBagModels.verified(this)
    ?"Открыть Мешочек Евы":"Скачать Мешочек Евы");
 }
 private void openBagModels(){
  if(EvaBagModels.verified(this)){
   if(!EvaBagModels.openBag(this))android.widget.Toast.makeText(this,
     "Не удалось открыть Мешочек Евы",android.widget.Toast.LENGTH_SHORT).show();
  }else if(!EvaBagModels.openDownload(this)){
   android.widget.Toast.makeText(this,"Не удалось открыть ссылку на Мешочек Евы",
     android.widget.Toast.LENGTH_SHORT).show();
  }
  refreshBagModelsButton();
 }
 private void showSettings(boolean open){
  if(widgetDictationHint!=null)widgetDictationHint.setVisibility(View.GONE);
  if(open){closeOnline();closeWeather();}
  if(open&&current!=null){abandon();status.setText("Запись отменена.");}
  hideKeyboard();settingsOpen=open;
  if(deck!=null)deck.setNavigationVisible(!open);
  settingsPage.setVisibility(open?View.VISIBLE:View.GONE);homePage.setVisibility(open?View.GONE:View.VISIBLE);
  controlsPage.setVisibility(!open&&splitHome?View.VISIBLE:View.GONE);
  composer.setVisibility(open?View.GONE:View.VISIBLE);
  onlineChat.setVisibility(!open&&onlinePanel!=null?View.VISIBLE:View.GONE);
  selectSettings(null);
  pages.announceForAccessibility(open?"Настройки":"Тень Евы");
 }
 private void submitText(){
  if(current!=null)return;
  String command=input.getText().toString();
  if(command.isBlank())return;
  hideKeyboard();whisperConfirm=false;updateSendAction();runCommand(command);
 }
 @Override public void onBackPressed(){
  if(settingsOpen){backSettings();return;}
  if(onlinePanel!=null){if(!onlinePanel.goBack())closeOnline();return;}
  if(weatherChat.getVisibility()==View.VISIBLE){closeWeather();return;}
  if(input.hasFocus()){hideKeyboard();pages.requestFocus();return;}
  super.onBackPressed();
 }

 private TextView label(String t,int size,int color){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);return v;}
 private Button button(LinearLayout root,String text,Runnable r){
  Button b=new Button(this);b.setText(text);b.setTextSize(15);b.setAllCaps(false);b.setTextColor(FG);b.setMinimumHeight(dp(52));b.setPadding(dp(12),dp(8),dp(12),dp(8));
  GradientDrawable shape=new GradientDrawable();shape.setColor(0xff352647);shape.setCornerRadius(dp(15));b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x55ffffff),shape,null));
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.setMargins(0,dp(7),0,dp(4));root.addView(b,p);b.setOnClickListener(v->r.run());return b;
 }
 private long downloadId(){return getPreferences(MODE_PRIVATE).getLong("modelDownloadId",-1);}
 private LocalSpeech.Model downloadModel(){
  try{return LocalSpeech.Model.valueOf(getPreferences(MODE_PRIVATE).getString("modelDownloadType","GIGA"));}
  catch(IllegalArgumentException ex){return LocalSpeech.Model.GIGA;}
 }
 private LocalSpeech.Model storedActiveModel(){
  var local=getPreferences(MODE_PRIVATE);
  var mirror=dictationPrefs();
  String saved=null,legacy=null;
  try{saved=local.getString("engine",null);}catch(ClassCastException ignored){}
  try{legacy=mirror.getString("engine",null);}catch(ClassCastException ignored){}
  return ModelOnboarding.active(saved,legacy,LocalSpeech.bundled(ModelOnboarding.RECOMMENDED),speech::ready);
 }
 private boolean modelReady(){return activeModelSelected&&speech.ready(chosen);}
 private void persistActiveModel(LocalSpeech.Model m){
  getPreferences(MODE_PRIVATE).edit().putString("engine",m.name()).apply();
  dictationPrefs().edit().putString("engine",m.name()).apply();
 }
 private void updateModel(){
  boolean yes=modelReady(),busy=downloadId()>0||preparing,selectedInstalled=speech.ready(firstModel);
  model.setText(busy?"Проверяю или скачиваю модель…":yes?"":
      ModelOnboarding.detail(firstModel,selectedInstalled,LocalSpeech.bundled(firstModel)));
  model.setVisibility(!yes||busy?View.VISIBLE:View.GONE);
  firstModelPicker.setText("Модель: "+ModelOnboarding.title(firstModel)+"  ▾");
  firstModelPicker.setContentDescription("Выбрать офлайн-модель: "+ModelOnboarding.title(firstModel));
  firstModelPicker.setVisibility(!yes&&!busy?View.VISIBLE:View.GONE);
  String action=selectedInstalled?"Использовать "+ModelOnboarding.title(firstModel):
      "Скачать "+ModelOnboarding.title(firstModel)+" · "+ModelOnboarding.size(firstModel.archiveSize());
  download.setText(action);
  download.setVisibility(!yes&&!busy?View.VISIBLE:View.GONE);
  progress.setVisibility(busy?View.VISIBLE:View.GONE);
  cancelDownload.setVisibility(downloadId()>0&&!preparing?View.VISIBLE:View.GONE);
  modelSwitch.setText(yes?"Модели · "+ModelOnboarding.title(chosen):"Выбрать офлайн-модель");
  modelSwitch.setEnabled(!busy);
  downloadModelHint.setText(busy?"Модель загружается или устанавливается. Для загрузки можно закрыть экран.":
      yes?ModelOnboarding.title(chosen)+" подключена.":"Для голоса выбери офлайн-модель. Текстовые команды уже работают.");
  settingsDownload.setText(action);
  settingsDownload.setEnabled(!busy);settingsDownload.setVisibility(yes?View.GONE:View.VISIBLE);
  install.setVisibility(yes?View.GONE:View.VISIBLE);install.setEnabled(!busy);
  updateSendAction();
  if(current==null)mic.setEnabled(yes&&!busy);
  refreshFirstSetup();
 }


 private void pickStartupScreen(){ChatStartup.settings(this);}
 private static final String PRIVATE_COMMAND_KEYBOARD="privateCommandKeyboard";
 private boolean privateCommandKeyboard(){
  return getPreferences(MODE_PRIVATE).getBoolean(PRIVATE_COMMAND_KEYBOARD,false);
 }
 private void applyCommandKeyboardPrivacy(){
  if(input==null)return;
  int options=android.view.inputmethod.EditorInfo.IME_ACTION_SEND;
  if(privateCommandKeyboard())options|=android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING;
  input.setImeOptions(options);
  if(input.hasFocus()){
   var ime=getSystemService(android.view.inputmethod.InputMethodManager.class);
   if(ime!=null)ime.restartInput(input);
  }
 }
 private CheckBox commandKeyboardPrivacyCheckbox(){
  CheckBox row=new CheckBox(this);
  row.setText("Не обучать клавиатуру на командах");
  row.setTextColor(FG);row.setTextSize(15);
  row.setButtonTintList(ColorStateList.valueOf(ACCENT));row.setMinHeight(dp(46));
  row.setChecked(privateCommandKeyboard());
  row.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   public void onViewAttachedToWindow(View v){row.setChecked(privateCommandKeyboard());}
   public void onViewDetachedFromWindow(View v){}
  });
  row.setOnCheckedChangeListener((view,enabled)->{
   getPreferences(MODE_PRIVATE).edit().putBoolean(PRIVATE_COMMAND_KEYBOARD,enabled).apply();
   applyCommandKeyboardPrivacy();
  });
  return row;
 }

 private boolean shouldOfferFirstSetup(){
  if(getPreferences(MODE_PRIVATE).getBoolean("firstSetupSeen",false))return false;
  try{
   PackageInfo p=getPackageManager().getPackageInfo(getPackageName(),0);
   return p.firstInstallTime==p.lastUpdateTime;
  }catch(PackageManager.NameNotFoundException ignored){return false;}
 }
  private void showFirstSetup(){
   if(firstSetup!=null)return;
   setupStep=Math.max(0,Math.min(2,getPreferences(MODE_PRIVATE).getInt(SETUP_STAGE,0)));
   hideKeyboard();
   Dialog d=new Dialog(this);
   d.requestWindowFeature(Window.FEATURE_NO_TITLE);
   d.setCanceledOnTouchOutside(false);
   LinearLayout root=new LinearLayout(this);
   root.setOrientation(1);root.setPadding(dp(16),dp(10),dp(16),dp(10));root.setBackground(bubble(BG,22));
   LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top);
   TextView h=label("Быстрая настройка",22,FG);
   h.setTypeface(null,Typeface.BOLD);h.setAccessibilityHeading(true);top.addView(h,new LinearLayout.LayoutParams(0,-2,1));
   Button later=button(top,"Позже",d::dismiss);later.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));later.setContentDescription("Закрыть настройку до следующего запуска");
   setupStepTitle=label("",15,ACCENT);setupStepTitle.setAccessibilityHeading(true);setupStepTitle.setPadding(0,dp(5),0,dp(7));root.addView(setupStepTitle);
   ScrollView scroll=setupScroll=new ScrollView(this);
   LinearLayout stack=new LinearLayout(this);stack.setOrientation(1);
   scroll.addView(stack,new ScrollView.LayoutParams(-1,-2));
   root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
   for(int i=0;i<3;i++){
    var panel=new LinearLayout(this);panel.setOrientation(1);stack.addView(panel);setupPanels[i]=panel;
   }
   var modelPanel=setupPanels[0];
   onboardingIllustration(modelPanel,"model","Пример: выбор и загрузка GigaAM v4");
   settingsHint(modelPanel,"GigaAM v4 распознаёт диктовку на телефоне. Интернет нужен только для скачивания.");
   setupModelDetail=settingsHint(modelPanel,"");
   setupModelAction=button(modelPanel,"Скачать по Wi-Fi",()->{
    if(modelChangeBlocked())return;
    var recommended=ModelOnboarding.RECOMMENDED;
    if(speech.ready(recommended)){
     useModel(recommended);setModelTransfer("GigaAM v4 подключена. Можно говорить.",false,-1);refreshFirstSetup();
    }else startDownload(recommended,false);
   });
   primary(setupModelAction,48);setupModelAction.setTextSize(16);
   setupTransferStatus=settingsHint(modelPanel,"");
   setupTransferStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
   setupTransferProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
   setupTransferProgress.setMax(100);setupTransferProgress.setContentDescription("Прогресс загрузки модели");
   setupTransferProgress.setProgressTintList(ColorStateList.valueOf(ACCENT));
   setupTransferProgress.setIndeterminateTintList(ColorStateList.valueOf(ACCENT));
   modelPanel.addView(setupTransferProgress,new LinearLayout.LayoutParams(-1,dp(10)));
   setupTransferCancel=button(modelPanel,"Отменить загрузку",this::cancelDownload);
   settingsHint(modelPanel,"Без модели остаются текстовые команды. Загрузку можно отложить.");

   var perms=setupPanels[1];
   onboardingIllustration(perms,"permissions","Пример: системный запрос разрешения");
   settingsHint(perms,"Android покажет запросы по очереди. Микрофон нужен для диктовки. Остальное включай только для нужных функций.");
   setupMicState=settingsHint(perms,"");
   setupContacts=setupOptional(perms,"Контакты · поиск номера по имени","quickSetupContacts");
   setupContactState=settingsHint(perms,"");
   setupNotifications=setupOptional(perms,"Уведомления · ход записи и загрузки","quickSetupNotifications");
   setupNotificationState=settingsHint(perms,"");
   setupAllPermissions=button(perms,"Выдать разрешения",this::beginSetupPermissions);primary(setupAllPermissions,48);setupAllPermissions.setTextSize(16);
   setupPermissionStatus=settingsHint(perms,"");
   setupPermissionStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
   button(perms,"Открыть карточку приложения",this::openOwnAppInfo);

   var keys=setupPanels[2];
   onboardingIllustration(keys,"keyboard","Пример: экран специальных возможностей Android");
   settingsHint(keys,"Чтобы феечка появлялась рядом с клавиатурой и вставляла текст, включи «"+getString(R.string.shadow_dictation_name)+"» в «Специальных возможностях» Android. Феечка слушает только по нажатию.");
   setupKeyboardState=settingsHint(keys,"");
   setupKeyboardState.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
   setupKeyboard=button(keys,"Включить Феечку у клавиатуры",this::setupEnableKeyboard);primary(setupKeyboard,48);setupKeyboard.setTextSize(16);
   button(keys,"Переключатель серый?",this::restrictedSetupHelp);
   settingsHint(keys,"Путь, название службы и меню зависят от оболочки. Назначать Тень Евы системным помощником не нужно.");

   sectionLabel(keys,"Системный ассистент · необязательно");
   settingsHint(keys,"Android сможет открывать Тень Евы системным жестом или кнопкой ассистента, если телефон это поддерживает. Для феечки возле клавиатуры этот выбор не нужен.");
   setupAssistantState=settingsHint(keys,"");
   setupAssistantState.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
   button(keys,"Сделать ассистентом по умолчанию",this::askRole);

   LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL);root.addView(footer);
   setupBack=button(footer,"Назад",()->showSetupStep(setupStep-1));
   setupBack.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
   setupNext=button(footer,"Далее",()->{
    if(setupStep<2)showSetupStep(setupStep+1);
    else{
     getPreferences(MODE_PRIVATE).edit().putBoolean("firstSetupSeen",true).remove(SETUP_STAGE).commit();
     d.dismiss();
    }
   });
   var nextSlot=new LinearLayout.LayoutParams(0,-2,2);nextSlot.setMarginStart(dp(8));setupNext.setLayoutParams(nextSlot);
   primary(setupNext,48);setupNext.setTextSize(16);
   d.setOnKeyListener((ignored,key,event)->{
    if(key!=KeyEvent.KEYCODE_BACK)return false;
    if(event.getAction()==KeyEvent.ACTION_UP){
     if(setupPermissionIndex>=0)return true;
     if(setupStep>0)showSetupStep(setupStep-1);else d.dismiss();
    }
    return true;
   });
   d.setContentView(root);firstSetup=d;
   d.setOnDismissListener(ignored->{
    if(firstSetup!=d)return;
    firstSetup=null;setupModelAction=setupKeyboard=setupNext=setupBack=null;
    setupModelDetail=setupKeyboardState=setupTransferStatus=setupStepTitle=setupAssistantState=null;
    setupMicState=setupContactState=setupNotificationState=null;
    setupContacts=setupNotifications=null;setupScroll=null;Arrays.fill(setupPanels,null);
    setupAllPermissions=null;setupPermissionStatus=null;
    setupPermissionIndex=-1;setupPermissionMessage="";setupRequests=List.of();
    setupTransferProgress=null;setupTransferCancel=null;
    if(commandPrivacySetting!=null)commandPrivacySetting.setChecked(privateCommandKeyboard());
    refreshDictationToggle();
   });
   d.show();
   Window w=d.getWindow();
   if(w!=null){
    w.setBackgroundDrawableResource(android.R.color.transparent);
    android.graphics.Rect visible=new android.graphics.Rect();
    pages.getWindowVisibleDisplayFrame(visible);
    int width=visible.width()>0?visible.width():getResources().getDisplayMetrics().widthPixels;
    int height=visible.height()>0?visible.height():getResources().getDisplayMetrics().heightPixels;
    w.setLayout(Math.min(dp(530),Math.max(dp(200),width-dp(16))),Math.max(dp(170),height-dp(22)));
   }
   showSetupStep(setupStep);
  }
  private void onboardingIllustration(LinearLayout panel,String asset,String alt){
   final android.graphics.Bitmap picture;
   try(var in=getAssets().open("onboarding/"+asset+".webp")){
    picture=android.graphics.BitmapFactory.decodeStream(in);
   }catch(java.io.IOException missing){return;}
   if(picture==null)return;
   ImageView image=new ImageView(this);
   image.setImageBitmap(picture);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
   image.setContentDescription(alt+". Нажми, чтобы увеличить.");
   image.setBackground(EvaGlass.pane(this,14,false));image.setPadding(dp(2),dp(2),dp(2),dp(2));
   int imageHeight=getResources().getConfiguration().screenHeightDp<610?132:172;
   var lp=new LinearLayout.LayoutParams(-1,dp(imageHeight));lp.bottomMargin=dp(7);panel.addView(image,lp);
   image.setOnClickListener(v->{
    ImageView full=new ImageView(this);full.setImageBitmap(picture);full.setAdjustViewBounds(true);
    full.setContentDescription(alt);
    FairyMenus.alert(this).setTitle("Иллюстрация шага").setView(full).setPositiveButton("Закрыть",null).show();
   });
  }
  private CheckBox setupOptional(LinearLayout parent,String text,String key){
   var box=new CheckBox(this);box.setText(text);box.setTextColor(FG);box.setTextSize(15);
   box.setButtonTintList(ColorStateList.valueOf(ACCENT));box.setMinHeight(dp(48));
   box.setChecked(getPreferences(MODE_PRIVATE).getBoolean(key,false));
   parent.addView(box);
   box.setOnCheckedChangeListener((v,checked)->{
    getPreferences(MODE_PRIVATE).edit().putBoolean(key,checked).apply();refreshSetupPermissions();
   });
   return box;
  }
  private void showSetupStep(int step){
   if(firstSetup==null)return;
   setupStep=Math.max(0,Math.min(2,step));
   getPreferences(MODE_PRIVATE).edit().putInt(SETUP_STAGE,setupStep).commit();
   for(int i=0;i<setupPanels.length;i++)setupPanels[i].setVisibility(i==setupStep?View.VISIBLE:View.GONE);
   setupStepTitle.setText("Шаг "+(setupStep+1)+" из 3  ·  "+SETUP_TITLES[setupStep]);
   setupBack.setVisibility(setupStep==0?View.GONE:View.VISIBLE);
   var scroll=setupScroll;scroll.post(()->scroll.scrollTo(0,0));
   refreshFirstSetup();
  }
  private void refreshFirstSetup(){
   if(firstSetup==null||setupModelAction==null)return;
   var recommended=ModelOnboarding.RECOMMENDED;
   boolean busy=downloadId()>0||preparing;
   boolean ready=speech.ready(recommended),activeModel=ready&&modelReady()&&recommended==chosen;
   setupModelDetail.setText(ModelOnboarding.detail(recommended,ready,LocalSpeech.bundled(recommended)));
   renderSetupTransfer();
   setupModelAction.setText(activeModel?"GigaAM v4 используется":ready?"Использовать установленную модель":
    busy?"Подготавливаю модель…":modelTransferStatus.isEmpty()?"Скачать по Wi-Fi":"Повторить по Wi-Fi");
   setupModelAction.setEnabled(!busy&&!activeModel);
   boolean audio=granted(Manifest.permission.RECORD_AUDIO);
   boolean enabled=dictationPrefs().getBoolean("enabled",false),access=ShadowAccessChecks.serviceEnabled(this);
   boolean keyboardReady=enabled&&access&&audio;
   setupKeyboard.setText(!audio?"Сначала разрешить микрофон":keyboardReady?"Феечка включена":access?"Включить Феечку у клавиатуры":"Открыть спецвозможности Android");
   setupKeyboard.setEnabled(!keyboardReady);
   setupKeyboardState.setText(keyboardReady?(modelReady()?"Включено. Феечка появится рядом с клавиатурой.":"Включено. Для диктовки ещё нужна модель из шага 1.")
    :access?"Доступ к вставке включён. Осталось включить Феечку в приложении"+(audio?".":" и разрешить микрофон.")
    :enabled?"Феечка ждёт разрешения на вставку. Вернись сюда после включения службы."
    :"Не включено. При необходимости можно настроить позже.");
   refreshSetupPermissions();
   setupAssistantState.setText(switch(setupAssistantStatus()){
    case 1->"Тень Евы выбрана ассистентом по умолчанию.";
    case 0->"Тень Евы не выбрана. Этот шаг можно пропустить.";
    default->"Текущий выбор можно посмотреть в настройках Android. Этот шаг можно пропустить.";
   });
   setupNext.setText(switch(setupStep){
    case 0->activeModel||busy?"Далее":"Пропустить загрузку";
    case 1->audio?"Далее":"Продолжить без микрофона";
    default->keyboardReady?"Готово":"Не сейчас · завершить";
   });
  }
  private boolean granted(String permission){return checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED;}
  private List<SetupPermission> chosenSetupPermissions(){
   var selected=new ArrayList<SetupPermission>();
   selected.add(SETUP_PERMISSIONS.get(0));
   if(setupContacts!=null&&setupContacts.isChecked())selected.add(SETUP_PERMISSIONS.get(1));
   if(setupNotifications!=null&&setupNotifications.isChecked())selected.add(SETUP_PERMISSIONS.get(2));
   return selected;
  }
  private void refreshSetupPermissions(){
   if(setupAllPermissions==null||setupPermissionStatus==null)return;
   boolean prompting=setupPermissionIndex>=0;
   boolean complete=chosenSetupPermissions().stream().allMatch(p->granted(p.permission()));
   setupAllPermissions.setEnabled(!prompting&&!complete);
   setupAllPermissions.setText(complete?"Выбранные разрешения выданы":"Выдать разрешения");
   setupContacts.setEnabled(!prompting);setupNotifications.setEnabled(!prompting);
   setupBack.setEnabled(!prompting);setupNext.setEnabled(!prompting);
   setupMicState.setText("Микрофон: "+(granted(Manifest.permission.RECORD_AUDIO)?"разрешён":"не разрешён"));
   setupContactState.setText(granted(Manifest.permission.READ_CONTACTS)?"Контакты уже разрешены.":"Необязательно. Без доступа можно звонить по номеру.");
   setupNotificationState.setText(granted(Manifest.permission.POST_NOTIFICATIONS)?"Уведомления уже разрешены.":"Необязательно. Статус всё равно виден в приложении.");
   setupPermissionStatus.setText(setupPermissionMessage);
   setupPermissionStatus.setVisibility(setupPermissionMessage.isEmpty()?View.GONE:View.VISIBLE);
  }
  private void beginSetupPermissions(){
   if(firstSetup==null||setupPermissionIndex>=0)return;
   setupRequests=List.copyOf(chosenSetupPermissions());
   setupPermissionIndex=0;
   nextSetupPermission();
  }
  private void nextSetupPermission(){
   if(firstSetup==null||setupPermissionIndex<0||isFinishing()||isDestroyed())return;
   while(setupPermissionIndex<setupRequests.size()){
    SetupPermission step=setupRequests.get(setupPermissionIndex);
    if(granted(step.permission())){setupPermissionIndex++;continue;}
    setupPermissionMessage="Запрашиваю: "+step.label()+" ("+step.purpose()+").";
    refreshSetupPermissions();
    requestPermissions(new String[]{step.permission()},SETUP_PERMISSION);
    return;
   }
   setupPermissionIndex=-1;
   var missing=new ArrayList<String>();
   for(var step:setupRequests)if(!granted(step.permission()))missing.add(step.label());
   setupPermissionMessage=missing.isEmpty()?"Все выбранные разрешения выданы.":
       "Не выдано: "+String.join(", ",missing)+". Можно продолжить или разрешить позже в карточке приложения.";
   refreshFirstSetup();
  }
  private void setupEnableKeyboard(){
   if(!granted(Manifest.permission.RECORD_AUDIO)){
    showSetupStep(1);setupPermissionMessage="Для Феечки у клавиатуры сначала нужен микрофон.";
    refreshFirstSetup();return;
   }
   enableDictation();refreshFirstSetup();
  }
  private void restrictedSetupHelp(){
   FairyMenus.alert(this).setTitle("Если переключатель серый")
    .setMessage("Если доверяешь источнику APK, открой карточку приложения. В меню ⋮ найди «Разрешить ограниченные настройки» — если такой пункт есть. Затем вернись в «Спецвозможности» и включи службу Тени Евы. На некоторых телефонах этот шаг не нужен.")
    .setNegativeButton("Закрыть",null).setPositiveButton("Карточка приложения",(d,w)->openOwnAppInfo()).show();
  }
 private void openOwnAppInfo(){
   try{
    startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.fromParts("package",getPackageName(),null)));
   }catch(android.content.ActivityNotFoundException ex){
    if(setupKeyboardState!=null)setupKeyboardState.setText("Открой настройки телефона → Приложения → Тень Евы.");
   }
  }
  private void renderSetupTransfer(){
   if(setupTransferStatus==null)return;
   String text=modelTransferStatus;
   if(text.isEmpty()&&downloadId()>0)text="Проверяю состояние загрузки "+ModelOnboarding.title(downloadModel())+"…";
   if(text.isEmpty()&&preparing)text="Проверяю и устанавливаю модель…";
   if(!text.contentEquals(setupTransferStatus.getText()))setupTransferStatus.setText(text);
   setupTransferStatus.setVisibility(text.isEmpty()?View.GONE:View.VISIBLE);
   boolean loading=modelTransferBusy||downloadId()>0||preparing;
   setupTransferProgress.setVisibility(loading?View.VISIBLE:View.GONE);
   setupTransferProgress.setIndeterminate(modelTransferPercent<0);
   if(modelTransferPercent>=0)setupTransferProgress.setProgress(modelTransferPercent);
   setupTransferCancel.setVisibility(downloadId()>0&&!preparing?View.VISIBLE:View.GONE);
  }
  private void setModelTransfer(String text,boolean busy,int percent){
   modelTransferStatus=text;modelTransferBusy=busy;modelTransferPercent=percent;
   status.setText(text);
   progress.setIndeterminate(percent<0);
   if(percent>=0)progress.setProgress(percent);
   renderSetupTransfer();
  }
  private void pickFirstModel(){
  if(modelChangeBlocked())return;
  var rows=new ArrayList<CommandAppDialog.Choice>();
  for(var m:ModelOnboarding.CATALOG){
   String label=ModelOnboarding.title(m)+(m==ModelOnboarding.RECOMMENDED?" · Рекомендуется":"");
   rows.add(new CommandAppDialog.Choice(label,ModelOnboarding.detail(m,speech.ready(m),LocalSpeech.bundled(m)),
    firstModel==m,()->{firstModel=m;modelTransferStatus="";updateModel();}));
  }
  CommandAppDialog.show(this,"Выбрать офлайн-модель","Языки и размер указаны под каждой моделью.",rows,
   new CommandAppDialog.Action("Отмена",false,null));
 }
 private void confirmDownload(){
  if(modelChangeBlocked())return;
  LocalSpeech.Model m=firstModel;
  if(speech.ready(m)){
   useModel(m);
   setModelTransfer(ModelOnboarding.title(m)+" подключена. Можно говорить.",false,-1);
  }else confirmDownload(m);
 }
 private void confirmDownload(LocalSpeech.Model m){
  if(downloadId()>0||preparing||speech.ready(m))return;
  String summary=ModelOnboarding.detail(m,false,false)+". После установки интернет для речи не нужен.";
  if(modelReady())summary+=" Активная модель останется прежней.";
  CommandAppDialog.show(this,"Скачать "+ModelOnboarding.title(m)+"?",summary,java.util.List.of(),
   new CommandAppDialog.Action("По Wi-Fi",true,()->{showSettings(false);startDownload(m,false);}),
   new CommandAppDialog.Action("Любая сеть",false,()->{showSettings(false);startDownload(m,true);}),
   new CommandAppDialog.Action("Не сейчас",false,null));
 }
 private void startDownload(LocalSpeech.Model m,boolean mobile){
  if(downloadId()>0||preparing||speech.ready(m))return;
  if(!modelReady())firstModel=m;
  long need=m.archiveSize()*2+32*1024*1024;
  for(long n:m.sizes)need+=n;
  if(getNoBackupFilesDir().getUsableSpace()<need){setModelTransfer("Мало места для распаковки. Нужно около "+((need+99999999)/100000000*100)+" МБ свободного места.",false,-1);return;}
  try{
   long id=transfer.start(m,mobile);
   if(!getPreferences(MODE_PRIVATE).edit().putLong("modelDownloadId",id).putString("modelDownloadType",m.name()).commit()){
    transfer.remove(id);setModelTransfer("Не удалось сохранить загрузку. Попробуй ещё раз.",false,-1);return;
   }
   setModelTransfer("Запускаю загрузку "+ModelOnboarding.title(m)+"…",true,-1);updateModel();pollDownload();
  }catch(RuntimeException e){setModelTransfer("Не удалось запустить загрузку. Попробуй ещё раз или подключи готовый архив.",false,-1);}
 }
 private void clearDownload(long id){
  if(id>0&&downloadId()==id){transfer.remove(id);getPreferences(MODE_PRIVATE).edit().remove("modelDownloadId").remove("modelDownloadType").commit();}
 }
 private void cancelDownload(){if(preparing)return;clearDownload(downloadId());setModelTransfer("Загрузка отменена.",false,-1);updateModel();}
 private void pollDownload(){
  long id=downloadId();if(id<=0||preparing)return;
  try{
   ModelDownload.State st=transfer.query(id);
   if(st==null||st.status()==DownloadManager.STATUS_FAILED){clearDownload(id);setModelTransfer(ModelDownload.explanation(st),false,-1);updateModel();return;}
   if(st.status()==DownloadManager.STATUS_SUCCESSFUL){
    var uri=transfer.uri(id);
    if(uri==null){clearDownload(id);setModelTransfer("Скачанный архив не открылся. Попробуй ещё раз.",false,-1);updateModel();return;}
    prepareArchive(uri,downloadModel(),id);return;
   }
   showDownloadState(st,downloadModel());
  }catch(RuntimeException ex){clearDownload(id);setModelTransfer("Загрузчик Android недоступен. Можно подключить готовый архив.",false,-1);updateModel();}
 }
 private void showDownloadState(ModelDownload.State st,LocalSpeech.Model m){
   String name=ModelOnboarding.title(m);
   int percent=st.total()>0?(int)Math.max(0,Math.min(100,st.bytes()*100/st.total())):-1;
   if(st.status()==DownloadManager.STATUS_PAUSED){
    setModelTransfer(name+" · "+ModelDownload.explanation(st),true,percent);
   }else if(st.status()==DownloadManager.STATUS_PENDING){
    setModelTransfer(name+" · Загрузка в очереди Android…",true,percent);
   }else if(percent>=0){
    setModelTransfer("Скачиваю "+name+" · "+percent+"% · "+
        ModelOnboarding.size(st.bytes())+" из "+ModelOnboarding.size(st.total()),true,percent);
   }else{
    setModelTransfer(name+" · Подключаюсь к серверу моделей…",true,-1);
   }
  }
  private static final Object INSTALL_LOCK=new Object();
 private void prepareArchive(android.net.Uri uri,LocalSpeech.Model requested,long download){
  if(preparing||isDestroyed()||(download<=0&&downloadId()>0))return;
     preparing=true;
   setModelTransfer("Архив готов. Проверяю и устанавливаю "+ModelOnboarding.title(requested)+"…",true,-1);
   updateModel();
  io.execute(()->{
   String failure=null;
   boolean verified=false;
   try{
    synchronized(INSTALL_LOCK){speech.installArchive(getApplicationContext(),uri,requested);}
    verified=speech.ready(requested);
    if(!verified)failure="Android не подтвердил установку модели.";
   }catch(Exception|LinkageError ex){failure=ex instanceof java.io.IOException&&ex.getMessage()!=null?ex.getMessage():
       "Не получилось установить модель. Попробуй скачать ещё раз.";}
   final String error=failure;
   final boolean installed=verified;
   runOnUiThread(()->{
    clearDownload(download);
    LocalSpeech.Model saved=storedActiveModel();
    LocalSpeech.Model next=ModelOnboarding.afterInstall(saved,requested,installed);
    if(installed&&next==requested)persistActiveModel(requested);
    if(isDestroyed())return;
    preparing=false;
    if(installed){
     if(next!=null&&(next!=chosen||!activeModelSelected))useModel(next);
     String name=ModelOnboarding.title(requested);
     setModelTransfer(next==requested?name+" подключена. Теперь можно пользоваться голосовыми командами.":
       name+" установлена. Активную модель не меняла. Для смены открой «Модели» и нажми «Использовать».",false,-1);
     face.happy();
    }else setModelTransfer(error,false,-1);
    updateModel();
   });
  });
 }
 private void chooseModel(){
  if(modelChangeBlocked())return;
  var content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
  content.setPadding(dp(20),dp(4),dp(20),dp(12));
  var scroll=new ScrollView(this);scroll.addView(content);
  var dialog=FairyMenus.alert(this).setTitle("Модели распознавания").setView(scroll)
    .setNegativeButton("Закрыть",null).create();
  for(var m:ModelOnboarding.CATALOG){
   boolean installed=speech.ready(m),selected=activeModelSelected&&chosen==m;
   String capacity=installed ? formatMb(m.installedSize())+" на устройстве"
      : formatMb(m.archiveSize())+" загрузка";
   String state=speech.sharedReady(m)?"Из Мешочка Евы":(selected?"Выбрана · ":"")+(installed?"Скачана":"Не скачана");
   section(content,ModelOnboarding.title(m)+(m==ModelOnboarding.RECOMMENDED?" · Рекомендуется":""),m.description()+"\n"+(LocalSpeech.bundled(m)?"Встроена · работает без загрузки":state+" · "+capacity));
   if(installed){
    if(!selected){
     button(content,"Использовать "+m.label,()->{
      if(modelChangeBlocked()||!speech.ready(m))return;
      useModel(m);dialog.dismiss();
     });
     if(!LocalSpeech.bundled(m)&&speech.localReady(m))button(content,"Удалить "+m.label,()->{dialog.dismiss();confirmDeleteModel(m);});
    }
   }else button(content,"Скачать "+m.label,()->{dialog.dismiss();confirmDownload(m);});
  }
  dialog.show();
 }
 private String formatMb(long bytes){return Math.round(bytes/1000000.0)+" МБ";}
 private boolean modelChangeBlocked(){
  if(current==null&&!preparing&&downloadId()<=0&&!MicLease.busy())return false;
  Toast.makeText(this,"Заверши запись, распознавание или установку модели.",Toast.LENGTH_SHORT).show();
  return true;
 }
 private void useModel(LocalSpeech.Model m){
  if(!speech.ready(m))return;
  chosen=m;activeModelSelected=true;
  persistActiveModel(m);
  io.execute(speech::close);
  updateModel();
 }
 private void confirmDeleteModel(LocalSpeech.Model m){
  if((activeModelSelected&&m==chosen)||LocalSpeech.bundled(m)||!speech.localReady(m)||modelChangeBlocked())return;
  FairyMenus.alert(this).setTitle("Удалить "+m.label+"?")
   .setMessage("Освободится около "+formatMb(m.installedSize())+". Активная модель и словарь не изменятся. Позже эту модель можно скачать снова.")
   .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,w)->{
    if((activeModelSelected&&m==chosen)||LocalSpeech.bundled(m)||!speech.localReady(m)||modelChangeBlocked())return;
    Object lease=new Object();
    if(!MicLease.acquire(lease)){
     Toast.makeText(this,"Сначала заверши запись или распознавание.",Toast.LENGTH_SHORT).show();
     return;
    }
    preparing=true;updateModel();
    try{
     io.execute(()->{
      boolean deleted=false;
      try{synchronized(INSTALL_LOCK){speech.delete(m);deleted=true;}}
      catch(java.io.IOException|RuntimeException ignored){}
      finally{MicLease.release(lease);}
      final boolean ok=deleted;
      runOnUiThread(()->{
       if(isDestroyed())return;
       preparing=false;updateModel();
       Toast.makeText(this,ok?"Модель удалена.":"Не удалось удалить все файлы модели.",Toast.LENGTH_SHORT).show();
      });
     });
    }catch(java.util.concurrent.RejectedExecutionException stopped){
     MicLease.release(lease);preparing=false;updateModel();
    }
   }).show();
 }

 @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putString("firstModel",firstModel.name());if(importModel!=null)out.putString("importModel",importModel.name());out.putBoolean("settingsOpen",settingsOpen&&!closeChatSettingsOnResume);out.putBoolean("firstSetupOpen",firstSetup!=null&&firstSetup.isShowing());if(settingsSection!=null)out.putString("settingsSection",settingsSection.name());}
 private void pinFairy(){
  var widgets=getSystemService(android.appwidget.AppWidgetManager.class);
  if(widgets!=null&&widgets.isRequestPinAppWidgetSupported()){
   if(widgets.requestPinAppWidget(new ComponentName(this,ShadowWidget.class),null,null)){
    status.setText("Подтверди добавление феи на рабочем столе.");return;
   }
  }
  status.setText("На рабочем столе зажми пустое место, открой «Виджеты» и выбери «Тень Евы · фея».");
 }
 private OfflineVoiceOptions voiceOptions(){return OfflineVoiceOptions.load(getPreferences(MODE_PRIVATE));}
 private boolean voiceEnabled(){return voiceOptions().enabled();}
 private void ensureVoice(){
  if(voice!=null&&(voice.state()==OfflineVoice.State.READY||voice.state()==OfflineVoice.State.INITIALIZING))return;
  if(isDestroyed())return;
  if(voice!=null)voice.close();
  voice=new OfflineVoice(this,state->{
   if(isDestroyed())return;
   paintVoice();
   if(refreshVoiceOptions!=null)refreshVoiceOptions.run();
  });
  paintVoice();
 }
 private void paintVoice(){
  var options=voiceOptions();
  if(!options.enabled()){voiceButton.setText("Офлайн-голос: выключен");return;}
  if(voice==null||voice.state()==OfflineVoice.State.INITIALIZING){voiceButton.setText("Офлайн-голос: проверяю…");return;}
  voiceButton.setText(voice.state()==OfflineVoice.State.READY?"Офлайн-голос: "+options.preset().title:"Офлайн-голос: нужен русский голос");
 }
 private void voiceMenu(){
  final var saved=voiceOptions();
  final var styles=OfflineVoiceOptions.Preset.values();
  var root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(dp(2),dp(6),dp(2),dp(4));

  root.addView(label("Для ответов ассистента. Работает с установленным русским голосом Android, без сети. Диктовку не меняет.",14,MUTED));
  var enabled=new Switch(this);enabled.setText("Озвучивать ответы");enabled.setTextColor(FG);
  enabled.setChecked(saved.enabled());enabled.setMinHeight(dp(48));root.addView(enabled);
  root.addView(label("Характер голоса",15,FG));
  var preset=new Spinner(this);
  String[] presetNames=Arrays.stream(styles).map(p->p.title).toArray(String[]::new);
  var presetAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,presetNames);
  preset.setAdapter(presetAdapter);preset.setSelection(saved.preset().ordinal());
  preset.setMinimumHeight(dp(48));preset.setContentDescription("Характер голоса");root.addView(preset);
  var character=label(saved.preset().description,13,MUTED);root.addView(character);
  preset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   @Override public void onItemSelected(AdapterView<?> parent,View view,int position,long id){character.setText(styles[position].description);}
   @Override public void onNothingSelected(AdapterView<?> parent){}
  });
  root.addView(label("Русский офлайн-голос",15,FG));
  var baseVoice=new Spinner(this);baseVoice.setMinimumHeight(dp(48));baseVoice.setContentDescription("Русский офлайн-голос");root.addView(baseVoice);
  var stateText=label("",13,MUTED);root.addView(stateText);
  var ids=new ArrayList<String>();ids.add("");
  Runnable listen=()->{
   int position=baseVoice.getSelectedItemPosition();
   String id=position>=0&&position<ids.size()?ids.get(position):"";
   int style=Math.max(0,preset.getSelectedItemPosition());
   var selection=new OfflineVoiceOptions(enabled.isChecked(),styles[style],id);
   if(!active||current!=null||voice==null||!voice.speak("Привет! Я Ева. Чем займёмся сегодня?",selection)){
    stateText.setText("Этот голос не удалось воспроизвести. Попробуй «Автоматически» или проверь русский голос Android.");
   }else stateText.setText("Послушай, как звучит этот вариант. Настройки сохранятся только по кнопке «Сохранить».");
  };
  var preview=button(root,"Послушать",listen);
  final Runnable refresh=()->{
   int before=baseVoice.getSelectedItemPosition();
   String preferred=before>=0&&before<ids.size()?ids.get(before):saved.voiceId();
   var available=voice==null?List.<String>of():voice.installedVoiceIds();
   ids.clear();ids.add("");ids.addAll(available);
   if(!preferred.isEmpty()&&!ids.contains(preferred))ids.add(preferred);
   var labels=new ArrayList<String>();labels.add("Автоматически");
   for(int n=0;n<available.size();n++)labels.add("Голос "+(n+1)+" · "+available.get(n));
   if(labels.size()<ids.size())labels.add("Ранее выбранный голос недоступен");
   baseVoice.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
   baseVoice.setSelection(Math.max(0,ids.indexOf(preferred)));
   boolean ready=voice!=null&&voice.state()==OfflineVoice.State.READY&&!available.isEmpty();
   baseVoice.setEnabled(ready);
   preview.setEnabled(ready);
   if(ready)stateText.setText("Можно послушать голос, не включая озвучку ответов.");
   else if(voice!=null&&voice.state()==OfflineVoice.State.INITIALIZING)stateText.setText("Проверяю установленные голоса…");
   else stateText.setText("Нет доступного русского офлайн-голоса. Установи его в настройках синтеза речи Android.");
  };
  Runnable save=()->{
    int position=baseVoice.getSelectedItemPosition();
    String id=position>=0&&position<ids.size()?ids.get(position):"";
    new OfflineVoiceOptions(enabled.isChecked(),styles[Math.max(0,preset.getSelectedItemPosition())],id)
        .save(getPreferences(MODE_PRIVATE));
    if(!enabled.isChecked()&&voice!=null)voice.stop();
    paintVoice();
  };
  Runnable androidSettings=()->{
    if(voice!=null){voice.close();voice=null;}
    if(!safeStart(new Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))){
     android.widget.Toast.makeText(this,"Открой настройки Android → Синтез речи и установи русский офлайн-голос.",android.widget.Toast.LENGTH_LONG).show();
    }
  };
  var dialog=CommandAppDialog.showContent(this,"Офлайн-голос",null,List.of(),root,true,
    new CommandAppDialog.Action("Сохранить",true,save),
    new CommandAppDialog.Action("Настройки Android",false,androidSettings),
    new CommandAppDialog.Action("Отмена",false,null));
  if(dialog==null)return;
  dialog.setOnDismissListener(d->{if(refreshVoiceOptions==refresh)refreshVoiceOptions=null;if(voice!=null)voice.stop();});
  refreshVoiceOptions=refresh;ensureVoice();refresh.run();
 }
 private void speakIfPossible(String line){
  var options=voiceOptions();
  if(!options.enabled()||!active||current!=null)return;
  ensureVoice();if(voice!=null)voice.speak(line,options);
 }
 private boolean handleOnline(String raw){
  if(OnlineSearchRoute.reader(raw)){OnlineSearch.reader(this);return true;}
  var request=OnlineSearchRoute.parse(raw);
  if(request!=null){OnlineSearch.confirm(this,getPreferences(MODE_PRIVATE),request,this::openOnline);return true;}
  var weatherRequest=WeatherPlaces.command(raw);
  if(weatherRequest!=null){
   var period=weatherRequest.period();
   if(weatherRequest.chooseCity())weather(null,period);
   else if("москва".equalsIgnoreCase(weatherRequest.city()))weather(WeatherData.City.MOSCOW,period);
   else if("люберцы".equalsIgnoreCase(weatherRequest.city()))weather(WeatherData.City.LYUBERTSY,period);
   else weatherCityPicker(weatherRequest.city(),period);
   return true;
  }
  return false;
 }
 private void openOnline(OnlineSearchRoute.Provider provider,String question){
  if(isFinishing()||isDestroyed()||!active)return;
  if(settingsOpen)showSettings(false);
  closeOnline();closeWeather();hideKeyboard();
  statusReply.setVisibility(View.GONE);
  if(this instanceof WidgetAssistantActivity widget)widget.onlineSize(true);
  onlinePanel=new OnlineSearchPanel(this,provider,question,this::closeOnline);
  onlineChat.addView(onlinePanel,new LinearLayout.LayoutParams(-1,-1));
  onlineChat.setVisibility(View.VISIBLE);
  queueFlexLayout();
 }
 private void closeOnline(){
  if(onlinePanel==null)return;
  onlinePanel.close();onlinePanel=null;
  onlineChat.removeAllViews();onlineChat.setVisibility(View.GONE);
  if(weatherChat.getVisibility()!=View.VISIBLE)statusReply.setVisibility(View.VISIBLE);
  if(this instanceof WidgetAssistantActivity widget)widget.onlineSize(false);
  queueFlexLayout();
 }
 private void weather(WeatherData.City city){weather(city,WeatherData.Period.NOW);}
 private void weather(WeatherData.City city,WeatherData.Period period){
  if(!active||current!=null)return;
  if(city==null){weatherCityPicker(null,period);return;}
  String cache=period==WeatherData.Period.NOW?city.name():city.name()+"_"+period.name();
  weatherForecast(city.label(),cache,period,()->WeatherData.summary(city,period));
 }
 private boolean currentWeather(int ticket){
  return active&&!isDestroyed()&&!settingsOpen&&weatherTicket==ticket&&weatherChat.getVisibility()==View.VISIBLE;
 }
 private void closeWeather(){
  if(weatherChat==null||weatherChat.getVisibility()!=View.VISIBLE)return;
  weatherTicket++;weatherLoading=false;
  Voice stopped=weatherVoice;weatherVoice=null;
  if(stopped!=null&&stopped==current)abandon();
  weatherChat.setVisibility(View.GONE);weatherChat.removeAllViews();
  statusReply.setVisibility(View.VISIBLE);
  status.setText(modelReady()?"Готова слушать.":"Чтобы говорить, сначала скачай модель.");
 }
 private int openWeather(){
  closeOnline();
  if(settingsOpen)showSettings(false);
  hideKeyboard();
  int ticket=++weatherTicket;
  weatherLoading=false;
  weatherChat.removeAllViews();
  weatherChat.setVisibility(View.VISIBLE);
  statusReply.setVisibility(View.GONE);
  homePage.post(()->{if(currentWeather(ticket))homePage.smoothScrollTo(0,Math.max(0,weatherChat.getTop()-dp(8)));});
  return ticket;
 }
 private void hideWeatherKeyboard(EditText city){
  var imm=getSystemService(android.view.inputmethod.InputMethodManager.class);
  if(imm!=null)imm.hideSoftInputFromWindow(city.getWindowToken(),0);
  city.clearFocus();
 }
 private LinearLayout weatherBubble(String title){
  weatherChat.removeAllViews();
  var row=new LinearLayout(this);row.setGravity(Gravity.TOP);
  row.setPadding(0,dp(10),0,dp(6));
  var avatar=ShadowIdentity.avatarView(this,ShadowIdentity.Surface.FAIRY,new ShadowAvatar(this,false));
  avatar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  var av=new LinearLayout.LayoutParams(dp(40),dp(40));av.rightMargin=dp(8);row.addView(avatar,av);
  var bubble=new LinearLayout(this);bubble.setOrientation(LinearLayout.VERTICAL);
  bubble.setPadding(dp(14),dp(11),dp(14),dp(12));bubble.setBackground(bubble(PANEL,18));
  row.addView(bubble,new LinearLayout.LayoutParams(0,-2,1));
  var heading=label(title,17,ACCENT);heading.setTypeface(null,Typeface.BOLD);heading.setAccessibilityHeading(true);
  bubble.addView(heading);
  weatherChat.addView(row,new LinearLayout.LayoutParams(-1,-2));
  return bubble;
 }
 private TextView weatherLine(LinearLayout parent,String message){
  var answer=label(message,16,FG);
  answer.setLineSpacing(dp(3),1f);answer.setPadding(0,dp(6),0,dp(4));
  answer.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  parent.addView(answer,new LinearLayout.LayoutParams(-1,-2));
  return answer;
 }
 private void weatherLink(LinearLayout parent){
  var link=label("Источник: "+WeatherData.SOURCE_LABEL,13,MUTED);
  link.setPaintFlags(link.getPaintFlags()|android.graphics.Paint.UNDERLINE_TEXT_FLAG);
  link.setGravity(Gravity.CENTER_VERTICAL);link.setMinHeight(dp(44));
  link.setFocusable(true);link.setOnClickListener(v->safeStart(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(WeatherData.SOURCE_URL))));
  parent.addView(link,new LinearLayout.LayoutParams(-1,-2));
 }
 private void weatherCityPicker(String directCity,WeatherData.Period period){
  if(!active||current!=null)return;
  int ticket=openWeather();
  var panel=weatherBubble(period.label);
  weatherLine(panel,"В каком городе? Назови его или набери. Для поиска и прогноза нужен интернет.");
  var favorites=new LinearLayout(this);favorites.setOrientation(LinearLayout.HORIZONTAL);panel.addView(favorites);
  for(WeatherData.City city:WeatherData.City.values()){
   var slot=new LinearLayout(this);slot.setPadding(dp(2),0,dp(2),0);
   favorites.addView(slot,new LinearLayout.LayoutParams(0,-2,1));
   button(slot,city.label(),()->{if(currentWeather(ticket)&&current==null)weather(city,period);});
  }
  var cityName=new EditText(this);
  cityName.setTextColor(FG);cityName.setHintTextColor(MUTED);cityName.setTextSize(16);
  cityName.setSingleLine(true);cityName.setHint("Название города");
  cityName.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
  cityName.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
  cityName.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
  if(directCity!=null)cityName.setText(directCity);
  panel.addView(cityName,new LinearLayout.LayoutParams(-1,-2));
  var info=label("",14,MUTED);info.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);panel.addView(info);
  var outcomes=new LinearLayout(this);outcomes.setOrientation(LinearLayout.VERTICAL);
  panel.addView(outcomes);
  boolean[] direct={directCity!=null};
  int[] searches={0};
  Runnable find=()->{
   if(!currentWeather(ticket)||current!=null)return;
   int revision=++searches[0];
   String query=WeatherPlaces.query(cityName.getText().toString());
   boolean auto=direct[0];direct[0]=false;outcomes.removeAllViews();
   if(query==null){weatherLoading=false;info.setText("Введи название города.");return;}
   hideWeatherKeyboard(cityName);
   weatherLoading=true;info.setText("Ищу город…");
   network.execute(()->{
    List<WeatherPlaces.Place> found;
    try{found=WeatherPlaces.search(query);}catch(Exception bad){found=null;}
    final var result=found;
    runOnUiThread(()->{
     if(!currentWeather(ticket)||revision!=searches[0])return;
     weatherLoading=false;
     if(!Objects.equals(query,WeatherPlaces.query(cityName.getText().toString()))){
      info.setText("Название изменилось. Нажми «Найти город».");return;
     }
     if(result==null){info.setText("Не удалось найти город. Проверь интернет.");return;}
     if(result.isEmpty()){info.setText("Город не найден. Проверь написание или добавь область.");return;}
     var exact=auto?WeatherPlaces.uniqueExact(query,result):null;
     if(exact!=null&&current==null){weatherForecast(exact.label(),null,period,()->WeatherData.summary(exact,period));return;}
     info.setText("Выбери нужный город:");
     for(var place:result)button(outcomes,place.label(),()->{
      if(currentWeather(ticket)&&current==null)weatherForecast(place.label(),null,period,()->WeatherData.summary(place,period));
     });
    });
   });
  };
  cityName.setOnEditorActionListener((v,id,event)->{
   if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;
   find.run();return true;
  });
  button(panel,"Найти город",find);
  Button[] voiceEntry={null};
  voiceEntry[0]=button(panel,"Сказать город",()->{
   if(!currentWeather(ticket))return;
   if(weatherVoice!=null&&weatherVoice==current){
    stopVoice(current);voiceEntry[0].setEnabled(false);info.setText("Распознаю название…");return;
   }
   if(weatherLoading||current!=null)return;
   if(!modelReady()){info.setText("Сначала установи модель. Город можно ввести вручную.");return;}
   if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
    info.setText("Разреши микрофон и нажми «Сказать город» ещё раз.");
    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},8);return;
   }
   hideWeatherKeyboard(cityName);
   weatherVoice=startVoice(true,(result,error)->{
    weatherVoice=null;
    if(!currentWeather(ticket))return;
    voiceEntry[0].setEnabled(true);voiceEntry[0].setText("Сказать город");
    if(error!=null||result.isBlank()){info.setText(error==null?"Не услышала название города.":error);return;}
    String cleaned=WeatherPlaces.query(result);
    cityName.setText(cleaned==null?result:cleaned);
    info.setText("Проверь название и нажми «Найти город».");
   });
   if(weatherVoice!=null){voiceEntry[0].setText("Закончить запись");info.setText("Слушаю название города…");}
   else info.setText("Микрофон занят. Попробуй ещё раз.");
  });
  button(panel,"Свернуть",this::closeWeather);
  if(directCity!=null)cityName.post(()->{if(currentWeather(ticket))find.run();});
 }
 private void weatherForecast(String cityLabel,String cachedCity,WeatherData.Period period,java.util.concurrent.Callable<String> lookup){
  if(!active||current!=null)return;
  int ticket=openWeather();
  String title=period==WeatherData.Period.NOW?cityLabel:period.label+" · "+cityLabel;
  var pending=weatherBubble(title);
  weatherLine(pending,"Проверяю погоду…");
  button(pending,"Свернуть",this::closeWeather);
  weatherLoading=true;
  network.execute(()->{
   String content;boolean fromCache=false;
   var prefs=getPreferences(MODE_PRIVATE);
   try{
    content=lookup.call();
    if(cachedCity!=null)prefs.edit().putString("weather_"+cachedCity,content)
        .putLong("weather_time_"+cachedCity,System.currentTimeMillis()).apply();
   }catch(Exception ex){
    String cached=cachedCity==null?null:prefs.getString("weather_"+cachedCity,null);
    if(cached==null)content="Не удалось получить прогноз. Проверь интернет и попробуй ещё раз.";
    else{
     String stamp=java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT,java.text.DateFormat.SHORT)
         .format(new java.util.Date(prefs.getLong("weather_time_"+cachedCity,0)));
     content="Свежий прогноз недоступен. Последнее обновление: "+stamp+".\n\n"+cached;
    }
    fromCache=true;
   }
   String announced=content;boolean stale=fromCache;
   runOnUiThread(()->{
    if(!currentWeather(ticket)||current!=null)return;
    weatherLoading=false;
    var answer=weatherBubble(title);
    weatherLine(answer,announced);
    weatherLink(answer);
    button(answer,"Другой город",()->weatherCityPicker(null,period));
    button(answer,"Свернуть",this::closeWeather);
    if(!stale)speakIfPossible(cityLabel+". "+announced.replace('\n',' '));
   });
  });
 }
 private String candidateLabel(ComponentName wanted){return aliases.selectedLabel(wanted);}
 private void aliasSettings(){
  var rows=new ArrayList<CommandAppDialog.Choice>();
  for(var kind:AppAliases.Kind.values()){
   ComponentName stored=aliases.getDefault(kind);
   String name=candidateLabel(stored);
   rows.add(new CommandAppDialog.Choice(kind.label(),name==null?(stored==null?"Не выбрано":"Приложение недоступно"):name,false,
    ()->chooseAlias(kind,false,true)));
  }
  CommandAppDialog.show(this,"Приложения для команд","Приложения, которые Тень открывает по голосовой команде.",rows,
    new CommandAppDialog.Action("Закрыть",false,null));
 }
 private boolean openAlias(ComponentName choice,String label){
  Intent i=aliases.launchIntent(choice);
  if(i==null||!safeStart(i)){status.setText("Это приложение больше не открывается. Выбери другое.");return false;}
  status.setText("Открываю: "+label);return true;
 }
 private void chooseAlias(AppAliases.Kind kind,boolean oneOff,boolean settings){
  String title=oneOff?"Открыть один раз":kind.label()+" по умолчанию";
  var back=new CommandAppDialog.Action(settings?"Назад":"Отмена",false,settings?this::aliasSettings:null);
  var loading=CommandAppDialog.showContent(this,title,"Ищу установленные приложения…",
    java.util.List.of(),null,false,back);
  if(loading==null)return;
  java.util.concurrent.CompletableFuture.supplyAsync(()->aliases.candidates(kind))
    .whenComplete((candidates,error)->runOnUiThread(()->{
      if(!loading.isShowing()||isFinishing()||isDestroyed())return;
      loading.dismiss();
      showAliasCandidates(kind,oneOff,settings,title,back,error==null?candidates:java.util.List.of());
    }));
 }
 private void showAliasCandidates(AppAliases.Kind kind,boolean oneOff,boolean settings,String title,
     CommandAppDialog.Action back,java.util.List<AppAliases.Candidate> candidates){
  ComponentName saved=aliases.getDefault(kind);
  var rows=new ArrayList<CommandAppDialog.Choice>();
  for(var candidate:candidates){
   if(oneOff&&saved!=null&&saved.getPackageName().equals(candidate.component().getPackageName()))continue;
   boolean chosen=candidate.component().equals(saved);
   String detail=chosen?"По умолчанию":candidate.suggested()?"Подходит для этой команды":null;
   rows.add(new CommandAppDialog.Choice(candidate.label(),detail,chosen,()->{
    if(oneOff){openAlias(candidate.component(),candidate.label());return;}
    CommandAppDialog.show(this,"Запомнить приложение?",kind.label()+": "+candidate.label(),java.util.List.of(),
     new CommandAppDialog.Action("Запомнить",true,()->{
      if(!aliases.remember(kind,candidate.component())){
       status.setText("Приложение больше недоступно. Привязку не изменила.");
       chooseAlias(kind,false,settings);return;
      }
      if(!settings)openAlias(candidate.component(),candidate.label());
      else{status.setText("Запомнила: "+kind.label()+" · "+candidate.label()+".");aliasSettings();}
     }),
     new CommandAppDialog.Action("Открыть один раз",false,()->openAlias(candidate.component(),candidate.label())),
     new CommandAppDialog.Action("Отмена",false,()->chooseAlias(kind,false,settings)));
   }));
  }
  String detail=rows.isEmpty()?"Android не показал доступных приложений для этой команды.":
    oneOff?"Этот выбор не меняет настройки.":"Выбери приложение для этой команды.";
  if(settings&&saved!=null){
   CommandAppDialog.show(this,title,detail,rows,new CommandAppDialog.Action("Сбросить выбор",false,()->{
    aliases.setDefault(kind,null);status.setText("Привязку сбросила.");aliasSettings();
   }),back);
  }else CommandAppDialog.show(this,title,detail,rows,back);
 }
 private boolean handlePhone(String raw){
  var alias=AppAliases.parse(raw);
  if(alias!=null){
   AppAliases.Kind kind=alias.kind();
   ComponentName saved=aliases.getDefault(kind);
   String name=candidateLabel(saved);
   if(alias.alternate()){
    String detail=name==null?"Приложение по умолчанию ещё не выбрано. Здесь можно открыть его один раз.":
     "По умолчанию: "+name+". Разовый выбор не изменит настройки.";
    CommandAppDialog.show(this,"Открыть другое приложение?",detail,java.util.List.of(),
     new CommandAppDialog.Action("Показать варианты",true,()->chooseAlias(kind,true,false)),
     new CommandAppDialog.Action("Отмена",false,null));
   }else if(name==null||!openAlias(saved,name))chooseAlias(kind,false,false);
   return true;
  }
  String t=Commands.stripCourtesy(raw);
  if(t.matches("(?:открой|покажи|запусти) (?:системные )?настройки")){
   if(!safeStart(new Intent(Settings.ACTION_SETTINGS)))status.setText("Android не открыл настройки.");
   return true;
  }
  if(t.matches("(?:открой|включи|выключи|запусти|покажи) (?:настройки )?(?:точку доступа|точка доступа|режим модема)")){
   status.setText("Точка доступа переключается в настройках Android.");
   if(!safeStart(new Intent("android.settings.TETHER_SETTINGS"))&&!safeStart(new Intent(Settings.ACTION_WIRELESS_SETTINGS)))status.setText("Открой «Другие соединения → Личная точка доступа» в настройках.");
   return true;
  }
  if(t.matches("(?:включи|запусти|начни) запись (?:с )?экрана")){
   status.setText("Для записи экрана открой шторку и нажми «Запись экрана». Тень не захватывает экран сама.");
   return true;
  }
  var brightness=java.util.regex.Pattern.compile("^(?:поставь|установи|поменяй|сделай) яркость (?:экрана )?на (.+?)(?: *(?:%|процент(?:а|ов)?))?$").matcher(t);
  boolean autoOn=t.matches("(?:включи|активируй) автояркость"),autoOff=t.matches("(?:выключи|отключи) автояркость");
  if(brightness.matches()||autoOn||autoOff){
   Integer n=null;
   if(!autoOn&&!autoOff){
    String value=brightness.group(1).trim();
    if(value.matches("[0-9]{1,3}"))n=Integer.valueOf(value);
    else{var spoken=Commands.parse("поставь громкость на "+value+" процентов");if(spoken!=null)n=spoken.percent();}
    if(n==null||n<1||n>100){status.setText("Назови яркость от 1 до 100 процентов.");return true;}
   }
   if(!Settings.System.canWrite(this)){
    FairyMenus.alert(this).setTitle("Разрешить изменение яркости?")
     .setMessage("Для общей яркости и автояркости Android просит отдельный доступ. После разрешения повтори команду.")
     .setNegativeButton("Отмена",null).setPositiveButton("Настройки доступа",(d,w)->safeStart(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,android.net.Uri.parse("package:"+getPackageName())))).show();
    return true;
   }
   try{
    int mode=autoOn?Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC:Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL;
    boolean ok=Settings.System.putInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS_MODE,mode);
    if(n!=null)ok=ok&&Settings.System.putInt(getContentResolver(),Settings.System.SCREEN_BRIGHTNESS,Math.max(1,Math.round(n*255f/100f)));
    status.setText(ok?(n!=null?"Яркость: "+n+"%.":autoOn?"Автояркость включена.":"Автояркость выключена."):"Android не подтвердил изменение яркости.");
   }catch(SecurityException ex){status.setText("Эта прошивка не дала изменить яркость.");}
   return true;
  }
  if(t.matches("(?:открой|покажи) (?:экран |настройки )?(?:яркость|яркости|автояркость)")){
   if(!safeStart(new Intent(Settings.ACTION_DISPLAY_SETTINGS)))status.setText("Открой настройки экрана Android.");
   return true;
  }
  var dial=java.util.regex.Pattern.compile("^позвони(?: по номеру)? (\\+?[0-9][0-9 ()-]{1,24})$").matcher(t);
  if(dial.matches()){
   String number=dial.group(1).replaceAll("[ ()-]","");
   if(!number.matches("\\+?[0-9]{3,15}"))return false;
   FairyMenus.alert(this).setTitle("Подготовить звонок?")
    .setMessage(number+"\nСам вызов будет только после нажатия кнопки в звонилке.")
    .setNegativeButton("Отмена",null).setPositiveButton("Открыть звонилку",(d,w)->{
     if(!safeStart(new Intent(Intent.ACTION_DIAL,android.net.Uri.fromParts("tel",number,null))))status.setText("Не нашла звонилку.");
    }).show();
   return true;
  }
  if(t.startsWith("позвони ")){
   FairyMenus.alert(this).setTitle("Выбрать контакт в телефоне?")
    .setMessage("По имени Тень пока не ищет. Можно выбрать контакт в звонилке или сказать номер.")
    .setNegativeButton("Отмена",null).setPositiveButton("Открыть звонилку",(d,w)->safeStart(new Intent(Intent.ACTION_DIAL))).show();
   return true;
  }
  var telegram=java.util.regex.Pattern.compile("(?i)^(?:ева[, ]+)?напиши в (?:телеграм(?:е)?|телеге) @([A-Za-z0-9_]{5,32})(?:[ :]+(.*))?$").matcher(raw.trim());
  if(telegram.matches()){
   String username=telegram.group(1),body=telegram.group(2)==null?"":telegram.group(2).trim();
   FairyMenus.alert(this).setTitle("Открыть Telegram: @"+username)
    .setMessage(body.isEmpty()?"Открою чат.":body+"\n\nТень не нажимает «Отправить».")
    .setNegativeButton("Отмена",null).setPositiveButton("Открыть Telegram",(d,w)->{
     var u=new android.net.Uri.Builder().scheme("tg").authority("resolve").appendQueryParameter("domain",username);
     if(!body.isEmpty())u.appendQueryParameter("text",body);
     if(!safeStart(new Intent(Intent.ACTION_VIEW,u.build())))status.setText("Не нашла приложение Telegram для черновика.");
    }).show();
   return true;
  }
  return false;
 }
 private int setupAssistantStatus(){
  if(Build.VERSION.SDK_INT>=29){
   try{
    RoleManager role=getSystemService(RoleManager.class);
    if(role!=null&&role.isRoleAvailable(RoleManager.ROLE_ASSISTANT))
     return role.isRoleHeld(RoleManager.ROLE_ASSISTANT)?1:0;
   }catch(RuntimeException ignored){
    // OEM can limit visibility of the assistant role; never infer that it is disabled.
   }
  }
  return -1;
 }
 private void askRole(){
  // The system Settings screen lets the user inspect or change the assistant even when this app already holds the role.
  if(safeStart(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)))return;
  if(safeStart(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)))return;
  boolean held=false;
  try{
   RoleManager role=getSystemService(RoleManager.class);
   if(role!=null&&role.isRoleAvailable(RoleManager.ROLE_ASSISTANT)){
    held=role.isRoleHeld(RoleManager.ROLE_ASSISTANT);
    if(!held){startActivityForResult(role.createRequestRoleIntent(RoleManager.ROLE_ASSISTANT),ROLE);return;}
   }
  }catch(RuntimeException ignored){
   // Some firmware exposes the role service without the corresponding selection screen.
  }
  String path="Настройки Android → Приложения → Приложения по умолчанию → Цифровой помощник. На некоторых телефонах этот пункт называется «Помощник и голосовой ввод».";
  FairyMenus.alert(this).setTitle("Помощник по умолчанию")
    .setMessage((held?"Тень Евы уже выбрана. ":"Не удалось открыть выбор напрямую. ")+path)
    .setNegativeButton("Закрыть",null)
    .setPositiveButton("Настройки Android",(d,w)->{
     if(!safeStart(new Intent(Settings.ACTION_SETTINGS)))Toast.makeText(this,"Открой системные настройки с рабочего стола.",Toast.LENGTH_LONG).show();
    }).show();
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(DictationAppearance.onProfileResult(this,request,result,data))return;
  if(DictationDictionaryUi.result(this,request,result,data))return;
  if(request==ROLE){
   String note=result==RESULT_OK?"Тень Евы выбрана помощником по умолчанию.":"Помощник по умолчанию не изменён.";
   refreshFirstSetup();
   if(settingsOpen)Toast.makeText(this,note,Toast.LENGTH_LONG).show();else status.setText(note);
   return;
  }
  if(request!=PACK||result!=RESULT_OK||data==null||data.getData()==null)return;
  final LocalSpeech.Model requested=importModel==null?(activeModelSelected?chosen:firstModel):importModel;importModel=null;
  prepareArchive(data.getData(),requested,-1);
 }
 private static final class Voice {
  volatile boolean stop,abort,auto;
  volatile long wave;
  boolean animateTalk;
 }
 private boolean micTouch(View view,MotionEvent event){
  switch(event.getActionMasked()){
   case MotionEvent.ACTION_DOWN -> {
    if(!view.isEnabled())return false;
    pointer=event.getPointerId(0);pressedAt=event.getEventTime();pressExisting=current;pressStarted=null;
    view.getParent().requestDisallowInterceptTouchEvent(true);view.setPressed(true);
    if(pressExisting==null&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)pressStarted=startVoice(false);
    return true;
   }
   case MotionEvent.ACTION_UP,MotionEvent.ACTION_POINTER_UP -> {
    if(event.getPointerId(event.getActionIndex())!=pointer)return pointer!=-1;
    view.setPressed(false);view.getParent().requestDisallowInterceptTouchEvent(false);pointer=-1;
    queueFlexLayout();
    Voice started=pressStarted,existing=pressExisting;pressStarted=null;pressExisting=null;
    if(started!=null&&started==current){
     if(event.getEventTime()-pressedAt<360){started.auto=true;status.setText("Слушаю. Пауза завершит запись; можно нажать ещё раз.");}
     else stopVoice(started);
    }else if(started==null&&(existing==null||existing==current))view.performClick();
    return true;
   }
   case MotionEvent.ACTION_CANCEL -> {
    view.setPressed(false);view.getParent().requestDisallowInterceptTouchEvent(false);pointer=-1;
    if(pressStarted!=null&&pressStarted==current){abandon();status.setText("Запись отменена.");}
    pressStarted=null;pressExisting=null;queueFlexLayout();return true;
   }
   default -> {return pointer!=-1;}
  }
 }
 private void stopVoice(Voice v){
  if(v!=current||v.stop)return;
  v.stop=true;face.listening(false);mic.processing();mic.setEnabled(false);status.setText("Распознаю…");
 }
 private void microphone(){
  if(!active||!modelReady())return;
  if(current!=null){stopVoice(current);return;}
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
   requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);return;
  }
  startVoice(true);
 }
 private Voice startVoice(boolean auto){closeWeather();return startVoice(auto,null);}
 private Voice startVoice(boolean auto,java.util.function.BiConsumer<String,String> resultHandler){
  if(!active||(compactWidget()&&(!hasWindowFocus()||!widgetUnlocked()))||!modelReady()||current!=null||checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)return null;
  if(voice!=null)voice.stop();
  Voice v=new Voice();
  if(!MicLease.acquire(v)){status.setText("Микрофон уже занят диктовкой.");return null;}
  v.auto=auto;v.animateTalk=resultHandler==null;current=v;face.listening(true);final int stage=generation.incrementAndGet();final LocalSpeech.Model engine=chosen;
  mic.recording(v.animateTalk?()->v.wave:null);updateRecordingCancel(true);updateSendAction();
  status.setText(auto?"Слушаю. Пауза завершит запись; можно нажать ещё раз.":"Слушаю. Если держишь кнопку, отпусти в конце фразы.");
  io.execute(()->{
   String heard="",error=null;
   try{
    float[] a=record(v);
    runOnUiThread(()->{if(stage==generation.get()){face.listening(false);v.stop=true;mic.processing();mic.setEnabled(false);status.setText("Распознаю…");}});
    if(!v.abort){if(a.length<LocalSpeech.RATE/4)error="Не расслышала. Попробуй ещё раз.";else heard=speech.decode(engine,a);}
    Arrays.fill(a,0f);
   }catch(Exception|LinkageError e){error="Не получилось записать или распознать речь. Проверь доступ к микрофону и модель.";}finally{MicLease.release(v);}
   final String result=heard,message=error;
   runOnUiThread(()->{
    if(stage!=generation.get()||!active||isDestroyed()||v.abort)return;
    current=null;resetMic();
    if(resultHandler!=null){resultHandler.accept(result,message);return;}
    if(message!=null){status.setText(message);return;}
    if(result.isBlank()){status.setText("Не расслышала. Нажми кнопку и попробуй ещё раз.");return;}
    input.setText(result);
    status.setText("Услышала: «"+result+"»");
    if(engine==LocalSpeech.Model.WHISPER){whisperConfirm=true;updateSendAction();status.setText("Услышала: «"+result+"». Проверь и нажми «Подтвердить команду».");}
    else {whisperConfirm=false;updateSendAction();runCommand(result);}
   });
  });
  return v;
 }
 private float[] record(Voice v){
  if(v.abort||v.stop)return new float[0];
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED)throw new SecurityException();
  int ch=AudioFormat.CHANNEL_IN_MONO, pcm=AudioFormat.ENCODING_PCM_16BIT;
  int min=AudioRecord.getMinBufferSize(LocalSpeech.RATE,ch,pcm);
  if(min<=0)throw new IllegalStateException();
  AudioRecord recorder=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,LocalSpeech.RATE,ch,pcm,Math.max(min*2,4096));
  short[] samples=new short[SpeechPause.FRAME];float[] buf=new float[SpeechPause.HARD_SECONDS*LocalSpeech.RATE];
  SpeechPause pause=new SpeechPause();int n=0;boolean started=false;
  DictationMusicFocus music=null;
  try{
   if(recorder.getState()!=AudioRecord.STATE_INITIALIZED)throw new IllegalStateException();
   if(v.abort||v.stop)return new float[0];
   recorder.startRecording();
   started=recorder.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING;
   if(!started)throw new IllegalStateException();
   if(!v.stop&&!v.abort)music=DictationMusicFocus.tryAcquire(this,false);
   long until=SystemClock.elapsedRealtime()+SpeechPause.HARD_SECONDS*1000L;
   while(!v.stop&&!v.abort&&SystemClock.elapsedRealtime()<until&&n<buf.length){
    int read=recorder.read(samples,0,Math.min(samples.length,buf.length-n),AudioRecord.READ_BLOCKING);
    if(read<0)throw new IllegalStateException();
    for(int i=0;i<read;i++)buf[n++]=samples[i]/32768f;
    if(v.animateTalk)v.wave=MicEnvelope.pack(samples,read);
    pause.observe(samples,read);
    if(pause.shouldStop(v.auto))break;
   }
   return v.abort||!pause.hasSpeech()?new float[0]:Arrays.copyOf(buf,n);
  }finally{
   try{
    v.wave=0;
    if(started)try{recorder.stop();}catch(IllegalStateException ignored){}
    recorder.release();
   }finally{
    if(music!=null)music.close();
    Arrays.fill(samples,(short)0);Arrays.fill(buf,0f);
   }
  }
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){
  super.onRequestPermissionsResult(r,p,g);refreshFirstSetup();
  if(r==SETUP_PERMISSION){
   if(setupPermissionIndex>=0){
    if(p.length==0||g.length==0){
     setupPermissionIndex=-1;
     setupPermissionMessage="Запрос прерван. Можно продолжить настройку или повторить.";
     refreshSetupPermissions();
    }else{
     setupPermissionIndex++;
     ui.post(this::nextSetupPermission);
    }
   }
   return;
  }
  if(ShadowContacts.permissionResult(this,r,g))return;
  if(r==ACCESS_MIC){
   status.setText(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED?"Микрофон разрешён.":"Микрофон не разрешён. Разрешение можно изменить в карточке приложения.");
   return;
  }
  if(r==DICT_MIC){
   if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)enableDictation();
   else status.setText("Диктовка не включена: нужен доступ к микрофону.");
   return;
  }
  if(r==MIC)status.setText(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED?"Разрешение получено. Нажми на микрофон.":"Доступ к микрофону не выдан. Можно вводить команды текстом.");
 }
 private void resetMic(){face.listening(false);mic.idle();mic.setEnabled(modelReady());updateRecordingCancel(false);updateSendAction();}
 private void abandon(){pointer=-1;pressStarted=null;pressExisting=null;mic.setPressed(false);generation.incrementAndGet();Voice v=current;if(v!=null){v.abort=true;v.stop=true;current=null;}resetMic();}
 @Override protected void onResume(){super.onResume();refreshBagModelsButton();if(closeChatSettingsOnResume){closeChatSettingsOnResume=false;settingsFromChat=false;showSettings(false);}if(deck!=null)deck.resumeMotion();dictationPrefs().registerOnSharedPreferenceChangeListener(quickSettingsListener);refreshKeyboardShortcuts();refreshIdentity();active=true;refreshFirstSetup();if(onlinePanel!=null)onlinePanel.resumed();face.awake(true);if(voiceEnabled())ensureVoice();ui.removeCallbacks(monitor);ui.post(monitor);ui.post(this::tryWidgetAction);}
 @Override protected void onPause(){if(deck!=null)deck.pauseMotion();dictationPrefs().unregisterOnSharedPreferenceChangeListener(quickSettingsListener);active=false;if(onlinePanel!=null)onlinePanel.paused();widgetAction=null;weatherTicket++;if(weatherLoading||weatherVoice!=null)closeWeather();if(voice!=null)voice.stop();face.awake(false);ui.removeCallbacks(monitor);boolean was=current!=null;abandon();if(widgetDraft!=null)widgetDraft.paused();if(was)status.setText("Запись прервана: окно было закрыто.");super.onPause();}
 @Override protected void onDestroy(){if(firstSetup!=null)firstSetup.dismiss();if(onlinePanel!=null){onlinePanel.close();onlinePanel=null;}if(widgetDraft!=null){widgetDraft.close();widgetDraft=null;}io.execute(speech::close);io.shutdown();network.shutdownNow();if(voice!=null){voice.close();voice=null;}super.onDestroy();}
 private boolean safeStart(Intent i){try{startActivity(i);return true;}catch(ActivityNotFoundException|SecurityException ex){return false;}}
 private void deviceReply(String text){status.setText(text);}
 private void runDeviceSequence(List<Commands.Command> items){new DeviceCommandExecution(this,this::deviceReply,text->{face.happy();speakIfPossible(text);}).run(items);}
 private LearnedCommands learned(){
  if(learnedCommands==null)learnedCommands=new LearnedCommands(this,this::hearLearnedPhrase,
      this::runLearnedAction,this::openAlias,status::setText);
  return learnedCommands;
 }
 private LearnedCommands.CaptureResult hearLearnedPhrase(java.util.function.BiConsumer<String,String> outcome){
  if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
   requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},ACCESS_MIC);
   return new LearnedCommands.CaptureResult("Разреши микрофон и снова нажми «Сказать фразу».",null);
  }
  if(!modelReady())return new LearnedCommands.CaptureResult("Сначала загрузи модель распознавания. Фразу также можно набрать.",null);
  hideKeyboard();
  Voice trainingVoice=startVoice(true,outcome);
  if(trainingVoice==null)return new LearnedCommands.CaptureResult("Микрофон уже занят или сейчас недоступен.",null);
  return new LearnedCommands.CaptureResult(null,()->{
   if(current!=trainingVoice)return;
   abandon();
   status.setText("Обучение прервано. Фраза не сохранена.");
  });
 }
 private void runLearnedAction(LearnedCommands.Action action){
  if(action==LearnedCommands.Action.SHOW_COMMANDS){OfflinePhoneActions.showHelp(this);return;}
  Commands.Kind kind=switch(action){
   case TORCH_ON->Commands.Kind.ON;
   case TORCH_OFF->Commands.Kind.OFF;
   case VOLUME_UP->Commands.Kind.UP;
   case VOLUME_DOWN->Commands.Kind.DOWN;
   default->throw new IllegalStateException("Unsupported learned action");
  };
  runDeviceSequence(List.of(new Commands.Command(kind,0,0,"")));
 }
 private void runCommand(String raw){
  String personal=PersonalLibraryActivity.command(raw);
  if(personal!=null){safeStart(PersonalLibraryActivity.open(this,personal));return;}
  if(!active||current!=null||raw.length()>180)return;
  closeWeather();
  String training=LearnedCommands.training(raw);
  if(training!=null){learned().teach(training);return;}
  OfflineCalculator.Result calculation=OfflineCalculator.tryCalculate(raw);
  if(calculation!=null){
   status.setText(calculation.text());
   if(calculation.success()){face.happy();speakIfPossible(calculation.text());}
   return;
  }
  if(handleOnline(raw)||OfflinePhoneActions.handle(this,raw,status::setText,this::speakIfPossible)||handlePhone(raw))return;
  List<Commands.Command> parsed=Commands.parseSequence(raw);
  if(learned().dispatch(raw,parsed))return;
  if(parsed.isEmpty()){status.setText("Не поняла команду целиком. Скажи «Покажи команды» или попробуй «громкость на 70 процентов».");return;}
  new DeviceCommandExecution(this,this::deviceReply,text->{face.happy();speakIfPossible(text);}).run(parsed);
 }
}

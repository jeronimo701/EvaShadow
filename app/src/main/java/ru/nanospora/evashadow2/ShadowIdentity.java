package ru.nanospora.evashadow2;

import android.app.Activity;
import java.util.ArrayList;
import java.util.List;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Local presentation settings. The assistant name stays owned by ShadowBranding. */
final class ShadowIdentity {
    private static final String PREFS = "shadow_identity";
    private static final String NICK = "nickname";
    private static final int MAX_NICK = 30;

    enum Surface {
        FAIRY("fairy", "Феечка"),
        OFFLINE_CHAT("offline_chat", "Офлайн-чат");

        final String key, title;
        Surface(String key, String title) { this.key = key; this.title = title; }
    }

    enum Choice {
        DEFAULT("По умолчанию", 0),
        FAIRY("Феечка", 0),
        PORTRAIT("Ева", R.drawable.eva_about_portrait),
        SPARK("Искра", R.drawable.shadow_shortcut_spark),
        WHISPER("Шёпот", R.drawable.shadow_shortcut_whisper),
        INK("Чернила", R.drawable.shadow_shortcut_ink),
        DUSK("Сумрак", R.drawable.shadow_shortcut_dusk),
        FROST("Иней", R.drawable.shadow_shortcut_frost),
        GLIMMER("Мерцание", R.drawable.shadow_shortcut_glimmer),
        SKIN_FAIRY("",0,0), RETRO("",0,1), GLYPH_SPARK("",0,2), ECHO("",0,3), WISP("",0,4),
        CAT("",0,5), CRESCENT("",0,6), RAVEN("",0,7), GHOST("",0,8), CRYSTAL("",0,9), SHADOW("",0,10),
        UFO("",0,11), DINO("",0,12), MUSHROOM("Гриб",R.drawable.eva_appearance_mushroom),
        DUCK_MONOWHEEL("Утёнок на моноколесе",R.drawable.eva_appearance_duck_monowheel);

        final String title;
        final int image,glyph;
        Choice(String title, int image){this(title,image,-1);}
        Choice(String title,int image,int glyph){this.title=title;this.image=image;this.glyph=glyph;}

        static Choice parse(String stored) {
            try { return valueOf(stored); }
            catch (IllegalArgumentException | NullPointerException invalid) { return DEFAULT; }
        }
    }


    private static final String FAIRY_DEFAULT_SAVED = "fairyDefaultIsolated";
    private static final String FAIRY_DEFAULT_SKIN = "fairyDefaultSkin", FAIRY_DEFAULT_INK = "fairyDefaultInk",
            FAIRY_DEFAULT_BRIGHT = "fairyDefaultBrightness";

    /** Capture the old inherited rendering once, even if the first action is editing the keyboard. */
    static synchronized void seedLegacyFairy(Context context) {
        var p=prefs(context);
        if(p.getBoolean(FAIRY_DEFAULT_SAVED,false))return;
        var old=DictationAppearance.load(context);
        p.edit().putBoolean(FAIRY_DEFAULT_SAVED,true)
                .putInt(FAIRY_DEFAULT_SKIN,DictationAppearance.skin(context))
                .putInt(FAIRY_DEFAULT_INK,old.ink())
                .putInt(FAIRY_DEFAULT_BRIGHT,old.brightness()).commit();
    }
    static int legacyFairySkin(Context context){
        seedLegacyFairy(context);
        int v=prefs(context).getInt(FAIRY_DEFAULT_SKIN,DictationFairyGlyph.CLASSIC);
        return v>=0&&v<DictationFairyGlyph.skinCount()?v:DictationFairyGlyph.CLASSIC;
    }
    static DictationAppearance.Settings legacyFairyColors(Context context){
        seedLegacyFairy(context);
        var p=prefs(context);var base=DictationAppearance.defaults();
        return new DictationAppearance.Settings(
                p.getInt(FAIRY_DEFAULT_INK,DictationAppearance.DEFAULT_COLOR),
                p.getInt(FAIRY_DEFAULT_BRIGHT,100),base.opacity(),base.sizeDp(),base.side(),base.riseDp(),base.locked(),base.insetDp());
    }

    private ShadowIdentity() {}
    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static String assistantName(Context context) { return ShadowBranding.name(context); }

    static String userName(Context context) {
        String nick = cleanNickname(prefs(context).getString(NICK, ""));
        return nick.isEmpty() ? "Ты" : nick;
    }

    static String cleanNickname(String raw) {
        if (raw == null) return "";
        String cleaned = raw.replaceAll("[\\p{Cc}\\u202A-\\u202E\\u2066-\\u2069]", "").strip();
        if (cleaned.codePointCount(0, cleaned.length()) > MAX_NICK)
            cleaned = cleaned.substring(0, cleaned.offsetByCodePoints(0, MAX_NICK)).strip();
        return cleaned;
    }

    static Choice avatar(Context context, Surface surface) {
        return Choice.parse(prefs(context).getString(surface.key, null));
    }

    /** Keep the caller's own live implementation if this choice already matches it. */
    static View avatarView(Context context, Surface surface, View defaultView) {
        Choice choice = avatar(context, surface);
        if (!available(context,choice) || choice == Choice.DEFAULT || (surface == Surface.OFFLINE_CHAT && choice == Choice.PORTRAIT))
            return defaultView;
        return render(context, choice);
    }

    private static View render(Context context, Choice choice) {
        if(choice.glyph>=0){
            var glyph=new DictationFairyGlyph(context);glyph.style(DictationAppearance.defaults(),choice.glyph);return glyph;
        }
        if (choice == Choice.FAIRY) {
            return new FairyFace(context);
        }
        if (choice == Choice.PORTRAIT) {
            return new EvaChatAvatar(context, false, EvaChatAvatar.Mood.READY);
        }
        ImageView icon = new ImageView(context);
        icon.setImageResource(choice.image);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return icon;
    }


    private static String choiceLabel(Choice choice){
        if(choice==Choice.SKIN_FAIRY)return "Неоновая феечка";
        if(choice.glyph>=0)return DictationFairyGlyph.skinLabel(choice.glyph);
        return choice.title;
    }
    private static boolean available(Context c,Choice choice){
        return choice==Choice.MUSHROOM ? LauncherAppearance.artAvailable(c,"mushroom"):
                choice!=Choice.DUCK_MONOWHEEL||LauncherAppearance.artAvailable(c,"duck_monowheel");
    }


    static void showNickname(Activity activity,Runnable refresh){
        var panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);
        var nickname=new EditText(activity);
        nickname.setSingleLine(true);nickname.setHint("Ты");nickname.setContentDescription("Мой ник");
        nickname.setTextColor(0xfff7f0ff);nickname.setHintTextColor(0xffc8b8d8);
        nickname.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        nickname.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_NICK*2)});
        nickname.setText(prefs(activity).getString(NICK,""));panel.addView(nickname);
        panel.setFocusableInTouchMode(true);panel.requestFocus();
        var dialog=CommandAppDialog.showContent(activity,"Мой ник",
                "Это имя показывается у твоих сообщений. Имя помощницы настраивается отдельно.",
                List.of(),panel,true,
                new CommandAppDialog.Action("Сохранить",true,()->{
                    prefs(activity).edit().putString(NICK,cleanNickname(nickname.getText().toString())).apply();
                    if(refresh!=null)refresh.run();
                }),
                new CommandAppDialog.Action("Отмена",false,null));
        if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }

    static void showAvatar(Activity activity,Surface surface,Runnable refresh){
        var body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);
        EditText assistantName=surface==Surface.FAIRY ? new EditText(activity) : null;
        if(assistantName!=null){
            var nameLabel=CommandAppDialog.text(activity,"Имя помощницы",15,0xffdec5ff);
            body.addView(nameLabel);
            assistantName.setSingleLine(true);
            assistantName.setHint("Тень Евы");
            assistantName.setContentDescription("Имя помощницы");
            assistantName.setTextColor(0xfff7f0ff);
            assistantName.setHintTextColor(0xffc8b8d8);
            assistantName.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            assistantName.setFilters(new InputFilter[]{new InputFilter.LengthFilter(60)});
            assistantName.setText(ShadowBranding.name(activity));
            body.addView(assistantName);
            var presets=new android.widget.Button(activity);
            presets.setAllCaps(false);presets.setText("Выбрать готовое имя");
            presets.setTextColor(0xfff7f0ff);
            presets.setBackground(CommandAppDialog.shape(activity,0xff38294b,13,0xff59426c));
            var presetSlot=new LinearLayout.LayoutParams(-1,dp(activity,44));
            presetSlot.topMargin=dp(activity,6);body.addView(presets,presetSlot);
            presets.setOnClickListener(v->{
                String[] names=ShadowBranding.suggestedNames();
                FairyMenus.alert(activity).setTitle("Готовые имена")
                        .setItems(names,(d,i)->{assistantName.setText(names[i]);assistantName.setSelection(assistantName.length());})
                        .setNegativeButton("Отмена",null).show();
            });
            body.setFocusableInTouchMode(true);body.requestFocus();
        }
        Choice[] staged={avatar(activity,surface)};
        var characters=new ArrayList<Choice>();
        var portraits=new ArrayList<Choice>();
        characters.add(Choice.DEFAULT);characters.add(Choice.FAIRY);
        for(var option:Choice.values()){
            if(!available(activity,option)||(surface!=Surface.OFFLINE_CHAT
                    &&(option==Choice.MUSHROOM||option==Choice.DUCK_MONOWHEEL)))continue;
            if(option.glyph>=0)characters.add(option);
            else if(option!=Choice.DEFAULT&&option!=Choice.FAIRY)portraits.add(option);
        }
        var cells=new java.util.LinkedHashMap<Choice,LinearLayout>();
        Runnable repaint=()->{
            for(var entry:cells.entrySet()){
                boolean selected=entry.getKey()==staged[0];
                entry.getValue().setSelected(selected);
                entry.getValue().setBackground(cellBackground(activity,selected));
                entry.getValue().setStateDescription(selected?"Выбрано":null);
            }
        };
        addChoices(activity,body,surface,"Персонажи",characters,staged,cells,repaint);
        addChoices(activity,body,surface,"Портреты и значки",portraits,staged,cells,repaint);
        repaint.run();
        String title=surface==Surface.FAIRY?"Персонаж «Феечки»":"Аватар «Чата»";
        var dialog=CommandAppDialog.showContent(activity,title,
                surface==Surface.FAIRY?"Облик на вкладке «Феечка» и у её ответов. Другие экраны не изменятся."
                        :"Облик в локальном чате и у его ответов. Другие экраны не изменятся.",
                List.of(),body,true,
                new CommandAppDialog.Action("Сохранить",true,()->{
                    prefs(activity).edit().putString(surface.key,staged[0].name()).apply();
                    if(assistantName!=null)ShadowBranding.saveName(activity,assistantName.getText().toString());
                    if(refresh!=null)refresh.run();
                }),
                new CommandAppDialog.Action("Отмена",false,null));
        if(assistantName!=null&&dialog!=null&&dialog.getWindow()!=null)
            dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
    }

    private static void addChoices(Activity a,LinearLayout body,Surface surface,String title,List<Choice> options,
                                   Choice[] staged,java.util.Map<Choice,LinearLayout> cells,Runnable repaint){
        var heading=CommandAppDialog.text(a,title,15,0xffdec5ff);
        heading.setAccessibilityHeading(true);heading.setPadding(0,dp(a,8),0,dp(a,5));body.addView(heading);
        for(int start=0;start<options.size();start+=3){
            var row=new LinearLayout(a);body.addView(row);
            for(int col=0;col<3;col++){
                int index=start+col;
                var lp=new LinearLayout.LayoutParams(0,dp(a,88),1f);
                int margin=dp(a,4);lp.setMargins(margin,margin,margin,margin);
                if(index>=options.size()){row.addView(new View(a),lp);continue;}
                Choice option=options.get(index);
                var cell=new LinearLayout(a);cells.put(option,cell);
                cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(a,4),dp(a,4),dp(a,4),dp(a,3));cell.setFocusable(true);
                cell.setContentDescription(choiceLabel(option));
                var preview=new FrameLayout(a);
                View artwork=option==Choice.DEFAULT
                        ?surface==Surface.FAIRY? new ShadowAvatar(a,false):new EvaChatAvatar(a,false,EvaChatAvatar.Mood.READY)
                        :render(a,option);
                artwork.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                preview.addView(artwork,new FrameLayout.LayoutParams(-1,-1));
                cell.addView(preview,new LinearLayout.LayoutParams(dp(a,44),dp(a,44)));
                var name=CommandAppDialog.text(a,choiceLabel(option),11,0xfff7f0ff);
                name.setGravity(Gravity.CENTER);name.setMaxLines(2);
                name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(name,new LinearLayout.LayoutParams(-1,-2));
                row.addView(cell,lp);
                cell.setOnClickListener(v->{staged[0]=option;repaint.run();});
            }
        }
    }
    private static RippleDrawable cellBackground(Context context, boolean selected) {
        GradientDrawable tile = new GradientDrawable();
        tile.setCornerRadius(dp(context, 15));
        tile.setColor(selected ? 0x605d3c88 : 0x253f3454);
        tile.setStroke(dp(context, 1), selected ? 0xe0c7aaff : 0x42b898ec);
        return new RippleDrawable(ColorStateList.valueOf(0x33d5bfff), tile, null);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}

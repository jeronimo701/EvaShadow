package ru.nanospora.evashadow2;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/** Launcher-owned configure transaction. Never starts gesture capture or a background service. */
public final class WidgetConfigureActivity extends Activity {
    private static final int BG=0xff15101f, PANEL=0xff251d34, ROW=0xff38294b, INK=0xfff6edff;
    private static final int MUTED=0xffc8b8d8, ACCENT=0xffe6ceff, BORDER=0xff514067;
    private static final String[] SKINS={"Феечка","Ретро","Искра","Эхо","Дымка","Ночной кот",
        "Полумесяц","Ворон","Призрак","Пиксель","Чернильный мотылёк","НЛО","Мини-дракончик","Оригинальная феечка"};

    static void showPlaced(Activity activity){
        var manager=AppWidgetManager.getInstance(activity);
        var rows=new ArrayList<CommandAppDialog.Choice>();
        var providers=java.util.List.of(ShadowWidget.class,ShadowWideWidget.class,ShadowTallWidget.class);
        String[] shapes={"1 × 1","4 × 1","1 × 4"};
        for(int shape=0;shape<providers.size();shape++){
            int[] ids=manager.getAppWidgetIds(new ComponentName(activity,providers.get(shape)));
            java.util.Arrays.sort(ids);
            for(int i=0;i<ids.length;i++){
                int widgetId=ids[i];
                String label="Виджет "+shapes[shape]+(ids.length==1?"":" · "+(i+1));
                int alpha=WidgetPreferences.load(activity,widgetId).backgroundTransparency();
                rows.add(new CommandAppDialog.Choice(label,"Прозрачность фона: "+alpha+"%",false,()->{
                    Intent settings=new Intent(activity,WidgetConfigureActivity.class)
                        .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,widgetId);
                    try{activity.startActivity(settings);}catch(RuntimeException unavailable){
                        Toast.makeText(activity,"Не удалось открыть настройки этого виджета.",Toast.LENGTH_SHORT).show();
                    }
                }));
            }
        }
        CommandAppDialog.show(activity,"Виджеты Тени",rows.isEmpty()
            ?"Сначала добавь виджет через меню рабочего стола Android. Затем здесь можно будет настроить каждый отдельно."
            :"Выбери виджет, чтобы поменять феечку или прозрачность.",rows,
            new CommandAppDialog.Action("Закрыть",false,null));
    }

    private int id=AppWidgetManager.INVALID_APPWIDGET_ID,transparency,avatar;
    private String mode;
    private ComponentName owner;
    private boolean single;
    private DictationFairyGlyph fairy;
    private FrameLayout preview;
    private TextView transparencyLabel;
    private Button avatarButton,assistantButton,dictationButton;
    private SeekBar opacity;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        Intent intent=getIntent();
        if(intent==null||!AppWidgetManager.ACTION_APPWIDGET_CONFIGURE.equals(intent.getAction())){finish();return;}
        id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
        owner=provider();
        if(owner==null){finish();return;}
        single=owner.getClassName().equals(getPackageName()+".ShadowWidget");
        var options=state==null?WidgetPreferences.load(this,id):new WidgetPreferences.Options(
            state.getInt("transparency",WidgetPreferences.DEFAULT_TRANSPARENCY),
            state.getInt("avatar",WidgetPreferences.FOLLOW_APP),state.getString("mode",WidgetPreferences.ASSISTANT));
        transparency=options.backgroundTransparency();avatar=options.avatar();mode=options.action();
        build();
    }

    private ComponentName provider(){
        if(id<=AppWidgetManager.INVALID_APPWIDGET_ID)return null;
        try{
            var info=AppWidgetManager.getInstance(this).getAppWidgetInfo(id);
            ComponentName component=info==null?null:info.provider;
            return WidgetPreferences.owns(getPackageName(),component)?component:null;
        }catch(RuntimeException inaccessible){return null;}
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putInt("transparency",transparency);state.putInt("avatar",avatar);state.putString("mode",mode);
    }

    private void build(){
        LinearLayout page=column();
        page.setPadding(dp(16),dp(14),dp(16),dp(9));
        page.setBackgroundColor(BG);
        TextView title=label("Виджет Тени",25,INK);
        title.setTypeface(null,Typeface.BOLD);
        title.setAccessibilityHeading(true);
        page.addView(title);
        add(page,label("Изменения относятся только к этому виджету.",14,MUTED),4);
        ScrollView scroll=new ScrollView(this);
        LinearLayout body=column();
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        FrameLayout sample=new FrameLayout(this);
        sample.setBackground(CommandAppDialog.shape(this,PANEL,18,BORDER));
        LinearLayout.LayoutParams sampleSize=new LinearLayout.LayoutParams(-1,dp(126));
        sampleSize.topMargin=dp(12);body.addView(sample,sampleSize);
        preview=new FrameLayout(this);
        FrameLayout.LayoutParams box=new FrameLayout.LayoutParams(dp(86),dp(86),Gravity.CENTER);
        sample.addView(preview,box);
        fairy=new DictationFairyGlyph(this);
        preview.addView(fairy,new FrameLayout.LayoutParams(dp(62),dp(62),Gravity.CENTER));
        sample.setContentDescription("Предпросмотр виджета");
        sample.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        transparencyLabel=label("",16,INK);
        add(body,transparencyLabel,13);
        add(body,label("Меняется только фон. Феечка и кнопки остаются видимыми.",14,MUTED),2);
        opacity=new SeekBar(this);
        opacity.setMax(100);
        opacity.setKeyProgressIncrement(5);
        opacity.setContentDescription("Прозрачность фона");
        opacity.setThumbTintList(ColorStateList.valueOf(ACCENT));
        opacity.setProgressTintList(ColorStateList.valueOf(ACCENT));
        opacity.setMinimumHeight(dp(48));
        opacity.setProgress(transparency);
        body.addView(opacity,new LinearLayout.LayoutParams(-1,dp(48)));
        opacity.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            @Override public void onStartTrackingTouch(SeekBar bar){}
            @Override public void onStopTrackingTouch(SeekBar bar){}
            @Override public void onProgressChanged(SeekBar bar,int value,boolean user){if(user){transparency=value;paint();}}
        });
        avatarButton=button("",false,()->chooseAvatar());
        add(body,avatarButton,10);
        if(single){
            TextView toggle=label("Действие по нажатию",16,INK);
            toggle.setAccessibilityHeading(true);
            add(body,toggle,14);
            assistantButton=button("Голосовой ассистент",false,()->{mode=WidgetPreferences.ASSISTANT;paint();});
            dictationButton=button("Диктовка у клавиатуры",false,()->{mode=WidgetPreferences.DICTATION;paint();});
            add(body,assistantButton,5);add(body,dictationButton,5);
        }else add(body,label("У этого виджета отдельные кнопки ассистента и диктовки.",14,MUTED),12);

        LinearLayout foot=new LinearLayout(this);
        var left=new LinearLayout.LayoutParams(0,-2,1f);left.rightMargin=dp(5);
        var right=new LinearLayout.LayoutParams(0,-2,1f);right.leftMargin=dp(5);
        foot.addView(button("Отмена",false,this::finish),left);
        foot.addView(button("Сохранить",true,this::save),right);
        add(page,foot,8);
        setContentView(page);
        paint();
    }

    private void chooseAvatar(){
        var rows=new ArrayList<CommandAppDialog.Choice>();
        rows.add(choice(DictationFairyGlyph.CLASSIC));
        rows.add(choice(WidgetPreferences.FOLLOW_APP));
        for(int skin=0;skin<DictationFairyGlyph.skinCount();skin++)
            if(skin!=DictationFairyGlyph.CLASSIC)rows.add(choice(skin));
        CommandAppDialog.show(this,"Аватар виджета","Этот выбор не меняет феечку у клавиатуры.",
            rows,new CommandAppDialog.Action("Назад",false,null));
    }

    private CommandAppDialog.Choice choice(int value){
        return new CommandAppDialog.Choice(avatarName(value),null,avatar==value,()->{avatar=value;paint();});
    }
    private String avatarName(int value){
        if(value==WidgetPreferences.FOLLOW_APP)return "Как в приложении";
        return value>=0&&value<SKINS.length?SKINS[value]:"Образ "+(value+1);
    }

    private void paint(){
        GradientDrawable background=CommandAppDialog.shape(this,ROW,18,0);
        background.setAlpha(Math.round(255f*(100-transparency)/100));
        preview.setBackground(background);
        int selected=avatar==WidgetPreferences.FOLLOW_APP?DictationAppearance.skin(this):avatar;
        fairy.style(DictationAppearance.defaults(),selected);
        transparencyLabel.setText("Прозрачность фона: "+transparency+"%");
        opacity.setStateDescription(transparency+" процентов");
        avatarButton.setText("Аватар: "+avatarName(avatar));
        if(single){
            selection(assistantButton,WidgetPreferences.ASSISTANT.equals(mode));
            selection(dictationButton,WidgetPreferences.DICTATION.equals(mode));
        }
    }

    private void selection(Button button,boolean chosen){
        button.setSelected(chosen);
        button.setStateDescription(chosen?"Выбрано":null);
        button.setBackground(CommandAppDialog.shape(this,chosen?0xff503967:ROW,13,chosen?ACCENT:0));
    }

    private void save(){
        if(owner==null||!owner.equals(provider())){setResult(RESULT_CANCELED);finish();return;}
        WidgetPreferences.Options before=WidgetPreferences.load(this,id);
        WidgetPreferences.save(this,id,new WidgetPreferences.Options(transparency,avatar,mode));
        try{ShadowWidget.updateOne(this,id);}
        catch(RuntimeException unavailable){
            WidgetPreferences.save(this,id,before);
            Toast.makeText(this,"Не удалось обновить виджет. Попробуй ещё раз.",Toast.LENGTH_LONG).show();
            return;
        }
        setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));
        finish();
    }

    private LinearLayout column(){LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);return layout;}
    private void add(LinearLayout holder,View view,int margin){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(margin);holder.addView(view,params);
    }
    private TextView label(String text,int size,int color){return CommandAppDialog.text(this,text,size,color);}
    private Button button(String label,boolean primary,Runnable action){
        Button b=new Button(this);
        b.setAllCaps(false);b.setText(label);b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));
        b.setTextSize(15);b.setTextColor(primary?0xff2d1d41:INK);
        b.setBackground(CommandAppDialog.shape(this,primary?ACCENT:ROW,13,0));
        b.setOnClickListener(v->action.run());
        return b;
    }
    private int dp(int value){return CommandAppDialog.dp(this,value);}
}

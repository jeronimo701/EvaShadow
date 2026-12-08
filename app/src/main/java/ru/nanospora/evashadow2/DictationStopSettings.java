package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.CheckBox;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import java.util.List;

final class DictationStopSettings {
    private static final String MODE="dictationStopMode", PAUSE="dictationQuietSec", TIMER="dictationTimerSec";

    static final String VERIFY_FIRST="dictationVerifyEditorBeforeRecording";
    static boolean verifyFirst(SharedPreferences prefs){
        if(prefs==null)return false;
        try{return prefs.getBoolean(VERIFY_FIRST,false);}catch(ClassCastException bad){return false;}
    }


    static final String EXPERIMENTAL_INSERT_FALLBACK="dictationExperimentalInsertFallback";
    static boolean experimentalInsertFallback(SharedPreferences prefs){
        if(prefs==null)return false;
        try{return prefs.getBoolean(EXPERIMENTAL_INSERT_FALLBACK,false);}catch(ClassCastException invalid){return false;}
    }
    private static void showExperimental(Activity a,SharedPreferences prefs){
        var panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
        var fallback=new CheckBox(a);
        fallback.setText("Резервная вставка");
        fallback.setTextSize(15);fallback.setTextColor(0xfff6edff);
        fallback.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
        fallback.setMinHeight(CommandAppDialog.dp(a,48));
        fallback.setChecked(experimentalInsertFallback(prefs));panel.addView(fallback);
        panel.addView(CommandAppDialog.text(a,
            "Для режима «Проверять поле до записи». Если клавиатура не подтвердила вставку и оба способа проверки видят то же неизменённое поле, Феечка попробует вставить один раз другим способом. В отдельных приложениях с запаздывающим вводом возможен дубль. По умолчанию выключено.",14,0xffc8b8d8));
        CommandAppDialog.showContent(a,"Экспериментальное",
                "Обычная диктовка работает без этой настройки.",List.of(),panel,true,
                new CommandAppDialog.Action("Сохранить",true,()->prefs.edit()
                        .putBoolean(EXPERIMENTAL_INSERT_FALLBACK,fallback.isChecked()).apply()),
                new CommandAppDialog.Action("Отмена",false,null));
    }
    static final String BATCH="dictationBatchAfterStop";
    static final boolean DEFAULT_BATCH=true;
    static boolean loadBatch(SharedPreferences prefs){
        if(prefs==null)return DEFAULT_BATCH;
        try{return prefs.getBoolean(BATCH,DEFAULT_BATCH);}catch(ClassCastException bad){return DEFAULT_BATCH;}
    }

    static DictationStopPolicy load(SharedPreferences prefs){
        if(prefs==null)return DictationStopPolicy.defaults();
        var fallback=DictationStopPolicy.defaults();
        var mode=fallback.mode();
        try{mode=DictationStopPolicy.Mode.valueOf(prefs.getString(MODE,mode.name()));}
        catch(RuntimeException ignored){}
        return new DictationStopPolicy(mode,integer(prefs,PAUSE,fallback.pauseSeconds()),
                integer(prefs,TIMER,fallback.timerSeconds()));
    }

    private static int integer(SharedPreferences prefs,String key,int fallback){
        try{return prefs.getInt(key,fallback);}catch(ClassCastException invalid){return fallback;}
    }

    static void show(Activity a){
        var prefs=a.getSharedPreferences(DictationAppearance.PREFS,Context.MODE_PRIVATE);
        var saved=load(prefs);
        var panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);
        var group=new RadioGroup(a);group.setOrientation(RadioGroup.VERTICAL);panel.addView(group);
        String[] labels={"Только повторным нажатием","Остановить после тишины","Остановить по таймеру"};
        var modes=DictationStopPolicy.Mode.values();
        int[] ids=new int[modes.length];
        for(int i=0;i<labels.length;i++){
            var row=new RadioButton(a);
            ids[i]=View.generateViewId();row.setId(ids[i]);
            row.setText(labels[i]);row.setTextSize(15);row.setTextColor(0xfff6edff);
            row.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
            row.setMinHeight(CommandAppDialog.dp(a,46));
            group.addView(row);
        }
        int[] values={saved.pauseSeconds(),saved.timerSeconds()};
        var active=new DictationStopPolicy.Mode[]{saved.mode()};
        group.check(ids[saved.mode().ordinal()]);
        var caption=CommandAppDialog.text(a,"",14,0xffe6ceff);
        var bar=new SeekBar(a);
        bar.setProgressTintList(ColorStateList.valueOf(0xffc5a3ff));
        bar.setThumbTintList(ColorStateList.valueOf(0xffe6ceff));
        bar.setMinHeight(CommandAppDialog.dp(a,44));
        panel.addView(caption);panel.addView(bar);
        var strict=new CheckBox(a);
        strict.setText("\u041f\u0440\u043e\u0432\u0435\u0440\u044f\u0442\u044c \u043f\u043e\u043b\u0435 \u0434\u043e \u0437\u0430\u043f\u0438\u0441\u0438");
        strict.setTextSize(15);strict.setTextColor(0xfff6edff);
        strict.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
        strict.setMinHeight(CommandAppDialog.dp(a,46));
        strict.setChecked(verifyFirst(prefs));panel.addView(strict);
        panel.addView(CommandAppDialog.text(a,
            "\u041f\u043e \u0443\u043c\u043e\u043b\u0447\u0430\u043d\u0438\u044e: \u0437\u0430\u043f\u0438\u0441\u044c \u043d\u0430\u0447\u0438\u043d\u0430\u0435\u0442\u0441\u044f \u043f\u043e \u043d\u0430\u0436\u0430\u0442\u0438\u044e, \u043f\u043e\u043b\u0435 \u043f\u0440\u043e\u0432\u0435\u0440\u044f\u0435\u0442\u0441\u044f \u0437\u0430\u043d\u043e\u0432\u043e \u043f\u043e\u0441\u043b\u0435 \u043e\u0441\u0442\u0430\u043d\u043e\u0432\u043a\u0438. \u0412 \u0441\u0442\u0440\u043e\u0433\u043e\u043c \u0440\u0435\u0436\u0438\u043c\u0435 \u043f\u043e\u043b\u0435 \u0434\u043e\u043b\u0436\u043d\u043e \u0431\u044b\u0442\u044c \u0433\u043e\u0442\u043e\u0432\u043e \u0443\u0436\u0435 \u0434\u043e \u0437\u0430\u043f\u0438\u0441\u0438.",14,0xffc8b8d8));
        var batch=new CheckBox(a);
        batch.setText("Вставлять всё после остановки");
        batch.setTextSize(15);batch.setTextColor(0xfff6edff);
        batch.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
        batch.setMinHeight(CommandAppDialog.dp(a,46));
        batch.setChecked(loadBatch(prefs));panel.addView(batch);
        panel.addView(CommandAppDialog.text(a,
            "Выключено: вставляет распознанное частями. Включено: вставляет весь текст после остановки в любом режиме.",14,0xffc8b8d8));
        var batchHint=(android.widget.TextView)panel.getChildAt(panel.getChildCount()-1);
        String originalBatchHint=batchHint.getText().toString() + "\n\u041F\u0440\u0438 \u0432\u0441\u0442\u0430\u0432\u043A\u0435 \u043D\u0430 \u0445\u043E\u0434\u0443 \u0441\u0442\u0438\u043B\u044C \u043C\u043E\u0436\u043D\u043E \u0432\u044B\u0431\u0440\u0430\u0442\u044C \u043F\u043E\u0441\u043B\u0435 \u0437\u0430\u043F\u0438\u0441\u0438 \u0447\u0435\u0440\u0435\u0437 \u043A\u0430\u0440\u0430\u043D\u0434\u0430\u0448.";
        boolean[] strictBatch={loadBatch(prefs)};
        batch.setOnCheckedChangeListener((button,checked)->{
            if(batch.isEnabled())strictBatch[0]=checked;
        });
        Runnable paintDelivery=()->{
            batch.setEnabled(false);
            batch.setChecked(!strict.isChecked()||strictBatch[0]);
            batch.setEnabled(strict.isChecked());
            batchHint.setText(strict.isChecked()?originalBatchHint:"\u0412 \u0440\u0435\u0436\u0438\u043c\u0435 \u043f\u0440\u043e\u0432\u0435\u0440\u043a\u0438 \u043f\u043e\u0441\u043b\u0435 \u0437\u0430\u043f\u0438\u0441\u0438 \u0432\u0435\u0441\u044c \u0442\u0435\u043a\u0441\u0442 \u0432\u0441\u0442\u0430\u0432\u043b\u044f\u0435\u0442\u0441\u044f \u0437\u0430 \u043e\u0434\u0438\u043d \u0440\u0430\u0437.");
        };
        strict.setOnCheckedChangeListener((button,checked)->paintDelivery.run());
        paintDelivery.run();
        Runnable paint=()->{
            switch(active[0]){
                case MANUAL->caption.setText("Можно делать паузы. Максимум одной записи — 3 минуты.");
                case PAUSE->caption.setText("Тишина после речи: "+values[0]+" с");
                case TIMER->caption.setText("Длительность с начала записи: "+values[1]+" с");
            }
            bar.setContentDescription(caption.getText());
        };
        Runnable applyMode=()->{
            bar.setVisibility(active[0]==DictationStopPolicy.Mode.MANUAL?View.GONE:View.VISIBLE);
            if(active[0]==DictationStopPolicy.Mode.PAUSE){
               bar.setMin(DictationStopPolicy.MIN_PAUSE);bar.setMax(DictationStopPolicy.MAX_PAUSE);bar.setProgress(values[0]);
            }else if(active[0]==DictationStopPolicy.Mode.TIMER){
               bar.setMax(DictationStopPolicy.MAX_TIMER);bar.setMin(DictationStopPolicy.MIN_TIMER);bar.setProgress(values[1]);
            }
            paint.run();
        };
        group.setOnCheckedChangeListener((g,id)->{
            for(int i=0;i<ids.length;i++)if(id==ids[i])active[0]=modes[i];
            applyMode.run();
        });
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){
                if(!user)return;
                if(active[0]==DictationStopPolicy.Mode.PAUSE)values[0]=n;
                else if(active[0]==DictationStopPolicy.Mode.TIMER)values[1]=n;
                paint.run();
            }
        });
        applyMode.run();
        var experiments=CommandAppDialog.text(a,"Экспериментальное  ›",15,0xffe6ceff);
        experiments.setMinHeight(CommandAppDialog.dp(a,48));experiments.setGravity(android.view.Gravity.CENTER_VERTICAL);
        experiments.setPadding(CommandAppDialog.dp(a,12),0,CommandAppDialog.dp(a,12),0);
        experiments.setBackgroundResource(android.R.drawable.list_selector_background);
        experiments.setFocusable(true);
        experiments.setOnClickListener(v->showExperimental(a,prefs));panel.addView(experiments);
        CommandAppDialog.showContent(a,"Остановка диктовки",
                "Только для короткого нажатия на феечку у клавиатуры. При удержании запись заканчивается при отпускании. Ассистент работает как раньше.",
                List.of(),panel,true,
                new CommandAppDialog.Action("Сохранить",true,()->{
                    var chosen=new DictationStopPolicy(active[0],values[0],values[1]);
                    prefs.edit().putString(MODE,chosen.mode().name()).putInt(PAUSE,chosen.pauseSeconds())
                            .putInt(TIMER,chosen.timerSeconds()).putBoolean(BATCH,strictBatch[0]).putBoolean(VERIFY_FIRST,strict.isChecked()).apply();
                }),
                new CommandAppDialog.Action("Отмена",false,null));
    }
}
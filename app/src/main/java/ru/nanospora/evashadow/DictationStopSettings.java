package ru.nanospora.evashadow;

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

    static final String BATCH="dictationBatchAfterStop";
    static boolean loadBatch(SharedPreferences prefs){
        if(prefs==null)return false;
        try{return prefs.getBoolean(BATCH,false);}catch(ClassCastException bad){return false;}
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
        var batch=new CheckBox(a);
        batch.setText("Вставлять всё после остановки");
        batch.setTextSize(15);batch.setTextColor(0xfff6edff);
        batch.setButtonTintList(ColorStateList.valueOf(0xffe6ceff));
        batch.setMinHeight(CommandAppDialog.dp(a,46));
        batch.setChecked(loadBatch(prefs));panel.addView(batch);
        panel.addView(CommandAppDialog.text(a,
            "Выключено: вставляет распознанное частями. Включено: вставляет весь текст после остановки в любом режиме.",14,0xffc8b8d8));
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
        CommandAppDialog.showContent(a,"Остановка диктовки",
                "Только для короткого нажатия на феечку у клавиатуры. При удержании запись заканчивается при отпускании. Ассистент работает как раньше.",
                List.of(),panel,true,
                new CommandAppDialog.Action("Сохранить",true,()->{
                    var chosen=new DictationStopPolicy(active[0],values[0],values[1]);
                    prefs.edit().putString(MODE,chosen.mode().name()).putInt(PAUSE,chosen.pauseSeconds())
                            .putInt(TIMER,chosen.timerSeconds()).putBoolean(BATCH,batch.isChecked()).apply();
                }),
                new CommandAppDialog.Action("Отмена",false,null));
    }
}
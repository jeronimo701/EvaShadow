package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayDeque;

/** Displays plain text only. Never fetches pages, follows links or interprets a command. */
public final class OnlineAnswerReaderActivity extends Activity {
    private final ArrayDeque<String> remaining=new ArrayDeque<>();
    private OfflineVoice voice;
    private TextView answer,note;
    private Button read,stop;
    private boolean resumed,requested;
    private int generation;

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        setTitle("Читалка ответа");
        getWindow().setStatusBarColor(MainActivity.BG);
        getWindow().setNavigationBarColor(MainActivity.BG);
        var root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(MainActivity.BG);
        root.setPadding(dp(18),dp(10),dp(18),dp(10));
        var heading=CommandAppDialog.text(this,"Читалка ответа",22,MainActivity.ACCENT);
        heading.setAccessibilityHeading(true);root.addView(heading);
        var scroll=new ScrollView(this);
        answer=CommandAppDialog.text(this,"",18,MainActivity.FG);
        answer.setPadding(0,dp(9),0,dp(9));answer.setLineSpacing(dp(4),1f);
        answer.setTextIsSelectable(true);answer.setAutoLinkMask(0);answer.setSaveEnabled(false);
        scroll.addView(answer);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        note=CommandAppDialog.text(this,"",14,MainActivity.MUTED);
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(note);
        action(root,"Вставить и читать",this::paste);
        var controls=new LinearLayout(this);
        read=action(controls,"Читать",this::requestRead);
        stop=action(controls,"Стоп",()->halt("Остановила."));
        controls.getChildAt(0).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        controls.getChildAt(1).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        root.addView(controls);
        action(root,"Закрыть",this::finish);
        setContentView(root);
        root.setFocusableInTouchMode(true);root.requestFocus();
        if(saved==null)receive(getIntent());
        else {note.setText("Скопируй или выдели только текст ответа.");updateButtons();}
    }

    private Button action(LinearLayout parent,String text,Runnable run){
        var b=new Button(this);
        b.setMinHeight(dp(48));b.setText(text);b.setAllCaps(false);b.setTextColor(MainActivity.ACCENT);
        b.setOnClickListener(v->run.run());parent.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;
    }
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}

    private void receive(Intent incoming){
        String action=incoming==null?null:incoming.getAction();
        boolean selected=Intent.ACTION_PROCESS_TEXT.equals(action);
        boolean sent=Intent.ACTION_SEND.equals(action);
        String text=null;
        if((selected||sent)&&"text/plain".equals(incoming.getType())){
            try{
                text=OnlineSearchRoute.answer(incoming.getCharSequenceExtra(selected?Intent.EXTRA_PROCESS_TEXT:Intent.EXTRA_TEXT));
            }catch(RuntimeException malformed){ }
        }
        if(text==null){
            note.setText(selected||sent?"Нужен сам текст ответа, не ссылка. Скопируй текст и нажми «Вставить и читать»."
                :"Скопируй только текст ответа в браузере, затем нажми «Вставить и читать».");
            updateButtons();return;
        }
        answer.setText(text);
        // ACTION_SEND can be forged. Only a system-verified expected browser from a
        // recent explicit query can auto-read; every other import needs «Читать».
        boolean auto=OnlineAnswerHandoff.consume(verifiedCaller(),SystemClock.elapsedRealtime());
        note.setText(auto?"Подготавливаю озвучку…":"Текст принят. Нажми «Читать», чтобы озвучить.");
        if(auto)requestRead();else updateButtons();
    }
    private String verifiedCaller(){
        String caller=getCallingPackage();
        if(caller!=null)return caller;
        if(Build.VERSION.SDK_INT>=35)try{
            var component=getInitialCaller();
            return component==null?null:component.getPackage();
        }catch(RuntimeException ignored){}
        return null;
    }
    private static boolean questionLabel(CharSequence label){
        return label!=null&&(OnlineSearch.COPIED_QUESTION.contentEquals(label)||"Вопрос для GigaChat".contentEquals(label));
    }
    private void paste(){
        if(!resumed||!hasWindowFocus())return;
        var clipboard=getSystemService(ClipboardManager.class);
        if(clipboard==null){note.setText("Буфер обмена недоступен.");return;}
        try{
            var clip=clipboard.getPrimaryClip();
            if(clip!=null&&clip.getItemCount()==1&&!"Запрос к GigaChat".contentEquals(clip.getDescription().getLabel()==null?"":clip.getDescription().getLabel())){
                String local=OnlineSearchRoute.answer(clip.getItemAt(0).getText());
                if(local!=null){halt(null);answer.setText(local);requestRead();return;}
            }
        }catch(RuntimeException unavailable){}
        note.setText("В буфере нет текста ответа. Скопируй текст, а не ссылку.");
    }
    private void requestRead(){
        if(isFinishing()||isDestroyed()||answer.getText().length()==0)return;
        halt(null);
        remaining.addAll(OnlineSearchRoute.chunks(answer.getText().toString()));
        if(remaining.isEmpty())return;
        requested=true;note.setText("Подготавливаю озвучку…");updateButtons();
        if(voice==null||voice.state()==OfflineVoice.State.FAILED||voice.state()==OfflineVoice.State.NO_OFFLINE_RUSSIAN){
            if(voice!=null)voice.close();
            voice=new OfflineVoice(this,state->{
                if(!requested)return;
                if(state==OfflineVoice.State.READY)startIfReady();
                else if(state!=OfflineVoice.State.INITIALIZING)halt("Нет установленного русского офлайн-голоса. Настрой синтез речи в Android.");
            });
        }
        startIfReady();
    }
    private void startIfReady(){
        if(requested&&resumed&&hasWindowFocus()&&voice!=null&&voice.state()==OfflineVoice.State.READY
                &&!remaining.isEmpty()){
            requested=false;
            note.setText("Читаю…");updateButtons();
            next(generation);
        }
    }
    private void next(int ticket){
        if(ticket!=generation||!resumed||!hasWindowFocus()||isFinishing()||isDestroyed())return;
        if(remaining.isEmpty()){halt("Дочитала.");return;}
        var options=OfflineVoiceOptions.load(getSharedPreferences("MainActivity",MODE_PRIVATE));
        String segment=remaining.removeFirst();
        if(!voice.speak(segment,options,done->{
            if(ticket!=generation)return;
            if(done)next(ticket);else halt("Не удалось продолжить озвучивание.");
        }))halt("Не удалось запустить установленный офлайн-голос.");
    }
    private void halt(String message){
        generation++;requested=false;remaining.clear();
        if(voice!=null)voice.stop();
        if(message!=null)note.setText(message);
        updateButtons();
    }
    private void updateButtons(){
        boolean playing=requested||!remaining.isEmpty();
        // Keep Stop active during even the last utterance, until its callback runs.
        playing|="Читаю…".contentEquals(note.getText());
        read.setEnabled(!playing&&answer.getText().length()>0);stop.setEnabled(playing);
    }

    @Override protected void onResume(){super.onResume();resumed=true;startIfReady();}
    @Override public void onWindowFocusChanged(boolean own){
        super.onWindowFocusChanged(own);
        if(own)startIfReady();
        else if("Читаю…".contentEquals(note.getText()))halt("Остановила.");
    }
    @Override protected void onPause(){
        resumed=false;
        if(requested||!remaining.isEmpty()||"Читаю…".contentEquals(note.getText()))halt("Остановила.");
        super.onPause();
    }
    @Override protected void onDestroy(){if(voice!=null){voice.close();voice=null;}super.onDestroy();}
}
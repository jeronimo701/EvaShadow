package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.PersistableBundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.function.BiConsumer;

/** Ephemeral foreground draft: local ASR, no command dispatch and no saved state. */
final class WidgetDictationDraft {
    interface Capture {
        /** Returns null if the current explicitly requested recording starts. */
        String start(BiConsumer<String,String> outcome);
        void finish();
        void cancel();
    }
    private enum State { IDLE, RECORDING, RECOGNIZING }
    private static final int MAX_TEXT=12000;
    private final Activity host;
    private final Capture capture;
    private final EditText draft;
    private final TextView note;
    private final Button dictate, copy;
    private Dialog dialog;
    private State state=State.IDLE;
    private boolean closed;
    private int attempt;

    private WidgetDictationDraft(Activity host,Capture capture){
        this.host=host;
        this.capture=capture;
        var column=new LinearLayout(host);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setFocusableInTouchMode(true);
        draft=new EditText(host);
        draft.setTextColor(0xfff6edff);draft.setHintTextColor(0xffc8b8d8);
        draft.setHint("Текст черновика");draft.setTextSize(16);
        draft.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        draft.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        draft.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        draft.setSaveEnabled(false);
        draft.setMinLines(3);draft.setMaxLines(6);draft.setGravity(Gravity.TOP|Gravity.START);
        draft.setFilters(new InputFilter[]{new InputFilter.LengthFilter(MAX_TEXT)});
        column.addView(draft);
        note=CommandAppDialog.text(host,"Микрофон выключен.",13,0xffc8b8d8);
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        column.addView(note);
        dictate=action(column,"Надиктовать",this::dictate,true);
        copy=action(column,"Копировать",this::copy,false);
        copy.setEnabled(false);
        draft.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence value,int start,int count,int after){}
            public void onTextChanged(CharSequence value,int start,int before,int count){
                copy.setEnabled(state==State.IDLE&&!value.toString().isBlank());
            }
            public void afterTextChanged(android.text.Editable value){}
        });
        column.requestFocus();
        dialog=CommandAppDialog.showContent(host,"Черновик диктовки",
            "Это только текст. Он не выполняет команды и не сохраняется после закрытия.",
            List.of(),column,true,new CommandAppDialog.Action("Закрыть",false,null));
        if(dialog!=null){
            dialog.setOnDismissListener(d->release());
            if(dialog.getWindow()!=null)dialog.getWindow().setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        }else closed=true;
    }

    static WidgetDictationDraft open(Activity host,Capture capture){return new WidgetDictationDraft(host,capture);}
    boolean isShowing(){return !closed&&dialog!=null&&dialog.isShowing();}

    void paused(){
        if(!isShowing()||state==State.IDLE)return;
        attempt++;
        capture.cancel();
        paint(State.IDLE,"Запись прервана. Текст в черновике остался.");
    }

    void close(){
        if(dialog!=null&&dialog.isShowing())dialog.dismiss();
        release();
    }

    private void release(){
        if(closed)return;
        closed=true;attempt++;
        capture.cancel();
        draft.setText("");
    }

    private Button action(LinearLayout parent,String title,Runnable click,boolean primary){
        var b=new Button(host);
        b.setText(title);b.setTextSize(15);b.setAllCaps(false);
        b.setTextColor(primary?0xff2b1640:0xfff6edff);
        var background=new GradientDrawable();
        background.setColor(primary?0xffe6ceff:0xff352647);
        background.setCornerRadius(CommandAppDialog.dp(host,14));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x337c5cab),background,null));
        b.setMinHeight(CommandAppDialog.dp(host,48));
        var lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=CommandAppDialog.dp(host,7);
        parent.addView(b,lp);
        b.setOnClickListener(v->click.run());
        return b;
    }

    private void paint(State next,String info){
        state=next;
        note.setText(info);
        dictate.setText(next==State.RECORDING?"Закончить запись":"Надиктовать");
        dictate.setEnabled(next!=State.RECOGNIZING);
        copy.setEnabled(next==State.IDLE&&!draft.getText().toString().isBlank());
    }

    private void dictate(){
        if(!isShowing())return;
        if(state==State.RECORDING){
            capture.finish();
            paint(State.RECOGNIZING,"Распознаю текст…");
            return;
        }
        if(state!=State.IDLE)return;
        var keyboard=host.getSystemService(InputMethodManager.class);
        if(keyboard!=null)keyboard.hideSoftInputFromWindow(draft.getWindowToken(),0);
        int captured=++attempt;
        String refused=capture.start((result,error)->{
            if(!isShowing()||attempt!=captured)return;
            if(error!=null||result==null||result.isBlank()){
                paint(State.IDLE,error==null?"Не услышала текст. Попробуй ещё раз.":error);
                return;
            }
            int length=draft.length(), cursor=draft.getSelectionEnd();
            int at=cursor<0||cursor>length?length:cursor;
            String left=draft.getText().subSequence(0,at).toString();
            String right=draft.getText().subSequence(at,length).toString();
            String chunk=result.strip();
            String prefix=!left.isEmpty()&&!Character.isWhitespace(left.charAt(left.length()-1))?" ":"";
            String suffix=!right.isEmpty()&&!Character.isWhitespace(right.charAt(0))?" ":"";
            // Always insert at the caret, without overwriting a selection.
            draft.getText().insert(at,prefix+chunk+suffix);
            paint(State.IDLE,"Текст добавлен. Его можно поправить или скопировать.");
        });
        if(refused==null)paint(State.RECORDING,"Слушаю только для черновика…");
        else paint(State.IDLE,refused);
    }

    private void copy(){
        if(!isShowing()||state!=State.IDLE)return;
        String content=draft.getText().toString();
        if(content.isBlank())return;
        var clipboard=host.getSystemService(ClipboardManager.class);
        if(clipboard==null){note.setText("Буфер обмена недоступен.");return;}
        var clip=ClipData.newPlainText("Черновик диктовки",content);
        var privacy=new PersistableBundle();
        privacy.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
        clip.getDescription().setExtras(privacy);
        try{clipboard.setPrimaryClip(clip);note.setText("Текст скопирован.");}
        catch(RuntimeException unavailable){note.setText("Не удалось скопировать текст.");}
    }
}
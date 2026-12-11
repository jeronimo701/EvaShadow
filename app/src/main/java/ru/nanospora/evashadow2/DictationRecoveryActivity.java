package ru.nanospora.evashadow2;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.List;
import java.util.Objects;

/** Latest completed overlay transcript and a separate path to original failed drafts. */
public final class DictationRecoveryActivity extends Activity {
    private static final int INK=0xfff6edff, MUTED=0xffc8b8d8, BACKGROUND=0xff171321;
    private final Handler ui=new Handler(Looper.getMainLooper());
    private LastDictation.Entry previewed;
    static ClipData sensitiveClip(String draft){
        ClipData clip=ClipData.newPlainText("Диктовка Тени",draft);
        var extras=new PersistableBundle();
        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
        clip.getDescription().setExtras(extras);
        return clip;
    }

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(!LastDictationStorage.unlocked(this)){LastDictationStorage.clear(this);finish();return;}
        FrameLayout base=new FrameLayout(this);base.setBackgroundColor(BACKGROUND);setContentView(base);
        boolean keeping=keeping();
        var latest=keeping?LastDictationStorage.peek(this):null;
        previewed=latest;
        if(latest!=null)ui.postDelayed(()->{LastDictationStorage.peek(this);finish();},
            LastDictationStorage.remaining(latest)+1);
        String aggregate=DictationOverlayService.peekRecovery();
        var rows=aggregate.isEmpty()?List.<CommandAppDialog.Choice>of():List.of(
            new CommandAppDialog.Choice("Невставленные фрагменты",null,false,()->showArchive(aggregate),false));
        var close=new CommandAppDialog.Action("Закрыть",false,null);
        var copy=new CommandAppDialog.Action("Скопировать",true,()->copyLatest(latest),false);
        var actions=latest==null?new CommandAppDialog.Action[]{close}:new CommandAppDialog.Action[]{close,copy};
        String value=latest!=null?latest.text():keeping?"Завершённых записей пока нет.":"Хранение выключено в разделе «Диктовка».";
        var dialog=CommandAppDialog.showContent(this,"Последняя диктовка",
            "Законченная запись, даже если текст вставился.",
            rows,preview(value,latest!=null?"Хранится только на телефоне до 10 минут.":null),true,actions);
        if(dialog==null){finish();return;}
        if(dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(ignored->finish());
    }

    @Override protected void onResume(){
        super.onResume();
        if(!LastDictationStorage.unlocked(this)){LastDictationStorage.clear(this);finish();return;}
        if(previewed!=null&&(!keeping()||!Objects.equals(previewed,LastDictationStorage.peek(this))))finish();
    }
    @Override protected void onDestroy(){
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private boolean keeping(){return DictationFeedback.keepLast(getSharedPreferences(DictationOverlayService.PREFS,MODE_PRIVATE));}

    private LinearLayout preview(String value,String note){
        var panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        TextView content=CommandAppDialog.text(this,value,18,INK);
        content.setTextIsSelectable(false);
        content.setPadding(0,CommandAppDialog.dp(this,8),0,CommandAppDialog.dp(this,12));
        panel.addView(content);
        if(note!=null)panel.addView(CommandAppDialog.text(this,note,14,MUTED));
        return panel;
    }

    private void showArchive(String aggregate){
        if(!LastDictationStorage.unlocked(this)||!aggregate.equals(DictationOverlayService.peekRecovery())){finish();return;}
        String warning=DictationOverlayService.uncertainRecovery()
            ?"Сначала проверь исходное поле: часть текста могла уже вставиться."
            :"Это отдельный временный черновик невставленного текста.";
        var dialog=CommandAppDialog.showContent(this,"Невставленные фрагменты",null,
            List.of(new CommandAppDialog.Choice("Очистить черновики",null,false,()->confirmClear(aggregate),false)),
            preview(aggregate,warning),true,
            new CommandAppDialog.Action("Назад",false,null),
            new CommandAppDialog.Action("Скопировать",true,()->{
                if(!LastDictationStorage.unlocked(this)||!aggregate.equals(DictationOverlayService.peekRecovery())){finish();return;}
                copyText(aggregate);
            },false));
        if(dialog!=null&&dialog.getWindow()!=null)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    private void confirmClear(String aggregate){
        CommandAppDialog.show(this,"Очистить черновики?","Последняя законченная диктовка не удалится.",
            List.of(),new CommandAppDialog.Action("Отмена",false,null),
            new CommandAppDialog.Action("Очистить",true,()->{DictationOverlayService.deleteRecovery(aggregate);finish();}));
    }

    private void copyLatest(LastDictation.Entry latest){
        if(latest==null||!keeping()||!LastDictationStorage.unlocked(this)
                ||!Objects.equals(latest,LastDictationStorage.peek(this))){finish();return;}
        copyText(latest.text());
    }

    private void copyText(String text){
        ClipboardManager clipboard=getSystemService(ClipboardManager.class);
        if(clipboard!=null&&!text.isEmpty())clipboard.setPrimaryClip(sensitiveClip(text));
    }
}

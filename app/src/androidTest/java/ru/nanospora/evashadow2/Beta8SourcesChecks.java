package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Fresh debug installation only. Proves entry points render without automatically asking access. */
final class Beta8SourcesChecks {
    static void run(Instrumentation test) {
        launch(test, MediaSourceActivity.class, new Intent().putExtra(MediaSourceActivity.EXTRA_QUERY,"EvaQAMelody"),"EvaQAMelody");
        launch(test, WikiLibraryActivity.class,new Intent(),"Вики");
        var c=test.getTargetContext();
        if(new java.io.File(c.getNoBackupFilesDir(),"offline-wiki/books.zim").isFile()){
            String answer=WikiLibraryActivity.askOffline(c,"По Вики: 1С:ERP Управление предприятием 2.0");
            if(answer==null||!answer.contains("Управление предприятием")||!answer.contains("Викиучебник"))
                throw new AssertionError("Actual Russian ZIM failed on Android");
        }
    }
    private static void launch(Instrumentation test,Class<?> type,Intent intent,String visibleText){
        intent.setClass(test.getTargetContext(),type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Activity a=test.startActivitySync(intent);
        try {
            test.waitForIdleSync();
            final boolean[] saw={false};
            test.runOnMainSync(()->saw[0]=hasText(a.getWindow().getDecorView(),visibleText));
            if(!saw[0])throw new AssertionError("Source entry did not render: "+type.getSimpleName());
        } finally {test.runOnMainSync(a::finish);}
    }
    private static boolean hasText(View v,String text){
        if(v instanceof TextView label&&label.isShown()&&label.getText().toString().contains(text))return true;
        if(v instanceof ViewGroup p)for(int i=0;i<p.getChildCount();i++)if(hasText(p.getChildAt(i),text))return true;
        return false;
    }
}
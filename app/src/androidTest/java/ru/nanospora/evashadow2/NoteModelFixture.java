package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import java.io.File;

final class NoteModelFixture {
    static void run(Instrumentation in)throws Exception{
        NoteWordTimelineChecks.main(new String[0]);
        Context app=in.getTargetContext();
        var local=new LocalSpeech(app);
        var model=LocalSpeech.Model.GIGA4;
        if(!local.ready(model)){
            File input=new File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),"gigaam-v4-verified.tar.bz2");
            if(!input.isFile())throw new AssertionError("Pinned fixture file was not staged");
            local.installArchive(app,Uri.fromFile(input),model);
        }
        if(!local.ready(model))throw new AssertionError("Model fixture unavailable");
        if(!app.getSharedPreferences(DictationAppearance.PREFS,Context.MODE_PRIVATE).edit().putString("engine",model.name()).commit()||
           !app.getSharedPreferences("MainActivity",Context.MODE_PRIVATE).edit().putString("engine",model.name()).commit())
          throw new AssertionError("Could not select fixture");
    }
}

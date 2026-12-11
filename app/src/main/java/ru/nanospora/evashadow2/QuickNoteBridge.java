package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;

final class QuickNoteBridge {
    enum Result { SAVED, UPDATE_NOTEBOOK, UNTRUSTED, TOO_LONG, STOPPED, FAILED }
    static Result save(Context c,String text,String request) {
        if(text.isBlank())return Result.FAILED;
        if(text.length()>4000)return Result.TOO_LONG;
        String target="ru.nanospora.evashadow.notebook"+(BuildConfig.DEBUG?".debug":"");
        String authority=target+".quick-note";
        try {
            var pm=c.getPackageManager();
            var receiver=pm.resolveContentProvider(authority,0);
            if(receiver==null)return Result.UPDATE_NOTEBOOK;
            if(!target.equals(receiver.packageName)||
                 pm.checkSignatures(c.getPackageName(),target)!=PackageManager.SIGNATURE_MATCH)
                return Result.UNTRUSTED;
            Bundle b=new Bundle();
            b.putString("text",text);
            // A process can disappear while Android is acquiring the provider.
            // Keep the same request ID so a lost reply cannot create a duplicate note.
            var uri=Uri.parse("content://"+authority);
            for(long pause:new long[]{0,220,620}){
                if(pause>0)android.os.SystemClock.sleep(pause);
                if(Thread.currentThread().isInterrupted())break;
                try{
                    var reply=c.getContentResolver().call(uri,"save_text_v1",request,b);
                    if(reply!=null&&request.equals(reply.getString("note_id")))return Result.SAVED;
                }catch(SecurityException denied){return Result.UNTRUSTED;}
                catch(RuntimeException unavailable){/* Retry the same authorized request. */}
                var now=pm.resolveContentProvider(authority,0);
                if(now==null)return Result.UPDATE_NOTEBOOK;
                if(!target.equals(now.packageName)||pm.checkSignatures(c.getPackageName(),target)!=PackageManager.SIGNATURE_MATCH)
                    return Result.UNTRUSTED;
                if((now.applicationInfo.flags&android.content.pm.ApplicationInfo.FLAG_STOPPED)!=0)return Result.STOPPED;
            }
            return Result.FAILED;
        } catch(SecurityException denied) {return Result.UNTRUSTED;}
        catch(RuntimeException failure) {return Result.FAILED;}
    }
}

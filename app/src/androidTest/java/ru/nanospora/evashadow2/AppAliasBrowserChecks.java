package ru.nanospora.evashadow2;

import android.content.ComponentName;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;

import java.util.Objects;

final class AppAliasBrowserChecks {
    static void run(Context app){
        String key="shadow_browser_alias_check_"+System.nanoTime();
        Context isolated=new ContextWrapper(app){
            @Override public Context getApplicationContext(){return this;}
            @Override public SharedPreferences getSharedPreferences(String name,int mode){return super.getSharedPreferences(key,mode);}
        };
        try{
            var aliases=new AppAliases(isolated);
            var kind=AppAliases.Kind.BROWSER;
            eq(new AppAliases.Request(kind,false),AppAliases.parse("Открой браузер"));
            eq(new AppAliases.Request(kind,true),AppAliases.parse("Открой другой браузер"));
            eq(null,aliases.getDefault(kind));
            eq(null,aliases.selectedLabel(null));
            var stale=new ComponentName("lab.shadow.uninstalled.browser","lab.shadow.uninstalled.browser.Main");
            aliases.setDefault(kind,stale);
            eq(stale,aliases.getDefault(kind));
            eq(null,aliases.selectedLabel(stale));
            eq(null,aliases.launchIntent(stale));
            eq(false,aliases.remember(kind,stale));
            eq(stale,aliases.getDefault(kind));
            eq(null,aliases.getDefault(AppAliases.Kind.FILES));

            var candidates=aliases.candidates(kind);
            int savedCount=0;
            for(var candidate:candidates){
                if(!aliases.remember(kind,candidate.component()))continue;
                eq(candidate.component(),aliases.getDefault(kind));
                eq(candidate.component(),aliases.launchIntent(candidate.component()).getComponent());
                if(aliases.selectedLabel(candidate.component())==null)
                    throw new AssertionError("Browser chooser lost the saved target");
                if(++savedCount>=2)break;
            }
            aliases.setDefault(kind,null);
            eq(null,aliases.getDefault(kind));
            if(!candidates.isEmpty()&&savedCount==0)throw new AssertionError("Browser chooser had no valid candidate");

            final String own=app.getPackageName();
            var activity=new ActivityInfo();
            activity.applicationInfo=new ApplicationInfo();
            activity.name=stale.getClassName();
            activity.packageName=stale.getPackageName();
            activity.exported=true;activity.enabled=true;activity.applicationInfo.enabled=true;
            eq(true,AppAliases.exactMatch(activity,stale,own));
            activity.exported=false;
            eq(false,AppAliases.exactMatch(activity,stale,own));
            activity.exported=true;activity.name=null;
            eq(false,AppAliases.usable(activity,own));
            eq(false,AppAliases.usable(null,own));
            eq("Browser",AppAliases.cleanLabel("\nBrowser\t","example"));
            eq("example",AppAliases.cleanLabel("\t\n","example"));
        }finally{app.deleteSharedPreferences(key);}
    }

    private static void eq(Object expected,Object actual){
        if(!Objects.equals(expected,actual))throw new AssertionError("Browser alias: expected="+expected+", got="+actual);
    }
}

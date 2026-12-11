package ru.nanospora.evashadow2;

import android.webkit.CookieManager;
import android.webkit.WebView;
import androidx.webkit.Profile;
import androidx.webkit.ProfileStore;
import androidx.webkit.WebStorageCompat;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;
import java.util.UUID;

/** A disposable Google-only guest profile. No shared Android/Soul/Chrome account or persistent identity. */
final class GoogleGuestProfile {
    private static final String PREFIX="eva-google-guest-";
    private static boolean startupSweep;
    final Profile profile;
    final CookieManager cookies;

    private GoogleGuestProfile(Profile profile){
        this.profile=profile;
        this.cookies=profile.getCookieManager();
    }

    static GoogleGuestProfile bind(WebView view){
        if(!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))return null;
        var store=ProfileStore.getInstance();
        if(!startupSweep){
            startupSweep=true;
            // This process has not created any of these profiles yet. Retired data left by
            // interrupted or older sessions can only be removed once it is no longer loaded.
            for(String name:store.getAllProfileNames()){
                if(!name.startsWith(PREFIX))continue;
                try{store.deleteProfile(name);}catch(IllegalStateException busy){/* never delete an active profile */}
            }
        }
        String name=PREFIX+UUID.randomUUID().toString();
        WebViewCompat.setProfile(view,name);
        Profile attached=WebViewCompat.getProfile(view);
        if(!name.equals(attached.getName()))throw new IllegalStateException("Guest profile binding failed");
        GoogleGuestProfile result=new GoogleGuestProfile(attached);
        result.cookies.setAcceptCookie(true);
        result.cookies.setAcceptThirdPartyCookies(view,false);
        return result;
    }

    void clear(){
        try{
            cookies.setAcceptCookie(false);
            cookies.removeAllCookies(ignored->cookies.flush());
        }catch(RuntimeException ignored){/* randomized profile is never reused */}
        try{
            if(WebViewFeature.isFeatureSupported(WebViewFeature.DELETE_BROWSING_DATA)){
                WebStorageCompat.deleteBrowsingData(profile.getWebStorage(),()->{});
            }else{
                // DOM storage is disabled for this panel. Older engines still support removal
                // of profile WebStorage and cookies. Startup sweep retires the remaining profile.
                profile.getWebStorage().deleteAllData();
            }
        }catch(RuntimeException ignored){/* a retired random profile is never reused */}
    }
}
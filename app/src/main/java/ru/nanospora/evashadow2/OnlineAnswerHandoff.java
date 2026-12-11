package ru.nanospora.evashadow2;

/** A browser return can auto-read only after one fresh authorized outgoing query. */
final class OnlineAnswerHandoff {
    private static final long MAX_MS=5*60*1000L;
    private static String browser;
    private static long issued;

    static synchronized void arm(String expectedBrowser,long now){
        browser=expectedBrowser==null||expectedBrowser.equals("android")||expectedBrowser.isBlank()?null:expectedBrowser;
        issued=now;
    }
    static synchronized boolean consume(String verifiedCaller,long now){
        if(browser==null)return false;
        if(now<issued||now-issued>MAX_MS){browser=null;return false;}
        if(!browser.equals(verifiedCaller))return false;
        browser=null;
        return true;
    }
    private OnlineAnswerHandoff(){}
}
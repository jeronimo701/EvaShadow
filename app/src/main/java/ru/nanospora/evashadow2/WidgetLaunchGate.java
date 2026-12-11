package ru.nanospora.evashadow2;

import java.util.UUID;

/** One-use in-process capability: the exported launcher does not trust incoming action strings. */
final class WidgetLaunchGate {
    enum Mode { ASSISTANT, DICTATION, COMPACT_ASSISTANT }
    static final long MAX_AGE_MS=5_000L;
    record Action(Mode mode,long issuedAt) {
        boolean fresh(long now){return now>=issuedAt&&now-issuedAt<=MAX_AGE_MS;}
    }
    private record Grant(String token,Action action) {}
    private static Grant pending;

    private WidgetLaunchGate(){}

    static synchronized String issue(Mode mode,long now){
        if(mode==null)throw new IllegalArgumentException("Missing widget mode");
        String token=UUID.randomUUID().toString();
        pending=new Grant(token,new Action(mode,now));
        return token;
    }

    static synchronized Action consume(String token,long now){
        if(pending==null)return null;
        if(!pending.action().fresh(now)){pending=null;return null;}
        if(token==null||!pending.token().equals(token))return null;
        Action action=pending.action();
        pending=null;
        return action;
    }
}
package ru.nanospora.evashadow2;

/** Visual continuity only; never used as evidence to start capture or insert text. */
final class DictationIdleGrace {
    static final long MAX_MS=650;
    record Host(String app,int window){}
    private DictationIdleGrace(){}
    static boolean retain(Host last,Host now,long age,boolean idle,boolean safe){
        return idle&&safe&&last!=null&&last.equals(now)&&age>=0&&age<MAX_MS;
    }
}
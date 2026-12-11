package ru.nanospora.evashadow2;

/** Stop policy for tap-to-dictate only; a hold still stops on release. */
record DictationStopPolicy(Mode mode,int pauseSeconds,int timerSeconds) {
    enum Mode { MANUAL, PAUSE, TIMER }
    static final int MIN_PAUSE=1, MAX_PAUSE=10, DEFAULT_PAUSE=3;
    static final int MIN_TIMER=10, MAX_TIMER=120, DEFAULT_TIMER=30;
    static final long HOLD_LIMIT_MS=60_000L, MAX_MIC_MS=180_000L;

    DictationStopPolicy {
        if(mode==null)mode=Mode.MANUAL;
        pauseSeconds=Math.max(MIN_PAUSE,Math.min(MAX_PAUSE,pauseSeconds));
        timerSeconds=Math.max(MIN_TIMER,Math.min(MAX_TIMER,timerSeconds));
    }

    static DictationStopPolicy defaults(){return new DictationStopPolicy(Mode.MANUAL,DEFAULT_PAUSE,DEFAULT_TIMER);}
    long limitMs(boolean streaming){
        if(!streaming)return HOLD_LIMIT_MS;
        return mode==Mode.TIMER?timerSeconds*1000L:MAX_MIC_MS;
    }
    boolean shouldStopForPause(boolean streaming,boolean heardSpeech,int quietFrames){
        return streaming&&mode==Mode.PAUSE&&heardSpeech&&quietFrames>=pauseSeconds*50;
    }
}
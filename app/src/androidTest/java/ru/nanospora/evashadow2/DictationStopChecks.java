package ru.nanospora.evashadow2;

final class DictationStopChecks {
    public static void main(String[] args){run();System.out.println("DictationStopChecks passed");}

    static void run(){
        var manual=DictationStopPolicy.defaults();
        equal(manual.mode(),DictationStopPolicy.Mode.MANUAL);
        equal(manual.limitMs(true),180_000L);
        equal(manual.shouldStopForPause(true,true,9000),false);
        var pause=new DictationStopPolicy(DictationStopPolicy.Mode.PAUSE,3,30);
        equal(pause.limitMs(true),180_000L);
        equal(pause.shouldStopForPause(true,false,9000),false);
        equal(pause.shouldStopForPause(true,true,149),false);
        equal(pause.shouldStopForPause(true,true,150),true);
        equal(pause.shouldStopForPause(false,true,9000),false);
        var timer=new DictationStopPolicy(DictationStopPolicy.Mode.TIMER,3,45);
        equal(timer.limitMs(true),45_000L);
        equal(timer.limitMs(false),60_000L);
        equal(timer.shouldStopForPause(true,true,9000),false);
        equal(new DictationStopPolicy(null,0,999).mode(),DictationStopPolicy.Mode.MANUAL);
        equal(new DictationStopPolicy(DictationStopPolicy.Mode.TIMER,0,999).limitMs(true),120_000L);

        var audio=new DictationSessionAudio();
        short[] quiet=new short[DictationSessionAudio.FRAME];
        short[] voice=new short[DictationSessionAudio.FRAME];
        java.util.Arrays.fill(voice,(short)1000);
        for(int i=0;i<151;i++)audio.push(quiet);
        equal(audio.hasSpeech(),false);
        equal(pause.shouldStopForPause(true,audio.hasSpeech(),audio.quietFrames()),false);
        for(int i=0;i<3;i++)audio.push(voice);
        equal(audio.hasSpeech(),true);
        for(int i=0;i<149;i++)audio.push(quiet);
        equal(audio.quietFrames(),149);
        equal(pause.shouldStopForPause(true,audio.hasSpeech(),audio.quietFrames()),false);
        audio.push(quiet);
        equal(pause.shouldStopForPause(true,audio.hasSpeech(),audio.quietFrames()),true);
        audio.push(voice);equal(audio.quietFrames(),0);

        var host=new DictationIdleGrace.Host("app.test",1);
        equal(DictationIdleGrace.retain(host,host,649,true,true),true);
        equal(DictationIdleGrace.retain(host,host,650,true,true),false);
        equal(DictationIdleGrace.retain(host,new DictationIdleGrace.Host("app.other",1),10,true,true),false);
        equal(DictationIdleGrace.retain(host,new DictationIdleGrace.Host("app.test",2),10,true,true),false);
        equal(DictationIdleGrace.retain(host,null,10,true,true),false);
        equal(DictationIdleGrace.retain(host,host,10,false,true),false);
        equal(DictationIdleGrace.retain(host,host,10,true,false),false);
    }

    private static void equal(Object actual,Object expected){
        if(!java.util.Objects.equals(actual,expected))throw new AssertionError(actual+" != "+expected);
    }
}
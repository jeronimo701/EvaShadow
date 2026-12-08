package ru.nanospora.evashadow2;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

final class TimeCommandChecks {
    public static void main(String[] args){
        run();
        System.out.println("TimeCommandChecks passed");
    }

    static void run(){
        alarm("разбуди меня завтра в семь",7,0,true);
        alarm("Ева, разбуди меня завтра в семь утра, пожалуйста!",7,0,true);
        alarm("будильник на 7:30",7,30,false);
        alarm("поставь мне будильник на завтра в 7:30",7,30,true);
        alarm("установи будильник на семь часов тридцать минут",7,30,false);
        alarm("поставь будильник на семь тридцать вечера",19,30,false);
        alarm("разбуди в двадцать три ноль завтра",23,0,true);
        alarm("будильник на 12 ночи",0,0,false);
        alarm("будильник на 12 дня",12,0,false);
        for(String s:new String[]{"не разбуди меня завтра в семь","поставь будильник на 25:00",
                "будильник на 7:99","поставь будильник на 7:30 если успею","разбуди в семь и включи фонарик",
                "будильник завтра позже","поставь будильник на семь и восемь"}){
            equal(0,Commands.parseSequence(s).size(),s);
        }

        timer("засеки пять минут",300);
        timer("Ева, засеки мне 5 минут, пожалуйста",300);
        timer("таймер на 1 минуту 30 секунд",90);
        timer("таймер на одну минуту тридцать секунд",90);
        timer("отсчитай две минуты и пятнадцать секунд",135);
        timer("запусти таймер на один час двадцать минут три секунды",4803);
        timer("таймер на минуту",60);
        timer("таймер на 24 часа",86400);
        equal(null,OfflinePhoneActions.parse("не засекай пять минут"),"negation");
        equal(OfflinePhoneActions.Kind.TIMER_INVALID,OfflinePhoneActions.parse("отсчитай ноль минут").kind(),"zero");
        equal(OfflinePhoneActions.Kind.TIMER_INVALID,OfflinePhoneActions.parse("таймер на 5 минут и включи фонарик").kind(),"chain");

        LocalDate today=LocalDate.of(2026,12,5),tomorrow=today.plusDays(1);
        equal(true,AlarmVoice.isNextOccurrence(today.atTime(23,0),tomorrow,7,0),"next occurs tomorrow");
        equal(false,AlarmVoice.isNextOccurrence(today.atTime(6,59),tomorrow,7,0),"next occurs today");
        equal(false,AlarmVoice.isNextOccurrence(today.atTime(7,0),tomorrow,7,0),"current minute is ambiguous");
        equal(false,AlarmVoice.isNextOccurrence(tomorrow.atTime(7,1),tomorrow,7,0),"confirmation crossed date");
    }

    private static void alarm(String raw,int hour,int minute,boolean tomorrow){
        var result=Commands.parseSequence(raw);
        equal(1,result.size(),raw);
        equal(new Commands.Command(Commands.Kind.ALARM,hour,minute,tomorrow?AlarmVoice.TOMORROW:""),result.get(0),raw);
    }
    private static void timer(String raw,int seconds){
        var result=OfflinePhoneActions.parse(raw);
        equal(new OfflinePhoneActions.Request(OfflinePhoneActions.Kind.TIMER,seconds,null,null),result,raw);
    }
    private static void equal(Object expected,Object actual,String clue){
        if(!Objects.equals(expected,actual))throw new AssertionError(clue+" expected="+expected+" actual="+actual);
    }
}

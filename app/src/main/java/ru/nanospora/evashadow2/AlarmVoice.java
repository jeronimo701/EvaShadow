package ru.nanospora.evashadow2;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class AlarmVoice {
    static final String TOMORROW="tomorrow";
    private static final Pattern REQUEST=Pattern.compile(
        "^(?:(?:(?:поставь|поставить|установи|установить|включи|включить|сделай) (?:мне )?)?будильник (?:на )?|(?:разбуди|разбудить) (?:меня )?)(.+)$");
    private static final Pattern DIGITS=Pattern.compile("^(\\d{1,2})(?:\\s*[:.]\\s*(\\d{1,2})| +(\\d{1,2}))?$");
    private static final Pattern HOURS=Pattern.compile("^(.+?) (?:час|часа|часов)(?: (.+))?$");

    static Commands.Command parse(String text){
        Matcher request=REQUEST.matcher(text);
        if(!request.matches())return null;
        String time=request.group(1);
        boolean tomorrow=time.startsWith("завтра ")||time.endsWith(" завтра");
        if(tomorrow)time=time.replaceFirst("^завтра (?:на )?","").replaceFirst(" завтра$","");
        time=time.replaceFirst("^(?:в|на) +","");
        boolean pm=time.endsWith(" вечера")||time.endsWith(" дня");
        boolean am=time.endsWith(" утра")||time.endsWith(" ночи");
        if(pm||am)time=time.substring(0,time.lastIndexOf(' '));
        time=time.replaceFirst(" минут(?:а|у|ы)?$","");

        Integer h=null,m=0;
        Matcher digits=DIGITS.matcher(time), hours=HOURS.matcher(time);
        if(digits.matches()){
            h=Integer.valueOf(digits.group(1));
            String minutes=digits.group(2)!=null?digits.group(2):digits.group(3);
            if(minutes!=null)m=Integer.valueOf(minutes);
        }else if(hours.matches()){
            h=number(hours.group(1));
            if(hours.group(2)!=null)m=number(hours.group(2));
        }else{
            h=number(time);
            if(h==null){
                String[] parts=time.split(" ");
                for(int i=1;i<parts.length;i++){
                    Integer a=number(String.join(" ",Arrays.copyOfRange(parts,0,i)));
                    Integer b=number(String.join(" ",Arrays.copyOfRange(parts,i,parts.length)));
                    if(a!=null&&a<24&&b!=null&&b<60){if(h!=null)return null;h=a;m=b;}
                }
            }
        }
        if(h==null||m==null||h<0||h>23||m<0||m>59)return null;
        if(pm||am){if(h<1||h>12)return null;h=pm?h%12+12:h%12;}
        return new Commands.Command(Commands.Kind.ALARM,h,m,tomorrow?TOMORROW:"");
    }

    private static Integer number(String value){
        return value.matches("\\d{1,2}")?Integer.valueOf(value):Commands.number(value);
    }

    // The intent accepts a clock time, not an exact date. Never pass a
    // date-specific command as a time that would target a different day.
    static boolean isNextOccurrence(LocalDateTime now,LocalDate target,int hour,int minute){
        LocalDateTime sameDay=now.toLocalDate().atTime(hour,minute);
        LocalDateTime currentMinute=now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        if(sameDay.equals(currentMinute))return false; // Clock apps can disagree in the current minute.
        LocalDate next=sameDay.isAfter(currentMinute)?now.toLocalDate():now.toLocalDate().plusDays(1);
        return next.equals(target);
    }
}

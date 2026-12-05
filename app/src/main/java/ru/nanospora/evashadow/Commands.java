package ru.nanospora.evashadow;
import java.util.Locale;
import java.util.regex.*;

final class Commands {
 enum Kind { ON, OFF, UP, DOWN, MUTE, ALARM, APP, VOLUME }
 record Command(Kind kind, int hour, int minute, String name, int percent) {
  Command(Kind kind,int hour,int minute,String name){this(kind,hour,minute,name,-1);}
 }
 static String normalize(String text){
  return text.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("[,.!?:;…]+$","").replaceAll("\\s+"," ").trim();
 }
 private static Command of(Kind k){ return new Command(k,0,0,""); }
 static Command parse(String raw){
  if(raw==null)return null;
  String t=stripCourtesy(raw);
  var volume=parseVolume(stripDeviceQualifier(t));if(volume!=null)return volume;
  if(t.matches("(?:подними|прибавь|добавь|увеличь) (?:громкость|звук)(?: музыки| медиа)?|немного громче|погромче"))return of(Kind.UP);
  if(t.matches("(?:убавь|понизь|снизь|уменьши) (?:громкость|звук)(?: музыки| медиа)?|немного тише|потише"))return of(Kind.DOWN);
  if(t.matches("(?:отключи|выключи|приглуши|убери) (?:звук музыки|громкость)"))return of(Kind.MUTE);
  if(t.matches("(?:включи|зажги|вруби|включить) (?:вспышку|фонарь)|фонарь включи"))return of(Kind.ON);
  if(t.matches("(?:выключи|отключи|погаси|выключить) (?:вспышку|фонарь)|фонарь выключи"))return of(Kind.OFF);
  if(t.matches("(?:включи|включить|вруби|зажги) (?:мне )?фонар(?:ик|ь)|фонар(?:ик|ь) (?:включи|включить)"))return of(Kind.ON);
  if(t.matches("(?:выключи|выключить|отключи|погаси) (?:мне )?фонар(?:ик|ь)|фонар(?:ик|ь) (?:выключи|выключить)"))return of(Kind.OFF);
  if(t.matches("(?:сделай )?(?:звук )?(?:погромче|громче)|(?:прибавь|увеличь) (?:звук|громкость)"))return of(Kind.UP);
  if(t.matches("(?:сделай )?(?:звук )?(?:потише|тише)|(?:убавь|уменьши) (?:звук|громкость)"))return of(Kind.DOWN);
  if(t.matches("(?:выключи|отключи|убери) звук|без звука"))return of(Kind.MUTE);
  Matcher alarm=Pattern.compile("^(?:заведи|поставь|установи) будильник на (.+)$").matcher(t);
  if(alarm.matches()){
   String time=alarm.group(1).replaceAll("\\s+(?:утра|вечера)$","").trim();
   Integer h=null,m=0;Matcher digits=Pattern.compile("^(\\d{1,2})(?:(?::| )(\\d{1,2}))?$").matcher(time);
   if(digits.matches()){h=Integer.parseInt(digits.group(1));if(digits.group(2)!=null)m=Integer.parseInt(digits.group(2));}
   else{
    String[] words=time.replaceAll("\\b(?:час|часа|часов|минут[уы]?)\\b","|").split("\\|", -1);
    h=number(words[0].trim());
    if(words.length>1&&!words[1].isBlank())m=number(words[1].trim());
    if(h==null && words.length==1){String[] parts=time.split(" ");for(int j=1;j<parts.length;j++){
     Integer a=number(String.join(" ",java.util.Arrays.copyOfRange(parts,0,j)));
     Integer b=number(String.join(" ",java.util.Arrays.copyOfRange(parts,j,parts.length)));
     if(a!=null&&a<=23&&b!=null&&b<=59){if(h!=null)return null;h=a;m=b;}
    }}
   }
   if(h!=null&&m!=null&&h>=0&&h<24&&m>=0&&m<60){
    if(t.endsWith(" вечера")){if(h<1||h>12)return null;h=(h%12)+12;}
    if(t.endsWith(" утра")){if(h>12)return null;h=h%12;}
    return new Command(Kind.ALARM,h,m,"");
   }
   return null;
  }
  Matcher app=Pattern.compile("^(?:открой|запусти) (?:приложение )?([\\p{L}\\p{N}][\\p{L}\\p{N} _.-]{0,62})$").matcher(t);
  if(app.matches())return new Command(Kind.APP,0,0,app.group(1));
  return null;
 }
 private static final Pattern CHAIN_SEPARATOR=Pattern.compile("\\s*(?:[,;]\\s*(?:(?:и|затем|потом)\\s+)?|\\s+(?:и|затем|потом)\\s+)\\s*");
 private static final Pattern UNSAFE_CONNECTOR=Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_])(?:не|нельзя|или|либо|если|иначе)(?![\\p{L}\\p{M}\\p{N}_])");
 private static final Pattern SET_VOLUME=Pattern.compile(
   "(?:(?:поставь|поставить|поставьте|поставив|установив|выставив|установи|установить|установите|выставь|выставить|выставьте|задать|задай|измени|сделай) )?"
   +"(?:(?:громкость|уровень громкости)(?: музыки| медиа)?|звук музыки)(?: *, *)? *(?:(?:на|до|в) )?"
   +"([0-9]{1,3}|[а-я]+(?: [а-я]+){0,2}?)(?:\\s*[%％]| (?:процент(?:а|ов)?|проц))?");
 private static final Pattern COURTESY_LEAD=Pattern.compile(
   "^(?:тень ева|ева|привет|приветик|здравствуйте|здравствуй|доброе утро|добрый день|добрый вечер|пожалуйста)(?: *[,!.:] *| +)");
 private static final Pattern COURTESY_TAIL=Pattern.compile("(?: *, *| +)(?:пожалуйста|спасибо)$");
 private static final Pattern POLITE_REQUEST=Pattern.compile(
   "^(?:можешь|можете|могла бы|мог бы|можно) +(?:мне +)?"
   +"(показать|открыть|запустить|назвать|сказать|включить|выключить|поставить|установить|прибавить|убавить) +");
 private static final Pattern POLITE_OBJECT=Pattern.compile(
   "^(покажи|открой|запусти|назови|скажи|включи|выключи|поставь|установи|прибавь|убавь|сделай|выставь)"
   +"(?: +| *, *)(?:мне|пожалуйста)(?: +| *, *)(?=\\S)");
 private static String imperative(String verb){
  return switch(verb){
   case "показать" -> "покажи"; case "открыть" -> "открой"; case "запустить" -> "запусти";
   case "назвать" -> "назови"; case "сказать" -> "скажи"; case "включить" -> "включи";
   case "выключить" -> "выключи"; case "поставить" -> "поставь"; case "установить" -> "установи";
   case "прибавить" -> "прибавь"; case "убавить" -> "убавь"; default -> throw new IllegalArgumentException();
  };
 }
 /** Remove known conversational markers around an explicit command, never its negation or payload. */
 static String stripCourtesy(String raw){
  if(raw==null||raw.length()>240)return "";
  String t=normalize(raw.replace('\u00a0',' ').replace('\u202f',' ').trim());
  for(int i=0;i<3;i++){
   Matcher leading=COURTESY_LEAD.matcher(t);
   if(!leading.find())break;
   t=t.substring(leading.end());
  }
  for(int i=0;i<2;i++){
   Matcher trailing=COURTESY_TAIL.matcher(t);
   if(!trailing.find())break;
   t=t.substring(0,trailing.start());
  }
  Matcher request=POLITE_REQUEST.matcher(t);
  if(request.find())t=imperative(request.group(1))+" "+t.substring(request.end());
  for(int i=0;i<2;i++){
   Matcher object=POLITE_OBJECT.matcher(t);
   if(!object.find())break;
   t=object.group(1)+" "+t.substring(object.end());
  }
  return t.trim();
 }

 private static String stripDeviceQualifier(String t){
  return t.replaceFirst("(?: на (?:телефоне|смартфоне)| пожалуйста)$","")
    .replaceFirst("(?: на (?:телефоне|смартфоне)| пожалуйста)$","");
 }
 private static Command parseVolume(String t){
  Matcher m=SET_VOLUME.matcher(t);
  if(!m.matches()) return null;
  String s=m.group(1);
  Integer value=null;
  if(s.matches("[0-9]{1,3}")) value=Integer.parseInt(s);
  else if(s.equals("сто")) value=100;
  else if(s.equals("нуль")) value=0;
  else {
   value=number(s);
   if(value==null) {
    String[] tens={"шестьдесят","семьдесят","восемьдесят","девяносто"};
    for(int i=0;i<tens.length;i++){
     if(s.equals(tens[i])) {value=(i+6)*10;break;}
     if(s.startsWith(tens[i]+" ")){
      Integer rest=number(s.substring(tens[i].length()+1));
      if(rest!=null&&rest>0&&rest<10) value=(i+6)*10+rest;
      break;
     }
    }
   }
  }
  return value!=null&&value>=0&&value<=100 ? new Command(Kind.VOLUME,0,0,"",value) : null;
 }
 private static Command deviceClause(String t){
  String c=stripDeviceQualifier(t);
  // Accept the dictated participles/infinitives as exact local aliases, never as loose keywords.
  c=c.replaceFirst("^(?:включив|включить) (?=(?:фонарик|фонарь)$)","включи ")
     .replaceFirst("^(?:выключив|выключить|отключив|отключить) (?=(?:фонарик|фонарь)$)","выключи ");
  Command command=parse(c);
  if(command==null)return null;
  return switch(command.kind()){
   case ON,OFF,VOLUME,UP,DOWN,MUTE -> command;
   default -> null;
  };
 }
 /** Parse all clauses before returning anything executable. One torch and one volume action at most. */
 static java.util.List<Command> parseSequence(String raw){
  if(raw==null||raw.length()>240)return java.util.List.of();
  String t=stripCourtesy(raw);
  if(t.isEmpty()||UNSAFE_CONNECTOR.matcher(t).find())return java.util.List.of();
  Command exactVolume=parseVolume(stripDeviceQualifier(t));
  if(exactVolume!=null)return java.util.List.of(exactVolume);
  String[] clauses=CHAIN_SEPARATOR.split(t,-1);
  if(clauses.length==1){
   Command command=deviceClause(t);
   if(command==null)command=parse(t);
   return command==null?java.util.List.of():java.util.List.of(command);
  }
  if(clauses.length!=2)return java.util.List.of();
  Command first=deviceClause(clauses[0].trim());
  Command second=deviceClause(clauses[1].trim());
  if(first==null||second==null)return java.util.List.of();
  boolean firstTorch=first.kind()==Kind.ON||first.kind()==Kind.OFF;
  boolean secondTorch=second.kind()==Kind.ON||second.kind()==Kind.OFF;
  return firstTorch==secondTorch?java.util.List.of():java.util.List.of(first,second);
 }

 static Integer number(String s){
  String[] nums={"ноль","один","два","три","четыре","пять","шесть","семь","восемь","девять","десять","одиннадцать","двенадцать","тринадцать","четырнадцать","пятнадцать","шестнадцать","семнадцать","восемнадцать","девятнадцать"};
  if(s.equals("одну"))return 1;if(s.equals("две"))return 2;
  for(int i=0;i<nums.length;i++)if(nums[i].equals(s))return i;
  String[] ties={"двадцать","тридцать","сорок","пятьдесят"};
  for(int i=0;i<ties.length;i++){
   if(s.equals(ties[i]))return (i+2)*10;
   if(s.startsWith(ties[i]+" ")){Integer tail=number(s.substring(ties[i].length()+1));if(tail!=null&&tail>0&&tail<10)return (i+2)*10+tail;}
  }
  return null;
 }
}



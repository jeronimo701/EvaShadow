package ru.nanospora.evashadow2;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Narrow offline fallback. No invented content or a theatrical prefix around unchanged dictation. */
final class LocalDictationStyles {
    private LocalDictationStyles(){}
    private record Replacement(Pattern pattern,String to){}
    private static Replacement[] rules(String... rows){
        var out=new Replacement[rows.length/2];
        for(int i=0;i<rows.length;i+=2)
            out[i/2]=new Replacement(Pattern.compile("(?iu)(?<![\\p{L}\\p{N}_-])(?:"+rows[i]+")(?![\\p{L}\\p{N}_-])"),rows[i+1]);
        return out;
    }
    private static final Replacement[] BUSINESS=rules(
        "скинь","пришли","кинь","пришли","фотку","фотографию","фотки","фотографии",
        "глянь","посмотри","зацени","оцени","гляну","проверю","зажуёт бумагу|зажует бумагу","замнёт бумагу",
        "опять","снова","телегу","Telegram","плиз","пожалуйста",
        "штуку","предмет","косяки","недочёты","походу","похоже","хреново","плохо",
        "всё ок|все ок","всё в порядке","забери","получи","ща","сейчас","чё","что",
        "держи в курсе","сообщай об изменениях","чиркни мне","напиши мне",
        "скинь мне ответ|кинь мне ответ|пришли мне ответ","дай мне ответ");
    private static final Replacement[] BIBLE=rules(
        "завтра","в грядущий день","сегодня","в сей день","утром","на заре","вечером","в вечерний час",
        "позже","после сего","потом","после сего","пока","до поры","опять","вновь",
        "проверю","осмотрю","проверит","осмотрит","глянь","воззри на","посмотри на","воззри на",
        "открою","отворю","откроет","отворит","закрою","затворю","закроет","затворит",
        "скинь|кинь|пришли","пошли","найду","отыщу","найдёт|найдет","отыщет",
        "отдаст","вручит","отдам","вручу","возьму","заберу","скажу","возвещу","скажет","возвестит",
        "фотку","снимок","фотки","снимки","если","ежели","когда","коли",
        "зажуёт бумагу|зажует бумагу","сомнёт бумагу","сломается","выйдет из строя","зависнет","перестанет отвечать",
        "передай","вручи","очень","весьма",
        "передам","вручу","ответь","дай ответ","до вечера","до вечернего часа","без изменений","без перемены");
    // Convert complete known verbs, never arbitrary endings (e.g. names and places).
    private static final Replacement[] STONE=rules(
        "проверю|проверим|проверит|проверишь|проверь","проверять","скинь|кинь|пришли|отправлю|отправит","отправлять",
        "не трогай","не трогать","глянь|посмотри|посмотрю|гляну|посмотрит","смотреть",
        "принесёт|принесет|принесу","нести","починит|починю|почини","чинить","зависнет","зависать","скажу|скажет|скажи","говорить",
        "открою|откроет|открой","открывать","закрою|закроет|закрой","закрывать","сделаю|сделаешь|сделает|сделай","делать",
        "отдаст|отдам|отдай","отдавать","зажуёт бумагу|зажует бумагу","жевать бумагу","положу|положит|положи","класть",
        "заберу|заберёт|заберет|забери","забирать","куплю|купит|купи","купить","возьму|возьми|возьмёт|возьмет","брать",
        "позвоню|позвонит|позвони","звонить","отвечу|ответит|ответь","отвечать",
        "фотку","снимок","фотки","снимки","утром","на рассвете",
        "присылай|направь","отправлять","передам|передаст|передай","передавать",
        "бумагу замнёт|бумагу замнет","мять бумагу");
    private static final Replacement[] SPELLING=rules(
        "принтор","принтер","завтро","завтра","пожалуста|пожайлуста","пожалуйста",
        "вообщем","в общем","потомучто","потому что","извените","извините","щас","сейчас");
    private static final Replacement[] SHORT=rules(
        "я хочу напомнить, что|хочу напомнить, что|хотел напомнить, что","",
        "в настоящий момент","сейчас","по причине того что","потому что",
        "до наступления вечера","до вечера","сделай фотографию","сфотографируй",
        "зажуёт бумагу|зажует бумагу","замнёт бумагу","фотку","фото",
        "на данный момент","сейчас","в случае если","если","с целью того чтобы","чтобы");
    private static final Replacement[] FRIENDLY=rules(
        "фотку","снимок","фотки","снимки","скинь|кинь","пришли",
        "глянь","посмотри","не трогай","не трогай, пожалуйста","проверь(?!,?\\s+пожалуйста)","проверь, пожалуйста",
        "ответь(?!,?\\s+пожалуйста)","ответь, пожалуйста","отправь(?!,?\\s+пожалуйста)","отправь, пожалуйста",
        "держи в курсе","дай знать, как идут дела","сообщи мне","дай мне знать");
    private static final Pattern FILLER=Pattern.compile("(?iu)(^|(?<=[.!?]\\s))\\s*(?:слушай|ну|короче|значит|в общем|типа)\\s*,\\s*|\\s*,\\s*(?:типа|как бы|значит|ну|короче|в общем)\\s*,\\s*");
    private static final Pattern YODA_ORDER=Pattern.compile("(?iu)(^|(?<=[.!?]\\s)|(?<=,\\s))((?:я|мы|ты|вы|он|она|они|[А-ЯЁ][а-яё]+))\\s+(завтра|сегодня|утром|вечером|позже|потом)\\b");
    // Only invert short declarative clauses with an explicit pronoun and a known
    // verb. No guessing at names, addressees, negation or conditional boundaries.
    private static final Pattern YODA_OBJECT=Pattern.compile(
            "(?iu)(^|(?<=[.!?]\\s))(?:(завтра|сегодня|утром|вечером|позже|потом)\\s+)?"
            +"(я|мы|ты|вы|он|она|они)\\s+((?:не\\s+)?(?:проверю|проверим|проверишь|проверит|"
            +"принесу|принесёт|принесет|положу|положит|открою|закрою|починю|починит|найду|найдёт|найдет))"
            +"\\s+((?!себя\\b)(?![^,.!?:;\\n]*\\s+(?:и|или|либо|но|а|чтобы|когда|если|затем|потом)\\s)[а-яё0-9][^,.!?:;\\n]{0,55})(?=[.!?]|$)");
    private static final Pattern YODA_CONDITION=Pattern.compile("(?iu)(^|[.!?]\\s+)(если\\s+[^,.!?]+),\\s*([^.!?]+)([.!?]|$)");
    private static final Pattern DUPLICATE=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}_])([а-яё]{3,})\\s+\\1(?![\\p{L}\\p{N}_])");

    private static String capitals(String text){
        Matcher match=Pattern.compile("(^|[.!?]\\s+)([а-яё])").matcher(text);
        return match.replaceAll(m->m.group(1)+m.group(2).toUpperCase(Locale.ROOT));
    }
    private static String replacements(String text,Replacement[] rules){
        for(var rule:rules)
            text=rule.pattern.matcher(text).replaceAll(m->{
                String t=rule.to;
                if(!t.isEmpty()&&Character.isUpperCase(m.group().charAt(0)))t=t.substring(0,1).toUpperCase(Locale.ROOT)+t.substring(1);
                return Matcher.quoteReplacement(t);
            });
        return text;
    }
    private static String fillers(String text){
        return FILLER.matcher(text).replaceAll(m->m.group().startsWith(",")||m.group().strip().startsWith(",")?", ":"");
    }
    private static final Pattern CUSTOM_COMMAND=Pattern.compile(
        "(?iu)\\s*(?:(?:замени\\s+(?:слово\\s+)?)«([^»]+)»\\s+на\\s+«([^»]+)»|(?:убери\\s+(?:слово\\s+)?)«([^»]+)»)\\s*(?:[.;]|$)");

    private static String explicitUserRules(String source,String rules){
        var g=CUSTOM_COMMAND.matcher(rules);
        String draft=source;
        int offset=0, count=0;
        while(g.find()){
            if(g.start()!=offset||++count>6)return source;
            String before=g.group(1)!=null?g.group(1):g.group(3);
            String after=g.group(2)!=null?g.group(2):"";
            Pattern p=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}_])"+Pattern.quote(before)+"(?![\\p{L}\\p{N}_])"+(after.isEmpty()?"(?:,\\s*|\\s+)?":""));
            draft=p.matcher(draft).replaceAll(Matcher.quoteReplacement(after));
            offset=g.end();
        }
        return count>0&&rules.substring(offset).isBlank()?draft:source;
    }

    private static String yoda(String text){
        text=YODA_ORDER.matcher(text).replaceAll(m->{
            String subject=m.group(2);
            if(subject.matches("(?iu)я|мы|ты|вы|он|она|они"))subject=subject.toLowerCase(Locale.ROOT);
            return Matcher.quoteReplacement(m.group(1)+m.group(3)+" "+subject);
        });
        text=YODA_OBJECT.matcher(text).replaceAll(m->Matcher.quoteReplacement(m.group(1)
                +(m.group(2)==null?"":m.group(2)+" ")+m.group(5).stripTrailing()+" "+m.group(4)
                +" "+m.group(3).toLowerCase(Locale.ROOT)));
        return YODA_CONDITION.matcher(text).replaceAll(m->Matcher.quoteReplacement(m.group(1)
                +m.group(3)+", "+m.group(2).substring(0,1).toLowerCase(Locale.ROOT)
                +m.group(2).substring(1)+m.group(4)));
    }

    static String apply(String source,DictationPolish.Mode style,String userRules){
        if(source==null||source.isBlank())return source;
        // Don't change the contents of a URL/address or text supplied as a quotation.
        if(source.contains("://")||source.contains("@")||source.contains("«")||source.contains("\""))return source;
        String text=switch(style){
            case BUSINESS -> replacements(fillers(source),BUSINESS);
            case BIBLICAL -> replacements(fillers(source),BIBLE);
            case STONE -> replacements(fillers(source),STONE).replaceAll("(?iu),\\s+а\\s+(?=[а-яё])",". ");
            case FRIENDLY -> replacements(fillers(source),FRIENDLY);
            case CLEAN -> DUPLICATE.matcher(fillers(source)).replaceAll("$1");
            case SHORT -> replacements(DUPLICATE.matcher(fillers(source)).replaceAll("$1"),SHORT);
            case GRAMMAR -> {
                String basic=replacements(source.strip(),SPELLING).replaceAll("[ \\t]+([,;:!?])","$1")
                    .replaceAll("(?iu)(?<![,;])\\s+(а (?:ты|вы|он|она|они|я|мы)\\b)",", $1");
                if(!basic.matches("(?s).*[.!?…]$"))basic+=".";
                yield basic;
            }
            case CUSTOM -> explicitUserRules(source,userRules);
            case YODA -> yoda(fillers(source));
            default -> source;
        };
        if(text.equals(source))return source;
        text=capitals(text.strip());
        if(DictationPolish.playful(style)){
            String[] before=source.split("(?<=[.!?])\\s+(?=[А-ЯЁа-яё])"),after=text.split("(?<=[.!?])\\s+(?=[А-ЯЁа-яё])");
            for(String phrase:before){
                if(phrase.length()<13)continue;
                for(String styled:after)if(phrase.equalsIgnoreCase(styled))return source;
            }
        }
        return text;
    }
}

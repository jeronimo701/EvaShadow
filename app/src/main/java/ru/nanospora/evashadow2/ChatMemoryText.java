package ru.nanospora.evashadow2;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.List;
import java.util.regex.Pattern;

/** Pure parsing and bounded relevance selection for explicitly saved user facts. */
final class ChatMemoryText {
    static final int MAX_FACT=240, MAX_FACTS=32, MAX_RECENT_STATEMENT=520, MAX_RECENT_CHARS=1040;
    enum Action { NONE, SAVE, LAST, SUMMARY, SHOW, MANAGE }
    record Request(Action action,String fact) {}
    private record Match(String fact,int score) {}
    private static final Pattern SAVE=Pattern.compile("^(?:пожалуйста\\s*[,]?\\s*)?запомни\\b\\s*(?:(?:[,!:]\\s*)?что\\s+|:\\s*)(.*)$",
            Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE|Pattern.DOTALL);
    private static final Pattern WORD=Pattern.compile("[\\p{L}\\p{N}]+");
    private static final Set<String> STOP=Set.of("меня","мене","мне","моя","мой","мои","моё","моего","это","что","как",
            "есть","будет","было","знаешь","помнишь","покажи","скажи","расскажи","какой","какая","какие","какое","сколько",
            "кого","такой","такая","про","для","над","когда","где","больше","пожалуйста","очень","посоветуй","помоги","можно");
    private ChatMemoryText(){}
    static Request request(String raw){
        String text=raw==null?"":raw.strip();
        var match=SAVE.matcher(text);
        if(match.matches())return new Request(Action.SAVE,clean(match.group(1)));
        String key=key(text).replaceFirst("[.!?\\s]+$","");
        if(key.equals("запомни"))return new Request(Action.LAST,"");
        if(key.matches("(?:сделай )?выжимку\\s*,?\\s*и запомни"))
            return new Request(Action.SUMMARY,"");
        if(key.matches("(?:что (?:ты )?помнишь(?: обо мне)?|что я помню|покажи (?:мою )?память|что (?:ты )?запомнила(?: обо мне)?)"))
            return new Request(Action.SHOW,"");
        if(key.matches("(?:открой (?:мою )?память|управление памятью|забудь(?:$|[ ,:].*))"))
            return new Request(Action.MANAGE,"");
        return new Request(Action.NONE,"");
    }
    static String clean(String value){
        return value==null?"":value.replaceAll("[\\p{Cc}\\p{Cf}\\s\\p{Z}]+"," ").strip();
    }
    static String meaningful(String text){
        String value=clean(text),normalized=key(value).replaceFirst("[.!?\\s]+$","");
        if(value.length()<7||value.length()>MAX_RECENT_STATEMENT||value.endsWith("?")
                ||normalized.matches("(?:(?:большое )?спасибо|давай|согласен|согласна|понял[а]?|окей|привет|приветик|хорошо|конечно|классно|здравствуйте|не знаю|доброе утро|добрый день|доброй ночи)"))
            return "";
        return value;
    }
    private static String key(String text){return clean(text).toLowerCase(Locale.ROOT).replace('ё','е');}
    static boolean same(String a,String b){return key(a).replaceFirst("[.!]+$","").equals(key(b).replaceFirst("[.!]+$",""));}
    private static Set<String> words(String text){
        var tokens=WORD.matcher(key(text));var out=new HashSet<String>();
        while(tokens.find()){
            String t=tokens.group();
            if(t.length()<3||STOP.contains(t))continue;
            if(t.matches("зовут|звать|имя|имени|именем")) {out.add("@name");continue;}
            if(t.matches("ко(?:т(?:[а-я]*)|ш(?:к|ек|еч)[а-я]*)")) {out.add("@cat");continue;}
            if(t.matches("собак[а-я]*|п[её]с(?:а|у|ом|ы|ов)?|щен[а-я]*")){out.add("@dog");continue;}
            if(t.matches("жив(?:у|ешь|ет|ем|ете|ут)|город[а-я]*")){out.add("@city");continue;}
            if(t.length()>5)t=t.replaceFirst("(?:ами|ями|ыми|ими|ого|ему|ому|ая|яя|ое|ее|ые|ие|ов|ев|ам|ям|ах|ях|ой|ей|ом|ем|а|я|у|ю|ы|и|е)$","");
            out.add(t);
        }
        return out;
    }
    static List<String> summaryStatements(List<String> recent){
        var output=new ArrayList<String>();
        for(String statement:recent){
            String normalized=key(statement);
            if(normalized.matches("^(?:нет[, ]|точнее\\b|вернее\\b|поправка\\b|на самом деле\\b).*")){
                String subject=correctionSubject(normalized);
                if(!subject.isEmpty())output.removeIf(old->correctionSubject(key(old)).equals(subject));
            }
            output.add(statement);
        }
        return List.copyOf(output);
    }
    private static String correctionSubject(String s){
        if(s.replaceFirst("^(?:нет|точнее|вернее|поправка|на самом деле)[:, ]+","").replaceFirst("[.!]$","").matches(".*[,;.!].*"))return "";
        if(s.matches(".*\\bменя зовут\\s+[^,;.!?]+[.!]?"))return "name";
        if(s.matches(".*\\bя живу\\s+[^,;.!?]+[.!]?"))return "city";
        return "";
    }
    /** Quote simple first-person facts without asking a small model to rewrite them. */
    static String exactSummary(List<String> recent){
        if(recent.isEmpty()||recent.size()>4)return "";
        StringBuilder text=new StringBuilder();
        var simpleSubjects=new HashSet<String>();
        for(String source:recent){
            String candidate=source.replaceFirst("(?iu)^(?:нет|точнее|вернее|поправка|на самом деле)[:, ]+","").strip();
            String body=candidate.replaceFirst("\\.$","").strip();
            if(body.isBlank()||candidate.contains("<|")||body.matches(".*[.!?;].*"))return "";
            String normalized=key(body);
            if(!normalized.matches("^(?:меня зовут |я (?:живу|работаю|люблю|занимаюсь) |у меня ).+"))return "";
            String subject=correctionSubject(normalized);
            if(!subject.isEmpty()&&!simpleSubjects.add(subject))return ""; // conflict without an explicit correction
            if(text.length()>0)text.append(' ');
            int head=body.codePointAt(0);
            text.appendCodePoint(Character.toUpperCase(head)).append(body.substring(Character.charCount(head))).append('.');
            if(text.length()>MAX_FACT)return "";
        }
        return text.toString();
    }

    static List<String> relevant(String question,Collection<String> facts){
        String normalized=key(question);
        var query=words(question);
        // A broad factual question must not retrieve private facts just because a topic name overlaps.
        boolean personal=normalized.matches(".*\\b(?:я|меня|мне|мой|моя|мое|мои|мою|моего|моих|помнишь|запомнила)\\b.*");
        if(!personal)query.removeIf(term->term.startsWith("@"));
        if(!normalized.matches(".*(?:как меня зовут|мое имя|имя мое|меня зовут|мое полное имя).*"))query.remove("@name");
        if(query.isEmpty())return List.of();
        var ranked=new ArrayList<Match>();
        var newestFirst=new ArrayList<>(facts);
        java.util.Collections.reverse(newestFirst);
        for(String fact:newestFirst){
            var terms=words(fact);int score=0;
            for(String term:query)if(terms.contains(term))score+=term.startsWith("@")?4:term.length()>=5?2:1;
            if(score>0)ranked.add(new Match(fact,score));
        }
        ranked.sort(Comparator.comparingInt(Match::score).reversed());
        var result=new ArrayList<String>(3);int chars=0;
        for(var item:ranked)if(result.size()<3&&chars+item.fact().length()<=360){
            result.add(item.fact());chars+=item.fact().length();
        }
        return List.copyOf(result);
    }
}

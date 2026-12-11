package ru.nanospora.evashadow2;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Only an explicit assistant command can expose a query to the internet. */
final class OnlineSearchRoute {
    enum Provider {
        GOOGLE_AI("Google AI Mode"), GIGACHAT("GigaChat");
        final String label;
        Provider(String label){this.label=label;}
    }
    record Request(Provider override,String query){}
    static final int MAX_ANSWER=12000;
    private static final String LEAD="(?:(?:ева|тень евы|привет|пожалуйста)\\s*[,!.]?\\s+){0,3}";
    private static final String FIND="(?:найди|поищи|поискать|хочу поискать)";
    private static final String QUERY="(?:\\s*[:,：]\\s*|\\s+)(.+)";
    private static final int FLAGS=Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE;
    private static final Pattern GOOGLE=Pattern.compile("^"+LEAD+"(?:"+FIND+" (?:в (?:гугле|google)|через (?:гугл|google))|спроси (?:(?:у )?(?:гугл(?:а)?|google)(?: ai mode)?|в (?:гугле|google)))"+QUERY+"$",FLAGS);
    private static final Pattern GIGA=Pattern.compile("^"+LEAD+"(?:"+FIND+" (?:в гиг[aа][- ]?чате|через (?:гиг[aа][- ]?чат|gigachat))|спроси (?:(?:у )?(?:гиг[aа][- ]?чат(?:а)?|gigachat)|в гиг[aа][- ]?чате))"+QUERY+"$",FLAGS);
    private static final Pattern DEFAULT=Pattern.compile("^"+LEAD+"(?:"+FIND+"|посмотри|проверь|что есть) (?:в интернете|в сети)"+QUERY+"$",FLAGS);
    private static final Pattern SHORT=Pattern.compile("^"+LEAD+"(?:поищи|загугли)"+QUERY+"$",FLAGS);
    private static final Pattern READ=Pattern.compile("^"+LEAD+"(?:открой читалку|прочитай ответ|прочитай ответ из буфера|озвучь ответ)[.!?]*$",FLAGS);

    static Request parse(String raw){
        if(raw==null||raw.length()>180||raw.indexOf('\n')>=0||raw.indexOf('\r')>=0)return null;
        String cleaned=raw.replace('\u00a0',' ').replace('\u202f',' ').strip();
        for(Pattern pattern:List.of(GOOGLE,GIGA,DEFAULT,SHORT)){
            var match=pattern.matcher(cleaned);
            if(match.matches()){
                String query=match.group(1).strip();
                if(query.isBlank()||query.matches("(?iu)^(?:в (?:интернете|сети|гугле|google|гиг[aа][- ]?чате)|через (?:гугл|google|гиг[aа][- ]?чат|gigachat))[\\p{Punct}\\s]*$")||query.codePoints().noneMatch(Character::isLetterOrDigit)
                        ||query.matches(".*[\\p{Cc}\\p{Cf}].*"))return null;
                Provider override=pattern==GOOGLE||(pattern==SHORT&&cleaned.matches("(?iu)^"+LEAD+"загугли(?:\\s|[,：:]).*"))?Provider.GOOGLE_AI:pattern==GIGA?Provider.GIGACHAT:null;
                return new Request(override,query);
            }
        }
        return null;
    }
    static boolean reader(String raw){return raw!=null&&raw.length()<120&&READ.matcher(raw.strip()).matches();}

    static String answer(CharSequence input){
        if(input==null||input.length()==0||input.length()>MAX_ANSWER)return null;
        String plain=input.toString().replace("\r\n","\n").replace('\r','\n')
                .replaceAll("[\\p{Cf}\\p{Cc}&&[^\\t\\n]]","").strip();
        if(plain.isBlank()||plain.matches("(?i)https?://\\S+"))return null;
        return plain;
    }
    static List<String> chunks(String text){
        var chunks=new ArrayList<String>();
        if(text==null)return chunks;
        int offset=0;
        while(offset<text.length()){
            int end=Math.min(text.length(),offset+185);
            if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            if(end<text.length()){
                for(int at=end-1;at>offset+70;at--){
                    if(Character.isWhitespace(text.charAt(at))){end=at+1;break;}
                }
            }
            String piece=text.substring(offset,end).strip();
            if(!piece.isEmpty())chunks.add(piece);
            offset=end;
        }
        return List.copyOf(chunks);
    }
}
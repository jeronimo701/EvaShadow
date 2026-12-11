package ru.nanospora.evashadow2;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Pattern;

/** Converts real Sherpa token timing into note word positions. Inconsistent or absent data stays untimed. */
final class NoteWordTimeline {
    private static final Pattern PIECE=Pattern.compile("[^\\p{Z}\\s]+");
    record Words(String[] text,long[] starts,long[] ends) {}
    private NoteWordTimeline(){}

    static Words build(String text,String[] tokens,float[] seconds,float[] durations,long segmentStartMs,long lengthMs){
        if(text==null||tokens==null||seconds==null||tokens.length==0||tokens.length!=seconds.length||
           segmentStartMs<0||lengthMs<=0||segmentStartMs>Long.MAX_VALUE-lengthMs)return null;
        var flattened=new StringBuilder();
        var source=new ArrayList<Integer>();
        float previous=-1;
        for(int i=0;i<tokens.length;i++){
            String token=tokens[i];
            if(token==null)return null;
            if(token.startsWith("<")&&token.endsWith(">"))continue;
            String normalized=key(token);
            if(normalized.isEmpty())continue;
            float when=seconds[i];
            if(!Float.isFinite(when)||when<0||when<previous||Math.round(when*1000d)>=lengthMs)return null;
            previous=when;
            flattened.append(normalized);
            for(int j=0;j<normalized.length();j++)source.add(i);
        }
        if(flattened.length()==0||!key(text).contentEquals(flattened))return null;
        var words=new ArrayList<String>();
        var starts=new ArrayList<Long>();
        var ends=new ArrayList<Long>();
        var m=PIECE.matcher(text);
        int pos=0;
        while(m.find()){
            String actual=m.group(), plain=key(actual);
            if(plain.isEmpty())continue;
            int first=source.get(pos),last=source.get(pos+plain.length()-1);
            pos+=plain.length();
            long start=Math.round(seconds[first]*1000d),lastStart=Math.round(seconds[last]*1000d);
            long end=lastStart;
            if(durations!=null&&durations.length==tokens.length&&Float.isFinite(durations[last])&&durations[last]>0)
                end=Math.round((seconds[last]+(double)durations[last])*1000d);
            else if(pos<source.size()&&source.get(pos)>last)end=Math.round(seconds[source.get(pos)]*1000d);
            end=Math.min(lengthMs,Math.max(start+1,end));
            words.add(actual);starts.add(segmentStartMs+start);ends.add(segmentStartMs+end);
        }
        if(words.isEmpty()||pos!=source.size())return null;
        return new Words(words.toArray(String[]::new),starts.stream().mapToLong(Long::longValue).toArray(),
            ends.stream().mapToLong(Long::longValue).toArray());
    }
    private static String key(String s){
        var text=Normalizer.normalize(s,Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        var out=new StringBuilder();
        text.codePoints().filter(Character::isLetterOrDigit).forEach(out::appendCodePoint);
        return out.toString();
    }
}

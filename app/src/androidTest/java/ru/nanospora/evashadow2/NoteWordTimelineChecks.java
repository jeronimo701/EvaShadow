package ru.nanospora.evashadow2;
final class NoteWordTimelineChecks {
    public static void main(String[] args){
        var actual=NoteWordTimeline.build("Привет, мир!",new String[]{"▁при","вет","▁мир"},new float[]{.10f,.30f,.80f},null,2000,1200);
        if(actual==null||!"Привет,".equals(actual.text()[0])||actual.starts()[0]!=2100||actual.ends()[0]!=2800||actual.starts()[1]!=2800)
            throw new AssertionError("Word positions");
        var ctc=NoteWordTimeline.build("A b",new String[]{"a","<blk>"," ","b"},new float[]{.1f,.2f,.3f,.4f},new float[]{.1f,0,0,.2f},0,800);
        if(ctc==null||ctc.ends()[0]!=200||ctc.ends()[1]!=600)throw new AssertionError("CTC alignment");
        if(NoteWordTimeline.build("Привет мир",new String[]{"мир"},new float[]{.8f},null,0,1200)!=null)
            throw new AssertionError("Fabricated timing on mismatched tokens");
        if(NoteWordTimeline.build("a",new String[]{"a"},new float[]{Float.NaN},null,0,1200)!=null)
            throw new AssertionError("Invalid timestamps");
        System.out.println("NoteWordTimelineChecks PASS");
    }
}

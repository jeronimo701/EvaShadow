package ru.nanospora.evashadow2;

import android.content.Context;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Private, no-backup, device-local storage. Never logged or shared with web/tool routes. */
final class ChatMemoryStore {
    record Fact(String id,String text){}
    record State(boolean useInAnswers,List<Fact> facts){}
    enum Saved { ADDED, DUPLICATE }
    private static final Object LOCK=new Object();
    private final AtomicFile file;
    ChatMemoryStore(Context c) {
        file=new AtomicFile(new File(c.getNoBackupFilesDir(),"offline-chat-facts.json"));
    }
    State read()throws IOException{synchronized(LOCK){return readLocked();}}
    private State readLocked()throws IOException{
        byte[] bytes;
        try{bytes=file.readFully();}
        catch(FileNotFoundException missing){
            if(file.getBaseFile().exists()||new File(file.getBaseFile().getPath()+".bak").exists())throw missing;
            return new State(true,List.of());
        }
        if(bytes.length>80000)throw new IOException("invalid local memory size");
        try{
            JSONObject data=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
            JSONArray rows=data.getJSONArray("facts");var facts=new ArrayList<Fact>();
            if(rows.length()>ChatMemoryText.MAX_FACTS)throw new IOException("invalid local memory count");
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                facts.add(new Fact(row.getString("id"),checked(row.getString("text"))));
            }
            return new State(data.optBoolean("useInAnswers",true),List.copyOf(facts));
        }catch(JSONException|IllegalArgumentException ex){throw new IOException("invalid local memory format",ex);}
    }
    private static String checked(String s){
        String text=ChatMemoryText.clean(s);
        if(text.isBlank()||text.length()>ChatMemoryText.MAX_FACT)throw new IllegalArgumentException("fact length");
        return text;
    }
    private void write(State state)throws IOException{
        var arr=new JSONArray();
        try{
            for(var fact:state.facts())arr.put(new JSONObject().put("id",fact.id()).put("text",fact.text()));
            byte[] data=new JSONObject().put("useInAnswers",state.useInAnswers()).put("facts",arr)
                    .toString().getBytes(StandardCharsets.UTF_8);
            FileOutputStream stream=file.startWrite();
            try{stream.write(data);file.finishWrite(stream);}
            catch(IOException|RuntimeException failure){file.failWrite(stream);throw failure;}
        }catch(JSONException ex){throw new IOException("cannot encode local memory",ex);}
    }
    Saved add(String value)throws IOException{
        String text=checked(value);
        synchronized(LOCK){
            State state=readLocked(); var next=new ArrayList<>(state.facts());
            for(var fact:next)if(ChatMemoryText.same(text,fact.text()))return Saved.DUPLICATE;
            if(next.size()>=ChatMemoryText.MAX_FACTS)throw new IllegalStateException("memory full");
            next.add(new Fact(UUID.randomUUID().toString(),text));write(new State(state.useInAnswers(),next));
            return Saved.ADDED;
        }
    }
    void edit(String id,String value)throws IOException{
        String text=checked(value);
        synchronized(LOCK){
            State state=readLocked();var next=new ArrayList<>(state.facts());
            for(var fact:next)if(!fact.id().equals(id)&&ChatMemoryText.same(text,fact.text()))
                throw new IllegalStateException("duplicate fact");
            for(int i=0;i<next.size();i++)if(next.get(i).id().equals(id)){
                next.set(i,new Fact(id,text));write(new State(state.useInAnswers(),next));return;
            }
        }
    }
    void delete(String id)throws IOException{
        synchronized(LOCK){
            State state=readLocked();var next=new ArrayList<>(state.facts());
            if(next.removeIf(f->f.id().equals(id)))write(new State(state.useInAnswers(),next));
        }
    }
    void clear()throws IOException{synchronized(LOCK){write(new State(readLocked().useInAnswers(),List.of()));}}
    void use(boolean enabled)throws IOException{
        synchronized(LOCK){write(new State(enabled,readLocked().facts()));}
    }
    List<String> relevant(String question){
        try{
            State s=read();
            if(s.useInAnswers()){
                var facts=new ArrayList<String>();
                for(var row:s.facts())facts.add(row.text());
                return ChatMemoryText.relevant(question,facts);
            }
        }catch(IOException ignored){}
        return List.of();
    }
    static String asData(List<String> facts){
        var list=new JSONArray();
        for(String fact:facts)list.put(fact);
        return list.toString();
    }
}

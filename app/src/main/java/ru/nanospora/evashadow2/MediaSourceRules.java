package ru.nanospora.evashadow2;

import java.util.Locale;
import java.util.Objects;

/** One MediaStore kind, storage volume and exact relative folder; never prefix-matched. */
final class MediaSourceRules {
    enum Kind { AUDIO, PHOTO }
    record Folder(Kind kind, String volume, String path) {
        Folder {
            Objects.requireNonNull(kind);
            if(volume==null||!volume.matches("[A-Za-z0-9_-]{1,80}"))throw new IllegalArgumentException("volume");
            path=canonicalPath(path);
        }
        boolean accepts(Kind type,String volumeName,String rawPath) {
            if(type!=kind||!volume.equals(volumeName))return false;
            try{return path.equals(canonicalPath(rawPath));}
            catch(IllegalArgumentException invalid){return false;}
        }
        String label(){return path.isEmpty()?"/":path.substring(0,path.length()-1);}
    }
    static String canonicalPath(String raw){
        if(raw==null||raw.length()>1024||raw.indexOf('\\')>=0||raw.indexOf('\u0000')>=0||raw.startsWith("/"))
            throw new IllegalArgumentException("path");
        if(raw.isEmpty())return "";
        String path=raw.endsWith("/")?raw.substring(0,raw.length()-1):raw;
        for(String segment:path.split("/",-1))
            if(segment.trim().isEmpty()||segment.equals(".")||segment.equals(".."))throw new IllegalArgumentException("segment");
        return path+"/";
    }
    static String documentType(String name,String mime){
        if(name==null)return null;
        String lower=name.toLowerCase(Locale.ROOT);
        if(lower.endsWith(".pdf"))return "application/pdf";
        if(lower.endsWith(".md")||lower.endsWith(".markdown")||lower.endsWith(".txt"))return "text/plain";
        if("application/pdf".equals(mime))return "application/pdf";
        if("text/markdown".equals(mime)||"text/plain".equals(mime))return "text/plain";
        return null;
    }
    static boolean matches(String query,String... fields){
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT).replace('ё','е');
        if(q.isEmpty())return true;
        StringBuilder hay=new StringBuilder();
        for(String f:fields)if(f!=null)hay.append(f.toLowerCase(Locale.ROOT).replace('ё','е')).append(' ');
        for(String word:q.split("\\s+"))if(hay.indexOf(word)<0)return false;
        return true;
    }
}
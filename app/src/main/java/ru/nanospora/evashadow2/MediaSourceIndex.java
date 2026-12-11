package ru.nanospora.evashadow2;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.content.ContentResolver;
import android.content.ContentUris;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Background-only, private source settings; no media/document bytes opened here. */
final class MediaSourceIndex {
    static final int DISCOVERY_CAP=6000, FILE_CAP=2000, MAX_SOURCES=48;
    private static final String VOL=MediaStore.MediaColumns.VOLUME_NAME;
    private static final String PATH=MediaStore.MediaColumns.RELATIVE_PATH;
    private static final String ID=MediaStore.MediaColumns._ID;
    private static final String NAME=MediaStore.MediaColumns.DISPLAY_NAME;
    private static final String AVAILABLE=Build.VERSION.SDK_INT>=30?"is_pending=0 AND is_trashed=0":"is_pending=0";
    private final Context context;
    private final ContentResolver resolver;
    private final java.util.function.Consumer<String> progress;
    private final java.util.function.IntConsumer percent;
    record Suggestion(MediaSourceRules.Folder folder,int examples){}
    record Discovery(List<Suggestion> folders, boolean approximate) {}
    record Entry(String name,String relativePath,String detail,String mime,Uri uri,MediaSourceRules.Folder folder, Uri tree){}
    record Catalog(List<Entry> entries,boolean truncated,int unavailableSources){}
    enum Group { PHOTO,AUDIO,DOCUMENT }
    record Work(Group group,int folder,int folders,int files,int unavailable,boolean finished){}
    record Settings(Set<MediaSourceRules.Folder> media,Set<String> documents){}
    record Stamp(Settings settings,int mediaPermissionMask,Set<String> persistedDocuments){}
    MediaSourceIndex(Context context,java.util.function.Consumer<String> progress){this(context,progress,n->{});}
    MediaSourceIndex(Context context,java.util.function.Consumer<String> progress,java.util.function.IntConsumer percent){
        this.context=context.getApplicationContext();resolver=this.context.getContentResolver();this.progress=progress;this.percent=percent;
    }
    Stamp stamp(){
        var settings=readSettings();int mask=0;
        for(var k:MediaSourceRules.Kind.values())for(String permission:permissions(k)){
            mask=(mask<<1)|(context.checkSelfPermission(permission)==PackageManager.PERMISSION_GRANTED?1:0);
        }
        var granted=new LinkedHashSet<String>();
        for(var permission:resolver.getPersistedUriPermissions())
            if(permission.isReadPermission()&&settings.documents().contains(permission.getUri().toString()))granted.add(permission.getUri().toString());
        return new Stamp(settings,mask,java.util.Collections.unmodifiableSet(granted));
    }

    static String[] permissions(MediaSourceRules.Kind kind){
        if(Build.VERSION.SDK_INT<33)return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
        if(kind==MediaSourceRules.Kind.AUDIO)return new String[]{Manifest.permission.READ_MEDIA_AUDIO};
        if(Build.VERSION.SDK_INT>=34)return new String[]{Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED};
        return new String[]{Manifest.permission.READ_MEDIA_IMAGES};
    }
    static boolean allowed(Context c,MediaSourceRules.Kind k){
        for(String p:permissions(k))if(c.checkSelfPermission(p)==PackageManager.PERMISSION_GRANTED)return true;
        return false;
    }
    private android.content.SharedPreferences prefs(){return context.getSharedPreferences("selective_media_sources_v1",0);}
    Settings readSettings(){
        var media=new LinkedHashSet<MediaSourceRules.Folder>();
        var docs=new LinkedHashSet<String>();
        try{
            var stored=new JSONArray(prefs().getString("sources","[]"));
            for(int i=0;i<Math.min(MAX_SOURCES,stored.length());i++){
                var item=stored.optJSONObject(i);if(item==null)continue;
                try{
                    if("DOCUMENT".equals(item.optString("kind"))){
                        String value=item.getString("uri");
                        Uri uri=Uri.parse(value);
                        if("content".equals(uri.getScheme())&&DocumentsContract.isTreeUri(uri))docs.add(value);
                    }else media.add(new MediaSourceRules.Folder(
                            MediaSourceRules.Kind.valueOf(item.getString("kind")),item.getString("volume"),item.getString("path")));
                }catch(Exception ignored){/* Malformed source is not trusted. */}
            }
        }catch(Exception ignored){/* Use empty, never broad access. */}
        return new Settings(java.util.Collections.unmodifiableSet(media),java.util.Collections.unmodifiableSet(docs));
    }
    boolean setSources(Collection<MediaSourceRules.Folder> media,Collection<String> documents){
        if(media.size()+documents.size()>MAX_SOURCES)return false;
        try{
            var out=new JSONArray();
            for(var f:media)out.put(new JSONObject().put("kind",f.kind().name()).put("volume",f.volume()).put("path",f.path()));
            for(var doc:documents)out.put(new JSONObject().put("kind","DOCUMENT").put("uri",doc));
            prefs().edit().putString("sources",out.toString()).apply();
            return true;
        }catch(org.json.JSONException invalid){return false;}
    }

    private Uri media(MediaSourceRules.Kind k,String volume){
        return k==MediaSourceRules.Kind.AUDIO?MediaStore.Audio.Media.getContentUri(volume):MediaStore.Images.Media.getContentUri(volume);
    }
    private Cursor query(Uri uri,String[] columns,String where,String[] params,int limit,CancellationSignal cancel){
        yieldForPhone(cancel);
        Bundle q=new Bundle();
        if(where!=null)q.putString(ContentResolver.QUERY_ARG_SQL_SELECTION,where);
        if(params!=null)q.putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS,params);
        q.putInt(ContentResolver.QUERY_ARG_LIMIT,limit);
        return resolver.query(uri,columns,q,cancel);
    }

    private boolean granted(Uri tree){
        return resolver.getPersistedUriPermissions().stream().anyMatch(p->p.isReadPermission()&&tree.equals(p.getUri()));
    }
    boolean stillAllowed(Entry entry){
        Settings setting=readSettings();
        return entry.tree()!=null?setting.documents().contains(entry.tree().toString())&&granted(entry.tree())
            :entry.folder()!=null&&setting.media().contains(entry.folder())&&allowed(context,entry.folder().kind());
    }
    boolean stillMatches(Entry entry,CancellationSignal cancel){
        if(!stillAllowed(entry))return false;
        try {
            if(entry.folder()!=null)try(Cursor c=query(entry.uri(),new String[]{VOL,PATH},AVAILABLE,null,1,cancel)){
                return c!=null&&c.moveToFirst()&&entry.folder().accepts(entry.folder().kind(),c.getString(0),c.getString(1));
            }
            String parent=DocumentsContract.getTreeDocumentId(entry.tree());
            var children=DocumentsContract.buildChildDocumentsUriUsingTree(entry.tree(),parent);
            String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
            String expected=DocumentsContract.getDocumentId(entry.uri());
            try(Cursor c=query(children,cols,null,null,FILE_CAP+1,cancel)){
                int seen=0;
                while(c!=null&&seen++<FILE_CAP&&c.moveToNext()){
                    if((seen&63)==1)yieldForPhone(cancel);else cancel.throwIfCanceled();
                    if(expected.equals(c.getString(0)))return MediaSourceRules.documentType(c.getString(1),c.getString(2))!=null;
                }
                return false;
            }
        }catch(SecurityException|IllegalArgumentException gone){return false;}
    }
    private void yieldForPhone(CancellationSignal cancel){
        cancel.throwIfCanceled();
        var power=context.getSystemService(android.os.PowerManager.class);
        boolean waiting=false;
        while(MicLease.busy() || (power!=null && power.getCurrentThermalStatus()>=android.os.PowerManager.THERMAL_STATUS_SEVERE)){
            if(!waiting){progress.accept(MicLease.busy()?"Поиск на паузе: идёт запись.":"Поиск на паузе: телефон нагрелся.");waiting=true;}
            cancel.throwIfCanceled();
            try{Thread.sleep(250);}catch(InterruptedException stop){
                Thread.currentThread().interrupt();throw new android.os.OperationCanceledException();
            }
        }
        if(waiting)progress.accept("Продолжаю поиск…");
    }
    Discovery suggest(MediaSourceRules.Kind type,CancellationSignal cancel){
        if(!allowed(context,type))return new Discovery(java.util.Collections.emptyList(),false);
        var folders=new HashMap<MediaSourceRules.Folder,Integer>();
        boolean approximate;
        try(Cursor c=query(media(type,MediaStore.VOLUME_EXTERNAL),new String[]{VOL,PATH},AVAILABLE,null,DISCOVERY_CAP+1,cancel)){
            int seen=0;
            while(c!=null&&seen<DISCOVERY_CAP&&c.moveToNext()){
                seen++;if((seen & 63)==1)yieldForPhone(cancel);else cancel.throwIfCanceled();
                try {
                    var f=new MediaSourceRules.Folder(type,c.getString(0),c.getString(1));
                    folders.merge(f,1,Integer::sum);
                }catch(IllegalArgumentException bad){/* Not a selectable volume/path. */}
            }
            approximate=c!=null&&c.moveToNext();
        }
        var found=new ArrayList<Suggestion>();
        folders.forEach((key,value)->found.add(new Suggestion(key,value)));
        found.sort(Comparator.comparingInt(Suggestion::examples).reversed().thenComparing(x->x.folder().label(),String.CASE_INSENSITIVE_ORDER));
        if(found.size()>150){approximate=true;found.subList(150,found.size()).clear();}
        return new Discovery(java.util.Collections.unmodifiableList(found),approximate);
    }

    Catalog catalog(Settings setting,CancellationSignal cancel){
        return catalog(setting,cancel,w->{});
    }
    Catalog catalog(Settings setting,CancellationSignal cancel,java.util.function.Consumer<Work> publish){
        var out=new ArrayList<Entry>();
        int unavailable=0;
        boolean truncated=false;
        int total=setting.media().size()+setting.documents().size(), current=0;
        for(Group group:Group.values()){
            List<MediaSourceRules.Folder> folders=group==Group.DOCUMENT?List.of():setting.media().stream()
                .filter(f->f.kind().name().equals(group.name())).collect(java.util.stream.Collectors.toList());
            List<String> trees=group==Group.DOCUMENT?List.copyOf(setting.documents()):List.of();
            int amount=folders.size()+trees.size(), initialSize=out.size(), denied=0, step=0;
            for(;step<amount;step++){
                cancel.throwIfCanceled();
                if(out.size()>=FILE_CAP){truncated=true;break;}
                percent.accept(current*100/Math.max(1,total));current++;
                progress.accept("Просматриваю папки: "+current+" из "+total);
                publish.accept(new Work(group,step+1,amount,out.size()-initialSize,denied,false));
                try{
                    if(group==Group.DOCUMENT){
                        Uri tree=Uri.parse(trees.get(step));
                        if(!granted(tree))denied++;else truncated|=appendDocuments(tree,out,cancel);
                    } else {
                        var folder=folders.get(step);
                        if(!allowed(context,folder.kind()))denied++;else truncated|=appendMedia(folder,out,cancel);
                    }
                }catch(SecurityException|IllegalArgumentException missing){denied++;}
            }
            unavailable+=denied;
            if(amount>0)publish.accept(new Work(group,step,amount,out.size()-initialSize,denied,true));
        }
        out.sort(Comparator.comparing(Entry::name,String.CASE_INSENSITIVE_ORDER));
        return new Catalog(java.util.Collections.unmodifiableList(out),truncated,unavailable);
    }
    private boolean appendMedia(MediaSourceRules.Folder f,ArrayList<Entry> out,CancellationSignal cancel){
        Uri uri=media(f.kind(),f.volume());
        String selection=AVAILABLE+" AND "+PATH+"=?";
        String[] cols=f.kind()==MediaSourceRules.Kind.AUDIO
                ?new String[]{ID,NAME,VOL,PATH,MediaStore.Audio.AudioColumns.ARTIST,MediaStore.Audio.AudioColumns.ALBUM,MediaStore.MediaColumns.MIME_TYPE}
                :new String[]{ID,NAME,VOL,PATH,MediaStore.MediaColumns.MIME_TYPE};
        try(Cursor c=query(uri,cols,selection,new String[]{f.path()},FILE_CAP-out.size()+1,cancel)){
            int seen=0;
            while(c!=null&&c.moveToNext()){
                cancel.throwIfCanceled();
                if(++seen>FILE_CAP||out.size()>=FILE_CAP)return true;
                if((seen & 63)==1)yieldForPhone(cancel);
                if(!f.accepts(f.kind(),c.getString(2),c.getString(3)))continue;
                String name=c.getString(1);if(name==null||name.trim().isEmpty())continue;
                String detail=f.kind()==MediaSourceRules.Kind.AUDIO?tags(c.getString(4),c.getString(5)):"";
                String mime=c.getString(cols.length-1);
                out.add(new Entry(name,f.label(),detail,mime==null?(f.kind()==MediaSourceRules.Kind.AUDIO?"audio/*":"image/*"):mime,
                        ContentUris.withAppendedId(uri,c.getLong(0)),f,null));
            }
        }
        return false;
    }
    private static String tags(String artist,String album){
        var tags=new ArrayList<String>();
        for(String t:new String[]{artist,album})if(t!=null&&!t.trim().isEmpty()&&!"<unknown>".equals(t))tags.add(t);
        return String.join(" · ",tags);
    }
    private boolean appendDocuments(Uri tree,ArrayList<Entry> out,CancellationSignal cancel){
        String parent=DocumentsContract.getTreeDocumentId(tree);
        var children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,parent);

        String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE};
        try(Cursor c=query(children,cols,null,null,FILE_CAP-out.size()+1,cancel)){
            int seen=0;
            while(c!=null&&c.moveToNext()){
                cancel.throwIfCanceled();
                if(++seen>FILE_CAP||out.size()>=FILE_CAP)return true;
                if((seen & 63)==1)yieldForPhone(cancel);
                String name=c.getString(1);if(DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)))continue;
                String mime=MediaSourceRules.documentType(name,c.getString(2));
                String id=c.getString(0);
                if(mime==null||id==null||id.trim().isEmpty()||id.equals(parent))continue;
                out.add(new Entry(name,parent,"Документ",mime,DocumentsContract.buildDocumentUriUsingTree(tree,id),null,tree));
            }
        }
        return false;
    }
}
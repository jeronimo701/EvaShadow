package ru.nanospora.evashadow2;

import android.content.Context;
import android.net.Uri;
import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import java.security.MessageDigest;

final class WikiPacks {
    static final String LOCAL = "local";
    private static final long RESERVE = 128L << 20;
    private static final long IMPORT_LIMIT = 8L << 30;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static volatile Task task;
    private static final Map<String,String> notes = new HashMap<>();
    enum Phase { TRANSFER, VERIFY, STOPPING }
    private static final class Task {
        final String id;
        volatile long done, total;
        volatile Phase phase = Phase.TRANSFER;
        volatile boolean stop, discard;
        Task(String id, long total) { this.id = id; this.total = total; }
    }
    record State(boolean busy, boolean installed, long partial, long done, long total, String status) {}
    record Hit(String title, String excerpt, String source, String url) {
        String display() { return title + "\n\n" + excerpt + "\n\nИсточник: " + source + (url.isEmpty() ? "" : "\n" + url); }
    }

    static File dir(Context c) {
        File d = new File(c.getNoBackupFilesDir(), "offline-wiki");
        if (!d.isDirectory()) d.mkdirs();
        return d;
    }
    private static File ready(Context c,String id) { return new File(dir(c),id+".zim"); }
    private static File partial(Context c,String id) { return new File(dir(c),id+".part"); }
    static long free(Context c) { return dir(c).getUsableSpace(); }
    static boolean busy() { return task != null; }
    static synchronized State state(Context c, String id) {
        Task t = task;
        boolean active=t!=null && t.id.equals(id);
        long part = partial(c,id).length();
        String label=notes.getOrDefault(id,"");
        if(active) label=t.phase==Phase.VERIFY ? "Проверка архива" : t.phase==Phase.STOPPING ? "Остановка…" : "Скачивание";
        return new State(active, ready(c,id).isFile(),part,active?t.done:0,active?t.total:0,label);
    }
    static synchronized boolean stop(String id, boolean discard) {
        if(task==null||!task.id.equals(id)) return false;
        task.discard |= discard;
        task.stop = true;
        task.phase = Phase.STOPPING;
        return true;
    }
    static synchronized boolean remove(Context c, String id) {
        if (task != null && task.id.equals(id)) return false;
        File a=ready(c,id), b=partial(c,id);
        boolean ok=(!a.exists()||a.delete()) & (!b.exists()||b.delete());
        if(ok) notes.remove(id);
        return ok;
    }

    static synchronized boolean start(Context context, WikiCatalog.Pack pack) {
        Context c=context.getApplicationContext();
        if(task!=null || ready(c,pack.id()).isFile()) return false;
        Task t = new Task(pack.id(),pack.bytes());
        task=t;
        notes.remove(t.id);
        IO.execute(() -> run(c,t,() -> download(c,t,pack)));
        return true;
    }
    static synchronized boolean importFile(Context context, Uri uri, long declaredBytes) {
        Context c=context.getApplicationContext();
        if(task!=null || ready(c,LOCAL).isFile()) return false;
        Task t=new Task(LOCAL,declaredBytes);
        task=t;
        notes.remove(LOCAL);
        IO.execute(() -> run(c,t,() -> {
            if(declaredBytes>IMPORT_LIMIT) throw new IOException("Файл больше 8 ГиБ");
            requireSpace(c, Math.max(0,declaredBytes));
            File p=partial(c,t.id);
            try(InputStream in=c.getContentResolver().openInputStream(uri);
                OutputStream out=new BufferedOutputStream(new FileOutputStream(p))) {
                if(in==null) throw new IOException("Не удалось открыть файл");
                transfer(c,t,in,out,declaredBytes>0?declaredBytes:IMPORT_LIMIT);
            }
            if(declaredBytes>0 && p.length()!=declaredBytes) throw new IOException("Файл прочитан не целиком");
            verifyAndCommit(c,t,p,null);
        }));
        return true;
    }
    private interface Work { void run() throws Exception; }
    private static void run(Context c, Task t, Work work) {
        String label="";
        try { work.run(); }
        catch(InvalidArchive e) { t.discard=true; label=e.getMessage(); }
        catch(InterruptedIOException e) { label=t.discard?"Отменено":"Пауза"; }
        catch(IOException | SecurityException e) { label=t.stop?(t.discard?"Отменено":"Пауза"):message(e); }
        catch(Exception | LinkageError e) { label="Не удалось подготовить архив"; }
        finally {
            if(t.discard || LOCAL.equals(t.id)) {
                File p=partial(c,t.id);
                if(p.exists()&&!p.delete()) label="Не удалось убрать временный файл";
            }
            synchronized(WikiPacks.class) {
                if(!label.isBlank()) notes.put(t.id,label);
                task=null;
            }
        }
    }
    private static String message(Exception e) {
        return e.getMessage()!=null && e.getMessage().matches("[А-Яа-яЁё].*")
            ? e.getMessage() : "Не удалось прочитать архив или соединиться с Kiwix. Можно повторить";
    }
    private static final class InvalidArchive extends IOException { InvalidArchive(String s) { super(s); } }
    private static void requireSpace(Context c,long bytes) throws IOException {
        if(bytes+RESERVE>free(c)) throw new IOException("Не хватает свободного места (оставляем запас 128 МиБ)");
    }
    private static void checkStop(Task t) throws InterruptedIOException {
        if(t.stop || Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
    }
    private static void download(Context c, Task t, WikiCatalog.Pack pack) throws Exception {
        File p=partial(c,t.id);
        long size=p.length();
        if(size>pack.bytes()) throw new InvalidArchive("Размер части не совпадает с каталогом");
        requireSpace(c,pack.bytes()-size);
        t.done=size;
        if(size<pack.bytes()){
            HttpsURLConnection connection=open(pack.url(),size);
            try {
                int code=connection.getResponseCode();
                if(code==206){
                    String expected="bytes "+size+"-"+(pack.bytes()-1)+"/"+pack.bytes();
                    if (!expected.equals(connection.getHeaderField("Content-Range")))
                        throw new IOException("Kiwix прислал неполный или неожиданный диапазон");
                } else if(code==200) {
                    if(connection.getContentLengthLong()!=pack.bytes() || size>0)
                        throw new IOException("Это зеркало не поддерживает продолжение. Сбросьте часть и повторите");
                } else throw new IOException("Kiwix временно недоступен: HTTP "+code);
                String encoding=connection.getContentEncoding();
                if(encoding!=null && !"identity".equalsIgnoreCase(encoding))
                    throw new IOException("Kiwix прислал неожиданный формат передачи");
                try(InputStream in=connection.getInputStream();
                    OutputStream out=new BufferedOutputStream(new FileOutputStream(p,size>0))){
                    transfer(c,t,in,out,pack.bytes());
                }
            } finally { connection.disconnect(); }
            if(p.length()!=pack.bytes()) throw new IOException("Загрузка прервалась. Нажмите «Продолжить»");
        }
        verifyAndCommit(c,t,p,pack.sha256());
    }
    private static HttpsURLConnection open(String link,long start) throws IOException {
        URL url=new URL(link);
        for(int i=0;i<5;i++){
            if(!"https".equals(url.getProtocol()) || url.getUserInfo()!=null ||
               !((url.getPort()==-1)||(url.getPort()==443))) throw new IOException("Kiwix предложил небезопасную ссылку");
            HttpsURLConnection conn=(HttpsURLConnection)url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("Accept-Encoding","identity");
            if(start>0) conn.setRequestProperty("Range","bytes="+start+"-");
            int code;
            try { code=conn.getResponseCode(); } catch(IOException e){ conn.disconnect(); throw e; }
            if(code!=301&&code!=302&&code!=303&&code!=307&&code!=308) return conn;
            String target=conn.getHeaderField("Location");
            conn.disconnect();
            if(target==null) throw new IOException("Нет адреса зеркала Kiwix");
            url=new URL(url,target);
        }
        throw new IOException("Слишком много перенаправлений зеркала Kiwix");
    }
    private static void transfer(Context c,Task t,InputStream in,OutputStream out,long limit) throws IOException {
        byte[] b=new byte[64*1024];
        long nextSpaceCheck=t.done;
        for(int n; (n=in.read(b))!=-1; ){
            checkStop(t);
            if(n==0) continue;
            if(t.done+n>limit) throw new InvalidArchive("Архив больше указанного размера");
            if(t.done>=nextSpaceCheck) { requireSpace(c,n); nextSpaceCheck=t.done+(4L<<20); }
            out.write(b,0,n); t.done+=n;
        }
    }
    private static String hex(byte[] data) {
        StringBuilder b=new StringBuilder(data.length*2);
        for(byte x:data) { b.append(Character.forDigit((x>>>4)&15,16)); b.append(Character.forDigit(x&15,16)); }
        return b.toString();
    }
    private static void verifyAndCommit(Context c, Task t, File p, String sha) throws Exception {
        checkStop(t);
        t.phase=Phase.VERIFY;
        if(sha!=null) {
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            byte[] b=new byte[64*1024]; t.done=0;
            try(InputStream in=new FileInputStream(p)){
                for(int n;(n=in.read(b))!=-1;){checkStop(t);digest.update(b,0,n);t.done+=n;}
            }
            if(!sha.equals(hex(digest.digest()))) throw new InvalidArchive("Ошибка контрольной суммы. Архив не сохранён");
        }
        try(WikiZim reader=new WikiZim(p)) {
            if(reader.size()==0) throw new IOException();
        } catch(IOException e) { throw new InvalidArchive("Файл не похож на поддерживаемый ZIM"); }
        synchronized (WikiPacks.class) {
            checkStop(t);
            if(!p.renameTo(ready(c,t.id))) throw new IOException("Не удалось сохранить архив");
        }
    }
    static boolean hasPacks(Context c) {
        if(ready(c,LOCAL).isFile())return true;
        for(WikiCatalog.Pack pack:WikiCatalog.PACKS)if(ready(c,pack.id()).isFile())return true;
        return false;
    }
    private static Hit tryLookup(Context c,String id,String title,String label,String wiki) throws IOException {
        File f=ready(c,id);
        if(!f.isFile()) return null;
        try(WikiZim w=new WikiZim(f)){
            WikiZim.Article a=w.find(title);
            if(a==null || a.excerpt().isBlank())return null;
            String url=wiki==null?"":"https://"+wiki+"/wiki/"+Uri.encode(a.title().replace(' ','_'));
            return new Hit(a.title(),a.excerpt(),label,url);
        }
    }
    static Hit lookup(Context c,String title) throws IOException {
        IOException readError=null;
        for(WikiCatalog.Pack p:WikiCatalog.PACKS) {
            if(Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            try { Hit h=tryLookup(c,p.id(),title,p.label(),p.wiki()); if(h!=null)return h; }
            catch(IOException e) { readError=e; }
        }
        try { Hit h=tryLookup(c,LOCAL,title,"Локальный ZIM", null); if(h!=null)return h; }
        catch(IOException e) { readError=e; }
        if(readError!=null) throw readError;
        return null;
    }
}

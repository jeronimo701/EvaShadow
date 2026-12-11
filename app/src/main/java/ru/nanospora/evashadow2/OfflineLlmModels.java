package ru.nanospora.evashadow2;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

import javax.net.ssl.HttpsURLConnection;

/** Pinned upstream model versions. A model is never sent to the UI until hash verification. */
final class OfflineLlmModels {
    enum Model {
        LFM_350M("Liquid LFM2 350M · 219 МБ","LiquidAI/LFM2-350M-GGUF",
                "8fdc9d526b7ed346b19257551b05816c7912ecc2","LFM2-350M-Q4_0.gguf",
                219306944L,"8e3ebc1c608dc8683adf8c3b3e6a40e2f4eab22aa33b908bff2ac03a1c16d796"),
        LFM_12B("Liquid LFM2.5 1,2B · 696 МБ","LiquidAI/LFM2.5-1.2B-Instruct-GGUF",
                "8ed288026e23958ad9dfa92d53ed773a8eee7125","LFM2.5-1.2B-Instruct-Q4_0.gguf",
                695751488L,"2ea801949d760cdf1a2cc04a54262c22c3c0c54f0769d57760c9adeb0e59233f"),
        QWEN_4B("Qwen3.5 4B · 3,03 ГБ","ggml-org/Qwen3.5-4B-GGUF",
                "8d43d974efc48399cb58957ad49c8b26bf5a109c","Qwen3.5-4B-Q4_K_M.gguf",
                3032091584L,"217002fa8008ef4fc6d548353a3aebef055a96e6ff8e0e2c0953ef8254a89c14"),
        QWEN_2B("Qwen3.5 2B · 1,30 ГБ","bartowski/Qwen_Qwen3.5-2B-GGUF",
                "7d26695454df6de5fbcce2e58681e62dae06ce43","Qwen_Qwen3.5-2B-Q4_0.gguf",
                1296764000L,"91c102fc9a86de80e427057ee938e1e34fcaf3bba956b7296e252406e05f36f6"),
        QWEN_08B("Qwen3.5 0,8B · 563 МБ","ggml-org/Qwen3.5-0.8B-GGUF",
                "4c11520cef475dd40ed72ec4a1e68b26721bd769","Qwen3.5-0.8B-Q4_0.gguf",
                563036064L,"57d1997790d1744fba5b40a7317df71ea5e2acee28c47e78f0cce39c0703f8cf");
        final String label, repo, revision, artifact, sha;
        final long bytes;
        Model(String label,String repo,String revision,String artifact,long bytes,String sha) {
            this.label=label;this.repo=repo;this.revision=revision;
            this.artifact=artifact;this.bytes=bytes;this.sha=sha;
        }
        boolean liquid() {return this==LFM_350M||this==LFM_12B;}
        String licenseUrl() {return "https://huggingface.co/"+repo+"/blob/"+revision+"/LICENSE";}
        URL url() throws IOException {
            return new URL("https://huggingface.co/"+repo+"/resolve/"+revision+"/"+artifact);
        }
    }
    static final long DISK_RESERVE=32L*1024*1024;
    static final Model[] DISPLAY_ORDER={Model.LFM_350M,Model.QWEN_08B,Model.LFM_12B,Model.QWEN_2B,Model.QWEN_4B};
    private final Context app;
    private final File storage,folder;
    OfflineLlmModels(Context context) { app=context.getApplicationContext();storage=context.getNoBackupFilesDir();folder = new File(storage,"offline-llm"); }
    long usableSpace() {return storage.getUsableSpace();}
    boolean hasSpace(Model m) {return usableSpace()>=m.bytes+DISK_RESERVE;}
    File path(Model m) { return new File(folder,m.revision+"-"+m.artifact); }
    private static String bagId(Model m){return switch(m){
        case LFM_350M->"lfm-350m";case LFM_12B->"lfm-12b";case QWEN_4B->"qwen-4b";
        case QWEN_2B->"qwen-2b";case QWEN_08B->"qwen-08b";
    };}
    boolean present(Model m) {return sharedPresent(m)||localPresent(m);}
    boolean localPresent(Model m) {File f=path(m);return f.isFile()&&f.length()==m.bytes;}
    boolean sharedPresent(Model m){return OfflineLlm.sharedAvailable()&&EvaBagModels.ready(app,false).contains(bagId(m));}
    record Source(Context app,String id,String part,long bytes,File local){
       android.os.ParcelFileDescriptor openShared()throws IOException{return EvaBagModels.open(app,id,part,bytes);}
       boolean hasLocal(){return local.isFile()&&local.length()==bytes;}
    }
    Source source(Model m){return new Source(app,bagId(m),m.artifact,m.bytes,path(m));}

    void remove(Model m) throws IOException { Files.deleteIfExists(path(m).toPath()); }

    void download(Model m, BooleanSupplier stopped, IntConsumer progress) throws IOException {
        if(!OfflineLlm.available())throw new IOException("native runtime unavailable");
        if(localPresent(m))return;
        if(!hasSpace(m))throw new IOException("not enough disk space");
        HttpsURLConnection connection=connect(m.url(),stopped);
        try (InputStream source=connection.getInputStream()) { install(m,source,stopped,progress); }
        finally { connection.disconnect(); }
    }

    // File import and HTTP use the same integrity gate. Caller owns the stream.
    synchronized void install(Model m,InputStream source,BooleanSupplier stopped,IntConsumer progress) throws IOException {
        if(!OfflineLlm.available())throw new IOException("native runtime unavailable");
        if(source==null)throw new IOException("unreadable model source");
        if(localPresent(m))return;
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("model folder unavailable");
        if(folder.getUsableSpace()<m.bytes+DISK_RESERVE)throw new IOException("not enough disk space");
        var temporary=Files.createTempFile(folder.toPath(),"model-",".part");
        try {
            var digest=sha256(); long total=0; int percent=-1;
            try(FileOutputStream sink=new FileOutputStream(temporary.toFile())){
                byte[] block=new byte[128*1024];
                for(int n;(n=source.read(block))!=-1;){
                    if(stopped.getAsBoolean())throw new CancellationException();
                    if(n==0)continue;
                    total+=n;
                    if(total>m.bytes)throw new IOException("model size mismatch");
                    digest.update(block,0,n);sink.write(block,0,n);
                    int p=(int)(total*100/m.bytes);
                    if(p!=percent){percent=p;progress.accept(p);}
                }
                if(total!=m.bytes||!m.sha.equals(hex(digest.digest())))throw new IOException("model size or checksum mismatch");
                sink.getFD().sync();
            }
            if(stopped.getAsBoolean())throw new CancellationException();
            try{ Files.move(temporary,path(m).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException unsafe){throw new IOException("cannot install verified file atomically",unsafe);}
        } finally {Files.deleteIfExists(temporary);}
    }
    private static HttpsURLConnection connect(URL url,BooleanSupplier stopped) throws IOException {
        for(int i=0;i<5;i++){
            if(stopped.getAsBoolean())throw new CancellationException();
            if(!permitted(url))throw new IOException("unsupported model download destination");
            HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);c.setReadTimeout(8000);
            c.setRequestProperty("Accept-Encoding","identity");
            try{
                int status=c.getResponseCode();
                if(status==200)return c;
                if(status<300||status>399)throw new IOException("model server HTTP "+status);
                String target=c.getHeaderField("Location");
                if(target==null||target.length()>8192)throw new IOException("invalid model redirect");
                url=new URL(url,target);
            }catch(IOException | RuntimeException e){
                c.disconnect();throw e;
            }
            c.disconnect();
        }
        throw new IOException("too many model redirects");
    }

    static boolean permitted(URL url){
        String host=url.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(url.getProtocol())&&url.getUserInfo()==null&&(url.getPort()==-1||url.getPort()==443)
                && (host.equals("huggingface.co")||host.endsWith(".huggingface.co")||host.endsWith(".hf.co")
                    );
    }
    private static MessageDigest sha256() {
        try{return MessageDigest.getInstance("SHA-256");}
        catch(NoSuchAlgorithmException impossible){throw new IllegalStateException(impossible);}
    }
    private static String hex(byte[] bytes) {
        char[] out=new char[bytes.length*2];
        String alphabet="0123456789abcdef";
        for(int i=0;i<bytes.length;i++){int b=bytes[i]&255;out[2*i]=alphabet.charAt(b>>>4);out[2*i+1]=alphabet.charAt(b&15);}
        return new String(out);
    }
}

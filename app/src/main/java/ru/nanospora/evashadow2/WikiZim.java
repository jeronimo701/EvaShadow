package ru.nanospora.evashadow2;
import com.github.luben.zstd.ZstdInputStream;
import org.tukaani.xz.XZInputStream;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** Bounded reader of a single, modern openZIM file; no network access, JNI, or full corpus indexing. */
public final class WikiZim implements Closeable {
 private static final long MAGIC=0x044d495aL;
 private static final int CAP=16*1024*1024, COUNT_SCAN=24000;
 private static final Pattern TAGS=Pattern.compile("(?is)<[^>]{0,8192}>");
 private static final Pattern NOISE=Pattern.compile("(?is)<(script|style|head)(?:\\s[^>]{0,8192})?>.*?</\\1\\s*>");
 private final RandomAccessFile f;
 private final long len, entries, clusters, paths, clusterPointers, endData;
 private final List<String> mimes=new ArrayList<>();
 public record Entry(long index,int mime,int ns,String path,String title,long cluster,long blob,long redirect){}
 public record Article(String title,String path,String excerpt){}

 public WikiZim(File source) throws IOException{
  f=new RandomAccessFile(source,"r"); boolean ok=false;
  try {
   len=f.length(); if(len<80||u32()!=MAGIC)throw err("Invalid ZIM header");
   int major=u16(),minor=u16();
   if(major!=5&&major!=6 || minor>3)throw err("Unsupported ZIM version "+major+"."+minor);
   f.seek(24);entries=u32();clusters=u32();paths=u64();f.readLong();
   clusterPointers=u64();long mimeList=u64();f.skipBytes(8);long checksum=u64();
   endData=checksum==0?len:checksum;
   if(endData>len||endData<80||entries==0||clusters==0)throw err("Unexpected ZIM archive bounds");
   check(paths,entries*8);check(clusterPointers,clusters*8);check(mimeList,1);
   f.seek(mimeList);
   for(int i=0;i<128;i++){
    String name=cstring(256);if(name.isEmpty())break;mimes.add(name);
   }
   if(mimes.isEmpty())throw err("Missing MIME table");
   ok=true;
  }finally{if(!ok)f.close();}
 }
 @Override public void close() throws IOException {f.close();}
 public long size(){return entries;}
 private static IOException err(String s){return new IOException(s);}
 private void check(long p,long n)throws IOException{
  if(p<0||n<0||p>endData||n>endData-p)throw err("ZIM pointer outside archive");
 }
 private int u8()throws IOException{return f.readUnsignedByte();}
 private int u16()throws IOException{return Short.toUnsignedInt(Short.reverseBytes(f.readShort()));}
 private long u32()throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()));}
 private long u64()throws IOException{
  long x=Long.reverseBytes(f.readLong());if(x<0)throw err("Unsupported 64-bit offset");return x;
 }
 private String cstring(int max)throws IOException{
  ByteArrayOutputStream b=new ByteArrayOutputStream();
  for(int i=0;i<max;i++){if(f.getFilePointer()>=endData)throw err("Unterminated ZIM text");
   int ch=u8();if(ch==0)return new String(b.toByteArray(),StandardCharsets.UTF_8);b.write(ch);}
  throw err("ZIM string exceeds limit");
 }
 public Entry entry(long idx)throws IOException{
  if(idx<0||idx>=entries)throw err("Invalid article index");
  f.seek(paths+idx*8);long offset=u64();check(offset,8);f.seek(offset);
  int mime=u16();u8();int ns=u8();u32();
  long c=-1,b=-1,redirect=-1;
  if(mime==0xffff){redirect=u32();}else if(mime<0xfffd){c=u32();b=u32();}
  String path=cstring(8192),title=cstring(8192);
  return new Entry(idx,mime,ns,path,title.isEmpty()?path:title,c,b,redirect);
 }
 private Entry findPath(int ns,String path)throws IOException{
  long lo=0,hi=entries-1;byte[] key=path.getBytes(StandardCharsets.UTF_8);
  while(lo<=hi){
   long mid=lo+(hi-lo)/2; Entry e=entry(mid);int cmp=Integer.compare(e.ns,ns);
   if(cmp==0)cmp=Arrays.compareUnsigned(e.path.getBytes(StandardCharsets.UTF_8),key);
   if(cmp==0)return e;
   if(cmp<0)lo=mid+1;else hi=mid-1;
  }
  return null;
 }
 private static String folded(String s){return s.trim().replace('_',' ').toLowerCase(Locale.ROOT).replace('ё','е');}
 private static boolean articleNs(int n){return n=='C'||n=='A';}
 private boolean html(Entry e){return e.mime<mimes.size()&&mimes.get(e.mime).startsWith("text/html");}
 private Entry getEntry(String title)throws IOException{
  String plain=title.strip(),under=plain.replace(' ','_');
  if(plain.isEmpty()||plain.length()>512)throw err("Enter a title of 1–512 characters");
  String capital=under.substring(0,1).toUpperCase(Locale.ROOT)+under.substring(1);
  for(int ns:new int[]{'C','A'})for(String key:new LinkedHashSet<>(List.of(under,plain,capital,under+".html",plain+".html",capital+".html"))){
   Entry e=findPath(ns,key);if(e!=null&&(html(e)||e.redirect>=0))return e;
  }
  // Bounded fallback is useful for short topical databases; not a full-text index.
  if(entries<=COUNT_SCAN){
   String needle=folded(plain);
   for(long i=0;i<entries;i++){if(Thread.currentThread().isInterrupted())throw err("Cancelled");
    Entry e=entry(i);if(articleNs(e.ns)&&html(e)&&folded(e.title).equals(needle))return e;}
  }
  return null;
 }
 public Article find(String title)throws IOException{
  Entry e=getEntry(title);if(e==null)return null;
  Set<Long> seen=new HashSet<>();
  while(e.redirect>=0){
   if(seen.size()>=12||!seen.add(e.index))throw err("ZIM redirect loop");
   e=entry(e.redirect);
  }
  if(!articleNs(e.ns)||!html(e))return null;
  byte[] bytes=blob(e.cluster,e.blob);
  String excerpt=stripMarkup(new String(bytes,StandardCharsets.UTF_8),800);
  return new Article(e.title,(char)e.ns+"/"+e.path,excerpt);
 }
 private long clusterOffset(long i)throws IOException{
  if(i<0||i>=clusters)throw err("Invalid cluster index");
  f.seek(clusterPointers+i*8);long off=u64();check(off,1);return off;
 }
 private byte[] blob(long index,long id)throws IOException{
  long start=clusterOffset(index),end=index+1<clusters?clusterOffset(index+1):endData;
  // The final cluster can be followed by directory and index tables.
  for(long section:new long[]{paths,clusterPointers})if(section>start&&section<end)end=section;
  if(end<=start||end-start>CAP)throw err("Cluster exceeds prototype size limit");
  f.seek(start);int flags=u8(),codec=flags&15,w=(flags&16)==0?4:8;
  byte[] compressed=new byte[(int)(end-start-1)];f.readFully(compressed);
  byte[] data;
  if(codec==0||codec==1)data=compressed;
  else {
   InputStream raw=new ByteArrayInputStream(compressed);
   InputStream decoder=switch(codec){
    case 4 -> new XZInputStream(raw,16*1024);
    case 5 -> new ZstdInputStream(raw);
    default -> throw err("Unsupported cluster codec "+codec);
   };
   try(decoder){
    if(decoder instanceof ZstdInputStream zstd)zstd.setLongMax(24);
    ByteArrayOutputStream buf=new ByteArrayOutputStream();
    byte[] tmp=new byte[8192];
    for(int n;(n=decoder.read(tmp))!=-1;){
     if(Thread.currentThread().isInterrupted())throw err("Cancelled");
     if(n>CAP-buf.size())throw err("Decoded cluster exceeds 16 MiB");
     buf.write(tmp,0,n);
    }
    data=buf.toByteArray();
   }
  }
  long first=offset(data,0,w);
  if(first<2*w||first%w!=0||first>data.length||id<0||id>=first/w-1)throw err("Invalid ZIM blob table");
  long a=offset(data,(int)(id*w),w),b=offset(data,(int)((id+1)*w),w);
  if(a<first||b<a||b>data.length||b-a>2*1024*1024)throw err("Unsupported article blob range");
  return Arrays.copyOfRange(data,(int)a,(int)b);
 }
 private static long offset(byte[] data,int p,int w)throws IOException{
  if(p<0||p>data.length-w)throw err("Truncated blob table");
  long n=0;for(int j=w-1;j>=0;j--)n=(n<<8)|(data[p+j]&255);
  if(n<0)throw err("Invalid 64-bit blob offset");return n;
 }
 static String stripMarkup(String html,int limit){
  String text=TAGS.matcher(NOISE.matcher(html).replaceAll(" ")).replaceAll(" ")
   .replace("&nbsp;"," ").replace("&lt;","<").replace("&gt;",">").replace("&quot;","\"").replace("&amp;","&")
   .replaceAll("[\\p{Z}\\s]+"," ").trim();
  if(text.length()<=limit)return text;
  int last=text.lastIndexOf(' ',limit);int end=last>limit-50?last:limit;
  if(Character.isHighSurrogate(text.charAt(end-1)))end--;
  return text.substring(0,end)+"…";
 }
 public static void main(String[] args)throws IOException{
  if(args.length<2)throw err("Usage: WikiZim archivo.zim \"Article title\" OR --sample");
  try(WikiZim z=new WikiZim(new File(args[0]))){
   if(args[1].equals("--sample")){int max=15;for(long i=0;i<Math.min(z.entries,4000)&&max>0;i++){
    Entry e=z.entry(i);if(articleNs(e.ns)&&z.html(e)){System.out.println((char)e.ns+" "+e.title+" | "+e.path);max--;}
   }return;}
   Article a=z.find(String.join(" ",Arrays.copyOfRange(args,1,args.length)));
   if(a==null)throw err("Title not found; positional search only");
   System.out.println(a.title+" | "+a.path+"\n"+a.excerpt);
  }
 }
}

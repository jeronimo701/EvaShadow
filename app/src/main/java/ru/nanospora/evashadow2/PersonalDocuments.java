package ru.nanospora.evashadow2;

import android.content.ContentResolver;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Build;
import android.provider.OpenableColumns;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;

final class PersonalDocuments {
    static final int LIMIT=120000, PDF_PAGES=250, PDF_CHARS=1_500_000;
    private static final long PDF_BYTES=64L*1024*1024;
    record Document(String title,String content){}
    record Source(String title,boolean pdf){}
    record PdfImport(int pages,int textPages){}
    interface PageProgress { void update(int done,int total) throws InterruptedException; }
    interface PageSink { void add(int page,ArrayList<Document> fragments) throws IOException; }
    private PersonalDocuments(){}

    static Source inspect(ContentResolver resolver,Uri source) throws IOException {
        String name=null;
        long size=-1;
        try(var cursor=resolver.query(source,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
            if(cursor!=null&&cursor.moveToFirst()){
                name=cursor.getString(0);
                if(!cursor.isNull(1))size=cursor.getLong(1);
            }
        }
        if(name==null||name.isBlank())throw new IOException("Не удалось определить имя файла.");
        String ext=name.toLowerCase(Locale.ROOT);
        int end=Math.min(94,name.length());
        if(end<name.length()&&Character.isHighSurrogate(name.charAt(end-1)))end--;
        String title=name.substring(0,end);
        if(ext.endsWith(".pdf")){
            if(Build.VERSION.SDK_INT<35)throw new IOException("Импорт текста из PDF доступен на Android 15 и новее.");
            if(size>PDF_BYTES)throw new IOException("PDF больше 64 МиБ.");
            return new Source(title,true);
        }
        if(ext.endsWith(".md")||ext.endsWith(".markdown")||ext.endsWith(".txt")){
            if(size>LIMIT)throw new IOException("Предел для TXT и Markdown — 120 КБ.");
            return new Source(title,false);
        }
        throw new IOException("Выбери Markdown, TXT или PDF.");
    }

    static ArrayList<Document> readText(ContentResolver resolver,Uri source,String title) throws IOException {
        var result=new ArrayList<Document>();
        try(var in=resolver.openInputStream(source)){
            if(in==null)throw new IOException("Не удалось открыть файл.");
            byte[] bytes=in.readNBytes(LIMIT+1);
            if(bytes.length>LIMIT)throw new IOException("Предел для TXT и Markdown — 120 КБ.");
            String content=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if(content.indexOf(0)>=0)throw new IOException("Нужен текстовый файл в UTF-8.");
            if(content.startsWith("\uFEFF"))content=content.substring(1);
            add(result,title,content);
        }
        if(result.isEmpty())throw new IOException("Текст не найден.");
        return result;
    }

    static PdfImport readPdf(ContentResolver resolver,Uri source,String title,PageProgress progress,PageSink sink)
            throws IOException,InterruptedException{
        if(Build.VERSION.SDK_INT<35)throw new IOException("Импорт текста из PDF доступен на Android 15 и новее.");
        return readPdf35(resolver,source,title,progress,sink);
    }

    @androidx.annotation.RequiresApi(35)
    private static PdfImport readPdf35(ContentResolver resolver,Uri source,String title,PageProgress progress,PageSink sink)
            throws IOException,InterruptedException {
        var fd=resolver.openFileDescriptor(source,"r");
        if(fd==null)throw new IOException("Не удалось открыть PDF.");
        PdfRenderer pdf;
        try {
            if(fd.getStatSize()>PDF_BYTES)throw new IOException("PDF больше 64 МиБ.");
            if(fd.getStatSize()<0)throw new IOException("Диск или облако не дали размер PDF. Скачай исходный файл на телефон и выбери его снова.");
            pdf=new PdfRenderer(fd);
        }catch(RuntimeException|IOException error){fd.close();throw error;}
        try(pdf){
            int pages=pdf.getPageCount();
            if(pages>PDF_PAGES)throw new IOException("В этой версии PDF может содержать до 250 страниц. Раздели этот файл на части.");
            int chars=0,textPages=0;
            for(int i=0;i<pages;i++){
                progress.update(i,pages);
                String data;
                try(var page=pdf.openPage(i)){
                    var text=new StringBuilder();
                    for(var part:page.getTextContents()){
                        String value=part.getText();
                        if(value.length()>PDF_CHARS-chars-text.length()-1)
                            throw new IOException("Текст PDF больше 1,5 млн символов. Раздели файл на части.");
                        text.append(value).append('\n');
                    }
                    chars+=text.length();data=text.toString();
                }
                if(data.isBlank())continue;
                var fragments=new ArrayList<Document>();
                add(fragments,title+" · стр. "+(i+1),data);
                sink.add(i+1,fragments);textPages++;
            }
            progress.update(pages,pages);
            if(textPages==0)throw new IOException("Не нашла выделяемый текст. Для сканов понадобится OCR.");
            return new PdfImport(pages,textPages);
        }
    }

    static void add(ArrayList<Document> out,String title,String value){
        String text=value.strip();
        int step=10000;
        int part=1; for(int at=0;at<text.length();part++){
            int end=Math.min(at+step,text.length());
            if(end<text.length()&&Character.isHighSurrogate(text.charAt(end-1)))end--;
            String fragment=text.substring(at,end).strip();
            if(!fragment.isEmpty())out.add(new Document(title+(text.length()>step?" · "+part:""),fragment));
            at=end;
        }
    }
}
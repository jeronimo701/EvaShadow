package ru.nanospora.evashadow2;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.net.Uri;
import java.io.IOException;
import java.util.ArrayList;
import java.util.UUID;

/** Private cache of extracted fragments. The original document is never copied. */
final class PersonalPdfStore extends SQLiteOpenHelper {
    private static final long CHAR_LIMIT=5_000_000, CHUNK_LIMIT=2500;
    private static final String PREFIX="pdf:";
    PersonalPdfStore(Context context){super(context,"eva2_personal_pdf.db",null,1);setWriteAheadLoggingEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE fragments (id TEXT PRIMARY KEY, document TEXT NOT NULL, title TEXT NOT NULL, body TEXT NOT NULL, chars INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX pdf_document ON fragments(document)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("Unsupported PDF cache upgrade");}
    static boolean isPdf(String id){return id.startsWith(PREFIX);}
    PersonalDocuments.PdfImport add(Context context,Uri source,String title,PersonalDocuments.PageProgress progress)
            throws IOException,InterruptedException {
        SQLiteDatabase db=getWritableDatabase();
        String document=UUID.randomUUID().toString();
        db.beginTransactionNonExclusive();
        try{
            long existingChars,existingChunks;
            try(var c=db.rawQuery("SELECT COALESCE(SUM(chars),0), COUNT(*) FROM fragments",null)){
                c.moveToFirst();existingChars=c.getLong(0);existingChunks=c.getLong(1);
            }
            long[] totals={existingChars,existingChunks};
            var report=PersonalDocuments.readPdf(context.getContentResolver(),source,title,progress,(page,parts)->{
                int ordinal=0;
                for(var part:parts){
                    totals[0]+=part.content().length();
                    if(totals[0]>CHAR_LIMIT||++totals[1]>CHUNK_LIMIT)
                        throw new IOException("Хранилище PDF заполнено. Удали один из документов и повтори импорт.");
                    var row=new ContentValues();
                    row.put("id",PREFIX+document+":"+page+":"+(++ordinal));
                    row.put("document",document);row.put("title",part.title());row.put("body",part.content());
                    row.put("chars",part.content().length());
                    db.insertOrThrow("fragments",null,row);
                }
            });
            db.setTransactionSuccessful();return report;
        }finally{db.endTransaction();}
    }

    void readInto(ArrayList<PersonalIndex.Note> notes) {
        try(var c=getReadableDatabase().query("fragments",new String[]{"id","title","body"},null,null,null,null,null)){
            while(c.moveToNext())notes.add(new PersonalIndex.Note(c.getString(0),c.getString(1),c.getString(2)));
        }
    }
    boolean deleteDocument(String id){
        if(!isPdf(id))return false;
        String[] fields=id.split(":",4);
        return fields.length==4&&getWritableDatabase().delete("fragments","document=?",new String[]{fields[1]})>0;
    }
}
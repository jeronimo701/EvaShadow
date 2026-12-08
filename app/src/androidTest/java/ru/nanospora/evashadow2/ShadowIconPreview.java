package ru.nanospora.evashadow2;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;

final class ShadowIconPreview {
 static void write(Context context)throws Exception{
  final int w=1440,h=1080;
  Bitmap sheet=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(sheet);
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  c.drawColor(0xff14101f);
  p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  text(c,p,"Тень Евы",54,70,52,0xfff4edff);
  text(c,p,"Два независимых набора: ярлык и плавающая кнопка",54,113,27,0xffbaaacb);
  text(c,p,"ИКОНКИ ЯРЛЫКА",54,173,27,0xffc8a9f8);
  Class<?> branding=ShadowBranding.class;
  Field iconField=branding.getDeclaredField("ICONS");
  Field labelField=branding.getDeclaredField("ICON_LABELS");
  iconField.setAccessible(true);labelField.setAccessible(true);
  int[] icons=(int[])iconField.get(null);
  String[] labels=(String[])labelField.get(null);
  if(icons.length!=11||labels.length!=11)throw new AssertionError("Unexpected launcher catalog");
  for(int i=0;i<10;i++){
   float x=54+(i%5)*268f,y=192+(i/5)*166f;
   card(c,p,x,y,252,148);
   Drawable art=context.getDrawable(icons[i+1]);
   if(art==null)throw new AssertionError("Launcher icon missing");
   art.setBounds((int)x+79,(int)y+12,(int)x+173,(int)y+106);
   art.draw(c);
   center(c,p,labels[i+1],x+126,y+128,22,0xffede3f9);
  }
  text(c,p,"ПЛАВАЮЩИЕ ОБРАЗЫ",54,562,27,0xffc8a9f8);
  text(c,p,"Слева покой, справа запись",54,602,23,0xffbaaacb);
  String[] names={"Феечка","Ретро","Искра","Эхо","Огонёк","Ночной кот","Полумесяц","Ворон","Призрак","Пиксель"};
  DictationFairyGlyph glyph=new DictationFairyGlyph(context);
  glyph.layout(0,0,106,106);
  for(int i=0;i<10;i++){
   float x=54+(i%5)*268f,y=622+(i/5)*177f;
   card(c,p,x,y,252,160);
   glyph.style(DictationAppearance.defaults(),i);
   glyph.listening(false);c.save();c.translate(x+16,y+8);glyph.draw(c);c.restore();
   glyph.listening(true);c.save();c.translate(x+130,y+8);glyph.draw(c);c.restore();
   p.setStrokeWidth(1.5f);p.setColor(0xff453657);c.drawLine(x+126,y+28,x+126,y+99,p);
   center(c,p,names[i],x+126,y+135,22,0xffede3f9);
  }
  text(c,p,"Цвет и размер плавающих образов настраиваются в Тени.",54,1040,21,0xffbaaacb);
  File target=new File(context.getCacheDir(),"shadow-icons-preview.png");
  try(var out=new FileOutputStream(target)){
   if(!sheet.compress(Bitmap.CompressFormat.PNG,100,out))throw new java.io.IOException("PNG failed");
  }finally{sheet.recycle();}
 }
 static void newSkins(Context context)throws Exception{
  Bitmap sheet=Bitmap.createBitmap(1200,530,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(sheet);
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  p.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
  c.drawColor(0xff14101f);
  text(c,p,"Три новых образа для Тени",42,72,45,0xfff4edff);
  text(c,p,"Как выглядят кнопки в приложении",42,112,26,0xffbaaacb);
  String[] names={"Чернильный мотылёк","НЛО","Мини-дракончик"};
  String[] effects={"Взмахивает крыльями","Включает луч","Выдыхает искры"};
  DictationFairyGlyph glyph=new DictationFairyGlyph(context);
  for(int i=0;i<3;i++){
   float x=42+i*378f;card(c,p,x,155,360,315);
   center(c,p,names[i],x+180,203,27,0xfff4edff);
   center(c,p,"Покой",x+92,245,20,0xffbaaacb);
   center(c,p,"Запись",x+267,245,20,0xffbaaacb);
   p.setColor(0xff453657);p.setStrokeWidth(2);c.drawLine(x+180,230,x+180,399,p);
   glyph.layout(0,0,138,138);glyph.style(DictationAppearance.defaults(),10+i);
   for(int recording=0;recording<2;recording++){
    glyph.listening(recording==1);c.save();c.translate(x+23+175*recording,251);glyph.draw(c);c.restore();
   }
   center(c,p,effects[i],x+180,429,22,0xffe1cef7);
  }
  File target=new File(context.getCacheDir(),"shadow-new-skins.png");
  try(var out=new FileOutputStream(target)){
   if(!sheet.compress(Bitmap.CompressFormat.PNG,100,out))throw new java.io.IOException("PNG failed");
  }finally{sheet.recycle();}
 }

 private static void card(Canvas c,Paint p,float x,float y,float w,float h){
  RectF r=new RectF(x,y,x+w,y+h);
  p.setStyle(Paint.Style.FILL);p.setColor(0xff251b34);c.drawRoundRect(r,16,16,p);
  p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(0xff3d2d50);c.drawRoundRect(r,16,16,p);
  p.setStyle(Paint.Style.FILL);
 }
 private static void center(Canvas c,Paint p,String s,float x,float y,float size,int color){
  p.setTextAlign(Paint.Align.CENTER);p.setTextSize(size);p.setColor(color);c.drawText(s,x,y,p);p.setTextAlign(Paint.Align.LEFT);
 }
 private static void text(Canvas c,Paint p,String s,float x,float y,float size,int color){
  p.setTextAlign(Paint.Align.LEFT);p.setTextSize(size);p.setColor(color);c.drawText(s,x,y,p);
 }
}

package ru.nanospora.evashadow2;import android.content.Context;import android.content.ContextWrapper;import android.content.SharedPreferences;final class DictationAppearanceChecks { static void run(Context base){  String key="shadow_appearance_instrumentation_"+System.nanoTime();  Context sandbox=new ContextWrapper(base){   @Override public SharedPreferences getSharedPreferences(String name,int mode){return super.getSharedPreferences(key,mode);}  };  SharedPreferences p=sandbox.getSharedPreferences(DictationAppearance.PREFS,Context.MODE_PRIVATE);  try{   DictationAppearance.Settings d=DictationAppearance.load(sandbox);   equal(d,DictationAppearance.defaults());equal(d.tint(0xeb24182f),0xeb24182f);   equal(d.brighten(0xff9f74c6),0xff9f74c6);equal(d.alpha(),1f);equal(d.insetDp(),4);equal(d.hitSizeDp(),54);   equal(DictationAppearance.legacyRiseDp(-105,2f),53);   equal(DictationAppearance.legacyRiseDp(90,2f),0);   equal(DictationAppearance.legacyRiseDp(Integer.MIN_VALUE,1f),240);   p.edit().putInt("bubbleSide",0).putInt("bubbleOffset",-96).putInt("bubbleSizeDp",1)    .putInt("bubbleBrightness",0).putInt("bubbleOpacity",900).putInt("bubbleColor",123)    .putInt("bubbleEdgeInsetDp",999).putString("bubblePositionLock","corrupt").commit();   d=DictationAppearance.load(sandbox);   equal(d.side(),0);equal(d.sizeDp(),28);equal(d.hitSizeDp(),48);equal(d.insetDp(),40);equal(d.opacity(),100);equal(d.brightness(),50);   equal(d.ink(),DictationAppearance.DEFAULT_COLOR);equal(d.locked(),false);   equal(d.riseDp(),DictationAppearance.legacyRiseDp(-96,base.getResources().getDisplayMetrics().density));   equal(d.brighten(0xaa804020),0xaa402010);   DictationAppearance.savePosition(sandbox,1,-17);   d=DictationAppearance.load(sandbox);   equal(d.side(),1);equal(d.riseDp(),-17);equal(d.insetDp(),40);equal(p.contains("bubbleOffset"),false);   DictationAppearance.savePosition(sandbox,0,-200,23);   d=DictationAppearance.load(sandbox);   equal(d.side(),0);equal(d.riseDp(),-144);equal(d.insetDp(),23);   DictationAppearance.savePosition(sandbox,1,DictationAppearance.KEYBOARD_PRESET_RISE);   d=DictationAppearance.load(sandbox);   equal(d.side(),1);equal(d.riseDp(),-72);equal(d.insetDp(),23);   equal(DictationAppearance.isAppearanceKey("bubbleRiseDp"),true);   equal(DictationAppearance.isAppearanceKey("bubbleEdgeInsetDp"),true);   equal(DictationAppearance.isAppearanceKey("enabled"),false);
   var glyph=new DictationFairyGlyph(base);
   size(glyph,64);
   var bmp=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888);
   var canvas=new android.graphics.Canvas(bmp);
   int[] pixels=new int[64*64];
   var signatures=new java.util.HashSet<Integer>();
   try{
    for(int skin=0;skin<DictationFairyGlyph.skinCount();skin++){
     glyph.style(DictationAppearance.defaults(),skin);     size(glyph,glyph.getWidth());
     glyph.listening(false);bmp.eraseColor(0);glyph.draw(canvas);
     equal(bmp.getPixel(0,0),0);equal(bmp.getPixel(63,63),0);
     bmp.getPixels(pixels,0,64,0,0,64,64);
     int idle=java.util.Arrays.hashCode(pixels);
     equal(signatures.add(idle),true);
     glyph.listening(true);bmp.eraseColor(0);glyph.draw(canvas);
     bmp.getPixels(pixels,0,64,0,0,64,64);
     equal(idle==java.util.Arrays.hashCode(pixels),false);
    }
   }finally{bmp.recycle();}
   equal(DictationFairyGlyph.skinCount(),14);   equal(DictationAppearance.skin(sandbox),DictationFairyGlyph.CLASSIC);   p.edit().putInt("bubbleGlyphSkin",0).commit();equal(DictationAppearance.skin(sandbox),0);   compareOriginal(base,glyph);
   checkPanelAnchor(base);
   equal(RecordingDots.alpha(0,0,true),255);equal(RecordingDots.alpha(1,0,true),74);
   equal(RecordingDots.alpha(1,200,true),255);equal(RecordingDots.alpha(2,400,true),255);
   equal(RecordingDots.alpha(0,600,true),255);equal(RecordingDots.alpha(2,400,false),164);
   equal(DictationAppearance.recordingGrowth(sandbox),10);
   equal(DictationAppearance.grow(54,10),59);equal(DictationAppearance.grow(48,50),72);
   equal(DictationAppearance.grow(54,0),54);
   p.edit().putInt("bubbleRecordingGrowth",70).commit();
   equal(DictationAppearance.recordingGrowth(sandbox),50);
   p.edit().putInt("bubbleGlyphSkin",12).commit();equal(DictationAppearance.skin(sandbox),12);
   p.edit().putInt("bubbleGlyphSkin",99).commit();equal(DictationAppearance.skin(sandbox),13);
   var tiny=android.graphics.Bitmap.createBitmap(28,28,android.graphics.Bitmap.Config.ARGB_8888);
   var tinyCanvas=new android.graphics.Canvas(tiny);
   size(glyph,28);
   try{
    for(int skin=10;skin<DictationFairyGlyph.CLASSIC;skin++){
     glyph.style(DictationAppearance.defaults(),skin);     size(glyph,glyph.getWidth());
     glyph.listening(false);tiny.eraseColor(0);glyph.draw(tinyCanvas);
     int idle=tiny.getPixel(24,23);
     glyph.listening(true);tiny.eraseColor(0);glyph.draw(tinyCanvas);
     equal(android.graphics.Color.alpha(tiny.getPixel(24,23))>90,true);
     equal(idle==tiny.getPixel(24,23),false);
     equal(tiny.getPixel(0,0),0);equal(tiny.getPixel(27,27),0);
    }
   }finally{tiny.recycle();}

  } finally { base.deleteSharedPreferences(key); } } private static void size(android.view.View v,int n){  int spec=android.view.View.MeasureSpec.makeMeasureSpec(n,android.view.View.MeasureSpec.EXACTLY);  v.measure(spec,spec);v.layout(0,0,n,n); } private static void compareOriginal(Context c,DictationFairyGlyph glyph){  var source=new FairyFace(c);  glyph.style(DictationAppearance.defaults(),DictationFairyGlyph.CLASSIC);  glyph.listening(false);  for(int n:new int[]{28,54,64}){   size(source,n);size(glyph,n);   var a=android.graphics.Bitmap.createBitmap(n,n,android.graphics.Bitmap.Config.ARGB_8888);   var b=android.graphics.Bitmap.createBitmap(n,n,android.graphics.Bitmap.Config.ARGB_8888);   try{    source.draw(new android.graphics.Canvas(a));glyph.draw(new android.graphics.Canvas(b));    if(!a.sameAs(b))throw new AssertionError("Classic differs from original at "+n);   }finally{a.recycle();b.recycle();}  } } private static void checkPanelAnchor(Context c){
  var row=new android.widget.LinearLayout(c);
  row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
  row.setPadding(3,2,3,2);
  var primary=new android.view.View(c);
  var status=new RecordingDots(c);
  var cancel=new android.view.View(c);
  row.addView(primary,new android.widget.LinearLayout.LayoutParams(54,54));
  row.addView(status,new android.widget.LinearLayout.LayoutParams(-2,48));
  row.addView(cancel,new android.widget.LinearLayout.LayoutParams(48,48));
  for(int screen:new int[]{160,360,720})for(boolean right:new boolean[]{true,false}){
   int inset=23, originalLeft=0, originalRight=0;
   for(int growth:new int[]{-1,0,10,50}){
    boolean recording=growth>=0;
    int hit=DictationAppearance.grow(54,Math.max(0,growth));
    primary.getLayoutParams().width=hit;
    primary.requestLayout();
    status.setMaxWidth(DictationOverlayService.dotSpace(screen-inset,hit+48+6));
    status.setVisibility(recording?android.view.View.VISIBLE:android.view.View.GONE);
    cancel.setVisibility(status.getVisibility());
    DictationOverlayService.orderControls(row,primary,status,cancel,right);
    row.measure(android.view.View.MeasureSpec.makeMeasureSpec(screen-inset,android.view.View.MeasureSpec.AT_MOST),
        android.view.View.MeasureSpec.makeMeasureSpec(58,android.view.View.MeasureSpec.EXACTLY));
    int w=row.getMeasuredWidth();
    row.layout(0,0,w,58);
    int x=DictationOverlayService.anchoredX(screen,w,inset,right);
    int left=x+primary.getLeft(), end=x+primary.getRight();
    if(recording){
     equal(left<=originalLeft&&end>=originalRight,true);
     if(right){equal(end,originalRight);equal(cancel.getRight()<=primary.getLeft(),true);}
     else{equal(left,originalLeft);equal(cancel.getLeft()>=primary.getRight(),true);}
    }else{originalLeft=left;originalRight=end;}
   }
  }
 }
 private static void equal(Object a,Object b){if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);}}
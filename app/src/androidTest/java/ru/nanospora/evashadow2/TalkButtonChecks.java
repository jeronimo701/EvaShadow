package ru.nanospora.evashadow2;

import android.animation.ValueAnimator;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import java.util.Arrays;

/** Optional real MainActivity layout and rendering test. Never enables or opens a real microphone. */
final class TalkButtonChecks {
 static void run(Instrumentation i) {
  MainActivity a=(MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),MainActivity.class)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
  try{
   i.waitForIdleSync();
   TalkButton[] talk={null};Bitmap[] quiet={null},loud={null};
   i.runOnMainSync(()->{
    talk[0]=find(a.findViewById(android.R.id.content));
    require(talk[0]!=null,"No round Talk button in main screen");
    talk[0].setVisibility(View.VISIBLE);
    talk[0].setEnabled(true);
   });
   i.waitForIdleSync();
   i.runOnMainSync(()->{
    TalkButton b=talk[0];
    require(b.getWidth()==b.getHeight()&&b.getWidth()>=50,"Talk target is not a large square");
    require(b.getText().length()==0&&"Говорить".contentEquals(b.getContentDescription()),"Unexpected idle name: "+b.getText());
    b.recording(()->0);
    require("Остановить запись".contentEquals(b.getContentDescription()),"Recording action is inaccessible");
    quiet[0]=render(b);
    short[] samples=new short[320];Arrays.fill(samples,(short)11000);
    long packed=MicEnvelope.pack(samples,samples.length);
    b.recording(()->packed);
   });
   // Allow actual scheduled draws to react to the prepared level. No audio recorder is involved.
   android.os.SystemClock.sleep(240);
   final boolean[] animated={false};
   i.runOnMainSync(()->{
    TalkButton b=talk[0];animated[0]=ValueAnimator.areAnimatorsEnabled();loud[0]=render(b);
    b.processing();require("Распознавание речи".contentEquals(b.getContentDescription()),"Missing processing state");
    b.idle();require(b.getText().length()==0&&"Говорить".contentEquals(b.getContentDescription()),"Idle label not restored");
   });
   int changed=0,side=quiet[0].getWidth();
   float center=(side-1)*.5f;
   for(int y=0;y<side;y++)for(int x=0;x<side;x++){
    float dx=x-center,dy=y-center;
    if(dx*dx+dy*dy>side*side*.1764f&&quiet[0].getPixel(x,y)!=loud[0].getPixel(x,y))changed++;
   }
   require(animated[0]?changed>20:changed==0,"Unexpected outer waveform variation: "+changed);
   quiet[0].recycle();loud[0].recycle();
  }finally{i.runOnMainSync(a::finish);}
 }
 private static Bitmap render(TalkButton b){
  Bitmap bitmap=Bitmap.createBitmap(b.getWidth(),b.getHeight(),Bitmap.Config.ARGB_8888);b.draw(new Canvas(bitmap));return bitmap;
 }
 private static TalkButton find(View v){
  if(v instanceof TalkButton b)return b;
  if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){
   TalkButton b=find(g.getChildAt(n));if(b!=null)return b;
  }
  return null;
 }
 private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

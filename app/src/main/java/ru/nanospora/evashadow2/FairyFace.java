package ru.nanospora.evashadow2;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import java.util.concurrent.ThreadLocalRandom;

final class FairyFace extends View {
 private final Drawable ground,wings,head,blink,happy;
 private boolean awake,listening,eyesClosed,smiling;
 private float phase;
 private ValueAnimator flutter;
 private final Runnable openEyes=()->{eyesClosed=false;invalidate();scheduleBlink();};
 private final Runnable doBlink=()->{if(awake&&!listening&&!smiling&&ValueAnimator.areAnimatorsEnabled()){eyesClosed=true;invalidate();postDelayed(openEyes,140);}else scheduleBlink();};
 private final Runnable normal=()->{smiling=false;invalidate();scheduleBlink();};
 FairyFace(Context c){
  super(c);ground=c.getDrawable(R.drawable.shadow_ground);wings=c.getDrawable(R.drawable.shadow_wings);
  head=c.getDrawable(R.drawable.shadow_head);blink=c.getDrawable(R.drawable.shadow_blink);happy=c.getDrawable(R.drawable.shadow_happy);
  for(Drawable d:new Drawable[]{ground,wings,head,blink,happy})d.setBounds(0,0,96,96);
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
 }
 void awake(boolean value){
  awake=value;
  if(awake)scheduleBlink();
  else{removeCallbacks(doBlink);removeCallbacks(openEyes);removeCallbacks(normal);eyesClosed=false;smiling=false;listening(false);invalidate();}
 }
 private void scheduleBlink(){
  removeCallbacks(doBlink);
  if(awake&&isAttachedToWindow()&&!listening&&!smiling&&ValueAnimator.areAnimatorsEnabled())
   postDelayed(doBlink,ThreadLocalRandom.current().nextLong(4300,7300));
 }
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();scheduleBlink();}
 void listening(boolean value){
  if(listening==value)return;
  listening=value;
  if(flutter!=null){flutter.cancel();flutter=null;}
  phase=0;
  if(value){
   removeCallbacks(doBlink);removeCallbacks(openEyes);removeCallbacks(normal);eyesClosed=false;smiling=false;
   if(awake&&ValueAnimator.areAnimatorsEnabled()){
    flutter=ValueAnimator.ofFloat(0f,(float)(2*Math.PI));flutter.setDuration(400);flutter.setRepeatCount(ValueAnimator.INFINITE);
    flutter.setInterpolator(new android.view.animation.LinearInterpolator());
    flutter.addUpdateListener(a->{phase=(float)a.getAnimatedValue();invalidate();});
    flutter.start();
   }
  }else scheduleBlink();
  invalidate();
 }
 void happy(){
  if(!awake)return;
  removeCallbacks(openEyes);removeCallbacks(doBlink);removeCallbacks(normal);eyesClosed=false;smiling=true;invalidate();postDelayed(normal,850);
 }
 @Override protected void onDetachedFromWindow(){awake(false);super.onDetachedFromWindow();}
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);
  float scale=Math.min(getWidth(),getHeight())/96f;if(scale<=0)return;
  c.save();c.translate((getWidth()-96*scale)/2f,(getHeight()-96*scale)/2f);c.scale(scale,scale);
  ground.draw(c);
  float wave=listening&&flutter!=null?(float)Math.sin(phase):0f;
  c.save();c.translate(0,-1.7f*wave);c.scale(1f-.15f*wave,1f+.09f*wave,48,49);wings.draw(c);c.restore();
  c.save();c.translate(0,-1.35f*wave);
  (smiling?happy:eyesClosed?blink:head).draw(c);c.restore();c.restore();
 }
}


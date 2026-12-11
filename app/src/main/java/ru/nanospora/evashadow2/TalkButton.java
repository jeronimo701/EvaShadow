package ru.nanospora.evashadow2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.widget.Button;
import java.util.Arrays;
import java.util.function.LongSupplier;

/** Main-screen button only; no recorder, retained PCM, or animation when the screen is closed. */
final class TalkButton extends Button {
 private static final int READY=0, RECORDING=1, FINISHING=2, RAYS=32;
 private static final float[] X=new float[RAYS],Y=new float[RAYS];
 static{
  for(int i=0;i<RAYS;i++){
   double angle=Math.PI*2*i/RAYS-Math.PI*.5;
   X[i]=(float)Math.cos(angle);Y[i]=(float)Math.sin(angle);
  }
 }
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private final float[] levels=new float[MicEnvelope.BANDS];
 private final String idleText;
 private int state;
 private LongSupplier meter;
 private Shader disc;
 private final Runnable ticker=this::tick;

 TalkButton(Context context,String title){
  super(context);
  idleText=title;
  setBackground(null);setStateListAnimator(null);
  setText("");setContentDescription(title);
  setMaxLines(1);setMinimumWidth(0);setMinWidth(0);setMinimumHeight(0);setMinHeight(0);
  setFocusable(true);
 }
 /** Keep the hit area square; layout may shrink it in narrow landscape/Flex panes. */
 @Override protected void onMeasure(int ws,int hs){
  int desired=dp(166);
  int side=Math.min(available(ws,desired),available(hs,desired));
  super.onMeasure(MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY),MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY));
 }
 private static int available(int spec,int nominal){
  int mode=MeasureSpec.getMode(spec);
  return mode==MeasureSpec.UNSPECIFIED?nominal:Math.min(MeasureSpec.getSize(spec),nominal);
 }
 private int dp(int i){return Math.round(getResources().getDisplayMetrics().density*i);}
 @Override protected void onSizeChanged(int w,int h,int ow,int oh){
  super.onSizeChanged(w,h,ow,oh);
  int s=Math.min(w,h);
  disc=s>0?new LinearGradient(0,s*.14f,s*.88f,s*.84f,0xfff2deff,0xffad82fa,Shader.TileMode.CLAMP):null;
  setPadding(0,0,0,0);
 }
 void recording(LongSupplier pcm){
  state=RECORDING;meter=pcm;
  setContentDescription("Остановить запись");setStateDescription("Запись идёт");
  schedule();invalidate();
 }
 void processing(){
  clear();state=FINISHING;
  setContentDescription("Распознавание речи");setStateDescription("Запись завершена");invalidate();
 }
 void idle(){
  clear();state=READY;
  setContentDescription(idleText);setStateDescription(null);invalidate();
 }
 private void clear(){meter=null;removeCallbacks(ticker);Arrays.fill(levels,0);}
 private void schedule(){
  removeCallbacks(ticker);
  if(meter!=null&&isAttachedToWindow()&&isShown()&&ValueAnimator.areAnimatorsEnabled())postOnAnimation(ticker);
 }
 private void tick(){
  LongSupplier source=meter;
  if(source==null||!isAttachedToWindow()||!isShown())return;
  if(!ValueAnimator.areAnimatorsEnabled()){Arrays.fill(levels,0);invalidate();return;}
  long frame=source.getAsLong();
  for(int b=0;b<levels.length;b++){
   float target=MicEnvelope.read(frame,b);
   levels[b]+=(target-levels[b])*(target>levels[b]?.65f:.31f);
  }
  invalidate();postDelayed(ticker,32);
 }
 @Override protected void onAttachedToWindow(){super.onAttachedToWindow();schedule();}
 @Override protected void onDetachedFromWindow(){removeCallbacks(ticker);super.onDetachedFromWindow();}
 @Override public void onVisibilityAggregated(boolean visible){
  super.onVisibilityAggregated(visible);
  if(visible)schedule();else removeCallbacks(ticker);
 }
 @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
 @Override protected void onDraw(Canvas canvas){
  float size=Math.min(getWidth(),getHeight());
  if(size<=0){super.onDraw(canvas);return;}
  float x=getWidth()*.5f,y=getHeight()*.5f;
  paint.setColor(isFocused()?0xfff1dbff:state==RECORDING?0xffba8cff:0xff715494);
  paint.setShader(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,size*.009f));
  canvas.drawCircle(x,y,size*.372f,paint);
  paint.setStyle(Paint.Style.FILL);
  if(state==RECORDING){
   paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(Math.max(1,size*.018f));paint.setColor(0xffd6b8ff);
   for(int i=0;i<RAYS;i++){
    int seen=i<16?i:31-i;
    float level=levels[seen/2],r1=size*.393f,r2=r1+size*(.017f+.072f*level);
    canvas.drawLine(x+X[i]*r1,y+Y[i]*r1,x+X[i]*r2,y+Y[i]*r2,paint);
   }
  }
  paint.setColor(state==FINISHING?0xff6c587e:0xffffffff);
  if(isEnabled()&&state!=FINISHING)paint.setShader(disc);
  canvas.drawCircle(x,y,size*.344f,paint);
  paint.setShader(null);
  if(isPressed()){
   paint.setColor(0x462b1640);canvas.drawCircle(x,y,size*.344f,paint);
  }
  paint.setColor(state==FINISHING?0xfff1ddff:0xff352152);
  float icon=y-size*.047f;
  if(state==RECORDING){
   float half=size*.100f; icon=y;
   canvas.drawRoundRect(x-half,icon-half,x+half,icon+half,size*.02f,size*.02f,paint);
  }else if(state==FINISHING){
   for(int i=-1;i<=1;i++)canvas.drawCircle(x+i*size*.078f,y,size*.022f,paint);
  }else{
   float stem=size*.060f,head=size*.115f;
   canvas.drawRoundRect(x-stem,icon-head,x+stem,icon+head,stem,stem,paint);
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,size*.019f));paint.setStrokeCap(Paint.Cap.ROUND);
   float r=size*.117f;
   canvas.drawArc(x-r,icon-r,x+r,icon+r,0,180,false,paint);
   canvas.drawLine(x,icon+r,x,icon+size*.177f,paint);
   canvas.drawLine(x-size*.052f,icon+size*.177f,x+size*.052f,icon+size*.177f,paint);
   paint.setStyle(Paint.Style.FILL);
  }
  super.onDraw(canvas);
 }
}

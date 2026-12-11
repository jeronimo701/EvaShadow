package ru.nanospora.evashadow2;

import java.util.Arrays;

/** Bounded, pure PCM segmenter; no Android or recognition dependency. */
final class DictationSessionAudio {
 static final int RATE=16000, FRAME=320;
 private static final int PREROLL=12, MAX_FRAMES=700, PAUSE=48, SHORT_PAUSE=12;
 private static final int HEADROOM_END=6;
 private static final long MIN_POWER=18500;
 private final short[] pre=new short[PREROLL*FRAME];
 private final float[] samples=new float[MAX_FRAMES*FRAME];
 private int nextPre,preCount,frames,consecutive,lastVoice;
 private boolean spoken;
 private int quietFrames;

 /** Receives one full 20 ms frame. Returned audio becomes the caller's responsibility. */
 float[] push(short[] frame){
  if(frame.length!=FRAME)throw new IllegalArgumentException("Expected 20 ms PCM frame");
  long power=0;
  for(short x:frame)power+=(long)x*x;
  boolean voice=power/FRAME>=MIN_POWER;
  quietFrames=voice?0:quietFrames+1;
  if(frames==0){
   System.arraycopy(frame,0,pre,nextPre*FRAME,FRAME);
   nextPre=(nextPre+1)%PREROLL;
   preCount=Math.min(preCount+1,PREROLL);
   consecutive=voice?consecutive+1:0;
   if(consecutive<3)return null;
   int first=(nextPre+PREROLL-preCount)%PREROLL;
   for(int f=0;f<preCount;f++)append(pre,((first+f)%PREROLL)*FRAME);
   spoken=true;
   lastVoice=frames;
   return null;
  }
  append(frame,0);
  if(voice) lastVoice=frames;
  int quiet=frames-lastVoice;
  if(quiet>=PAUSE || (frames>=MAX_FRAMES*3/4 && quiet>=SHORT_PAUSE) || frames>=MAX_FRAMES)return take();
  return null;
 }
 boolean hasSpeech(){return spoken;}
 int quietFrames(){return quietFrames;}
 float[] finish(){return frames==0?null:take();}
 void clear(){
  Arrays.fill(pre,(short)0);
  Arrays.fill(samples,0f);
  nextPre=preCount=frames=consecutive=lastVoice=0;
  spoken=false;quietFrames=0;
 }

 private void append(short[] input,int offset){
  int dst=frames++*FRAME;
  for(int i=0;i<FRAME;i++)samples[dst+i]=input[offset+i]/32768f;
 }
 private float[] take(){
  int count=Math.min(frames,lastVoice+HEADROOM_END)*FRAME;
  float[] result=Arrays.copyOf(samples,count);
  Arrays.fill(samples,0,frames*FRAME,0f);
  Arrays.fill(pre,(short)0);
  nextPre=preCount=frames=consecutive=lastVoice=0;
  return result;
 }
}

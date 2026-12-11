package ru.nanospora.evashadow2;
/** 20 ms frames, a short voiced run to start, and a trailing pause only in tap mode. */
final class SpeechPause {
 static final int FRAME=320;
 static final int HARD_SECONDS=20;
 private static final long MIN_POWER=18500;
 private static final int FIRST_TIMEOUT=200, TRAIL=60;
 private int frames,consecutive,lastVoice;
 private boolean spoken;
 void observe(short[] pcm,int n){
  if(n<=0)return;
  long power=0;
  for(int i=0;i<n;i++)power+=(long)pcm[i]*pcm[i];
  frames++;
  if(power/n>=MIN_POWER){
   if(++consecutive>=3)spoken=true;
   if(spoken)lastVoice=frames;
  }else consecutive=0;
 }
 boolean hasSpeech(){return spoken;}
 boolean shouldStop(boolean auto){return auto&&(spoken?frames-lastVoice>=TRAIL:frames>=FIRST_TIMEOUT);}
}


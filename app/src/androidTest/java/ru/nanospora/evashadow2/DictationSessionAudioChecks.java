package ru.nanospora.evashadow2;

import java.util.Arrays;

/** Standalone synthetic PCM checks; no device microphone or recognition model required. */
final class DictationSessionAudioChecks {
 public static void main(String[] args){run();System.out.println("PASS: segmentation, no speech, pause continuation, release tail, hard bound");}
 static void run(){
  var audio=new DictationSessionAudio();
  short[] quiet=new short[DictationSessionAudio.FRAME];
  short[] voice=quiet.clone();
  Arrays.fill(voice,(short)1800);
  for(int n=0;n<100;n++) check(audio.push(quiet)==null);
  audio.push(voice);audio.push(voice);
  check(audio.finish()==null&&!audio.hasSpeech());
  audio.push(quiet);
  for(int n=0;n<22;n++)check(audio.push(voice)==null);
  float[] first=null;
  for(int n=0;n<50;n++){
   float[] piece=audio.push(quiet);
   if(piece!=null){check(first==null);first=piece;}
  }
  check(first!=null&&first.length>22*DictationSessionAudio.FRAME);
  check(first.length<(22+48)*DictationSessionAudio.FRAME);
  check(audio.hasSpeech());
  for(int n=0;n<8;n++)check(audio.push(voice)==null);
  float[] release=audio.finish();
  check(release!=null&&release.length>=8*DictationSessionAudio.FRAME);
  check(audio.finish()==null);
  audio.clear();
  check(!audio.hasSpeech());
  float[] longSegment=null;
  for(int n=0;n<705;n++){
   float[] piece=audio.push(voice);
   if(piece!=null){check(longSegment==null);longSegment=piece;}
  }
  check(longSegment!=null&&longSegment.length==700*DictationSessionAudio.FRAME);
  check(audio.finish()!=null);
 }
 private static void check(boolean condition){if(!condition)throw new AssertionError();}
}

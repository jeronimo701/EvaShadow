package ru.nanospora.evashadow2;

import java.util.Arrays;

final class MicEnvelopeChecks {
 public static void main(String[] args){run();System.out.println("MicEnvelope checks passed");}
 static void run(){
  short[] frame=new short[320];
  if(MicEnvelope.pack(frame,320)!=0||MicEnvelope.pack(frame,0)!=0)
   throw new AssertionError("Silence produced nonzero level");
  Arrays.fill(frame,(short)80);
  if(MicEnvelope.pack(frame,320)!=0)throw new AssertionError("Noise floor not rejected");
  Arrays.fill(frame,(short)0);
  Arrays.fill(frame,80,120,(short)-4500);
  long frame1=MicEnvelope.pack(frame,320);
  float middle=MicEnvelope.read(frame1,2);
  if(middle<.55f||middle>.80f||MicEnvelope.read(frame1,1)!=0||MicEnvelope.read(frame1,3)!=0)
   throw new AssertionError("Waveform subdivisions not conserved");
  Arrays.fill(frame,80,120,Short.MIN_VALUE);
  long clipped=MicEnvelope.pack(frame,320);
  if(MicEnvelope.read(clipped,2)!=1f)throw new AssertionError("Clip not bounded");
  long partial=MicEnvelope.pack(frame,80);
  if(partial!=0)throw new AssertionError("Ignored samples affected level");
 }
}

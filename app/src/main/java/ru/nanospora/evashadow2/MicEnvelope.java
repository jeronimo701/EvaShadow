package ru.nanospora.evashadow2;

/** Eight sub-frame PCM amplitudes, quantized to one primitive. This is a time envelope, not FFT. */
final class MicEnvelope {
 static final int BANDS=8;
 private static final double FLOOR=0.004, SPAN=0.23;
 private MicEnvelope(){}
 static long pack(short[] pcm,int count){
  int n=Math.max(0,Math.min(count,pcm.length));
  if(n==0)return 0L;
  long out=0;
  for(int b=0;b<BANDS;b++){
   int lo=b*n/BANDS,hi=(b+1)*n/BANDS;
   if(hi<=lo)continue;
   long sum=0;
   for(int i=lo;i<hi;i++)sum+=(long)pcm[i]*pcm[i];
   double rms=Math.sqrt(sum/(double)(hi-lo))/32768.0;
   double scaled=Math.min(1,Math.max(0,(rms-FLOOR)/SPAN));
   int amplitude=(int)Math.round(Math.pow(scaled,.72)*255);
   out|=((long)amplitude)<<(b*8);
  }
  return out;
 }
 static float read(long packed,int band){return ((packed>>>(band*8))&255L)/255f;}
}

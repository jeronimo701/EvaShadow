package ru.nanospora.evashadow2;

final class DictationDeliveryChecks {
 static void run(){
  var manual=DictationStopPolicy.defaults();
  var pause=new DictationStopPolicy(DictationStopPolicy.Mode.PAUSE,3,30);
  var timer=new DictationStopPolicy(DictationStopPolicy.Mode.TIMER,3,30);
  boolean m=DictationDelivery.buffered(true,true);
  yes(m&&!DictationDelivery.buffered(false,true)&&!DictationDelivery.buffered(true,false));
  yes(!DictationDelivery.recoveryOnly(m,DictationDelivery.Stop.USER,false,manual.mode()));
  yes(DictationDelivery.recoveryOnly(m,DictationDelivery.Stop.NONE,false,manual.mode()));
  yes(DictationDelivery.recoveryOnly(m,DictationDelivery.Stop.RECOVERY,false,manual.mode()));
  yes(DictationDelivery.recoveryOnly(m,DictationDelivery.Stop.USER,true,manual.mode()));
  yes(!DictationDelivery.recoveryOnly(false,DictationDelivery.Stop.NONE,false,manual.mode()));
  for(var automaticMode:new DictationStopPolicy[]{pause,timer}){
   yes(!DictationDelivery.recoveryOnly(m,DictationDelivery.Stop.NONE,false,automaticMode.mode()));
   yes(DictationDelivery.recoveryOnly(m,DictationDelivery.Stop.RECOVERY,false,automaticMode.mode()));
  }
  var joined=new StringBuilder();
  DictationDelivery.append(joined,"Первая мысль.",m);
  DictationDelivery.append(joined,"Вторая мысль",m);
  DictationDelivery.append(joined,"?",m);
  DictationDelivery.append(joined,"",m);
  yes(joined.toString().equals("Первая мысль. Вторая мысль?"));
  StringBuilder automatic=new StringBuilder("первая");
  DictationDelivery.append(automatic,"?",false);
  yes(automatic.toString().equals("первая ?")); // Preserve the streaming prefix contract.
 }
 private static void yes(boolean ok){if(!ok)throw new AssertionError("Unexpected manual dictation delivery policy");}
 public static void main(String[] args){run();}
}

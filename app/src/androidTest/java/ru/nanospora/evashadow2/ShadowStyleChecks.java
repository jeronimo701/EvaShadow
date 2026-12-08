package ru.nanospora.evashadow2;

final class ShadowStyleChecks {
 static void run(android.app.Instrumentation in,android.os.Bundle notes)throws Exception{
  var context=in.getTargetContext();
  if(DictationPolish.STYLES.length!=4||DictationPolish.PLAYFUL.length!=3)throw new AssertionError("Wrong number of styles");
  String raw="\u041d\u0443 \u044f, \u0442\u0438\u043f\u0430, \u0441\u0435\u0433\u043e\u0434\u043d\u044f \u043a \u0432\u0435\u0447\u0435\u0440\u0443 \u043f\u043e\u0441\u043c\u043e\u0442\u0440\u044e \u0434\u043e\u043a\u0443\u043c\u0435\u043d\u0442, \u0442\u043e \u0435\u0441\u0442\u044c \u0433\u043b\u044f\u043d\u0443 \u0434\u043e\u043a\u0443\u043c\u0435\u043d\u0442, \u0438 \u0441\u043a\u0430\u0436\u0443, \u0447\u0442\u043e \u0438\u0441\u043f\u0440\u0430\u0432\u0438\u0442\u044c.";
  var modes=new java.util.ArrayList<DictationPolish.Mode>();
  modes.add(DictationPolish.Mode.GRAMMAR);
  modes.addAll(java.util.Arrays.asList(DictationPolish.STYLES));
  modes.addAll(java.util.Arrays.asList(DictationPolish.PLAYFUL));
  var observed=new java.util.HashSet<String>();
  int changed=0;
  for(var mode:modes){
   var finished=new java.util.concurrent.CountDownLatch(1);
   String[] output={null};
   in.runOnMainSync(()->{
    if(!DictationPolish.start(context,mode,raw,x->{output[0]=x;finished.countDown();},true))
     throw new AssertionError("Could not start style "+mode);
   });
   if(!finished.await(22,java.util.concurrent.TimeUnit.SECONDS)||output[0]==null||output[0].isBlank())
    throw new AssertionError("No safe output from "+mode);
   if(DictationPolish.playful(mode)&&(!output[0].contains("\u0434\u043e\u043a\u0443\u043c\u0435\u043d\u0442")||!output[0].contains("\u0438\u0441\u043f\u0440\u0430\u0432\u0438\u0442\u044c")||raw.equals(output[0])))
    throw new AssertionError("Playful mode changed meaning or did not change form: "+mode);
   if(!raw.equals(output[0])){changed++;observed.add(output[0]);}
   notes.putString("style_"+mode,output[0]);
   Thread.sleep(100);
  }
  if(changed<6||observed.size()<5)throw new AssertionError("Too many no-op styles "+changed+"/"+observed.size());
  notes.putString("styles_result",changed+" of "+modes.size()+" changed the same input; "+observed.size()+" distinct outputs");
 }
}

package ru.nanospora.evashadow2;

import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Rect;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Tests the real composer view hierarchy with simulated UI states, without opening the microphone. */
final class ShadowComposerChecks {
 static void run(Instrumentation i) throws Exception {
  MainActivity a=(MainActivity)i.startActivitySync(new Intent(i.getTargetContext(),MainActivity.class)
     .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  try{
   i.waitForIdleSync();
   EditText input=(EditText)field(a,"input").get(a);
   Button cancel=(Button)field(a,"cancel").get(a);
   Button send=(Button)field(a,"sendText").get(a);
   TalkButton mic=(TalkButton)field(a,"mic").get(a);
   TextView status=(TextView)field(a,"status").get(a);
   Field confirmation=field(a,"whisperConfirm");
   Method refresh=method(a,"updateSendAction");
   require(input.isShown()&&!input.hasFocus(),"Input should be visible and initially unfocused");
   require((input.getImeOptions()&EditorInfo.IME_MASK_ACTION)==EditorInfo.IME_ACTION_SEND,"IME send missing");
   require(cancel.getVisibility()==View.INVISIBLE&&cancel.getHeight()>0,"Cancel does not reserve layout space");
   require(mic.getWidth()==mic.getHeight()&&mic.getWidth()>0,"Mic not square");
   require(position(mic).left>=position(input).right,"Mic not to the right of input");
   Rect initial=position(mic);
   i.runOnMainSync(()->{
    mic.recording(()->-1L);cancel.setVisibility(View.VISIBLE);
    status.setText("Запись идёт.\nЭтот текст намеренно высокий: он не должен сдвигать нижний микрофон.\nЕщё одна строка.");
   });
   awaitLayoutFrames(i,mic);
   require(initial.equals(position(mic)),"Recording moved mic from "+initial+" to "+position(mic));
   i.runOnMainSync(mic::processing);i.waitForIdleSync();
   require(initial.equals(position(mic)),"Processing moved mic");
   i.runOnMainSync(()->{mic.idle();cancel.setVisibility(View.INVISIBLE);});
   i.waitForIdleSync();
   require(initial.equals(position(mic)),"Idle return moved mic");
   if(send.isShown()){
    i.runOnMainSync(()->{
     try{
      confirmation.setBoolean(a,true);input.setText("который час");refresh.invoke(a);
     }catch(ReflectiveOperationException e){throw new AssertionError(e);}
     require(send.isEnabled()&&"Подтвердить распознанную команду".contentEquals(send.getContentDescription()),"Whisper confirmation unavailable");
     send.performClick();
     require(!input.hasFocus(),"Send should not focus the editor");
    });
    require(!confirmation.getBoolean(a),"Whisper confirmation not cleared after explicit send");
   }
   Field mode=field(a,"flexMode");
   Object prev=mode.get(a);
   Method lay=method(a,"applyFlexLayout");
   i.runOnMainSync(()->{
    try{mode.set(a,ShadowFlex.Mode.HORIZONTAL);lay.invoke(a);}
    catch(ReflectiveOperationException e){throw new AssertionError(e);}
   });
   i.waitForIdleSync();
   require(input.isShown()&&mic.isShown(),"Flex dock lost composer");
   Rect flex=position(mic);
   i.runOnMainSync(()->{mic.recording(()->0L);cancel.setVisibility(View.VISIBLE);});awaitLayoutFrames(i,mic);
   require(flex.equals(position(mic)),"Flex recording moved mic");
   i.runOnMainSync(()->{mic.idle();cancel.setVisibility(View.INVISIBLE);try{mode.set(a,prev);}catch(IllegalAccessException e){throw new AssertionError(e);}});
  }finally{i.runOnMainSync(a::finish);}
 }
 private static void awaitLayoutFrames(Instrumentation i,View view)throws Exception{
  var observed=new java.util.concurrent.CountDownLatch(1);
  i.runOnMainSync(()->view.postOnAnimation(()->view.postOnAnimation(observed::countDown)));
  if(!observed.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("No frames for mic animation");
 }
 private static Rect position(View v){
  int[] p=new int[2];v.getLocationOnScreen(p);return new Rect(p[0],p[1],p[0]+v.getWidth(),p[1]+v.getHeight());
 }
 private static Field field(MainActivity a,String name)throws Exception{Field f=a.getClass().getDeclaredField(name);f.setAccessible(true);return f;}
 private static Method method(MainActivity a,String name)throws Exception{Method m=a.getClass().getDeclaredMethod(name);m.setAccessible(true);return m;}
 private static void require(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

package ru.nanospora.evashadow2;

import android.content.Context;
import android.view.View;
import android.widget.FrameLayout;

/** Original local Fairy rendering, seeded once from pre-separation appearance. */
final class ShadowAvatar extends FrameLayout {
 private final boolean animated;
 private FairyFace original;
 private DictationFairyGlyph spirit;
 private int selected=-1, ink, brightness;
 private boolean requestedAwake,requestedListening,running;

 ShadowAvatar(Context c,boolean animated){
  super(c);
  this.animated=animated;
  setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  refresh();
 }
 @Override protected void onAttachedToWindow(){
  super.onAttachedToWindow();
  refresh();sync();
 }
 @Override protected void onDetachedFromWindow(){
  stopAnimation();
  super.onDetachedFromWindow();
 }
 @Override public void onVisibilityAggregated(boolean visible){
  super.onVisibilityAggregated(visible);
  if(visible)sync();else stopAnimation();
 }
 void awake(boolean value){requestedAwake=value;sync();}
 void listening(boolean value){requestedListening=value;sync();}
 void happy(){if(running&&selected==DictationFairyGlyph.CLASSIC&&original!=null)original.happy();}
 int selectedSkin(){return selected;}

 private void refresh(){
  int next=ShadowIdentity.legacyFairySkin(getContext());
  DictationAppearance.Settings s=ShadowIdentity.legacyFairyColors(getContext());
  if(next==selected&&s.ink()==ink&&s.brightness()==brightness)return;
  if(next!=selected)stopAnimation();
  selected=next;ink=s.ink();brightness=s.brightness();
  if(next==DictationFairyGlyph.CLASSIC){
   if(spirit!=null)spirit.setVisibility(View.GONE);
   if(original==null){original=new FairyFace(getContext());addView(original,match());}
   original.setRenderEffect(s.faceEffect());original.setVisibility(View.VISIBLE);
  }else{
   if(original!=null)original.setVisibility(View.GONE);
   if(spirit==null){spirit=new DictationFairyGlyph(getContext());addView(spirit,match());}
   spirit.style(s,next);spirit.setVisibility(View.VISIBLE);
  }
  sync();
 }
 private static FrameLayout.LayoutParams match(){return new FrameLayout.LayoutParams(-1,-1);}
 private void stopAnimation(){
  if(!running)return;
  if(original!=null)original.awake(false);
  if(spirit!=null){spirit.listening(false);spirit.awake(false);}
  running=false;
 }
 private void sync(){
  if(!animated||!requestedAwake||!isAttachedToWindow()||getWindowVisibility()!=View.VISIBLE||!isShown()){
   stopAnimation();return;
  }
  if(selected==DictationFairyGlyph.CLASSIC&&original!=null){
   if(!running)original.awake(true);
   original.listening(requestedListening);
  }else if(spirit!=null){
   if(!running)spirit.awake(true);
   spirit.listening(requestedListening);
  }
  running=true;
 }
}

package ru.nanospora.evashadow2;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.FrameLayout;

/** In-process widget serialization/render checks; pages do not tap or open launcher actions. */
final class ShadowWidgetChecks {
 static void run(Context c){
  if((ShadowWidget.panelColor(0)>>>24)!=255||(ShadowWidget.panelColor(100)>>>24)!=0||
     (ShadowWidget.panelColor(50)>>>24)!=128)throw new AssertionError("Invalid widget transparency");
  if(ShadowWidget.effectiveAvatar(c,-1)!=DictationAppearance.skin(c)||
     ShadowWidget.effectiveAvatar(c,1)!=1||
     ShadowWidget.effectiveAvatar(c,Integer.MAX_VALUE)!=DictationFairyGlyph.CLASSIC)throw new AssertionError("Invalid widget skin");
  Bitmap classic=ShadowWidget.renderAvatar(c,DictationFairyGlyph.CLASSIC),retro=ShadowWidget.renderAvatar(c,1);
  var dark=new DictationAppearance.Settings(DictationAppearance.DEFAULT_COLOR,65,100,54,1,0,false);
  Bitmap shaded=ShadowWidget.renderAvatar(c,DictationFairyGlyph.CLASSIC,dark);
  try{
   if(shaded.sameAs(classic))throw new AssertionError("Classic bitmap ignored selected brightness");
   if(classic.sameAs(retro)||classic.getWidth()!=128||retro.getHeight()!=128)
    throw new AssertionError("Widget avatar does not reflect custom skin");
   boolean painted=false;
   for(int k=0;k<retro.getWidth()&&!painted;k++)painted=retro.getPixel(k,retro.getHeight()/2)!=0;
   if(!painted)throw new AssertionError("Widget glyph empty");
  }finally{classic.recycle();retro.recycle();shaded.recycle();}
  for(int layout:new int[]{R.layout.shadow_widget,R.layout.shadow_widget_wide,R.layout.shadow_widget_tall}){
   var opts=new WidgetPreferences.Options(50,1,WidgetPreferences.DICTATION);
   View view=ShadowWidget.buildViews(c,77_101,layout,opts).apply(c,new FrameLayout(c));
   if(!(view.getBackground() instanceof ColorDrawable paint)||paint.getColor()!=ShadowWidget.panelColor(50))
    throw new AssertionError("Host did not apply opacity");
   check(view,R.id.shadow_widget_primary,"Открыть диктовку");
   if(layout!=R.layout.shadow_widget){
    check(view,R.id.shadow_widget_assistant,"Открыть помощника");
    check(view,R.id.shadow_widget_dictation,"Открыть диктовку");
    check(view,R.id.shadow_widget_settings,"Настроить этот виджет");
   }
  }
 }
 private static void check(View root,int id,String label){
  View v=root.findViewById(id);
  if(v==null||!label.contentEquals(v.getContentDescription())||!v.hasOnClickListeners())
    throw new AssertionError("Missing quick action: "+label);
 }
}

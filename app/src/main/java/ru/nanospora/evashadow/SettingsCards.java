package ru.nanospora.evashadow;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.*;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;

/** Native cards: a standard accessible button, no images or framework dependency. */
final class SettingsCards {
 enum Icon { TYPE, COMMAND, MODEL, SOUND, FAIRY, DEVICE }
 private static final int[] TINT={0xffdcc1ff,0xffb3ddff,0xffa8e5d9,0xffffc4df,0xffd3c7ff,0xffffd3ab};
 static Button card(Context c, String title, String hint, Icon icon, Runnable action){
  Button b=new Button(c);
  b.setAllCaps(false);b.setStateListAnimator(null);b.setMinWidth(0);b.setMinimumWidth(0);
  b.setMinHeight(0);b.setMinimumHeight(dp(c,icon==null?58:105));
  b.setPadding(dp(c,12),dp(c,9),dp(c,12),dp(c,9));
  b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
  b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},
   new int[]{MainActivity.MUTED,MainActivity.FG}));
  b.setTextSize(15);b.setFontFeatureSettings("kern");
  GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
   icon==null?new int[]{0xff30243f,0xff291f37}:new int[]{0xff34264b,0xff251e36});
  surface.setCornerRadius(dp(c,16));surface.setStroke(dp(c,1),icon==null?0xff453654:0xff594471);
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33dbc2ff),surface,null));
  if(icon!=null){
   Glyph g=new Glyph(icon);
   int size=dp(c,32);g.setBounds(0,0,size,size);
   b.setCompoundDrawablesRelative(null,g,null,null);
   b.setCompoundDrawablePadding(dp(c,5));
  }
  if(hint==null)b.setText(title);
  else {
   SpannableString text=new SpannableString(title+"\n"+hint);
   text.setSpan(new StyleSpan(Typeface.BOLD),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
   text.setSpan(new RelativeSizeSpan(.84f),title.length()+1,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
   text.setSpan(new ForegroundColorSpan(MainActivity.MUTED),title.length()+1,text.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
   b.setText(text);
  }
  b.setOnClickListener(v->action.run());
  return b;
 }
 static int dp(Context c,int value){return Math.round(c.getResources().getDisplayMetrics().density*value);}
 static final class Row extends LinearLayout {
  Row(Context c, View... cells){super(c);for(View v:cells)addView(v,new LayoutParams(0,-1,1));}
  @Override protected void onMeasure(int width,int height){
   int gap=dp(getContext(),9);
   boolean one=MeasureSpec.getSize(width)<dp(getContext(),(int)(276*Math.max(1,getResources().getConfiguration().fontScale)));
   setOrientation(one?VERTICAL:HORIZONTAL);
   int n=0, count=0;
   for(int i=0;i<getChildCount();i++)if(getChildAt(i).getVisibility()!=GONE)count++;
   for(int i=0;i<getChildCount();i++){
    View child=getChildAt(i);LayoutParams lp=(LayoutParams) child.getLayoutParams();
    boolean later=child.getVisibility()!=GONE&&++n>1;
    lp.width=one||count==1?-1:0;lp.height=one||count==1?-2:-1;
    lp.weight=one||count==1?0:1;
    lp.leftMargin=!one&&later&&getLayoutDirection()!=LAYOUT_DIRECTION_RTL?gap:0;
    lp.rightMargin=!one&&later&&getLayoutDirection()==LAYOUT_DIRECTION_RTL?gap:0;
    lp.topMargin=one&&later?gap:0;
   }
   super.onMeasure(width,height);
  }
 }
 private static final class Glyph extends Drawable {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);final Icon icon;
  Glyph(Icon icon){this.icon=icon;}
  @Override public void draw(Canvas c){
   c.save();c.translate(getBounds().left,getBounds().top);
   c.scale(getBounds().width()/32f,getBounds().height()/32f);
   p.setStyle(Paint.Style.FILL);p.setColor((TINT[icon.ordinal()]&0x00ffffff)|0x28000000);
   c.drawRoundRect(0,0,32,32,10,10,p);
   p.setStyle(Paint.Style.STROKE);p.setColor(TINT[icon.ordinal()]);
   p.setStrokeWidth(1.65f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
   switch(icon){
    case TYPE -> { c.drawRoundRect(7.5f,10,24.5f,22,3,3,p);
     for(int y=14;y<=18;y+=4)for(int x=11;x<=21;x+=5)c.drawPoint(x,y,p);line(c,14,19.5f,18,19.5f); }
    case COMMAND -> { path(c,17,7,10,17,15,17,14,25,23,13,17,13,17,7); }
    case MODEL -> { c.drawRoundRect(10,10,22,22,2,2,p);c.drawRect(14,14,18,18,p);
     for(int i=13;i<=19;i+=6){line(c,i,7,i,10);line(c,i,22,i,25);line(c,7,i,10,i);line(c,22,i,25,i);} }
    case SOUND -> { path(c,8,13,12,13,16,9.5f,16,22.5f,12,19,8,19,8,13);
     c.drawArc(14,11,23,21,-55,110,false,p);c.drawArc(14,7,27,25,-45,90,false,p); }
    case FAIRY -> { path(c,16,7,18.4f,13.6f,25,16,18.4f,18.4f,16,25,13.6f,18.4f,7,16,13.6f,13.6f,16,7); }
    case DEVICE -> { c.drawRoundRect(9,7,23,25,3,3,p);line(c,13.5f,21.5f,18.5f,21.5f);line(c,9,16,23,16); }
   }
   c.restore();
  }
  private void line(Canvas c,float a,float b,float x,float y){c.drawLine(a,b,x,y,p);}
  private void path(Canvas c,float... xy){
   Path path=new Path();path.moveTo(xy[0],xy[1]);
   for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);c.drawPath(path,p);
  }
  @Override public void setAlpha(int a){}
  @Override public void setColorFilter(ColorFilter cf){}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}

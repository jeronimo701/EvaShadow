package ru.nanospora.evashadow2;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Transparent overlay material: it draws only its own tint and rim, never samples the editor. */
final class DictationGlass extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF frame = new RectF(), inner = new RectF();
    private final float corner, density, insetX, insetY;
    private final int tint, matte;
    private final boolean selected;
    private Shader body, rim, bevel;
    private int alpha=255;
    DictationGlass(float density, float radiusDp, int tint, boolean selected){
        this(density,radiusDp,tint,selected,0,0);
    }
    // Shape can be smaller without stealing space from the 48 dp touch target.
    DictationGlass(float density,float radiusDp,int tint,boolean selected,float insetDpX,float insetDpY){
        this(density,radiusDp,tint,selected,insetDpX,insetDpY,0);
    }
    DictationGlass(float density,float radiusDp,int tint,boolean selected,float insetDpX,float insetDpY,int matte){
        this.density=density;this.corner=radiusDp*density;this.tint=tint;this.selected=selected;
        this.matte=Math.max(0,Math.min(100,matte));
        insetX=insetDpX*density;insetY=insetDpY*density;
    }
    private int tone(int a){return (a<<24)|(tint&0x00ffffff);}
    private int frost(int key,int target){
        if(matte==0)return key;
        float strength=matte/100f;
        int a=Math.round(Color.alpha(key)+(target-Color.alpha(key))*strength);
        int red=Math.round(Color.red(key)+(Color.red(tint)-Color.red(key))*strength);
        int green=Math.round(Color.green(key)+(Color.green(tint)-Color.green(key))*strength);
        int blue=Math.round(Color.blue(key)+(Color.blue(tint)-Color.blue(key))*strength);
        return Color.argb(a,red,green,blue);
    }
    @Override protected void onBoundsChange(Rect bounds) {
        frame.set(bounds);frame.inset(.9f*density+insetX,.9f*density+insetY);
        inner.set(frame);inner.inset(1.8f*density,1.8f*density);
        float top=frame.top,bottom=Math.max(top+1f,frame.bottom),left=frame.left,right=Math.max(left+1f,frame.right);
        body=new LinearGradient(left,top,left,bottom,
            new int[]{frost(0x27f7efff,226),frost(tone(selected?52:18),240),
                      frost(tone(selected?28:7),242),frost(tone(selected?45:22),240),frost(0x40a995d8,226)},
            new float[]{0,.22f,.50f,.82f,1},Shader.TileMode.CLAMP);
        rim=new LinearGradient(left,top,right,bottom,
            selected?new int[]{0xfffff5ff,0xffc5ddff,0xc3e8d1ff,0xffc8a9ff,0xfff3f0ff}:
                     new int[]{0xdcffffff,0x949bc5ff,0x35e5d3ff,0xadab91ff,0x72effcff},
            new float[]{0,.24f,.57f,.88f,1},Shader.TileMode.CLAMP);
        bevel=new LinearGradient(left,bottom,right,top,0x88daceff,0x0bedf7ff,Shader.TileMode.CLAMP);
    }
    @Override public void draw(Canvas canvas){
        if(body==null||frame.width()<1||frame.height()<1)return;
        float r=Math.min(corner,frame.height()/2f);
        paint.setStyle(Paint.Style.FILL);paint.setShader(body);paint.setAlpha(alpha);
        canvas.drawRoundRect(frame,r,r,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.95f*density);paint.setShader(rim);
        canvas.drawRoundRect(frame,r,r,paint);
        if(inner.width()>1&&inner.height()>1){
            float ir=Math.max(0,r-1.8f*density);
            paint.setStrokeWidth(.65f*density);paint.setShader(bevel);
            canvas.drawRoundRect(inner,ir,ir,paint);
        }
        paint.setShader(null);
    }
    @Override public void setAlpha(int a){alpha=a;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}

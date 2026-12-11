package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;

/** Matte frosted look using compositing; no system blur or capture of the backdrop. */
final class EvaGlass {
    static final int WALL=0xff171225, WALL_LOWER=0xff211933;
    static final int PANE=0xca3d2c50,PANE_LOW=0xe027203c, RIM=0x9ca285ba;
    static final int SELECTED=0xe6543c70,TINTED=0xd245345c;
    static final int FG=0xfff6edff,MUTED=0xffc8b8d8;
    private EvaGlass(){}

    static GradientDrawable background(){
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{WALL,WALL_LOWER,0xff181428});
    }

    static GradientDrawable pane(Context c,int radius,boolean selected){
        return matte(c,radius,selected?SELECTED:PANE,selected?0xec3e304f:PANE_LOW,selected?0xffd5b9ef:RIM);
    }
    static GradientDrawable matte(Context c,int radius,int high,int low,int ring){
        GradientDrawable surface=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{high,low});
        surface.setCornerRadius(dp(c,radius));
        if(ring!=0)surface.setStroke(dp(c,1),ring);
        return surface;
    }
    static GradientDrawable liquid(Context c,int radius,boolean accent){
        return matte(c,radius,accent?0x814d386f:0x5c564465,
                accent?0x4d382956:0x322c243d,accent?0x5ec5a4e7:0x3bc3a8df);
    }
    static GradientDrawable dockFade(){
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x001a1327,0x521c152b,0xbb181223});
    }
    static RippleDrawable tile(Context c,int radius,boolean active){
        var face=matte(c,radius,active?0xb05b477f:0x8b514162,
                active?0x80413966:0x492a223e,active?0x7ed6b8ef:0x45bfa4d6);
        var sheen=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{active?0x33ecd7ff:0x24ead6fa,0x04e7cffa,0x1426193c});
        sheen.setCornerRadius(dp(c,radius));
        var layers=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{face,sheen});
        return new RippleDrawable(ColorStateList.valueOf(0x3be0c6ff),layers,null);
    }
    static RippleDrawable liquidTap(Context c,int radius){
        return new RippleDrawable(ColorStateList.valueOf(0x35efd8ff),liquid(c,radius,false),null);
    }
    static RippleDrawable tap(Context c,int radius,boolean selected){
        return new RippleDrawable(ColorStateList.valueOf(0x35efd8ff),pane(c,radius,selected),null);
    }

    static double contrastOnWall(int foreground,int translucent){
        int alpha=Color.alpha(translucent);
        int color=Color.rgb(composite(Color.red(translucent),Color.red(WALL_LOWER),alpha),
            composite(Color.green(translucent),Color.green(WALL_LOWER),alpha),
            composite(Color.blue(translucent),Color.blue(WALL_LOWER),alpha));
        return (y(foreground)+0.05)/(y(color)+0.05);
    }
    private static double y(int c){return .2126*linear(Color.red(c))+.7152*linear(Color.green(c))+.0722*linear(Color.blue(c));}
    private static double linear(int c){
        double v=c/255.0;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);
    }
    private static int composite(int a,int b,int opacity){return (a*opacity+b*(255-opacity)+127)/255;}
    private static int dp(Context c,int n){return Math.max(1,Math.round(c.getResources().getDisplayMetrics().density*n));}
}

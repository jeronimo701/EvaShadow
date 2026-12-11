package ru.nanospora.evashadow2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

/** Left-to-right, independent of the position of the listening panel. */
final class RecordingDots extends View {
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private int maxWidth = Integer.MAX_VALUE;
    private boolean active, lightInk;
    private float scale=1f;
    private long start;

    RecordingDots(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
    }

    void buttonStyle(float newScale,boolean useLightInk){
        boolean resized=scale!=newScale;boolean recolored=lightInk!=useLightInk;
        scale=newScale;lightInk=useLightInk;
        if(resized)requestLayout();
        if(resized||recolored)invalidate();
    }
    void setMaxWidth(int width) {
        if (maxWidth == width) return;
        maxWidth = width;
        requestLayout();
    }

    void active(boolean on) {
        if (active == on) return;
        active = on;
        start = SystemClock.uptimeMillis();
        invalidate();
    }

    @Override protected void onMeasure(int width, int height) {
        setMeasuredDimension(resolveSize(Math.min(maxWidth, Math.round(34*density*scale)), width),
                resolveSize(Math.round(24*density), height));
    }

    static int alpha(int dot, long elapsed, boolean animated) {
        if (!animated) return 164;
        float step = Math.max(0,elapsed)%600/200f;
        float delta = Math.abs(step-dot);
        delta = Math.min(delta,3-delta);
        return Math.round(74+181*Math.max(0,1-delta));
    }

    static float hop(int dot,long elapsed,boolean animated) {
        if(!animated)return 0;
        long phase=(Math.max(0,elapsed)+720-dot*180)%720;
        if(phase>=300)return 0;
        return (float)Math.sin(Math.PI*phase/300d);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float spacing = Math.min(8*density*scale,getWidth()/4f);
        if (spacing <= 0) return;
        boolean animate = active && isShown() && ValueAnimator.areAnimatorsEnabled();
        long elapsed = SystemClock.uptimeMillis()-start;
        boolean night=lightInk;
        for (int i=0;i<3;i++) {
            float x=getWidth()/2f+(i-1)*spacing;
            float y=getHeight()/2f-Math.min(4.2f*density*scale,getHeight()/6f)*hop(i,elapsed,animate);
            float r=Math.min(2.35f*density*scale,spacing/3f);
            int pulse=alpha(i,elapsed,animate);
            dot.setColor(night?0xff2c1940:0xfffcf5ff);
            dot.setAlpha(120+pulse/3);
            canvas.drawCircle(x,y,r+.9f*density,dot);
            dot.setColor(night?0xfffbf4ff:0xff302049);
            dot.setAlpha(Math.max(130,pulse));
            canvas.drawCircle(x,y,r,dot);
        }
        if (animate) postInvalidateOnAnimation();
    }
}
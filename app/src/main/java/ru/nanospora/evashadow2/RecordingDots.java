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
    private boolean active;
    private long start;

    RecordingDots(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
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
        setMeasuredDimension(resolveSize(Math.min(maxWidth, Math.round(34*density)), width),
                resolveSize(Math.round(24*density), height));
    }

    static int alpha(int dot, long elapsed, boolean animated) {
        if (!animated) return 164;
        float step = Math.max(0,elapsed)%600/200f;
        float delta = Math.abs(step-dot);
        delta = Math.min(delta,3-delta);
        return Math.round(74+181*Math.max(0,1-delta));
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float spacing = Math.min(8*density,getWidth()/4f);
        if (spacing <= 0) return;
        boolean animate = active && isShown() && ValueAnimator.areAnimatorsEnabled();
        long elapsed = SystemClock.uptimeMillis()-start;
        for (int i=0;i<3;i++) {
            dot.setColor(0xfff4eaff);
            dot.setAlpha(alpha(i,elapsed,animate));
            canvas.drawCircle(getWidth()/2f + (i-1)*spacing,getHeight()/2f,Math.min(2.35f*density,spacing/3f),dot);
        }
        if (animate) postInvalidateDelayed(32);
    }
}
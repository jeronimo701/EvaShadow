package ru.nanospora.evashadow2;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/** Local sprite reactions. Static avatars share the bitmap and never post animation frames. */
final class EvaChatAvatar extends View {
    enum Mood {
        READY("Феечка готова",0,0,0xffb486ee),
        LISTENING("Феечка слушает",6,1,0xff8deae4),
        THINKING("Феечка думает",0,2,0xffc4a4ff),
        WORKING("Феечка занята моделью",4,3,0xffbdb4ff),
        HAPPY("Феечка улыбается",3,1,0xfff2b7ff),
        SORRY("Феечка не смогла ответить",5,2,0xffffc0b3),
        SURPRISED("Феечка удивилась",6,2,0xffe6c9fa),
        ANNOYED("Феечка сердится понарошку",5,5,0xffffa9bb),
        STOPPED("Феечка остановилась",0,3,0xffa6a0b5);

        final String label;
        final int row,frame,color;
        Mood(String label,int row,int frame,int color){
            this.label=label;this.row=row;this.frame=frame;this.color=color;
        }
    }
    private static final int W=192,H=208;
    private static Bitmap portrait;
    private final Bitmap art;
    private final Rect source=new Rect();
    private final RectF dest=new RectF();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final boolean live;
    private Mood mood;
    private long until;
    private boolean active=true;
    private boolean visible;
    private long lastTap;
    private int taps;

    void tapped(){
        if(!live||isBusy())return;
        long now=SystemClock.uptimeMillis();
        taps=lastTap==0||now-lastTap>3800?0:taps+1;lastTap=now;
        mood(switch(taps%3){case 1->Mood.SURPRISED;case 2->Mood.ANNOYED;default->Mood.HAPPY;});
    }

    EvaChatAvatar(Context context,boolean live,Mood initial){
        super(context);
        this.live=live;this.mood=initial;
        if(portrait==null){portrait=BitmapFactory.decodeResource(getResources(),R.drawable.eva_about_portrait);}
        art=portrait;
        if(live){
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
            setContentDescription(mood.label);
        }else setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void mood(Mood next){
        if(!live||mood==next)return;
        mood=next;
        setContentDescription(next.label);
        until=(next==Mood.HAPPY||next==Mood.SORRY||next==Mood.SURPRISED||next==Mood.ANNOYED)?SystemClock.uptimeMillis()+1900:0;
        if(visible&&active)invalidate();
    }

    boolean isBusy(){return mood==Mood.LISTENING||mood==Mood.THINKING||mood==Mood.WORKING;}
    void active(boolean value){
        active=value;
        if(visible)invalidate();
    }

    @Override public void onVisibilityAggregated(boolean shown){
        super.onVisibilityAggregated(shown);
        visible=shown;
        if(shown)invalidate();
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float d=Math.min(getWidth(),getHeight());
        if(d<=0)return;
        float x=getWidth()/2f,y=getHeight()/2f;
        long now=SystemClock.uptimeMillis();
        boolean frames=live&&active&&visible&&ValueAnimator.areAnimatorsEnabled();
        Mood chosen=until!=0&&now>=until?Mood.READY:mood;
        int frame=chosen.frame;
        if(frames&&chosen==Mood.LISTENING)frame=1+(int)(now/300%2);
        if(frames&&chosen==Mood.HAPPY)frame=1+(int)(now/210%2);
        if(frames&&chosen==Mood.THINKING)frame=2+(int)(now/420%3);
        if(frames&&chosen==Mood.WORKING)frame=1+(int)(now/460%3);
        if(frames&&chosen==Mood.SURPRISED)frame=1+(int)(now/270%2);
        if(art!=null&&art.getWidth()==W*8&&art.getHeight()==H*7){
            source.set(frame*W,chosen.row*H,(frame+1)*W,(chosen.row+1)*H);
            float h=d*(live?.98f:1f),w=h*W/H;
            dest.set(x-w/2,y-h/2,x+w/2,y+h/2);
            canvas.drawBitmap(art,source,dest,paint);
        }else{
            paint.setColor(chosen.color);paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(d*.47f);paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("✦",x,y-(paint.ascent()+paint.descent())/2f,paint);
        }
        if(live&&(chosen==Mood.THINKING||chosen==Mood.WORKING)){
            float px=x+d*.26f,py=y+d*.31f;

            for(int i=0;i<3;i++){
                paint.setColor(chosen.color);
                paint.setAlpha(!frames||now/240%3==i?255:116);
                canvas.drawCircle(px+(i-1)*d*.079f,py,d*.027f,paint);
            }
            paint.setAlpha(255);
        }
        if(live&&chosen==Mood.ANNOYED){
            Paint p=paint;
            p.setColor(chosen.color);p.setStrokeWidth(Math.max(1f,d*.025f));p.setStrokeCap(Paint.Cap.ROUND);
            float a=x+d*.29f,b=y-d*.32f;
            canvas.drawLine(a-d*.065f,b-d*.035f,a,b,p);
            canvas.drawLine(a,b,a+d*.032f,b-d*.072f,p);
            canvas.drawLine(a+d*.018f,b+d*.05f,a+d*.085f,b+d*.055f,p);
            canvas.drawLine(a+d*.018f,b+d*.05f,a-d*.005f,b+d*.114f,p);
        }
        if(live&&until!=0&&now>=until){
            until=0;mood=Mood.READY;setContentDescription(mood.label);
        }
        if(frames&&(isBusy()||until!=0))postInvalidateDelayed(220);
        else if(live&&active&&visible&&until>now)postInvalidateDelayed(until-now);
    }
}

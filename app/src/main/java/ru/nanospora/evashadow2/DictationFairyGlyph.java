package ru.nanospora.evashadow2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.widget.FrameLayout;

/** A frameless, recolorable dictation icon. Animates only while recording and attached. */
final class DictationFairyGlyph extends FrameLayout {
    static final int CLASSIC=13;
    private final FairyFace classic;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path upper=new Path(),lower=new Path(),facet=new Path(),shape=new Path();
    private boolean retro, recording, awake;
    private long started;
    private int ink,brightness,skin;
    private static final int[] DEFAULT_TINTS={0xffc5a3ff,0xff86d8ff,0xffffcc6a,0xff78decc,0xffa9f2b1,0xfff09ec2,0xffc9bcff,0xff8baafd,0xffb6f0de,0xff88e0fe,0xffb798ff,0xff7cddff,0xff9de8a9,0xffc5a3ff};
    private static final String[] SKIN_LABELS={"Феечка","Ретро","Искра","Эхо","Огонёк","Ночной кот","Полумесяц","Ворон","Призрак","Пиксель","Чернильный мотылёк","НЛО","Мини-дракончик","Оригинальная феечка"};
    static int skinCount(){return DEFAULT_TINTS.length;}
    static String skinLabel(int skin){return SKIN_LABELS[skin>=0&&skin<SKIN_LABELS.length?skin:CLASSIC];}
    private Shader aura,orb,wings;

    DictationFairyGlyph(Context c){
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setWillNotDraw(false);
        classic=new FairyFace(c);
        classic.setVisibility(GONE);
        addView(classic,new LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.MATCH_PARENT));
        style(DictationAppearance.defaults(),CLASSIC);
    }
    void awake(boolean on){awake=on;syncClassic();invalidate();}
    void listening(boolean on){
        if(recording==on)return;
        recording=on;started=SystemClock.uptimeMillis();syncClassic();invalidate();
    }
    void style(DictationAppearance.Settings s,int nextSkin){
        nextSkin=Math.max(0,Math.min(nextSkin,DEFAULT_TINTS.length-1));
        int tint=s.ink()==DictationAppearance.DEFAULT_COLOR?DEFAULT_TINTS[nextSkin]:s.ink();
        if(orb!=null&&skin==nextSkin&&ink==tint&&brightness==s.brightness())return;
        skin=nextSkin;retro=skin==1;ink=tint;brightness=s.brightness();
        classic.setVisibility(skin==CLASSIC?VISIBLE:GONE);
        if(skin==CLASSIC)classic.setRenderEffect(s.faceEffect());
        syncClassic();
        int color=s.brighten(tint),pale=blend(color,Color.WHITE,0.55f);
        aura=new RadialGradient(48,56,24,new int[]{withAlpha(color,180),withAlpha(color,55),withAlpha(color,0)},
                new float[]{0,.47f,1},Shader.TileMode.CLAMP);
        orb=new RadialGradient(45,52,15,new int[]{Color.WHITE,pale,color},new float[]{0,.37f,1},Shader.TileMode.CLAMP);
        wings=new LinearGradient(10,16,48,60,new int[]{pale,withAlpha(color,160),withAlpha(color,37)},
                new float[]{0,.63f,1},Shader.TileMode.CLAMP);
        upper.reset();lower.reset();facet.reset();
        upper.moveTo(47,55);
        lower.moveTo(44,57);
        if(retro){
            upper.lineTo(26,49);upper.lineTo(11,30);upper.lineTo(7,13);
            upper.quadTo(8,10,12,12);upper.lineTo(32,26);upper.lineTo(44,43);
            lower.lineTo(26,61);lower.lineTo(20,73);lower.lineTo(35,70);
            facet.moveTo(10,15);facet.lineTo(28,33);facet.lineTo(25,47);
            facet.moveTo(28,33);facet.lineTo(43,45);
        }else{
            upper.cubicTo(18,59,11,38,10,17);
            upper.cubicTo(13,8,39,22,47,55);
            lower.cubicTo(26,58,19,70,22,75);lower.cubicTo(30,72,43,69,47,59);
            facet.moveTo(13,19);facet.quadTo(24,43,45,54);
        }
        upper.close();lower.close();invalidate();
    }
    private void syncClassic(){
        if(skin==CLASSIC&&awake){classic.awake(true);classic.listening(recording);}
        else classic.awake(false);
    }
    private void drawSpirit(Canvas c,float pulse){
        c.save();
        if(recording)c.translate(0,-2f-2.5f*pulse);
        paint.setStyle(Paint.Style.FILL);paint.setShader(orb);
        switch(skin){
            case 2: // Spark
                shape.reset();shape.moveTo(48,22);shape.quadTo(52,42,68,49);shape.quadTo(52,55,47,73);
                shape.quadTo(42,54,26,49);shape.quadTo(43,42,48,22);shape.close();
                c.drawPath(shape,paint);paint.setShader(null);paint.setColor(ink);
                c.drawCircle(66,26,3.5f,paint);c.drawCircle(29,66,2.5f,paint);break;
            case 3: // Echo
                c.drawCircle(48,54,9,paint);paint.setShader(null);paint.setColor(ink);
                paint.setStrokeWidth(4);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStyle(Paint.Style.STROKE);
                for(int i=0;i<2;i++){
                    float a=17+8*i;c.drawArc(48-a,54-a,48+a,54+a,-49,98,false,paint);
                    c.drawArc(48-a,54-a,48+a,54+a,131,98,false,paint);
                } break;
            case 4: // Wisp
                shape.reset();shape.moveTo(50,22);shape.cubicTo(62,43,72,45,66,61);
                shape.cubicTo(63,72,50,77,38,68);shape.cubicTo(24,57,33,43,42,41);
                shape.cubicTo(43,53,49,50,49,42);shape.cubicTo(50,33,47,31,50,22);shape.close();
                c.drawPath(shape,paint);break;
            case 5: // Night cat
                shape.reset();shape.moveTo(28,28);shape.lineTo(40,37);shape.quadTo(48,34,56,37);
                shape.lineTo(68,28);shape.lineTo(68,46);shape.quadTo(80,69,49,72);
                shape.quadTo(17,70,28,46);shape.close();c.drawPath(shape,paint);
                paint.setShader(null);paint.setColor(0xff312641);c.drawOval(36,51,43,58,paint);c.drawOval(53,51,60,58,paint);break;
            case 6: // Crescent
                shape.reset();shape.moveTo(54,26);shape.cubicTo(18,19,15,73,48,74);
                shape.cubicTo(58,75,67,70,71,62);shape.cubicTo(47,73,34,38,54,26);
                shape.close();c.drawPath(shape,paint);paint.setShader(null);paint.setColor(ink);
                c.drawCircle(65,39,4,paint);break;
            case 7: // Raven
                shape.reset();shape.moveTo(21,66);shape.lineTo(36,50);shape.lineTo(24,29);
                shape.quadTo(50,31,53,44);shape.quadTo(62,32,72,43);shape.lineTo(80,50);
                shape.lineTo(68,52);shape.quadTo(62,69,35,68);shape.lineTo(24,72);shape.close();
                c.drawPath(shape,paint);paint.setShader(null);paint.setColor(0xff251c34);c.drawCircle(66,44,2.4f,paint);break;
            case 8: // Ghost
                shape.reset();shape.moveTo(27,71);shape.lineTo(27,49);shape.cubicTo(27,19,69,19,69,49);
                shape.lineTo(69,71);shape.quadTo(63,76,58,67);shape.quadTo(52,76,47,69);
                shape.quadTo(40,76,36,68);shape.quadTo(33,74,27,71);shape.close();
                c.drawPath(shape,paint);paint.setShader(null);paint.setColor(0xff322541);
                c.drawOval(37,44,44,54,paint);c.drawOval(52,44,59,54,paint);break;
            case 9: // Pixel
                c.drawRect(37,24,59,30,paint);c.drawRect(31,30,65,37,paint);c.drawRect(25,37,71,63,paint);
                c.drawRect(31,63,65,69,paint);c.drawRect(37,69,59,75,paint);
                paint.setShader(null);paint.setColor(0xff332347);
                c.drawRect(35,45,43,54,paint);c.drawRect(53,45,61,54,paint);break;
            case 10:drawMoth(c,pulse);break;
            case 11:drawSaucer(c,pulse);break;
            case 12:drawDragon(c,pulse);break;
            default:break;
        }
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);c.restore();
    }

    private void drawMoth(Canvas c,float pulse){
        int rim=blend(ink,Color.WHITE,.46f);
        paint.setShader(null);
        for(int side=1;side>=-1;side-=2){
            c.save();c.scale(side*(recording?.82f+.17f*pulse:.79f),1,48,50);
            shape.reset();shape.moveTo(49,51);
            shape.cubicTo(33,42,17,25,9,28);shape.cubicTo(8,39,18,56,27,58);
            shape.cubicTo(21,64,24,73,31,74);shape.cubicTo(41,73,47,64,49,51);shape.close();
            paint.setColor(blend(0xff22192e,ink,.24f));c.drawPath(shape,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3f);paint.setColor(rim);c.drawPath(shape,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(withAlpha(rim,160));c.drawOval(23,42,33,50,paint);
            c.drawCircle(34,62,3,paint);c.restore();
        }
        paint.setColor(0xff282035);c.drawOval(43,38,53,72,paint);
        paint.setColor(rim);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(2.5f);
        c.drawLine(48,43,42,31,paint);c.drawLine(48,43,54,31,paint);paint.setStyle(Paint.Style.FILL);
        c.drawCircle(48,45,4,paint);
    }
    private void drawSaucer(Canvas c,float pulse){
        paint.setShader(null);
        if(recording){
            float half=18+4*pulse;
            shape.reset();shape.moveTo(40,54);shape.lineTo(56,54);
            shape.lineTo(48+half,81);shape.lineTo(48-half,81);shape.close();
            paint.setColor(withAlpha(ink,160));c.drawPath(shape,paint);
            paint.setColor(blend(ink,Color.WHITE,.4f));c.drawOval(48-half,78,48+half,83,paint);
        }
        paint.setColor(0xff28314c);c.drawOval(13,44,83,65,paint);
        paint.setColor(blend(0xff34405d,ink,.68f));c.drawOval(15,42,81,59,paint);
        paint.setColor(blend(ink,Color.WHITE,.52f));c.drawOval(31,27,65,55,paint);
        paint.setColor(0xff28314c);c.drawOval(36,32,60,49,paint);
        paint.setColor(ink);c.drawOval(39,35,52,40,paint);
        paint.setColor(blend(ink,Color.WHITE,.6f));
        for(int i=0;i<3;i++)c.drawCircle(33+15*i,55,2.8f,paint);
    }
    private void drawDragon(Canvas c,float pulse){
        paint.setShader(null);
        shape.reset();shape.moveTo(22,66);shape.quadTo(18,54,25,44);
        shape.lineTo(21,28);shape.quadTo(29,23,35,39);
        shape.lineTo(39,37);shape.lineTo(39,23);shape.quadTo(48,23,50,39);
        shape.quadTo(61,40,65,49);shape.lineTo(75,50);shape.quadTo(81,52,77,59);
        shape.lineTo(72,63);shape.quadTo(69,74,53,75);shape.lineTo(35,74);shape.close();
        paint.setColor(blend(0xff273444,ink,.68f));c.drawPath(shape,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2.5f);
        paint.setColor(blend(ink,Color.WHITE,.43f));c.drawPath(shape,paint);
        paint.setStyle(Paint.Style.FILL);c.drawOval(36,60,63,72,paint);
        paint.setColor(0xff26304a);c.drawOval(53,44,59,52,paint);c.drawCircle(72,54,2.25f,paint);
        paint.setColor(0xff3c3550);c.drawRoundRect(63,59,77,63,2,2,paint);
        if(recording){
            float x=84+3*pulse;
            paint.setColor(0xffffc875);c.drawCircle(x,60,3.5f,paint);
            paint.setColor(0xffffe6aa);c.drawCircle(x+4,51-3*pulse,2.9f,paint);
            c.drawCircle(x+3,67+3*pulse,2.5f,paint);
        }
    }

    @Override protected void dispatchDraw(Canvas c){
        super.dispatchDraw(c);
        if(skin!=CLASSIC||!recording)return;
        float size=Math.min(getWidth(),getHeight());
        if(size<=0)return;
        c.save();c.translate((getWidth()-size)/2f,(getHeight()-size)/2f);c.scale(size/96f,size/96f);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
        paint.setColor(blend(ink,Color.WHITE,.40f));
        for(int i=0;i<3;i++){
            float x=70f+7f*i;
            c.drawRoundRect(x,90f-(7f+i*4f),x+4f,90f,2f,2f,paint);
        }
        c.restore();
    }
    private static int withAlpha(int c,int a){return (c&0xffffff)|(a<<24);}
    private static int blend(int a,int b,float p){
        return Color.rgb(Math.round(Color.red(a)*(1-p)+Color.red(b)*p),
            Math.round(Color.green(a)*(1-p)+Color.green(b)*p),
            Math.round(Color.blue(a)*(1-p)+Color.blue(b)*p));
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(skin==CLASSIC)return;
        float size=Math.min(getWidth(),getHeight());
        if(size<=0)return;
        c.save();c.translate((getWidth()-size)/2f,(getHeight()-size)/2f);c.scale(size/96f,size/96f);
        double phase=(SystemClock.uptimeMillis()-started)*Math.PI*2/340.0;
        boolean animate=recording&&awake&&android.animation.ValueAnimator.areAnimatorsEnabled();
        float pulse=animate?(float)Math.sin(phase):0f;
        paint.setShader(aura);c.drawCircle(48,56,recording?23:19,paint);
        if(skin>1)drawSpirit(c,pulse); else {
        float spread=recording?.90f+.10f*pulse:(retro?.84f:.70f);
        for(int sign=1;sign>=-1;sign-=2){
            c.save();c.scale(sign*spread,1f,48,56);
            paint.setShader(wings);paint.setStyle(Paint.Style.FILL);
            c.drawPath(upper,paint);c.drawPath(lower,paint);
            paint.setShader(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f);
            paint.setColor(withAlpha(blend(ink,Color.WHITE,.63f),180));
            c.drawPath(upper,paint);c.drawPath(lower,paint);
            paint.setColor(withAlpha(Color.WHITE,80));c.drawPath(facet,paint);
            paint.setStyle(Paint.Style.FILL);c.restore();
        }
        paint.setShader(orb);c.drawCircle(48,56,recording?12:10.7f,paint);paint.setShader(null);
        }
        if(recording){
            paint.setColor(blend(ink,Color.WHITE,.40f));
            for(int i=0;i<3;i++){
                float h=9f+4f*i+(animate?3f*(float)Math.sin(phase+i):0f);
                float x=65f+8.2f*i;
                c.drawRoundRect(x,86f-h,x+5.3f,86f,2.65f,2.65f,paint);
            }
        }
        c.restore();
        if(animate&&isShown())postInvalidateOnAnimation();
    }
}

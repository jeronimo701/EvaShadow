package ru.nanospora.evashadow2;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Decorates the existing screen without moving its editor, messages or voice state. */
final class ShadowDeck extends FrameLayout {
    private final boolean chat;
    private final LinearLayout header;
    private final View page;
    private final FrameLayout card, stack;
    private final Edge edge;
    private boolean navigation=true;
    private android.animation.ValueAnimator tabAnimator;
    private boolean tabLeaving, handingOff, sceneMoving;
    private final Paint headerShadow=new Paint(Paint.ANTI_ALIAS_FLAG);
    {
        headerShadow.setShader(new android.graphics.RadialGradient(0,0,1,
            new int[]{0xbe070311,0x9c080414,0x51090517,0x00090517},
            new float[]{0f,.54f,.82f,1f},Shader.TileMode.CLAMP));
    }

    ShadowDeck(Activity a,boolean chat,LinearLayout header,View page,Runnable openOther){
        super(a);
        this.chat=chat;this.header=header;this.page=page;
        setBackground(new Wallpaper(a,false,false));
        setWillNotDraw(false);
        setClipChildren(false);
        setClipToPadding(false);
        header.setBackground(EvaGlass.matte(a,29,0xf055456c,0xe5322a47,0x88d4bce9));
        header.setElevation(dp(13));
        header.setOutlineAmbientShadowColor(0xff11071c);
        header.setOutlineSpotShadowColor(0xff0b0417);
        header.setPadding(dp(15),dp(4),dp(5),dp(4));
        header.setMinimumHeight(dp(56));
        for(int i=0;i<header.getChildCount();i++){
            if(header.getChildAt(i) instanceof TextView t && !(t instanceof Button)){
                t.setMaxLines(1);t.setEllipsize(TextUtils.TruncateAt.END);
            }
        }
        stack=new FrameLayout(a);
        stack.setClipChildren(false);stack.setClipToPadding(false);
        addView(stack,new FrameLayout.LayoutParams(-1,-1));
        edge=new Edge(a);
        float r=dp(25);
        var rear=EvaGlass.matte(a,0,0xde473550,0xe8201a32,0x67aa91c4);
        // Only the outer edge is rounded. The flat half extends below the front
        // card, so neither of its inside corners can appear at the seam.
        rear.setCornerRadii(chat?new float[]{r,r,0,0,0,0,r,r}:new float[]{0,0,r,r,r,r,0,0});
        edge.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x46e7c9ff),rear,null));
        edge.setOnClickListener(v->openOther.run());
        edge.setFocusable(true);
        stack.addView(edge,new FrameLayout.LayoutParams(0,0));
        card=new FrameLayout(a);
        card.setBackground(new LayerDrawable(new Drawable[]{
            new Wallpaper(a,chat,true),EvaGlass.matte(a,24,0x003c3250,0x060e0c20,0x66b59bcf)}));
        card.setOutlineProvider(new android.view.ViewOutlineProvider(){
            @Override public void getOutline(View v,android.graphics.Outline o){
                o.setRoundRect(0,0,v.getWidth(),v.getHeight(),dp(24));
            }
        });
        card.setClipToOutline(true);
        card.setElevation(dp(8));
        card.setOutlineAmbientShadowColor(0xff140820);
        card.setOutlineSpotShadowColor(0xff0b0517);
        page.setBackground(null);
        card.addView(page,new FrameLayout.LayoutParams(-1,-1));
        stack.addView(card,new FrameLayout.LayoutParams(0,0));
        addView(header,new FrameLayout.LayoutParams(0,0));
        layoutDeck();
        refreshName();
    }
    private int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    void refreshName(){
        edge.text=chat?ShadowIdentity.assistantName(getContext()):"Чат";
        edge.setContentDescription("Открыть: "+edge.text);
        edge.pen.setTypeface(AppTypography.medium(getContext()));
        edge.invalidate();
    }
    void setNavigationVisible(boolean show){
        if(navigation==show)return;
        resetTab();
        navigation=show;
        edge.setVisibility(show?VISIBLE:GONE);header.setVisibility(show?VISIBLE:GONE);
        layoutDeck();
    }
    private void resetTab(){
        if(tabAnimator!=null){tabAnimator.removeAllListeners();tabAnimator.cancel();tabAnimator=null;}
        card.setAlpha(1);card.setTranslationX(0);card.setTranslationY(0);
        card.setScaleX(1);card.setScaleY(1);
        edge.setTranslationX(0);edge.setAlpha(1);edge.setScaleX(1);edge.setScaleY(1);
        stack.setRotationY(0);stack.setTranslationY(0);stack.setAlpha(1);stack.setScaleX(1);stack.setScaleY(1);
        header.setAlpha(1);header.setTranslationY(0);tabLeaving=false;handingOff=false;sceneMoving=false;
    }
    void resetMotion(){resetTab();}
    void resumeMotion(){if(handingOff)resetTab();}
    void pauseMotion(){if(!handingOff)resetTab();}
    boolean changingScene(){return sceneMoving||tabLeaving;}
    void exitTab(ShadowTabs.Motion motion,boolean towardChat,boolean swipe,Runnable launch){
        if(tabLeaving)return;
        if(!navigation||!isShown()){launch.run();return;}
        resetTab();
        tabLeaving=true;
        int side=towardChat?1:-1;


        tabAnimator=android.animation.ValueAnimator.ofFloat(0,1);
        tabAnimator.setDuration(ShadowTabs.duration(getContext(),motion.isFlip()?270:motion==ShadowTabs.Motion.EDGE?195:170));
        tabAnimator.setInterpolator(motion.isFlip()?
                new android.view.animation.PathInterpolator(.40f,0,.70f,.62f):ShadowTabs.curve());
        tabAnimator.addUpdateListener(a->{
            float t=(float)a.getAnimatedValue();
            if(motion.isFlip()){flipFrame(ShadowTabs.flipDirection(towardChat,swipe),t);return;}
            header.setAlpha(1-.90f*t);edge.setAlpha(1-.93f*t);
            card.setAlpha(1-.94f*t);
            if(motion==ShadowTabs.Motion.EDGE){
                edge.setTranslationX(-side*dp(5)*t);
                card.setTranslationX(-side*dp(20)*t);
                card.setScaleX(1-.018f*t);card.setScaleY(1-.029f*t);
            }else if(motion==ShadowTabs.Motion.DESKTOPS){
                card.setTranslationX(-side*card.getWidth()*.24f*t);
            }else{
                card.setScaleX(1-.031f*t);card.setScaleY(1-.031f*t);
            }
        });
        tabAnimator.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){tabAnimator=null;handingOff=true;launch.run();}
        });
        tabAnimator.start();
    }
    void enterTab(boolean swipe){
        resetTab();
        if(!navigation||!android.animation.ValueAnimator.areAnimatorsEnabled())return;
        var form=ShadowTabs.motion(getContext());
        card.setAlpha(0);edge.setAlpha(form.isFlip()?0:.07f);
        header.setAlpha(form.isFlip()?1:.10f);
        getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
            @Override public boolean onPreDraw(){
                getViewTreeObserver().removeOnPreDrawListener(this);
                if(!navigation||tabLeaving||card.getAlpha()!=0)return true;
                if(card.getWidth()==0){resetTab();return true;}
                startEntry(form,swipe);
                return true;
            }
        });
    }
    private void startEntry(ShadowTabs.Motion form,boolean swipe){
        final int side=chat?1:-1, width=card.getWidth();



        java.util.function.Consumer<Float> frame=t->{
            float rest=1-t;
            if(form.isFlip()){
                card.setAlpha(1);edge.setAlpha(1);flipFrame(-ShadowTabs.flipDirection(chat,swipe),rest);return;
            }
            card.setAlpha(.06f+.94f*t);edge.setAlpha(.07f+.93f*t);header.setAlpha(.10f+.90f*t);
            if(form==ShadowTabs.Motion.EDGE){
                // Move the complete rounded card in from its edge. Cropping
                // its contents mid-transition tore text and left a wide seam.
                card.setTranslationX(side*dp(18)*rest);
                card.setScaleX(1-.046f*rest);card.setScaleY(1-.046f*rest);
                edge.setTranslationX(-side*dp(5)*rest);
            }else if(form==ShadowTabs.Motion.DESKTOPS){
                card.setTranslationX(side*width*.30f*rest);
                edge.setTranslationX(-side*dp(10)*rest);
            }else{
                card.setScaleX(1-.044f*rest);card.setScaleY(1-.044f*rest);
                // Common opacity curve keeps the handoff identical in both directions.
            }
        };
        frame.accept(0f);
        tabAnimator=android.animation.ValueAnimator.ofFloat(0,1);
        tabAnimator.setDuration(ShadowTabs.duration(getContext(),form.isFlip()?315:form==ShadowTabs.Motion.EDGE?430:390));
        tabAnimator.setInterpolator(form.isFlip()?
                new android.view.animation.PathInterpolator(.30f,.38f,.60f,1):ShadowTabs.curve());
        tabAnimator.addUpdateListener(a->frame.accept((float)a.getAnimatedValue()));
        tabAnimator.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){resetTab();}
        });
        tabAnimator.start();
    }
    private void flipFrame(int side,float travel){
        // Two real views, one surface: rotate to edge-on, then show the
        // opposing Activity face unmirrored. Chrome and wallpaper stay put.
        stack.setPivotX(stack.getWidth()*.5f);
        stack.setPivotY((card.getTop()+card.getBottom())*.5f);
        stack.setCameraDistance(Math.max(dp(1250),stack.getWidth()*1.8f));
        stack.setRotationY(side*90f*travel);
        stack.setTranslationY(-dp(17)*travel);
        stack.setScaleX(1+.018f*travel);stack.setScaleY(1+.018f*travel);
        stack.setAlpha(travel<.83f?1:Math.max(0,(1-travel)/.17f));
    }
    // Change layout only while the old deck is nearly invisible, never
    // while its header, rounded outline and content are still on screen.
    void exitScene(boolean towardSettings,boolean switchActivity,Runnable commit){
        if(changingScene())return;
        if(!isLaidOut()||!android.animation.ValueAnimator.areAnimatorsEnabled()){
            commit.run();return;
        }
        resetTab();sceneMoving=true;
        sceneAnimator(false,towardSettings,175,()->{
            tabAnimator=null;
            if(switchActivity)handingOff=true;
            else sceneMoving=false;
            commit.run();
        });
    }
    void enterScene(boolean settings){
        resetTab();
        if(!android.animation.ValueAnimator.areAnimatorsEnabled())return;
        sceneMoving=true;
        sceneFrame(0,settings);
        sceneAnimator(true,settings,335,this::resetTab);
    }
    private void sceneFrame(float shown,boolean towardSettings){
        float hidden=1-shown;
        card.setAlpha(.055f+.945f*shown);
        card.setTranslationY(dp(21)*hidden*(towardSettings?-1:1));
        card.setScaleX(1-.025f*hidden);card.setScaleY(1-.025f*hidden);
        edge.setAlpha(.065f+.935f*shown);
        header.setTranslationY(-dp(9)*hidden);
        header.setAlpha(.095f+.905f*shown);
        invalidate();
    }
    private void sceneAnimator(boolean incoming,boolean towardSettings,int duration,Runnable done){
        tabAnimator=android.animation.ValueAnimator.ofFloat(incoming?0:1,incoming?1:0);
        tabAnimator.setDuration(ShadowTabs.duration(getContext(),duration));
        tabAnimator.setInterpolator(ShadowTabs.curve());
        tabAnimator.addUpdateListener(a->sceneFrame((float)a.getAnimatedValue(),towardSettings));
        tabAnimator.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){done.run();}
        });
        tabAnimator.start();
    }
    static void appear(View target,boolean fromTop){
        if(target==null)return;
        target.animate().cancel();
        if(!android.animation.ValueAnimator.areAnimatorsEnabled()){
            target.setAlpha(1);target.setTranslationY(0);return;
        }
        target.setAlpha(.60f);
        target.setTranslationY((fromTop?-1:1)*target.getResources().getDisplayMetrics().density*11);
        target.animate().alpha(1).translationY(0).setDuration(245)
                .setInterpolator(new android.view.animation.PathInterpolator(.20f,.72f,.26f,1f)).start();
    }
    private void layoutDeck(){
        int base=dp(9), reveal=dp(46), head=dp(57), spacing=dp(12);
        int l=base+(navigation&&chat?reveal:0),r=base+(navigation&&!chat?reveal:0);
        var body=new LayoutParams(-1,-1);
        body.setMargins(l,navigation?base+head+spacing:base,r,base);
        card.setLayoutParams(body);
        var bar=new LayoutParams(-1,head,Gravity.TOP);
        bar.setMargins(base,base,base,0);header.setLayoutParams(bar);
        var peek=new LayoutParams(reveal+dp(36),-1,chat?Gravity.LEFT:Gravity.RIGHT);
        peek.setMargins(base,base+head+spacing+dp(13),base,base+dp(13));
        edge.setLayoutParams(peek);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(!navigation||header.getWidth()==0)return;
        c.save();
        headerShadow.setAlpha(Math.round(255*header.getAlpha()));
        c.translate(header.getLeft()+header.getWidth()*.5f,header.getBottom()-dp(1)+header.getTranslationY());
        c.scale(header.getWidth()*.51f,dp(17));
        c.drawCircle(0,0,1,headerShadow);
        c.restore();
    }
    static void headerAction(Activity a,Button b){
        int inset=ShadowTabs.dp(a,3);
        b.setBackground(new android.graphics.drawable.InsetDrawable(EvaGlass.tap(a,21,false),inset));
        b.setStateListAnimator(null);
        addIconShadow(a,b,3,3);
        b.setMinimumWidth(0);b.setMinWidth(0);
        b.setMinimumHeight(0);b.setMinHeight(0);
        b.setPadding(0,0,0,0);
    }

    static void addIconShadow(Activity a,View v,int insetDp,int elevationDp){
        int inset=ShadowTabs.dp(a,insetDp);
        v.setOutlineProvider(new android.view.ViewOutlineProvider(){
            @Override public void getOutline(View target,android.graphics.Outline o){
                int w=target.getWidth(),h=target.getHeight();
                if(w>2*inset&&h>2*inset){
                    o.setOval(inset,inset,w-inset,h-inset);
                    o.setAlpha(.74f);
                }
            }
        });
        v.setOutlineAmbientShadowColor(0xff120622);
        v.setOutlineSpotShadowColor(0xff080211);
        v.setElevation(ShadowTabs.dp(a,elevationDp));
        v.setClipToOutline(false);
    }
    static void shadeAvatar(Activity a,FrameLayout slot){
        var shade=new android.graphics.drawable.GradientDrawable();
        shade.setGradientType(android.graphics.drawable.GradientDrawable.RADIAL_GRADIENT);
        shade.setGradientCenter(.5f,.60f);
        shade.setGradientRadius(ShadowTabs.dp(a,24));
        shade.setColors(new int[]{0x900f071b,0x350f071b,0x000f071b});
        slot.setBackground(shade);
        addIconShadow(a,slot,5,3);
        slot.setClipChildren(false);slot.setClipToPadding(false);
    }

    private final class Edge extends View {
        private final TextPaint pen=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final Paint seamPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        String text="";
        Edge(Activity a){
            super(a);pen.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            pen.setColor(EvaGlass.FG);pen.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,16,getResources().getDisplayMetrics()));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        }
        @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
            super.onInitializeAccessibilityNodeInfo(info);info.setClassName(Button.class.getName());
        }
        @Override protected void onSizeChanged(int w,int h,int ow,int oh){
            super.onSizeChanged(w,h,ow,oh);
            float seam=chat?dp(46):w-dp(46);
            float outer=seam+(chat?-dp(18):dp(18));
            if(w<=0||h<=0)return;
            var spread=new LinearGradient(outer,0,seam,0,
                new int[]{0x00140a23,0x36130a21,0x9711091b},null,Shader.TileMode.CLAMP);
            float fade=Math.min(.26f,(float)dp(48)/h);
            var ends=new LinearGradient(0,0,0,h,new int[]{0x00ffffff,0xffffffff,0xffffffff,0x00ffffff},
                new float[]{0,fade,1-fade,1},Shader.TileMode.CLAMP);
            seamPaint.setShader(new android.graphics.ComposeShader(
                spread,ends,android.graphics.PorterDuff.Mode.DST_IN));
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float seam=chat?dp(46):getWidth()-dp(46);
            c.drawRect(chat?seam-dp(18):0,0,chat?getWidth():seam+dp(18),getHeight(),seamPaint);
            float x=chat?dp(23):getWidth()-dp(23), mid=getHeight()*.48f;
            var fm=pen.getFontMetrics();float baseline=-(fm.ascent+fm.descent)/2;
            c.save();c.translate(x,mid);c.rotate(chat?-90:90);
            String line=TextUtils.ellipsize(text,pen,Math.max(dp(12),getHeight()-dp(42)),TextUtils.TruncateAt.END).toString();
            c.drawText(line,-pen.measureText(line)/2,baseline,pen);c.restore();
        }
    }

    /** Low-contrast, local wallpaper; shader geometry is rebuilt only on resize. */
    private static final class Wallpaper extends Drawable {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean chat,inside;
        private final float density;
        private LinearGradient shades;
        Wallpaper(Activity a,boolean chat,boolean inside){
            this.chat=chat;this.inside=inside;density=a.getResources().getDisplayMetrics().density;
        }
        @Override protected void onBoundsChange(Rect b){
            if(b.height()>0)shades=new LinearGradient(b.left,b.top,b.right,b.bottom,chat
                ?new int[]{0xff25213c,0xff1a2438,0xff17172d}
                :new int[]{0xff2a2042,0xff29213c,0xff17162b},null,Shader.TileMode.CLAMP);
        }
        @Override public void draw(Canvas c){
            Rect b=getBounds();if(shades==null)return;
            paint.setStyle(Paint.Style.FILL);paint.setColor(0xffffffff);paint.setShader(shades);
            c.drawRect(b,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(density);
            paint.setColor(inside?0x24bfa9e9:0x1ad1b8ec);
            float pitch=77*density;
            for(int j=0;j*pitch<b.height();j++){
                for(int i=-1;i*pitch<b.width();i++){
                    float x=b.left+(i+.48f+(j%2)*.5f)*pitch,y=b.top+(j+.44f)*pitch;
                    int shape=Math.floorMod(i+2*j,4);
                    float r=(shape==2?7:5)*density;
                    if(shape==0){
                        c.drawLine(x-r,y,x+r,y,paint);c.drawLine(x,y-r,x,y+r,paint);
                        c.drawCircle(x+11*density,y-9*density,1.2f*density,paint);
                    }else if(shape==1){
                        c.drawArc(x-r,y-r,x+r,y+r,48,260,false,paint);
                        c.drawArc(x-r*.45f,y-r,x+r*1.05f,y+r*.60f,58,246,false,paint);
                    }else if(shape==2){
                        c.drawRoundRect(x-r,y-r*.65f,x+r,y+r*.58f,r*.55f,r*.55f,paint);
                        c.drawLine(x-r*.49f,y+r*.58f,x-r*.66f,y+r,paint);
                    }else{
                        c.drawCircle(x,y,1.8f*density,paint);
                        c.drawCircle(x+7*density,y-4*density,1.1f*density,paint);
                    }
                }
            }
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
}

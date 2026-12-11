package ru.nanospora.evashadow2;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.view.MotionEvent;
import android.content.Context;
import android.view.View;
import android.widget.EditText;

final class ShadowTabs {
    static final String FROM_CHAT_SETTINGS="ru.nanospora.evashadow2.sharedSettings";
    static final String FROM_SETTINGS="ru.nanospora.evashadow2.returnFromSettings";
    private ShadowTabs(){}
    enum Speed {
        QUICK("Быстро",.76f), SMOOTH("Плавно",1f), SLOW("Медленно",1.32f);
        final String label; final float factor;
        Speed(String label,float factor){this.label=label;this.factor=factor;}
    }
    static Speed speed(Context c){
        try{return Speed.valueOf(c.getSharedPreferences("shadow_app_appearance",0).getString("tabMotionSpeed","SMOOTH"));}
        catch(IllegalArgumentException e){return Speed.SMOOTH;}
    }
    static void selectSpeed(Context c,Speed value){
        c.getSharedPreferences("shadow_app_appearance",0).edit().putString("tabMotionSpeed",value.name()).apply();
    }
    static long duration(Context c,int normal){return Math.round(normal*speed(c).factor);}
    static android.view.animation.PathInterpolator curve(){
        return new android.view.animation.PathInterpolator(.26f,.13f,.27f,1f);
    }
    static void returnFromSettings(Activity a){
        start(a,new Intent(a,OfflineChatActivity.class).addFlags(
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_NO_ANIMATION)
            .putExtra(FROM_SETTINGS,true));
    }
    private static void start(Activity a,Intent intent){
        if(!a.isFinishing()&&!a.isDestroyed()){
            a.startActivity(intent,ActivityOptions.makeCustomAnimation(a,0,0).toBundle());
            a.overridePendingTransition(0,0);
        }
    }
    static final String TAB_MOTION="ru.nanospora.evashadow2.tabMotion";
    static final String TAB_SWIPE="ru.nanospora.evashadow2.tabSwipe";
    enum Motion {
        EDGE("Из-за края","Задняя вкладка разворачивается поверх передней"),
        DESKTOPS("Рабочие столы","Карточки сдвигаются, как страницы лаунчера"),
        SOFT("Мягкая смена","Лёгкое уменьшение и проявление без сдвига"),
        FLIP("Переворот 180°","Тап по нижней карточке и свайп вращают её в разные стороны");
        boolean isFlip(){return this==FLIP;}
        final String title, description;
        Motion(String title,String description){this.title=title;this.description=description;}
    }
    static Motion motion(Context c){
        String value=c.getSharedPreferences("shadow_app_appearance",0).getString("tabMotion","EDGE");
        if("FLIP_REVERSE".equals(value))return Motion.FLIP; // Existing selection migrates on read.
        try{return Motion.valueOf(value);}catch(IllegalArgumentException e){return Motion.EDGE;}
    }
    static void select(Context c,Motion value){
        c.getSharedPreferences("shadow_app_appearance",0).edit().putString("tabMotion",value.name()).apply();
    }
    static int flipDirection(boolean towardChat,boolean swipe){
        return (towardChat?1:-1)*(swipe?-1:1);
    }
    static void go(Activity a,boolean chat,boolean settings){
        go(a,chat,settings,false);
    }
    static void go(Activity a,boolean chat,boolean settings,boolean swipe){
        if(a.isFinishing()||a.isDestroyed())return;
        Intent intent=new Intent(a,chat?OfflineChatActivity.class:MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if(settings)intent.putExtra(FROM_CHAT_SETTINGS,true);
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        if(!settings)intent.putExtra(TAB_MOTION,true).putExtra(TAB_SWIPE,swipe);
        View content=a.findViewById(android.R.id.content);
        ShadowDeck deck=content instanceof android.view.ViewGroup group&&group.getChildCount()>0
                &&group.getChildAt(0) instanceof ShadowDeck d?d:null;
        Runnable launch=()->start(a,intent);
        if(deck!=null&&ValueAnimator.areAnimatorsEnabled()){
            if(settings)deck.exitScene(true,true,launch);
            else deck.exitTab(motion(a),chat,swipe,launch);
        }else launch.run();
    }
    static int dp(Activity a,int n){return Math.round(a.getResources().getDisplayMetrics().density*n);}
    static final class Swipe {
        private float x,y;
        private long at;
        private boolean tracking;
        boolean complete(Activity a,MotionEvent e,boolean chat,boolean allowed) {
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){
                x=e.getX();y=e.getY();at=e.getEventTime();
                View focus=a.getCurrentFocus();
                int width=a.getWindow().getDecorView().getWidth();
                var insets=a.getWindow().getDecorView().getRootWindowInsets();
                boolean editing=focus instanceof EditText&&insets!=null
                        &&insets.isVisible(android.view.WindowInsets.Type.ime());
                tracking=allowed&&!editing&&x>dp(a,20)&&x<width-dp(a,20);
            }else if(action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_DOWN){
                tracking=false;
            }else if(action==MotionEvent.ACTION_UP){
                boolean active=tracking;tracking=false;
                if(!active||!allowed||e.getEventTime()-at>850)return false;
                float dx=e.getX()-x,dy=e.getY()-y;
                return Math.abs(dx)>=dp(a,72)&&Math.abs(dy)<Math.abs(dx)*.42f&&(chat?dx>0:dx<0);
            }
            return false;
        }
    }
}
package ru.nanospora.evashadow2;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

final class ShadowTabs {
    static final String FROM_CHAT_SETTINGS="ru.nanospora.evashadow2.sharedSettings";
    private ShadowTabs(){}
    static LinearLayout bar(Activity a,boolean chat){
        var row=new LinearLayout(a);
        row.setPadding(0,dp(a,4),0,dp(a,10));
        row.setClipToPadding(false);row.setClipChildren(false);
        tab(a,row,"Феечка",!chat,()->go(a,false,false));
        tab(a,row,"Чат",chat,()->go(a,true,false));
        return row;
    }
    private static void tab(Activity a,LinearLayout row,String label,boolean selected,Runnable tap){
        var b=new Button(a);
        b.setAllCaps(false);b.setText(label);b.setTextSize(15);b.setSelected(selected);
        b.setTextColor(selected?EvaGlass.FG:EvaGlass.MUTED);
        b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(a,10),0,dp(a,10),0);
        b.setStateListAnimator(null);b.setBackground(EvaGlass.tile(a,17,selected));
        b.setElevation(dp(a,selected?3:1));
        b.setOnClickListener(v->{if(!selected)tap.run();});
        if(selected&&ValueAnimator.areAnimatorsEnabled()){
            b.setScaleX(.97f);b.setScaleY(.95f);
            b.animate().scaleX(1).scaleY(1).setDuration(180).start();
        }
        var slot=new LinearLayout.LayoutParams(0,dp(a,48),1);
        if(row.getChildCount()>0)slot.leftMargin=dp(a,9);
        row.addView(b,slot);
    }
    static void go(Activity a,boolean chat,boolean settings){
        if(a.isFinishing()||a.isDestroyed())return;
        Intent intent=new Intent(a,chat?OfflineChatActivity.class:MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if(settings)intent.putExtra(FROM_CHAT_SETTINGS,true);
        if(ValueAnimator.areAnimatorsEnabled()){
            int enter=chat?R.anim.shadow_tab_in_right:R.anim.shadow_tab_in_left;
            int exit=chat?R.anim.shadow_tab_out_left:R.anim.shadow_tab_out_right;
            a.startActivity(intent,ActivityOptions.makeCustomAnimation(a,enter,exit).toBundle());
        }else a.startActivity(intent);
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
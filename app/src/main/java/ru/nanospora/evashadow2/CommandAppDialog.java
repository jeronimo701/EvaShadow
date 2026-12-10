package ru.nanospora.evashadow2;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.TypefaceSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** A compact, scrollable chooser in the same palette as Shadow's settings. */
final class CommandAppDialog {
    private static final int PANEL=0xff251d34, BORDER=0xff514067, ROW=0xff38294b;
    private static final int CHOSEN=0xff503967, INK=0xfff6edff, MUTED=0xffc8b8d8, HIGHLIGHT=0xffe6ceff;
    record Choice(String title, String detail, boolean selected, Runnable action, boolean dismissFirst, Typeface previewFace) {
        Choice(String title,String detail,boolean selected,Runnable action,boolean dismissFirst) {
            this(title,detail,selected,action,dismissFirst,null);
        }
        Choice(String title,String detail,boolean selected,Runnable action,Typeface previewFace) {
            this(title,detail,selected,action,true,previewFace);
        }
        Choice(String title,String detail,boolean selected,Runnable action) {
            this(title,detail,selected,action,true);
        }
    }
    record Action(String title, boolean primary, Runnable action, boolean dismissFirst) {
        Action(String title,boolean primary,Runnable action) {
            this(title,primary,action,true);
        }
    }

    static void show(Activity activity,String title,String detail,List<Choice> choices,Action... actions) {
        showContent(activity,title,detail,choices,null,false,actions);
    }

    static Dialog showContent(Activity activity,String title,String detail,List<Choice> choices,
                              View content,boolean scrollContent,Action... actions) {
        if(activity.isFinishing() || activity.isDestroyed()) return null;
        Dialog dialog=new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel=column(activity);
        panel.setPadding(dp(activity,16),dp(activity,16),dp(activity,16),dp(activity,12));
        panel.setBackground(shape(activity,PANEL,22,BORDER));
        TextView heading=text(activity,title,23,INK);
        heading.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        heading.setAccessibilityHeading(true);
        panel.addView(heading);
        if(detail!=null&&!detail.isBlank()){
            TextView subtitle=text(activity,detail,14,MUTED);
            subtitle.setPadding(0,dp(activity,6),0,dp(activity,8));
            panel.addView(subtitle);
        }
        if(!choices.isEmpty()){
            ListView rows=new ListView(activity){
                @Override protected void onMeasure(int width,int height){
                    super.onMeasure(width,boundedHeight(activity,height));
                }
            };
            rows.setPadding(0,dp(activity,6),0,dp(activity,4));
            rows.setClipToPadding(false);
            rows.setDivider(new ColorDrawable(Color.TRANSPARENT));
            rows.setDividerHeight(dp(activity,6));
            rows.setItemsCanFocus(true);
            rows.setAdapter(new BaseAdapter(){
                @Override public int getCount(){return choices.size();}
                @Override public Choice getItem(int index){return choices.get(index);}
                @Override public long getItemId(int index){return index;}
                @Override public View getView(int index,View reusable,ViewGroup parent){
                    Choice choice=getItem(index);
                    Button row=reusable instanceof Button button?button:button(activity,"",false,false);
                    row.setText(choiceText(choice));
                    row.setBackground(choiceBackground(activity,false,choice.selected()));
                    row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(activity,13),dp(activity,8),dp(activity,13),dp(activity,8));
                    row.setSelected(choice.selected());
                    row.setStateDescription(choice.selected()?"Выбрано":null);
                    row.setOnClickListener(v->{if(choice.dismissFirst())dialog.dismiss();choice.action().run();});
                    return row;
                }
            });
            panel.addView(rows,new LinearLayout.LayoutParams(-1,-2));
        }
        if(content!=null){
            if(scrollContent){
                ScrollView scroll=scroller(activity);
                scroll.addView(content);
                panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
            }else panel.addView(content,new LinearLayout.LayoutParams(-1,-2));
        }
        for(Action action:actions){
            Button button=button(activity,action.title(),action.primary(),false);
            add(activity,panel,button,6);
            button.setOnClickListener(v->{if(action.dismissFirst())dialog.dismiss();if(action.action()!=null)action.action().run();});
        }
        dialog.setContentView(panel);
        if((activity.getClass()==MainActivity.class||activity instanceof OfflineChatActivity)&&AppTypography.selected(activity)!=AppTypography.Option.SYSTEM)
            new AppTypography(panel);
        dialog.show();
        Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.66f);
            int width=activity.getWindowManager().getCurrentWindowMetrics().getBounds().width();
            window.setLayout(Math.max(1,Math.min(dp(activity,440),width-dp(activity,26))),WindowManager.LayoutParams.WRAP_CONTENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        return dialog;
    }

    private static CharSequence choiceText(Choice choice){
        String title=choice.title();
        String value=choice.detail()==null?title:title+"\n"+choice.detail();
        if(choice.previewFace()==null)return value;
        // Font spans survive the dialog-wide app typography pass and do not
        // leak the preview face when the scrollable list reuses a row.
        SpannableString display=new SpannableString(value);
        display.setSpan(new TypefaceSpan(choice.previewFace()),0,value.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        display.setSpan(new RelativeSizeSpan(1.14f),0,title.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return display;
    }

    private static ScrollView scroller(Activity activity){
        return new ScrollView(activity){
            @Override protected void onMeasure(int width,int height){
                super.onMeasure(width,boundedHeight(activity,height));
            }
        };
    }

    private static int boundedHeight(Activity activity,int height){
        int available=View.MeasureSpec.getMode(height)==View.MeasureSpec.UNSPECIFIED
            ?Integer.MAX_VALUE:View.MeasureSpec.getSize(height);
        int screen=activity.getWindowManager().getCurrentWindowMetrics().getBounds().height();
        return View.MeasureSpec.makeMeasureSpec(Math.min(available,Math.round(screen*.52f)),View.MeasureSpec.AT_MOST);
    }
    private static LinearLayout column(Activity a){
        LinearLayout out=new LinearLayout(a);
        out.setOrientation(LinearLayout.VERTICAL);
        return out;
    }
    static TextView text(Activity a,String value,int size,int color){
        TextView out=new TextView(a);
        out.setText(value);out.setTextSize(size);out.setTextColor(color);
        return out;
    }
    private static Button button(Activity a,String value,boolean primary,boolean selected){
        Button out=new Button(a);
        out.setText(value);out.setTextSize(15);out.setAllCaps(false);
        out.setGravity(Gravity.CENTER);out.setMinHeight(dp(a,48));out.setMinimumHeight(dp(a,48));
        out.setTextColor(primary?0xff2d1d41:INK);
        out.setBackground(choiceBackground(a,primary,selected));
        return out;
    }
    private static RippleDrawable choiceBackground(Activity a,boolean primary,boolean selected){
        return new RippleDrawable(ColorStateList.valueOf(0x40ead6ff),
            shape(a,primary?HIGHLIGHT:selected?CHOSEN:ROW,13,selected?HIGHLIGHT:0),null);
    }
    private static void add(Activity a,LinearLayout list,View view,int space){
        LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);
        row.topMargin=dp(a,space);
        list.addView(view,row);
    }
    static GradientDrawable shape(Activity a,int fill,int radius,int border){
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(fill);shape.setCornerRadius(dp(a,radius));
        if(border!=0)shape.setStroke(dp(a,1),border);
        return shape;
    }
    static int dp(Activity a,int value){
        return Math.round(a.getResources().getDisplayMetrics().density*value);
    }
}

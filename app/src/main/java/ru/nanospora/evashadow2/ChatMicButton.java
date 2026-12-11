package ru.nanospora.evashadow2;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.RippleDrawable;
import android.widget.Button;

/** Wide, accessible microphone control specific to the chat composer. */
final class ChatMicButton extends Button {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private DictationSession.State state=DictationSession.State.IDLE;

    ChatMicButton(Context context) {
        super(context);
        setStateListAnimator(null);
        setMinWidth(0);setMinimumWidth(0);
        setMinHeight(0);setMinimumHeight(0);
        setPadding(0,0,0,0);setFocusable(true);
        showState(state);
    }

    void showState(DictationSession.State next) {
        state=next;
        setBackground(new RippleDrawable(ColorStateList.valueOf(0x49efd8ff),
                EvaGlass.liquid(getContext(),24,next!=DictationSession.State.FINALIZING),null));
        setContentDescription(switch (next) {
            case RECORDING -> "Остановить запись и отправить";
            case FINALIZING -> "Распознаю речь";
            default -> "Задать вопрос голосом";
        });
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.save();
        canvas.translate(getWidth()*.5f,getHeight()*.5f);
        float density=getResources().getDisplayMetrics().density;
        canvas.scale(density,density);
        ink.setColor(isEnabled()?0xffefd9ff:0xff9d8caf);
        ink.setStyle(Paint.Style.FILL);
        if(state==DictationSession.State.RECORDING) {
            canvas.drawRoundRect(-7,-7,7,7,2,2,ink);
        } else if(state==DictationSession.State.FINALIZING) {
            for(int i=-1;i<=1;i++)canvas.drawCircle(i*5,0,1.4f,ink);
        } else {
            canvas.drawRoundRect(-4,-10,4,3,4,4,ink);
            ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(1.7f);ink.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawArc(-7,-7,7,7,0,180,false,ink);
            canvas.drawLine(0,7,0,10,ink);
            canvas.drawLine(-3,10,3,10,ink);
        }
        canvas.restore();
    }

    @Override protected void drawableStateChanged() {
        super.drawableStateChanged();invalidate();
    }
}

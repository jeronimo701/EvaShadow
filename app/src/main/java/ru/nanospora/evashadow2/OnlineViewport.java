package ru.nanospora.evashadow2;

import android.graphics.Rect;

/** Places the online card in the selected Flex pane without taking space from its input dock. */
final class OnlineViewport {
    private OnlineViewport(){}
    static Rect bounds(Rect available,boolean compact,float density){
        int h=Math.max(0,available.height()),w=Math.max(0,available.width());
        int horizontal=Math.min(Math.round((compact?8:14)*density),w/8);
        int edge=Math.min(Math.round((compact?7:8)*density),h/12);
        int top=compact||h<Math.round(390*density)?edge
            :Math.min(Math.round(68*density),Math.max(edge,Math.round(h*.085f)));
        int bottom=Math.min(Math.round(2*density),h/16);
        return new Rect(available.left+horizontal,available.top+top,
            available.right-horizontal,Math.max(available.top+top,available.bottom-bottom));
    }
}
package ru.nanospora.evashadow2;

import android.app.Activity;
import android.graphics.Rect;
import androidx.core.util.Consumer;
import androidx.window.java.layout.WindowInfoTrackerCallbackAdapter;
import androidx.window.layout.DisplayFeature;
import androidx.window.layout.FoldingFeature;
import androidx.window.layout.WindowInfoTracker;
import androidx.window.layout.WindowLayoutInfo;

/** Observe real folding features without inferring posture from orientation. */
final class ShadowFlex {
 enum Mode { AUTO, OFF, HORIZONTAL, VERTICAL }
 static final class Fold {
  final Mode axis;
  final Rect bounds;
  Fold(Mode axis, Rect bounds) { this.axis=axis; this.bounds=new Rect(bounds); }
 }
 private final Activity activity;
 private final Consumer<Fold> listener;
 private WindowInfoTrackerCallbackAdapter tracker;
 private final Consumer<WindowLayoutInfo> observer=this::accept;

 ShadowFlex(Activity activity, Consumer<Fold> listener) {
  this.activity=activity;
  this.listener=listener;
 }
 void start() {
  if(tracker!=null)return;
  try {
   tracker=new WindowInfoTrackerCallbackAdapter(WindowInfoTracker.getOrCreate(activity));
   tracker.addWindowLayoutInfoListener(activity,activity.getMainExecutor(),observer);
  } catch(RuntimeException|LinkageError unavailable) {
   stop();
  }
 }
 void stop() {
  WindowInfoTrackerCallbackAdapter registered=tracker;
  tracker=null;
  if(registered!=null) {
   try { registered.removeWindowLayoutInfoListener(observer); }
   catch(RuntimeException|LinkageError unavailable) { /* Manual modes remain available. */ }
  }
  listener.accept(null);
 }
 private void accept(WindowLayoutInfo info) {
  if(tracker==null)return;
  Fold selected=null;
  int largest=-1;
  for(DisplayFeature feature:info.getDisplayFeatures()) {
   if(!(feature instanceof FoldingFeature fold))continue;
   if(!fold.isSeparating()&&!FoldingFeature.State.HALF_OPENED.equals(fold.getState())
     &&!FoldingFeature.OcclusionType.FULL.equals(fold.getOcclusionType()))continue;
   Rect rect=fold.getBounds();
   boolean horizontal=FoldingFeature.Orientation.HORIZONTAL.equals(fold.getOrientation());
   int span=horizontal?rect.width():rect.height();
   if(span<=largest)continue;
   selected=new Fold(horizontal?Mode.HORIZONTAL:Mode.VERTICAL,rect);
   largest=span;
  }
  listener.accept(selected);
 }

 static final class Panes {
  final Rect first, second;
  Panes(Rect first,Rect second){this.first=first;this.second=second;}
 }
 /** Root coordinates and fold bounds use the same window coordinate system. */
 static Panes panes(Mode mode,Fold fold,int x,int y,int width,int height,int gap,int minPane) {
  if(mode==Mode.OFF||width<=0||height<=0)return null;
  if(fold!=null) {
   Panes real=split(fold.axis,fold.bounds,x,y,width,height,gap,minPane);
   if(real!=null)return real;
   // The real feature may be outside the visible window, e.g. while the IME is up.
   if(mode==Mode.AUTO)return null;
  }
  if(mode==Mode.AUTO)return null;
  return split(mode,null,x,y,width,height,gap,minPane);
 }
 private static Panes split(Mode axis,Rect hinge,int x,int y,int width,int height,int gap,int minPane) {
  boolean horizontal=axis==Mode.HORIZONTAL;
  int length=horizontal?height:width;
  int low=length/2,high=low;
  if(hinge!=null) {
   int crossStart=horizontal?hinge.left-x:hinge.top-y;
   int crossEnd=horizontal?hinge.right-x:hinge.bottom-y;
   int crossLength=horizontal?width:height;
   if(crossEnd<=0||crossStart>=crossLength)return null;
   low=horizontal?hinge.top-y:hinge.left-x;
   high=horizontal?hinge.bottom-y:hinge.right-x;
  }
  int pad=Math.max(0,gap-(high-low));
  low-=pad/2; high+=pad-pad/2;
  if(low<minPane||length-high<minPane)return null;
  return horizontal
    ?new Panes(new Rect(0,0,width,low),new Rect(0,high,width,height))
    :new Panes(new Rect(0,0,low,height),new Rect(high,0,width,height));
 }
}


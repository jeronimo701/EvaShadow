package ru.nanospora.evashadow2;
import android.graphics.Rect;
public final class ShadowFlexChecks {
 public static void run(){
  ShadowFlex.Mode auto=ShadowFlex.Mode.AUTO, off=ShadowFlex.Mode.OFF,
    horizontal=ShadowFlex.Mode.HORIZONTAL, vertical=ShadowFlex.Mode.VERTICAL;
  empty(ShadowFlex.panes(auto,null,0,24,900,1100,12,92),"Auto without hinge");
  ShadowFlex.Fold table=new ShadowFlex.Fold(horizontal,new Rect(0,480,900,500));
  ShadowFlex.Panes tabletop=ShadowFlex.panes(auto,table,0,24,900,1000,12,92);
  same(tabletop.first,0,0,900,456);same(tabletop.second,0,476,900,1000);
  empty(ShadowFlex.panes(off,table,0,24,900,1000,12,92),"Disabled with hinge");
  empty(ShadowFlex.panes(auto,table,0,24,900,395,12,92),"Invisible hinge");
  ShadowFlex.Fold book=new ShadowFlex.Fold(vertical,new Rect(460,0,460,1000));
  ShadowFlex.Panes bookPanes=ShadowFlex.panes(auto,book,20,24,900,900,12,92);
  same(bookPanes.first,0,0,434,900);same(bookPanes.second,446,0,900,900);
  ShadowFlex.Panes manualStack=ShadowFlex.panes(horizontal,null,0,0,420,800,12,92);
  same(manualStack.first,0,0,420,394);same(manualStack.second,0,406,420,800);
  ShadowFlex.Panes manualBook=ShadowFlex.panes(vertical,null,0,0,420,800,12,92);
  same(manualBook.first,0,0,204,800);same(manualBook.second,216,0,420,800);
  ShadowFlex.Panes respectHinge=ShadowFlex.panes(horizontal,book,20,24,900,900,12,92);
  same(respectHinge.first,0,0,434,900);
  empty(ShadowFlex.panes(vertical,null,0,0,150,500,12,92),"Unsafe minimum pane");
 }
 private static void same(Rect actual,int left,int top,int right,int bottom){
  if(actual.left!=left||actual.top!=top||actual.right!=right||actual.bottom!=bottom)
   throw new AssertionError("Unexpected pane: "+actual);
 }
 private static void empty(Object actual,String what){if(actual!=null)throw new AssertionError(what);}
}


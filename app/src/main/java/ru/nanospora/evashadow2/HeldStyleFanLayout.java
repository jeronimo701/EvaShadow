package ru.nanospora.evashadow2;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Pure pixel-space geometry for a single-finger style fan. */
final class HeldStyleFanLayout {
    record Tile(int left,int top,int width,int height){
        int right(){return left+width;}
        int bottom(){return top+height;}
        int cx(){return left+width/2;}
        int cy(){return top+height/2;}
        boolean overlaps(Tile t,int gap){
            return left<t.right()+gap&&right()+gap>t.left
                    &&top<t.bottom()+gap&&bottom()+gap>t.top;
        }
    }
    /** Last-resort compact grid inside the safe band, ordered nearest the pencil. */
    static List<Tile> strip(int left,int top,int right,int bottom,int anchorX,int anchorY,
                            int w,int h,int gap,int count,Tile... reserved){
        if(w<1||h<1||gap<0||count<1||right-left<w||bottom-top<h)return List.of();
        List<Scored> eligible=new ArrayList<>();
        int cols=(right-left+gap)/(w+gap),full=cols*w+(cols-1)*gap;
        int start=anchorX<(left+right)/2?left:right-full;
        for(int y=bottom-h;y>=top;y-=h+gap)for(int k=0;k<cols;k++){
            var tile=new Tile(start+k*(w+gap),y,w,h);
            boolean occupied=false;
            if(reserved!=null)for(Tile block:reserved)if(block!=null&&tile.overlaps(block,gap)){occupied=true;break;}
            if(!occupied)eligible.add(new Scored(tile,Math.hypot(tile.cx()-anchorX,tile.cy()-anchorY)));
        }
        eligible.sort(Comparator.comparingDouble(Scored::score));
        if(eligible.size()<count)return List.of();
        var result=new ArrayList<Tile>();
        for(int i=0;i<count;i++)result.add(eligible.get(i).tile());
        return List.copyOf(result);
    }
    private record Scored(Tile tile,double score){}
    private HeldStyleFanLayout(){}

    static List<Tile> place(int left,int top,int right,int bottom,int anchorX,int anchorY,
                            int width,int height,int gap,int count){
        return place(left,top,right,bottom,anchorX,anchorY,width,height,gap,count,new Tile[0]);
    }
    static List<Tile> place(int left,int top,int right,int bottom,int anchorX,int anchorY,
                            int width,int height,int gap,int count,Tile... reserved){
        if(width<1||height<1||count<1||left>=right||top>=bottom)return List.of();
        var candidates=new ArrayList<Scored>();
        var noCover=new Tile(anchorX-height/2,anchorY-height/2,height,height);
        int inward=anchorX<(left+right)/2?1:-1;
        // Candidate centers lie on concentric rays, not a rectangular menu. Nearby
        // upward/inward options rank first, but a short viewport can use other rays.
        double inner=Math.max(width,1.38*height)+gap;
        double step=Math.max(height*.80,width*.51);
        for(int ring=0;ring<6;ring++){
            double radius=inner+ring*step;
            for(int sector=0;sector<36;sector++){
                double theta=(sector*10.0+(ring%2==0?0:5))*Math.PI/180.0;
                double dx=Math.cos(theta)*radius,dy=Math.sin(theta)*radius;
                var tile=new Tile(anchorX+(int)Math.round(dx)-width/2,anchorY+(int)Math.round(dy)-height/2,width,height);
                if(tile.left<left||tile.top<top||tile.right()>right||tile.bottom()>bottom||tile.overlaps(noCover,gap))continue;
                boolean hitReserved=false;
                if(reserved!=null)for(Tile blocked:reserved)
                    if(blocked!=null&&tile.overlaps(blocked,gap)){hitReserved=true;break;}
                if(hitReserved)continue;
                double cost=radius+Math.max(0,dy)*.35+(dy>height*.40?width*.70:0)
                        +Math.max(0,-inward*dx)*.22;
                candidates.add(new Scored(tile,cost));
            }
        }
        candidates.sort(Comparator.comparingDouble(Scored::score));
        var answer=new ArrayList<Tile>();
        for(var candidate:candidates){
            boolean free=true;
            for(Tile existing:answer)if(candidate.tile.overlaps(existing,gap)){free=false;break;}
            if(free){answer.add(candidate.tile);if(answer.size()==count)break;}
        }
        return List.copyOf(answer);
    }
}

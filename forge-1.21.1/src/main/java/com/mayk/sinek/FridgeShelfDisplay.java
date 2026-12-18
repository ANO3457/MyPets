package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;

/** A readable tray per item type: bounded sample piles and an exact quantity label. */
final class FridgeShelfDisplay {
    record Layer(float x,float y,float z,float scale,float depth,float pitch,float spin) { }
    record Tray(int count,List<Layer> layers,List<FridgeDoorGeometry.Box> boxes,float x,float y,float z) { }
    static Tray tray(FridgeShelves.Group group,int index,FridgeBlock.Part part,boolean block) {
        var stacks=FridgeShelves.piles(group);int visible=Math.min(3,stacks.size());
        float x=(index%3-1)*.27F;
        float floor=index<3?.46875F:(part==FridgeBlock.Part.UPPER?.03125F:.05F);
        var layers=new ArrayList<Layer>();
        for(int pile=0;pile<visible;pile++) {
            int count=stacks.get(pile),limit=Math.max(1,group.item().getMaxStackSize());
            int models=block?Math.min(3,count):count<=4?count:4+(int)Math.ceil((count-4)*4D/Math.max(1,limit-4));
            models=Math.min(8,models);
            float scale=visible==1?(block?.12F:.19F):.105F;
            float px=visible==1?0:pile==0?-.062F:pile==1?.062F:0;
            float pz=visible==1?-.25F:pile<2?-.29F:-.13F;
            for(int layer=0;layer<models;layer++) layers.add(new Layer(x+px,
                floor+.01F+(block?scale*.5F+layer*scale:.045F+layer*.033F),pz,
                scale,block?scale:.448F,block?0:-75,block?0:((layer+pile)%2==0?-6:6)));
        }
        var boxes=new ArrayList<FridgeDoorGeometry.Box>();
        // Floor and four short rims touch, but do not overlap one another.
        boxes.add(box(x-.123F,floor,-.38F,x+.123F,floor+.009F,-.045F,0,0));
        boxes.add(box(x-.123F,floor+.009F,-.38F,x+.123F,floor+.035F,-.371F,0,0));
        boxes.add(box(x-.123F,floor+.009F,-.054F,x+.123F,floor+.035F,-.045F,0,0));
        boxes.add(box(x-.123F,floor+.009F,-.371F,x-.114F,floor+.035F,-.054F,0,0));
        boxes.add(box(x+.114F,floor+.009F,-.371F,x+.123F,floor+.035F,-.054F,0,0));
        boxes.add(box(x-.08F,floor+.005F,-.383F,x+.08F,floor+.031F,-.38F,4,4));
        return new Tray(group.counts().stream().mapToInt(Integer::intValue).sum(),List.copyOf(layers),List.copyOf(boxes),x,floor+.018F,-.384F);
    }
    private static FridgeDoorGeometry.Box box(float x,float y,float z,float X,float Y,float Z,int u,int v) {
        return new FridgeDoorGeometry.Box(x*16,y*16,z*16,X*16,Y*16,Z*16,u,v,u+4,v+4);
    }
}

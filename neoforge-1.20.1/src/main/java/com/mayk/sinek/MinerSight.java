package com.mayk.sinek;

import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** A 24-block forward cone sees exposed ores; the independent local sensor still sees all directions. */
final class MinerSight {
    static final double RANGE=24;
    static List<BlockPos> visibleOres(PetEntity pet,ServerLevel level) {
        var found=new LinkedHashSet<BlockPos>();Vec3 eye=pet.getEyePosition();
        double yaw=Math.toRadians(pet.getYRot()),pitch=Math.toRadians(pet.getXRot());
        // Stagger the ray grid between scans so a small exposed vein between rays is not ignored.
        double phase=(level.getGameTime()/40%2)*2;
        for(int horizontal=-12;horizontal<=12;horizontal++) for(int vertical=-10;vertical<=10;vertical++) {
            double y=yaw+Math.toRadians(horizontal*4+(horizontal==0?0:phase));
            double p=pitch+Math.toRadians(vertical*4+(vertical==0?0:phase));
            Vec3 direction=new Vec3(-Math.sin(y)*Math.cos(p),-Math.sin(p),Math.cos(y)*Math.cos(p));
            Vec3 previous=eye;
            for(double distance=0;distance<=RANGE;distance+=.5) {
                Vec3 point=eye.add(direction.scale(distance));BlockPos pos=BlockPos.containing(point);
                if(!level.hasChunkAt(pos) || level.getFluidState(pos).is(FluidTags.LAVA)) break;
                var state=level.getBlockState(pos);var shape=state.getCollisionShape(level,pos);
                if(!shape.isEmpty() && shape.clip(previous,point,pos)!=null) {
                    String ore=MinerWork.oreKey(state);
                    if(ore!=null && pet.inArea(pos) && !pet.disabled().contains(ore) && !pet.miningSkipped().contains(pos.asLong())) found.add(pos.immutable());
                    break;
                }
                previous=point;
            }
        }
        return List.copyOf(found);
    }
}

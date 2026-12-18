package com.mayk.sinek;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.BiPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Find actual body clearance inside a voxel, including slab floors and low ceilings. */
final class FlightClearance {
    private FlightClearance() { }
    static Vec3 feet(PetEntity pet,ServerLevel level,BlockPos cell) {
        var standard=WorkerRoutes.feet(cell);
        // Builders cruise higher in open air, but retain the normal low corridor anchor.
        if(pet.kind().constructor()) {
            var raised=standard.add(0,.4,0);
            if(PetFlightPath.safeFeet(pet,level,raised))return raised;
        }
        if(PetFlightPath.safeFeet(pet,level,standard))return standard;
        if(!level.hasChunkAt(cell) || level.getBlockState(cell).isCollisionShapeFullBlock(level,cell))return null;
        double side=Math.max(0,Math.min(.15,.5-pet.getBbWidth()/2-.02));
        for(double dx:new double[]{0,-side,side})for(double dz:new double[]{0,-side,side}) {
            var point=new Vec3(cell.getX()+.5+dx,standard.y,cell.getZ()+.5+dz);
            if((dx!=0 || dz!=0) && PetFlightPath.safeFeet(pet,level,point))return point;
            var aligned=verticalGap(pet,level,cell,point);
            if(aligned!=null)return aligned;
        }
        return null;
    }
    private static Vec3 verticalGap(PetEntity pet,ServerLevel level,BlockPos cell,Vec3 point) {
        double low=cell.getY()+.01,high=Math.min(cell.getY()+.99,level.getMaxBuildHeight()-pet.getBbHeight()-.01);
        if(low>=high)return null;
        var body=pet.getBoundingBox().move(point.subtract(pet.position()));
        var scan=new AABB(body.minX,low,body.minZ,body.maxX,high+pet.getBbHeight(),body.maxZ);
        var blocked=new ArrayList<double[]>();
        for(var shape:level.getBlockCollisions(pet,scan))for(var box:shape.toAabbs()) {
            if(box.maxX<=body.minX || box.minX>=body.maxX || box.maxZ<=body.minZ || box.minZ>=body.maxZ)continue;
            double bottom=Math.max(low,box.minY-pet.getBbHeight()-.01),top=Math.min(high,box.maxY+.01);
            if(bottom<top)blocked.add(new double[]{bottom,top});
        }
        blocked.sort(Comparator.comparingDouble(interval->interval[0]));
        double cursor=low;
        for(var interval:blocked) {
            if(interval[1]<=cursor)continue;
            if(interval[0]>cursor) {
                var candidate=new Vec3(point.x,(cursor+interval[0])/2,point.z);
                if(PetFlightPath.safeFeet(pet,level,candidate))return candidate;
            }
            cursor=Math.max(cursor,interval[1]);if(cursor>=high)return null;
        }
        if(cursor<high) {
            var candidate=new Vec3(point.x,(cursor+high)/2,point.z);
            if(PetFlightPath.safeFeet(pet,level,candidate))return candidate;
        }
        return null;
    }
    static boolean clearSlope(PetEntity pet, ServerLevel level, Vec3 from, Vec3 to, AABB body) {
        Vec3 delta = to.subtract(from);
        if (delta.y == 0 || delta.horizontalDistanceSqr() == 0) return true;
        // A sampled diagonal can miss a very short overlap at a ceiling edge.
        Vec3 center = body.getCenter();
        Vec3 end = center.add(delta);
        for (var shape : level.getBlockCollisions(pet, body.expandTowards(delta))) {
            for (AABB box : shape.toAabbs()) {
                AABB bounds = box.inflate(body.getXsize() / 2, body.getYsize() / 2, body.getZsize() / 2);
                if (bounds.contains(center) || bounds.contains(end) || bounds.clip(center, end).isPresent())
                    return false;
            }
        }
        return true;
    }

    /** One verified bend lets a body clear the edge before descending from a half block. */
    static Vec3 steering(PetEntity pet,ServerLevel level,Vec3 from,Vec3 to) {
        return steering(from, to, (start, end) -> PetFlightPath.clearBetween(pet, level, start, end));
    }

    static Vec3 steering(Vec3 from, Vec3 to, BiPredicate<Vec3, Vec3> clear) {
        if (clear.test(from, to)) return to;
        for(var corner:new Vec3[]{new Vec3(to.x,from.y,to.z),new Vec3(from.x,to.y,from.z),
            new Vec3(to.x,to.y,from.z),new Vec3(from.x,to.y,to.z),
            new Vec3(to.x,from.y,from.z),new Vec3(from.x,from.y,to.z)}) {
            if(corner.distanceToSqr(from)<.000001 || corner.distanceToSqr(to)<.000001)continue;
            if (clear.test(from, corner) && clear.test(corner, to)) return corner;
        }
        return null;
    }
}

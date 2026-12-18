package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Prove a return route before closing a cell. Reused paths are rechecked against real changes. */
final class BuilderEscape {
    private static final WeakHashMap<PetEntity,Check> CHECKS=new WeakHashMap<>();
    private static final WeakHashMap<PetEntity,List<ReturnPath>> RETURNS=new WeakHashMap<>();
    private record ReturnPath(BlockPos destination,List<Vec3> points) { }
    private static final class Check {
        BlockPos block,start,chest,food;AABB obstacle;WorkerRoutes.Search search;boolean foodPhase,failed;
    }
    static void clear(PetEntity pet) {CHECKS.remove(pet);}
    static BlockPos chunkTarget(PetEntity pet) {var c=CHECKS.get(pet);return c==null || c.search==null?pet.workTarget():c.search.pendingChunk();}
    static int ready(PetEntity pet,ServerLevel level,BlockPos block) {
        return ready(pet,level,block,new AABB(block));
    }
    static int ready(PetEntity pet,ServerLevel level,BlockPos block,AABB obstacle) {
        var c=CHECKS.get(pet);
        if(c==null || !block.equals(c.block) || !obstacle.equals(c.obstacle) || !pet.blockPosition().equals(c.start) || !java.util.Objects.equals(c.chest,pet.chestPos()) || !java.util.Objects.equals(c.food,pet.foodBasketPos())) {
            c=new Check();c.block=block.immutable();c.obstacle=obstacle;c.start=pet.blockPosition();c.chest=pet.chestPos();c.food=pet.foodBasketPos();CHECKS.put(pet,c);
        }
        if(c.failed)return -1;
        for(int phase=0;phase<2;phase++) {
            var destination=c.foodPhase?c.food:c.chest;
            if(c.search==null && !reuse(pet,level,destination,obstacle))c.search=new WorkerRoutes.Search(pet,destination.above(),obstacle);
            if(c.search!=null) {
                c.search.advance(pet,level);
                if(!c.search.finished)return 0;
                if(c.search.result==null) {c.failed=true;return -1;}
                var points=new ArrayList<Vec3>();points.add(pet.position());
                for(var cell:c.search.result) {var point=PetFlightPath.anchor(pet,level,cell);if(point!=null)points.add(point);}
                var routes=RETURNS.computeIfAbsent(pet,key->new ArrayList<>());
                routes.removeIf(path->path.destination().equals(destination));
                if(routes.size()>=2)routes.remove(0);
                routes.add(new ReturnPath(destination,List.copyOf(points)));c.search=null;
            }
            if(!c.foodPhase && c.food!=null && !c.food.equals(c.chest)) {c.foodPhase=true;continue;}
            return 1;
        }
        return 1;
    }
    private static boolean reuse(PetEntity pet,ServerLevel level,BlockPos destination,AABB obstacle) {
        for(var route:RETURNS.getOrDefault(pet,List.of())) {
            if(!route.destination().equals(destination) || route.points().isEmpty())continue;
            var points=route.points();var end=points.get(points.size()-1);
            if(!PetFlightPath.chestReachableAt(pet,level,end,destination,6)
                || obstacle.clip(end.add(0,pet.getBbHeight()*.5,0),Vec3.atCenterOf(destination)).isPresent())continue;
            int join=-1;double nearest=Double.POSITIVE_INFINITY;
            for(int i=0;i<points.size();i++) {
                var point=points.get(i);double distance=pet.position().distanceToSqr(point);
                if(distance>16 || distance>=nearest || !clear(pet,level,pet.position(),point,obstacle))continue;
                join=i;nearest=distance;
            }
            if(join<0)continue;
            boolean valid=true;
            for(int i=join;i<points.size()-1;i++)if(!clear(pet,level,points.get(i),points.get(i+1),obstacle)) {valid=false;break;}
            if(valid)return true;
        }
        return false;
    }
    private static boolean clear(PetEntity pet,ServerLevel level,Vec3 from,Vec3 to,AABB obstacle) {
        if(!PetFlightPath.clearBetween(pet,level,from,to))return false;
        // Minkowski expansion checks the full swept body against the proposed block.
        double radius=pet.getBbWidth()/2+.03;
        var expanded=obstacle.inflate(radius,0,radius);
        expanded=new AABB(expanded.minX,expanded.minY-pet.getBbHeight()-.03,expanded.minZ,expanded.maxX,expanded.maxY+.03,expanded.maxZ);
        return !expanded.contains(from) && !expanded.contains(to) && expanded.clip(from,to).isEmpty();
    }
}

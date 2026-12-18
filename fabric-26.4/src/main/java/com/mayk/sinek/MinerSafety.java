package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Bounded escape when a pet body is embedded in a real collision shape. */
final class MinerSafety {
    private MinerSafety() { }
    static boolean tick(PetEntity pet,ServerLevel level) {
        if(!pet.isAlive() || pet.isRemoved()) return false;
        AABB body=pet.getBoundingBox().deflate(.00001);
        if(!loaded(level,body) || !level.getBlockCollisions(pet,body).iterator().hasNext()) {
            pet.miningEmbeddedTicks(0);return false;
        }
        int ticks=pet.miningEmbeddedTicks()>=1000?10:pet.miningEmbeddedTicks()+1;pet.miningEmbeddedTicks(ticks);
        pet.getNavigation().stop();pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
        pet.setDeltaMovement(Vec3.ZERO);
        if(ticks==1) PetWork.cancelBreak(pet);
        pet.status("Sıkıştığı dar geçitten kurtuluyor");
        // Ignore a transient brush against a surface; retry a bounded local search every half second.
        if(ticks%10!=0) return true;
        Vec3 best=null;double nearest=Double.POSITIVE_INFINITY;
        BlockPos origin=pet.blockPosition();
        for(int dx=-2;dx<=2;dx++)for(int dy=-2;dy<=2;dy++)for(int dz=-2;dz<=2;dz++) {
            BlockPos cell=origin.offset(dx,dy,dz);
            if(cell.getY()<level.getMinY() || cell.getY()>=level.getMaxY()+1) continue;
            Vec3 candidate=PetFlightPath.anchor(pet,level,cell);
            if(candidate==null)continue;
            double distance=candidate.distanceToSqr(pet.position());
            if(distance>4 || distance>=nearest) continue;
            AABB space=pet.getBoundingBox().move(candidate.subtract(pet.position()));
            if(!PetFlightPath.dryBody(pet,level,space) || !level.noCollision(pet,space)) continue;
            best=candidate;nearest=distance;
        }
        if(best!=null) {
            // At most two blocks: an emergency escape, preserving the trip, chest and inventory.
            pet.teleportTo(best.x,best.y,best.z);pet.setDeltaMovement(Vec3.ZERO);
            pet.getMoveControl().setWantedPosition(best.x,best.y,best.z,0);
            if(pet.kind()==PetKind.MINER) MinerWork.clear(pet);else PetFlightPath.clear(pet);
            PetWork.cancelBreak(pet);pet.miningEmbeddedTicks(0);
            pet.status("Dar geçitten kurtuldu; görevine devam ediyor");return true;
        }
        // If entirely enclosed, only the ordinary mining rules may remove an obstruction.
        if(pet.kind()==PetKind.MINER && !pet.stoneGenerator() && pet.isTame() && pet.workEnabled() && pet.hasWorkLocation() && pet.cornerOne()!=null && pet.cornerTwo()!=null)
            MinerWork.clearBodyObstacle(pet,level,origin,pet.miningTripMode()==1);
        return true;
    }
    private static boolean loaded(ServerLevel level,AABB box) {
        for(BlockPos cell:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
            if(level.getChunkSource().getChunkNow(cell.getX()>>4,cell.getZ()>>4)==null) return false;
        return true;
    }
}

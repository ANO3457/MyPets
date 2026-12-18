package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

final class BuilderRecall {
    static MinerRecall.Result call(PetEntity pet,ServerPlayer owner) {
        if(!pet.kind().constructor() || !pet.ownedBy(owner) || !pet.isAlive())return new MinerRecall.Result("Bu inşaatçı sana ait değil veya artık hayatta değil",false);
        if(pet.level()!=owner.level())return new MinerRecall.Result("İnşaatçıyı çağırmak için aynı boyutta olmalısın",false);
        var level=owner.serverLevel();Vec3 best=null;double score=Double.POSITIVE_INFINITY;
        for(var cell:BlockPos.betweenClosed(owner.blockPosition().offset(-3,0,-3),owner.blockPosition().offset(3,2,3))) {
            var feet=PetFlightPath.anchor(pet,level,cell);if(feet==null || !level.getWorldBorder().isWithinBounds(pet.getBoundingBox().move(feet.subtract(pet.position()))))continue;
            double distance=feet.distanceToSqr(owner.position());if(distance<1 || distance>=score)continue;
            if(pet.getBoundingBox().move(feet.subtract(pet.position())).intersects(owner.getBoundingBox().inflate(.2)))continue;
            best=feet;score=distance;
        }
        if(best==null)return new MinerRecall.Result("Yanında inşaatçının sığacağı güvenli boşluk bulunamadı",false);
        PetWork.cancelAnimations(pet);FoodSupply.cancel(pet);BuilderEscape.clear(pet);PetFlightPath.clear(pet);WorkerRoutes.invalidate(pet);
        pet.getNavigation().stop();pet.teleportTo(best.x,best.y,best.z);pet.setDeltaMovement(Vec3.ZERO);pet.getMoveControl().setWantedPosition(best.x,best.y,best.z,0);
        pet.fallDistance=0;pet.setWorkEnabled(false);pet.setFollowing(true);pet.builder().targetSince=level.getGameTime();
        pet.status("Sahibinin yanında; inşaat duraklatıldı");PetRosterData.get(level.getServer()).track(pet);
        return new MinerRecall.Result("İnşaatçı yanına geldi; görev ve malzemeler korundu. Devam et ile işine döner",true);
    }
}

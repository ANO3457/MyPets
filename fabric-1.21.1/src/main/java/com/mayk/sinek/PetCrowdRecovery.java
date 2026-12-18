package com.mayk.sinek;

import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;

/** Only a working caretaker genuinely stalled in a herd may make a short safe escape. */
final class PetCrowdRecovery {
    private static final WeakHashMap<PetEntity,State> STATES=new WeakHashMap<>();
    private static final class State {Vec3 anchor;int ticks;long retry;}
    private PetCrowdRecovery() { }
    static boolean tick(PetEntity pet,ServerLevel level) {
        if(pet.kind()!=PetKind.CARETAKER || !pet.isTame() || !pet.workEnabled() || !pet.hasWorkLocation() || !pet.isAlive()) {STATES.remove(pet);return false;}
        var state=STATES.computeIfAbsent(pet,key->new State());
        if(level.getGameTime()<state.retry) return false;
        boolean moving=PetFlightPath.active(pet) || !pet.getNavigation().isDone();
        boolean crowded=level.getEntitiesOfClass(Animal.class,pet.getBoundingBox().inflate(.3),Animal::isAlive).size()>=2;
        if(!moving || !crowded || state.anchor==null || pet.position().distanceToSqr(state.anchor)>.25) {
            state.anchor=pet.position();state.ticks=0;return false;
        }
        if(++state.ticks<40) return false;
        state.ticks=0;state.retry=level.getGameTime()+100;
        var origin=pet.blockPosition();
        for(int y=1;y<=4;y++) for(int radius=0;radius<=2;radius++) for(int dx=-radius;dx<=radius;dx++) for(int dz=-radius;dz<=radius;dz++) {
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius) continue;
            var target=origin.offset(dx,y,dz);
            if(!pet.inArea(new net.minecraft.core.BlockPos(target.getX(),origin.getY(),target.getZ())) || !PetFlightPath.free(pet,level,target)) continue;
            var destination=new Vec3(target.getX()+.5,target.getY()+.18,target.getZ()+.5);
            var body=pet.getBoundingBox().move(destination.subtract(pet.position()));
            if(!level.getEntitiesOfClass(Animal.class,body.inflate(.15),Animal::isAlive).isEmpty()) continue;
            pet.teleportTo(destination.x,destination.y,destination.z);pet.setDeltaMovement(Vec3.ZERO);
            pet.getNavigation().stop();pet.getMoveControl().setWantedPosition(destination.x,destination.y,destination.z,0);
            PetFlightPath.clear(pet);state.anchor=destination;pet.status("Hayvanların sıkıştırdığı yerden güvenli boşluğa çıktı");return true;
        }
        return false;
    }
}

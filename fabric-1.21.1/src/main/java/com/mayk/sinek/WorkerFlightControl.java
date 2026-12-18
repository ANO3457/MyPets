package com.mayk.sinek;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.phys.Vec3;

/** Follow navigation keeps vanilla steering; precise job waypoints use proportional flight. */
final class WorkerFlightControl extends FlyingMoveControl {
    WorkerFlightControl(PetEntity pet) {super(pet,12,true);}
    @Override public void tick() {
        if(!PetFlightPath.active((PetEntity)mob)) {super.tick();return;}
        mob.setNoGravity(true);mob.setYya(0);mob.setZza(0);mob.setXxa(0);mob.setSpeed(0);
        if(operation!=Operation.MOVE_TO) {mob.setDeltaMovement(mob.getDeltaMovement().scale(.8));return;}
        operation=Operation.WAIT;
        Vec3 direction=new Vec3(wantedX,wantedY,wantedZ).subtract(mob.position());double distance=direction.length();
        if(distance<.002) {mob.setDeltaMovement(Vec3.ZERO);return;}
        double speed=Math.min(.35,Math.max(0,speedModifier)*.16);
        Vec3 desired=direction.scale(Math.min(speed,distance*.35)/distance);
        mob.setDeltaMovement(mob.getDeltaMovement().lerp(desired,.55));
        if(direction.horizontalDistanceSqr()>.0001)
            mob.setYRot(rotlerp(mob.getYRot(),(float)(Mth.atan2(direction.z,direction.x)*Mth.RAD_TO_DEG)-90,90));
        mob.setXRot(0);
    }
}

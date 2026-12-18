package com.mayk.sinek;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.phys.Vec3;

/** Proportional flight with real velocity braking; LivingEntity still performs normal collision movement. */
final class MinerFlightControl extends MoveControl {
    MinerFlightControl(PetEntity pet) { super(pet); }
    @Override public void tick() {
        mob.setNoGravity(true);mob.setYya(0);mob.setZza(0);mob.setXxa(0);mob.setSpeed(0);
        if(operation!=Operation.MOVE_TO) {
            mob.setDeltaMovement(mob.getDeltaMovement().scale(.8));
            return;
        }
        operation=Operation.WAIT;
        Vec3 direction=new Vec3(wantedX,wantedY,wantedZ).subtract(mob.position());
        double distance=direction.length();
        if(distance<(PetFlightPath.active((PetEntity)mob)?.002:.05)) {mob.setDeltaMovement(Vec3.ZERO);return;}
        double speed=Math.min(.40,Math.max(0,speedModifier)*(((PetEntity)mob).shouldFollowOwner() ? .14 : .1));
        Vec3 desired=direction.scale(Math.min(speed,distance*.35)/distance);
        mob.setDeltaMovement(mob.getDeltaMovement().lerp(desired,.55));
        if(direction.horizontalDistanceSqr()>.0001) {
            float yaw=(float)(Mth.atan2(direction.z,direction.x)*Mth.RAD_TO_DEG)-90;
            mob.setYRot(rotlerp(mob.getYRot(),yaw,90));
        }
        mob.setXRot(0);
    }
}

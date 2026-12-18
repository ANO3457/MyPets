package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Harvest real regenerating stone from dry adjacent air; never dig a route through the machine. */
final class StoneGeneratorWork {
    static final double MAX_REACH=2.25;
    // Leave room for the flight controller's 0.2-block arrival tolerance.
    private static final double STAND_REACH=MAX_REACH-.25;
    private static final TagKey<Block> STONE=TagKey.create(Registries.BLOCK,Sinek.id("stone_generator_blocks"));
    static boolean candidate(ServerLevel level,BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockEntity(pos)==null && level.getFluidState(pos).isEmpty()
            && level.getBlockState(pos).is(STONE) && level.getBlockState(pos).getDestroySpeed(level,pos)>=0 && outputCell(level,pos);
    }
    /** A generator output cell: stone there now, or air waiting for the next stone. */
    static boolean outputSpot(ServerLevel level,BlockPos pos) {
        if(!level.hasChunkAt(pos) || level.getBlockEntity(pos)!=null || !level.getFluidState(pos).isEmpty()) return false;
        var state=level.getBlockState(pos);
        return (state.isAir() || state.is(STONE)) && outputCell(level,pos);
    }
    /** Real generator outputs in a small cube around the block the owner clicked. */
    static java.util.List<BlockPos> outputsNear(ServerLevel level,BlockPos center,int radius) {
        var found=new java.util.ArrayList<BlockPos>();
        for(var pos:BlockPos.betweenClosed(center.offset(-radius,-radius,-radius),center.offset(radius,radius,radius)))
            if(outputSpot(level,pos)) found.add(pos.immutable());
        return found;
    }
    static int outputCount(PetEntity pet) {
        if(!(pet.level() instanceof ServerLevel level) || pet.areaVolume()==0 || pet.areaVolume()>4096) return 0;
        int count=0;for(int i=0;i<pet.areaVolume();i++) if(outputSpot(level,pet.areaAt(i))) count++;
        return count;
    }
    private static boolean outputCell(ServerLevel level,BlockPos pos) {
        boolean lava=false,water=false,ice=false;
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var neighbor=pos.relative(side);if(!level.hasChunkAt(neighbor))continue;
            var fluid=level.getFluidState(neighbor);lava|=fluid.is(net.minecraft.tags.FluidTags.LAVA);water|=fluid.is(net.minecraft.tags.FluidTags.WATER);
            ice|=level.getBlockState(neighbor).is(net.minecraft.world.level.block.Blocks.BLUE_ICE);
        }
        // Horizontal water/lava identifies the output rather than the stone floor under
        // the lava source. Down-flowing lava can also make stone in a water channel.
        boolean above=level.hasChunkAt(pos.above()) && level.getFluidState(pos.above()).is(net.minecraft.tags.FluidTags.LAVA);
        return water && (lava || above) || ice && (lava || above) && level.getBlockState(pos.below()).is(net.minecraft.world.level.block.Blocks.SOUL_SOIL);
    }
    static boolean inReach(PetEntity pet,ServerLevel level,Vec3 feet,BlockPos target) {
        if(!PetFlightPath.safeFeet(pet,level,feet) || !PetFlightPath.dryBody(pet,level,pet.getBoundingBox().move(feet.subtract(pet.position()))))return false;
        if(feet.distanceToSqr(Vec3.atCenterOf(target))>MAX_REACH*MAX_REACH || new AABB(target).inflate(.35).intersects(pet.getBoundingBox().move(feet.subtract(pet.position()))))return false;
        var hit=level.clip(new ClipContext(feet.add(0,pet.getBbHeight()*.5,0),Vec3.atCenterOf(target),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,pet));
        return hit.getType()==HitResult.Type.MISS || hit.getBlockPos().equals(target);
    }
    static void tick(PetEntity pet,ServerLevel level) {
        var state=pet.generator();var chest=pet.chest();
        if(pet.areaVolume()==0 || chest==null) {pet.status("Taş modu: alan asasıyla makine alanını ve sandığını seç");return;}
        int carried=0;for(int i=0;i<pet.inventory().getContainerSize();i++)carried+=pet.inventory().getItem(i).getCount();
        boolean deliver=carried>0 && (carried>=64*(1+pet.workLevel()) || level.getGameTime()-state.lastDelivery>=200);
        if(deliver) {
            PetWork.cancelBreak(pet);
            if(!PetWork.canDeposit(pet,chest)) {PetWork.waitForStorage(pet,level,"Taş jeneratörü sandığı dolu; yer açılmasını bekliyor");return;}
            if(!PetFlightPath.readyToDeposit(pet,level,pet.chestPos())) {PetFlightPath.approachDeposit(pet,level,pet.chestPos());pet.status("Üretilen taşları sandığa taşıyor");return;}
            if(!PetWork.depositWithAnimation(pet,level,chest))return;
            state.lastDelivery=level.getGameTime();return;
        }
        var target=pet.workTarget();
        if(target!=null && (!pet.inArea(target) || !candidate(level,target))) {PetWork.cancelBreak(pet);pet.workTarget(null);target=null;}
        if(target==null) {
            int count=pet.areaVolume();
            for(int i=0;i<Math.min(32,count);i++) {var pos=pet.areaAt(Math.floorMod(state.cursor++,count));if(candidate(level,pos)) {target=pos;pet.workTarget(pos);break;}}
            if(target==null) {pet.status("Taşın yeniden oluşmasını bekliyor");return;}
        }
        if(!inReach(pet,level,pet.position(),target)) {
            BlockPos stand=null;double score=Double.POSITIVE_INFINITY;
            for(var cell:BlockPos.betweenClosed(target.offset(-3,-2,-3),target.offset(3,3,3))) {
                var feet=PetFlightPath.anchor(pet,level,cell);
                if(feet==null || feet.distanceToSqr(Vec3.atCenterOf(target))>STAND_REACH*STAND_REACH || !inReach(pet,level,feet,target))continue;
                double distance=feet.distanceToSqr(pet.position());if(distance<score){score=distance;stand=cell.immutable();}
            }
            PetWork.cancelBreak(pet);pet.status("Lava girmeden güvenli kırma konumuna gidiyor");
            if(stand!=null)PetFlightPath.to(pet,level,stand,.04);
            else {PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);pet.status("Taşa yakın, kuru ve açık bir kırma noktası bekliyor");}
            return;
        }
        PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
        var delta=Vec3.atCenterOf(target).subtract(pet.position());float yaw=(float)(net.minecraft.util.Mth.atan2(delta.z,delta.x)*180/Math.PI)-90;
        pet.setYRot(yaw);pet.yBodyRot=yaw;pet.setYHeadRot(yaw);
        if(!PetWork.breakProgress(pet,level,target,Math.max(2,8-pet.workLevel()*2)))return;
        // Deliberately do not call the ordinary miner's lava-adjacency veto: only the
        // worker's own swept body must be dry. The water and lava source blocks stay untouched.
        int before=carried;var block=level.getBlockState(target);MinerWork.dig(pet,level,target,block);
        int after=0;for(int i=0;i<pet.inventory().getContainerSize();i++)after+=pet.inventory().getItem(i).getCount();
        state.collected+=Math.max(0,after-before);pet.workTarget(null);pet.status("Taş jeneratöründen topluyor");
    }
}

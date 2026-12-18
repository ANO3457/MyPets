package com.mayk.sinek;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.NetherFungusBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Learned planting uses allowed carried seeds, fallen seeds or the worker's own assigned chest. */
final class WoodReplanting {
    private static final TagKey<Item> SEEDS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("pet", "tree_seeds"));
    private static final java.util.WeakHashMap<PetEntity,Approach> APPROACHES=new java.util.WeakHashMap<>();
    private static final class Approach { BlockPos target; double distance=Double.POSITIVE_INFINITY;int stalls;long blockedUntil; }
    static boolean approach(PetEntity pet,ServerLevel level,BlockPos target) {
        var state=APPROACHES.computeIfAbsent(pet,p->new Approach());
        if(level.getGameTime()<state.blockedUntil) return false;
        double distance=pet.distanceToSqr(target.getX()+.5,target.getY()+.5,target.getZ()+.5);
        if(!target.equals(state.target)) {state.target=target;state.distance=distance;state.stalls=0;}
        else if(distance<state.distance-.1) {state.distance=distance;state.stalls=0;}
        else state.stalls++;
        if(state.stalls>=20) {
            state.blockedUntil=level.getGameTime()+200;state.stalls=0;pet.workTarget(null);pet.getNavigation().stop();return false;
        }
        pet.workTarget(target);PetFlightPath.to(pet,level,target,1.4*1.4);return true;
    }
    private WoodReplanting() { }
    static boolean enabled(PetEntity pet) { return pet.workLevel() >= 1 && pet.plantSaplings(); }
    static boolean allowed(PetEntity pet,ItemStack stack) {
        if(plant(stack)==null) return false;
        String key=WoodSaplings.key(stack.getItem());
        return pet.disabledSaplings().stream().noneMatch(saved->key.equals(saved) || key.equals(WoodSaplings.resolve(saved)));
    }
    static BlockState plant(ItemStack stack) {
        if (!(stack.getItem() instanceof BlockItem item)) return null;
        var block = item.getBlock();
        return stack.is(SEEDS) || block.defaultBlockState().is(net.minecraft.tags.BlockTags.SAPLINGS) || block instanceof SaplingBlock || block instanceof NetherFungusBlock
            ? block.defaultBlockState() : null;
    }
    static boolean inArea(PetEntity pet, BlockPos pos) {
        var one = pet.cornerOne(); var two = pet.cornerTwo();
        return one != null && two != null && pos.getX() >= Math.min(one.getX(),two.getX()) && pos.getX() <= Math.max(one.getX(),two.getX())
            && pos.getZ() >= Math.min(one.getZ(),two.getZ()) && pos.getZ() <= Math.max(one.getZ(),two.getZ())
            && pos.getY() >= Math.min(one.getY(),two.getY()) - 1 && pos.getY() <= Math.max(one.getY(),two.getY()) + 1;
    }
    static boolean tick(PetEntity pet, ServerLevel level) {
        if (!enabled(pet)) return false;
        int slot = -1;
        for (int i=0;i<pet.inventory().getContainerSize();i++) if (allowed(pet,pet.inventory().getItem(i))) { slot=i; break; }
        if (slot < 0) {
            var chest=pet.chest();
            if(chest!=null) for(int i=0;i<chest.getContainerSize();i++) {
                var stack=chest.getItem(i);
                if(!allowed(pet,stack) || site(pet,level,plant(stack))==null) continue;
                var home=pet.chestPos();
                if(pet.distanceToSqr(home.getX()+.5,home.getY()+1,home.getZ()+.5)>4) {pet.status("Dikimi açık fidanı kendi sandığından almaya gidiyor");return approach(pet,level,home.above());}
                var single=stack.copy();single.setCount(1);if(!pet.inventory().canAddItem(single)) return false;
                var seed=chest.removeItem(i,1);var left=pet.inventory().addItem(seed);
                if(!left.isEmpty()) {var remaining=chest.getItem(i);if(remaining.isEmpty()) chest.setItem(i,left);else {remaining.grow(left.getCount());chest.setChanged();}return false;}
                pet.status("Kendi sandığından dikim için bir fidan aldı");return true;
            }
            AABB area = new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerOne()), net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerTwo())).inflate(1,4,1);
            var seed = level.getEntitiesOfClass(ItemEntity.class,area,item -> item.isAlive() && !item.hasPickUpDelay()
                && allowed(pet,item.getItem()) && inArea(pet,item.blockPosition()))
                .stream().min(Comparator.comparingDouble(pet::distanceToSqr)).orElse(null);
            if (seed == null) return false;
            if(site(pet,level,plant(seed.getItem()))==null) return false;
            if (pet.distanceToSqr(seed) > 4) {
                pet.workTarget(seed.blockPosition()); pet.status("Ustalık: yerdeki fidanı almaya gidiyor");
                return approach(pet,level,seed.blockPosition());
            }
            var one=seed.getItem().copy();one.setCount(1);ItemStack remaining = pet.inventory().addItem(one);
            if (!remaining.isEmpty()) return false;
            var left=seed.getItem().copy();left.shrink(1);if(left.isEmpty()) seed.discard();else seed.setItem(left);
            pet.workTarget(null); pet.status("Ustalık: yerdeki fidanı aldı"); return true;
        }
        BlockState plant = plant(pet.inventory().getItem(slot));
        BlockPos target=site(pet,level,plant);
        if (target==null) return false;
        if (pet.distanceToSqr(target.getX()+.5,target.getY()+.5,target.getZ()+.5)>4) {
            pet.workTarget(target);pet.status("Ustalık: fidanı dikmeye gidiyor");
            return approach(pet,level,target);
        }
        PetFlightPath.to(pet,level,target,1.4*1.4);
        if (!level.setBlock(target,plant,3)) return false;
        pet.inventory().getItem(slot).shrink(1);pet.inventory().setChanged();
        pet.woodPlantingSites().remove(target.asLong());pet.workTarget(null);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,target.getX()+.5,target.getY()+.7,target.getZ()+.5,6,.2,.2,.2,0);
        pet.swing(net.minecraft.world.InteractionHand.MAIN_HAND);pet.rewardWork("sapling",2);
        pet.status("Ustalık: fidanı en az 5 blok aralıkla dikti");return true;
    }
    static boolean spaced(PetEntity pet,ServerLevel level,BlockPos candidate) {
        for(BlockPos nearby:BlockPos.betweenClosed(candidate.offset(-4,-1,-4),candidate.offset(4,1,4))) {
            int dx=nearby.getX()-candidate.getX(),dz=nearby.getZ()-candidate.getZ();
            if(dx*dx+dz*dz>=25) continue;
            if(level.getChunkSource().getChunkNow(nearby.getX()>>4,nearby.getZ()>>4)==null) return false;
            var state=level.getBlockState(nearby);
            if(WoodCompatibility.log(state) || state.is(net.minecraft.tags.BlockTags.SAPLINGS) || state.getBlock() instanceof SaplingBlock || state.getBlock() instanceof NetherFungusBlock) return false;
        }
        return true;
    }
    private static BlockPos site(PetEntity pet,ServerLevel level,BlockState plant) {
        BlockPos target = null;
        for (long packed : java.util.List.copyOf(pet.woodPlantingSites())) {
            BlockPos candidate=BlockPos.of(packed);
            if (!inArea(pet,candidate)) { pet.woodPlantingSites().remove(packed); continue; }
            if (level.getChunkSource().getChunkNow(candidate.getX()>>4,candidate.getZ()>>4)==null) continue;
            if (!level.getBlockState(candidate).isAir()) { pet.woodPlantingSites().remove(packed); continue; }
            if (plant.canSurvive(level,candidate) && spaced(pet,level,candidate) && (target==null || pet.distanceToSqr(candidate.getX()+.5,candidate.getY()+.5,candidate.getZ()+.5)
                < pet.distanceToSqr(target.getX()+.5,target.getY()+.5,target.getZ()+.5))) target=candidate;
        }
        // A carried seed can also be planted on suitable free soil in the selected area.
        if (target == null) for (int i=0;i<Math.min(64,pet.areaVolume());i++) {
            BlockPos sample=pet.areaAt(pet.workCursor());pet.workCursor(pet.workCursor()+1);
            for(int y=0;y<=1;y++) {
                BlockPos candidate=sample.above(y);
                if (!inArea(pet,candidate) || level.getChunkSource().getChunkNow(candidate.getX()>>4,candidate.getZ()>>4)==null
                    || !level.getBlockState(candidate).isAir() || !plant.canSurvive(level,candidate)) continue;
                if(spaced(pet,level,candidate)) {target=candidate;break;}
            }
            if(target!=null) break;
        }
        return target;
    }
}

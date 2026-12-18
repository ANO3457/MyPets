package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Mastery belongs to the pet; the temporary chest remembers its minimum required tier. */
final class ChestMastery {
    static int size(ChestRole role,int tier) {
        if(role==ChestRole.FOOD) return 36;
        if(role==ChestRole.COPIER)return new int[]{27,54,108,162}[PetMastery.level(tier)];
        return role==ChestRole.COURIER?54*(1+PetMastery.level(tier)):27+9*PetMastery.level(tier);
    }
    static boolean canAssign(ServerLevel level,BlockPos pos,int tier) {
        if(pos==null) return true;
        if(level.getBlockEntity(pos) instanceof WorkChestBlockEntity chest && chest.tier()>tier) return false;
        BlockPos second=WorkChestAccess.partner(level,pos);
        return second==null || !(level.getBlockEntity(second) instanceof WorkChestBlockEntity other) || other.tier()<=tier;
    }
    static void sync(PetEntity pet) {
        if(!(pet.level() instanceof ServerLevel level) || !pet.isTame()) return;
        for(BlockPos pos:new BlockPos[]{pet.chestPos(),pet.ingredientPos()}) {
            if(pos==null || level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) continue;
            var entry=ChestRegistry.get(level.getServer()).at(level,pos);
            if(entry==null || !entry.owner().equals(pet.getOwnerUUID()) || entry.role()==ChestRole.FOOD) continue;
            if(entry.role()==ChestRole.ALCHEMIST_OUTPUT && level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.CHEST)) WorkChestAccess.reserveOutput(level,pos,pet.getOwnerUUID());
            upgrade(level,pos,pet.workLevel());
            mode(level,pos,pet);
            var second=WorkChestAccess.partner(level,pos);if(second!=null) upgrade(level,second,pet.workLevel());
            if(second!=null)mode(level,second,pet);
        }
    }
    private static void upgrade(ServerLevel level,BlockPos pos,int tier) {
        if(level.getBlockEntity(pos) instanceof WorkChestBlockEntity chest) chest.upgradeTier(tier);
    }
    private static void mode(ServerLevel level,BlockPos pos,PetEntity pet) {
        if(pet.kind()==PetKind.MINER && level.getBlockEntity(pos) instanceof WorkChestBlockEntity chest) {
            boolean generator=pet.stoneGenerator();
            if(!generator)for(var entity:level.getAllEntities())if(entity instanceof PetEntity other && other!=pet && other.stoneGenerator()
                && other.isTame() && java.util.Objects.equals(other.getOwnerUUID(),pet.getOwnerUUID()) && ChestLifecycle.sameChest(level,pos,other.chestPos())) {generator=true;break;}
            chest.stoneGenerator(generator);
        }
    }
}

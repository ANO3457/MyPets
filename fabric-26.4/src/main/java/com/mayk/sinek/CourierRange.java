package com.mayk.sinek;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Horizontal square anchored to the assigned main depot; height is unrestricted. */
final class CourierRange {
    static final int REACH = PetJobRules.MINER_AREA_EDGE / 2;
    static boolean contains(BlockPos center, BlockPos target) {
        return center != null && target != null
            && Math.abs((long)target.getX()-center.getX()) <= REACH
            && Math.abs((long)target.getZ()-center.getZ()) <= REACH;
    }
    static boolean contains(PetEntity pet, BlockPos target) { return contains(pet.chestPos(),target); }
    static BlockPos center(ServerLevel level, UUID id) {
        var binding=ChestRegistry.get(level.getServer()).binding(id);
        return binding != null && binding.dimension().equals(level.dimension().identifier().toString()) ? binding.chest() : null;
    }
    static boolean check(ServerPlayer owner, UUID id, BlockPos target) {
        BlockPos center=center(owner.level(),id);
        if (contains(center,target)) return true;
        WorkFeedback.error(owner,(center==null ? PetText.message("feedback.pet.once_kargocunun_ana_deposunu_ata") : PetText.message("feedback.pet.sandik_kargocunun_merkezinden_uzakta_sinir_her_yonde")));
        return false;
    }
}

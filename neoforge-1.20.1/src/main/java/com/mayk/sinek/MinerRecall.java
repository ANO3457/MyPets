package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class MinerRecall {
    record Result(String message, boolean success, boolean queued) {
        Result(String message, boolean success) { this(message, success, false); }
    }
    private MinerRecall() { }
    static Result call(PetEntity pet, ServerPlayer owner) {
        if (pet.kind() != PetKind.MINER || !pet.ownedBy(owner) || !pet.isAlive())
            return new Result("Bu madenci sana ait değil veya artık hayatta değil", false);
        ServerLevel level = (ServerLevel) pet.level();
        BlockPos chest = pet.chestPos();
        if (chest == null || !level.hasChunkAt(chest) || pet.chest() == null)
            return new Result("Madencinin bağlı sandığı bulunamadı veya yüklü değil", false);
        for (int dy = 1; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            BlockPos cell = chest.offset(dx, dy, dz);
            if (!level.isInWorldBounds(cell) || !level.hasChunkAt(cell) || !level.getFluidState(cell).isEmpty()
                || !level.getFluidState(cell.above()).isEmpty()) continue;
            boolean lavaNearby = false;
            for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.values()) {
                BlockPos side = cell.relative(direction);
                if (!level.hasChunkAt(side) || level.getFluidState(side).is(net.minecraft.tags.FluidTags.LAVA)) lavaNearby = true;
            }
            if (lavaNearby) continue;
            double x = cell.getX() + 0.5, y = cell.getY() + 0.05, z = cell.getZ() + 0.5;
            double half = pet.getBbWidth() / 2.0;
            AABB body = new AABB(x - half, y, z - half, x + half, y + pet.getBbHeight(), z + half);
            if (!level.getWorldBorder().isWithinBounds(body) || !level.noCollision(pet, body)) continue;
            PetWork.cancelAnimations(pet);
            MinerWork.clear(pet);
            pet.getNavigation().stop();
            pet.teleportTo(x, y, z);
            pet.getMoveControl().setWantedPosition(x, y, z, 0);
            pet.setDeltaMovement(Vec3.ZERO);
            pet.fallDistance = 0;
            // Preserve the last work endpoint: unload before resuming its saved route.
            pet.miningTripMode(1);
            pet.miningTripCursor(-1);
            pet.status("Sandığa çağrıldı; eşyalarını boşaltıyor");
            return new Result(PetText.petName(pet) + " " + chest.toShortString()
                + " konumundaki sandığına geri çağrıldı", true);
        }
        return new Result("Sandığın çevresinde madencinin sığacağı güvenli boşluk yok", false);
    }
}

package com.mayk.sinek;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shortcut only through currently loaded, collision-free corridors; never through a wall or lava. */
final class MinerTravel {
    static int shortcutIndex(List<BlockPos> trail, int cursor, boolean backwards, BlockPos start, Predicate<BlockPos> reachable) {
        int result = cursor, direction = backwards ? -1 : 1;
        for (int index = cursor + direction, checked = 0; index >= 0 && index < trail.size() && checked < 256; index += direction, checked++) {
            BlockPos target = trail.get(index);
            if (start.distSqr(target) <= 32 * 32 && reachable.test(target)) result = index;
        }
        return result;
    }
    static Vec3 feet(BlockPos pos) {
        return new Vec3(pos.getX() + .5, pos.getY() + .18, pos.getZ() + .5);
    }

    static boolean fits(PetEntity pet, ServerLevel level, BlockPos target) {
        return anchor(pet, level, target) != null;
    }

    static Vec3 anchor(PetEntity pet, ServerLevel level, BlockPos target) {
        if (!level.hasChunkAt(target)) return null;
        Vec3 standard = feet(target);
        AABB body = pet.getBoundingBox().move(standard.subtract(pet.position()));
        // When a fence reaches into this cell, try the actual gap above it.
        return level.getBlockCollisions(pet, body).iterator().hasNext()
            ? FlightClearance.feet(pet, level, target) : standard;
    }

    static boolean clear(PetEntity pet, ServerLevel level, BlockPos target) {
        Vec3 end = anchor(pet, level, target);
        return end != null && clearBetween(pet, level, pet.position(), end);
    }

    static boolean clearBetween(PetEntity pet, ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() > 32 * 32) return false;
        AABB start = pet.getBoundingBox().move(from.subtract(pet.position())).deflate(.00001);
        if (!FlightClearance.clearSlope(pet, level, from, to, start)) return false;
        int samples = Math.max(1, (int)Math.ceil(delta.length() / .3));
        double radius = pet.getBbWidth() / 2.0 + .02;
        for (int index = 0; index <= samples; index++) {
            Vec3 feet = from.add(delta.scale((double)index / samples));
            AABB body = new AABB(feet.x-radius, feet.y+.005, feet.z-radius, feet.x+radius, feet.y+pet.getBbHeight(), feet.z+radius);
            for (BlockPos cell : BlockPos.betweenClosed((int)Math.floor(body.minX), (int)Math.floor(body.minY), (int)Math.floor(body.minZ),
                (int)Math.floor(body.maxX), (int)Math.floor(body.maxY), (int)Math.floor(body.maxZ))) {
                if (!level.hasChunkAt(cell) || !level.getFluidState(cell).isEmpty() && !level.getFluidState(cell).is(FluidTags.WATER)) return false;
                for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
                    BlockPos neighbor = cell.relative(side);
                    if (!level.hasChunkAt(neighbor) || level.getFluidState(neighbor).is(FluidTags.LAVA)) return false;
                }
            }
            if (!level.noCollision(pet, body)) return false;
        }
        return true;
    }
}

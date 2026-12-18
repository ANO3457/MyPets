package com.mayk.sinek;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** 26.x save/load helpers shared with the Fabric 26.4 game tests. */
final class GT {
    private GT() {}

    static boolean saveEntity(net.minecraft.world.entity.Entity entity, CompoundTag tag) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.level().registryAccess());
        boolean saved = entity.save(output);
        tag.merge(output.buildResult());
        return saved;
    }

    static void loadEntity(net.minecraft.world.entity.Entity entity, CompoundTag tag) {
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.level().registryAccess(), tag));
    }

    static void load(BlockEntity entity, CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, registries, tag));
    }
}

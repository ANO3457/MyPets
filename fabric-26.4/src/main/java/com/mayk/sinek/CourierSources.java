package com.mayk.sinek;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class CourierSources {
    private CourierSources() { }
    public static void blockReplaced(ServerLevel level, BlockPos pos, BlockState previous, BlockState next) {
        // Assigning/restoring a pet role swaps the shell, but preserves the physical inventory.
        boolean oldChest = previous.getBlock() instanceof ChestBlock || previous.getBlock() instanceof WorkChestBlock;
        boolean newChest = next.getBlock() instanceof ChestBlock || next.getBlock() instanceof WorkChestBlock;
        if (oldChest && newChest) return;
        PetRosterData.get(level.getServer()).forgetChestSources(level.dimension().identifier().toString(), Set.of(pos));
    }
}

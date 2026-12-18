package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;

public final class EnergyCableBlockEntity extends BlockEntity {


    public EnergyCableBlockEntity(BlockPos pos, BlockState state) {
        super(EnergySystem.CABLE_ENTITY, pos, state);
    }

    EnergyHandler energyStorage(Direction side) {
        return isRemoved() || level == null ? null : EnergyCableNetwork.storage(level, worldPosition);
    }
}

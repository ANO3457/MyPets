package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public final class EnergyCableBlockEntity extends BlockEntity {
    private LazyOptional<IEnergyStorage> energyCap;

    public EnergyCableBlockEntity(BlockPos pos, BlockState state) {
        super(EnergySystem.CABLE_ENTITY, pos, state);
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY && !remove && level != null) {
            if (energyCap == null || !energyCap.isPresent()) {
                energyCap = LazyOptional.of(() -> EnergyCableNetwork.storage(level, worldPosition));
            }
            return energyCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        if (energyCap != null) {
            energyCap.invalidate();
            energyCap = null;
        }
    }
}

package com.mayk.sinek.mixin;

import com.mayk.sinek.CourierSources;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Covers destruction by players, explosions, pistons and other mods; chunk unloading is not removal. */
@Mixin(LevelChunk.class)
abstract class CourierChestRemovalMixin {
    @Inject(method = "setBlockState", at = @At("RETURN"))
    private void sinek$forgetRemovedSource(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> callback) {
        BlockState previous = callback.getReturnValue();
        var level = ((LevelChunk)(Object)this).getLevel();
        if (previous != null && previous.hasBlockEntity() && previous.getBlock() != state.getBlock() && level instanceof ServerLevel server)
            CourierSources.blockReplaced(server, pos, previous, state);
    }
}

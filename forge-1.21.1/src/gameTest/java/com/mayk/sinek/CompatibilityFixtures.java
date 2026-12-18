package com.mayk.sinek;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(modid = "pet", bus = Mod.EventBusSubscriber.Bus.MOD)
public final class CompatibilityFixtures {
    static final Map<Long, Integer> GROWTH_TICKS = new HashMap<>();
    static Block GROWING_BLOCK;

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, helper -> {
            GROWING_BLOCK = new Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).randomTicks()) {
                @Override
                protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
                    GROWTH_TICKS.merge(new ChunkPos(pos).toLong(), 1, Integer::sum);
                }
            };
            helper.register(Sinek.id("test_growing_block"), GROWING_BLOCK);
        });
    }
}

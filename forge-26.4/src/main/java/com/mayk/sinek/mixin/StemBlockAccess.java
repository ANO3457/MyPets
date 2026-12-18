package com.mayk.sinek.mixin;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StemBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(StemBlock.class)
public interface StemBlockAccess {
    @Accessor("fruit")
    ResourceKey<Block> mypets$fruit();

    @Accessor("attachedStem")
    ResourceKey<Block> mypets$attachedStem();
}

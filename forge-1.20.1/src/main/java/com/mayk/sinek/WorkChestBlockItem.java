package com.mayk.sinek;

import java.util.function.Consumer;
import net.minecraft.world.item.BlockItem;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.fml.DistExecutor;

public final class WorkChestBlockItem extends BlockItem {
    public WorkChestBlockItem(WorkChestBlock block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        // Forge calls initializeClient inside Item.<init> before BlockItem.<init> assigns this.block,
        // so capture a lazy supplier instead of reading the block during construction.
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> consumer.accept(WorkChestItemRenderer.createExtension(() -> (WorkChestBlock) getBlock())));
    }
}

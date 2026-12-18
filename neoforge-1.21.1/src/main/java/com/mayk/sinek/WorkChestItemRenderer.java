package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;

final class WorkChestItemRenderer {
    private WorkChestItemRenderer() { }

    static IClientItemExtensions createExtension(Supplier<WorkChestBlock> blockSupplier) {
        return new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;
            private WorkChestBlockEntity itemChest;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    var mc = Minecraft.getInstance();
                    renderer = new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels()) {
                        @Override
                        public void renderByItem(ItemStack stack, ItemDisplayContext mode, PoseStack pose,
                                                 MultiBufferSource buffers, int light, int overlay) {
                            if (itemChest == null) {
                                WorkChestBlock block = blockSupplier.get();
                                if (block == null || Sinek.WORK_CHEST_ENTITY == null) return;
                                itemChest = new WorkChestBlockEntity(BlockPos.ZERO,
                                    block.defaultBlockState().setValue(WorkChestBlock.FACING, Direction.SOUTH));
                            }
                            mc.getBlockEntityRenderDispatcher().renderItem(itemChest, pose, buffers, light, overlay);
                        }
                    };
                }
                return renderer;
            }
        };
    }
}

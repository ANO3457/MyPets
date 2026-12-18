package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;

final class PetGlowLayer extends RenderLayer<PetEntity, PetModel> {
    PetGlowLayer(RenderLayerParent<PetEntity, PetModel> parent) { super(parent); }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, PetEntity pet,
                                 float limbSwing, float limbAmount, float partialTick, float age,
                                 float yaw, float pitch) {
        if (pet.isInvisible()) return;
        getParentModel().renderToBuffer(pose,
            buffers.getBuffer(RenderType.eyes(Sinek.id("textures/entity/pet_" + (pet.stoneGenerator()?"madenci_jeneratoru":pet.kind().id) + "_glow.png"))),
            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1F, 1F, 1F, 1F);
    }
}

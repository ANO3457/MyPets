package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;

final class PetGlowLayer extends RenderLayer<PetRenderState, PetModel> {
    PetGlowLayer(RenderLayerParent<PetRenderState, PetModel> parent) { super(parent); }

    @Override public void submit(PoseStack pose, SubmitNodeCollector collector, int light, PetRenderState pet,
                                 float yaw, float pitch) {
        if (pet.isInvisible) return;
        collector.order(1).submitModel(getParentModel(), pet, pose,
            RenderTypes.eyes(PetRenderer.texture(pet, "_glow")),
            LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1, null, pet.outlineColor);
    }
}

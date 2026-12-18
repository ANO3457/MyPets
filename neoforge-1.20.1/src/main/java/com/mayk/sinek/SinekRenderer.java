package com.mayk.sinek;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

public class SinekRenderer extends MobRenderer<SinekEntity, SinekModel> {
    private static final ResourceLocation TEXTURE = Sinek.id("textures/entity/sinek.png");

    public SinekRenderer(EntityRendererProvider.Context context) {
        super(context, new SinekModel(context.bakeLayer(SinekModel.LAYER)), 0.1F);
    }

    @Override
    public ResourceLocation getTextureLocation(SinekEntity entity) {
        return TEXTURE;
    }
}

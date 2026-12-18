package com.mayk.sinek;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;

public class SinekRenderer extends MobRenderer<SinekEntity, net.minecraft.client.renderer.entity.state.LivingEntityRenderState, SinekModel> {
    private static final Identifier TEXTURE = Sinek.id("textures/entity/sinek.png");

    public SinekRenderer(EntityRendererProvider.Context context) {
        super(context, new SinekModel(context.bakeLayer(SinekModel.LAYER)), 0.1F);
    }

    @Override
    public Identifier getTextureLocation(net.minecraft.client.renderer.entity.state.LivingEntityRenderState state) {
        return TEXTURE;
    }

    @Override
    public net.minecraft.client.renderer.entity.state.LivingEntityRenderState createRenderState() {
        return new net.minecraft.client.renderer.entity.state.LivingEntityRenderState();
    }
}

package com.mayk.sinek;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import com.mojang.blaze3d.vertex.PoseStack;

public class PetRenderer extends MobRenderer<PetEntity, PetModel> {
    private final PetModel normalModel,generatorModel;
    public PetRenderer(EntityRendererProvider.Context context, PetKind kind) {
        super(context, new PetModel(context.bakeLayer(PetModel.layer(kind))), 0.22F);
        normalModel=model;generatorModel=kind==PetKind.MINER?new PetModel(context.bakeLayer(PetModel.generatorLayer())):null;
        if (kind == PetKind.MINER || kind == PetKind.ALCHEMIST || kind == PetKind.LOADER || kind==PetKind.ENERGY) addLayer(new PetGlowLayer(this));
    }
    @Override public void render(PetEntity pet,float yaw,float partialTick,PoseStack pose,net.minecraft.client.renderer.MultiBufferSource buffers,int light) {
        model=pet.stoneGenerator()?generatorModel:normalModel;super.render(pet,yaw,partialTick,pose,buffers,light);
    }

    @Override protected void scale(PetEntity pet, PoseStack pose, float partialTick) {
        float scale = pet.kind() == PetKind.MINER ? 0.53F : 0.60F;
        pose.scale(scale, scale, scale);
    }

    @Override
    public ResourceLocation getTextureLocation(PetEntity entity) {
        return Sinek.id("textures/entity/pet_" + (entity.stoneGenerator()?"madenci_jeneratoru":entity.kind().id) + ".png");
    }
}

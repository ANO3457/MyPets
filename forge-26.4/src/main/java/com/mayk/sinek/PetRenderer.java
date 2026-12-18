package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;

public class PetRenderer extends MobRenderer<PetEntity, PetRenderState, PetModel> {
    private final PetModel normalModel,generatorModel;
    public PetRenderer(EntityRendererProvider.Context context, PetKind kind) {
        super(context, new PetModel(context.bakeLayer(PetModel.layer(kind))), 0.22F);
        normalModel=model;generatorModel=kind==PetKind.MINER?new PetModel(context.bakeLayer(PetModel.generatorLayer())):null;
        if (kind == PetKind.MINER || kind == PetKind.ALCHEMIST || kind == PetKind.LOADER || kind==PetKind.ENERGY) addLayer(new PetGlowLayer(this));
    }
    @Override public PetRenderState createRenderState() {return new PetRenderState();}
    @Override public void extractRenderState(PetEntity pet, PetRenderState state, float partialTick) {
        super.extractRenderState(pet, state, partialTick);
        state.kind=pet.kind();
        state.stoneGenerator=pet.stoneGenerator();
        state.energyUpgradeVisual=pet.energyUpgradeVisual();
        state.entityId=pet.getId();
        state.speed=PetCompat.clamp((float) pet.getDeltaMovement().length() * 4F, 0F, 1F);
        state.attackAnim=pet.getSwingAnimation(partialTick);
        state.celebrating=pet.isCelebrating();
        state.generatingEnergy=pet.isGeneratingEnergy();
        state.carryingCargo=pet.isCarryingCargo();
    }
    /** Models are drawn from the queued state, so choose the miner/generator body per submitted pet. */
    @Override public void submit(PetRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        model=state.stoneGenerator && generatorModel!=null?generatorModel:normalModel;
        super.submit(state, pose, collector, camera);
    }

    @Override protected void scale(PetRenderState pet, PoseStack pose) {
        float scale = pet.kind == PetKind.MINER ? 0.53F : 0.60F;
        pose.scale(scale, scale, scale);
    }

    @Override
    public Identifier getTextureLocation(PetRenderState state) {
        return texture(state, "");
    }
    static Identifier texture(PetRenderState state, String suffix) {
        return Sinek.id("textures/entity/pet_" + (state.stoneGenerator?"madenci_jeneratoru":state.kind.id) + suffix + ".png");
    }
}

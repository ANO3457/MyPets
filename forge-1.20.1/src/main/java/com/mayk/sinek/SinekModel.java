package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

public class SinekModel extends EntityModel<SinekEntity> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Sinek.id("sinek"), "main");

    private final ModelPart root;
    private final ModelPart leftWing;
    private final ModelPart rightWing;

    public SinekModel(ModelPart root) {
        this.root = root;
        this.leftWing = root.getChild("left_wing");
        this.rightWing = root.getChild("right_wing");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create()
            .texOffs(0, 0).addBox(-2.0F, -2.0F, -3.0F, 4.0F, 4.0F, 6.0F), PartPose.offset(0, 20, 0));
        root.addOrReplaceChild("head", CubeListBuilder.create()
            .texOffs(0, 10).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 3.0F, 3.0F), PartPose.offset(0, 19, -4));
        root.addOrReplaceChild("left_eye", CubeListBuilder.create()
            .texOffs(12, 10).addBox(-0.5F, -1.0F, -1.0F, 1.0F, 2.0F, 2.0F), PartPose.offset(1.7F, 19, -4.5F));
        root.addOrReplaceChild("right_eye", CubeListBuilder.create()
            .texOffs(12, 10).addBox(-0.5F, -1.0F, -1.0F, 1.0F, 2.0F, 2.0F), PartPose.offset(-1.7F, 19, -4.5F));
        root.addOrReplaceChild("left_wing", CubeListBuilder.create()
            .texOffs(0, 17).addBox(0, 0, -2, 5, 0, 4), PartPose.offset(1.5F, 18, 0));
        root.addOrReplaceChild("right_wing", CubeListBuilder.create()
            .texOffs(0, 17).addBox(-5, 0, -2, 5, 0, 4), PartPose.offset(-1.5F, 18, 0));
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public void setupAnim(SinekEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {
        float beat = Mth.sin(ageInTicks * 2.5F) * 0.8F;
        this.leftWing.zRot = beat;
        this.rightWing.zRot = -beat;
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer consumer, int packedLight,
                               int packedOverlay, float red, float green, float blue, float alpha) {
        this.root.render(poseStack, consumer, packedLight, packedOverlay, red, green, blue, alpha);
    }
}

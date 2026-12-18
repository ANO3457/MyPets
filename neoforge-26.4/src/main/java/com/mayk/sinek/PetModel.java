package com.mayk.sinek;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

public class PetModel extends EntityModel<PetRenderState> {
    private final ModelPart spirit;
    private final ModelPart head;
    private final ModelPart rightArm;
    private final ModelPart leftArm;
    private final ModelPart rightWing;
    private final ModelPart leftWing;
    private final ModelPart eyelids;
    private final ModelPart charm;
    private final ModelPart backpack;

    public static ModelLayerLocation layer(PetKind kind) {
        return new ModelLayerLocation(Sinek.id("spirit_" + kind.id), "main");
    }
    static ModelLayerLocation generatorLayer(){return new ModelLayerLocation(Sinek.id("spirit_stone_generator"),"main");}

    public PetModel(ModelPart root) {
        super(root); // entityCutout in 26.x is the old no-cull cutout default
        spirit = root.getChild("spirit");
        head = spirit.getChild("head");
        rightArm = spirit.getChild("right_arm");
        leftArm = spirit.getChild("left_arm");
        rightWing = spirit.getChild("right_wing");
        leftWing = spirit.getChild("left_wing");
        eyelids = head.getChild("eyelids");
        charm = spirit.getChild("charm");
        backpack = spirit.getChild("backpack");
    }

    @Override public void setupAnim(PetRenderState pet) {
        super.setupAnim(pet); // resets every part pose
        float age = pet.ageInTicks, yaw = pet.yRot, pitch = pet.xRot;
        if(pet.kind==PetKind.ENERGY) {
            for(int i=1;i<=3;i++) spirit.getChild("upgrade_"+i).visible=pet.energyUpgradeVisual>=i;
            for(String coil:new String[]{"coil_left","coil_right"})for(int i=1;i<=3;i++)head.getChild(coil).getChild(coil+"_upgrade_"+i).visible=pet.energyUpgradeVisual>=i;
        }
        float phase = age + (pet.entityId % 37) * 3F;
        float speed = pet.speed;
        float swing = Mth.sin(pet.attackAnim * Mth.PI);
        float cheer = pet.celebrating ? Mth.sin(phase * 0.7F) : 0F;
        spirit.y += Mth.sin(phase * 0.09F) * 0.45F + cheer * 0.28F;
        spirit.xRot = speed * 0.12F;
        spirit.zRot = Mth.sin(phase * 0.055F) * 0.025F;
        head.yRot = PetCompat.clamp(yaw * Mth.DEG_TO_RAD, -0.45F, 0.45F);
        head.xRot = PetCompat.clamp(pitch * Mth.DEG_TO_RAD, -0.25F, 0.25F);
        head.xRot += Mth.sin(phase * 0.07F) * 0.025F;
        eyelids.visible = ((int) phase % 103) < 3;
        rightArm.zRot = 0.28F + Mth.sin(phase * 0.1F) * 0.055F;
        leftArm.zRot = -rightArm.zRot;
        rightArm.xRot = -0.18F - swing * 1.15F;
        leftArm.xRot = -0.1F - swing * 0.35F;
        if(pet.kind.constructor() && swing>0) {
            rightArm.xRot=-.25F-swing*1.65F;rightArm.zRot=.16F+swing*.12F;
            leftArm.xRot=-.15F-swing*.8F;leftArm.zRot=-.22F;
            spirit.xRot+=swing*.1F;head.xRot+=swing*.13F;
        }
        if(pet.stoneGenerator && swing>0) {
            // The server's real mining swing drives the attached pickaxe, including
            // its follow-through after a fast break. No swing while merely travelling.
            // This model's pick head is above the hand. Positive pitch brings
            // that head forward; a negative pitch would hide it behind the helmet.
            rightArm.xRot=.15F+swing*1.45F;rightArm.zRot=-.12F;
            rightArm.z-=swing*3F;
            leftArm.xRot=-.15F-swing*.65F;leftArm.zRot=-.3F;
            spirit.xRot+=swing*.16F;head.xRot+=swing*.12F;
        }
        if(pet.kind==PetKind.ENERGY && pet.generatingEnergy) {
            rightArm.xRot=-.45F+Mth.sin(phase*.25F)*.18F;leftArm.xRot=-.45F-Mth.sin(phase*.25F)*.18F;
            head.getChild("coil_left").zRot=Mth.sin(phase*.18F)*.12F;
            head.getChild("coil_right").zRot=-Mth.sin(phase*.18F)*.12F;
        }
        if (pet.celebrating && swing < 0.1F) {
            rightArm.zRot += 0.48F + cheer * 0.12F;
            leftArm.zRot -= 0.48F + cheer * 0.12F;
        }
        float flap = Mth.sin(phase * (0.42F + speed * 0.16F)) * (0.18F + speed * 0.12F);
        leftWing.zRot = -0.38F + flap;
        rightWing.zRot = 0.38F - flap;
        charm.zRot = Mth.sin(phase * 0.08F) * 0.045F;
        backpack.xRot = -speed * 0.05F;
        backpack.y += pet.carryingCargo ? Mth.sin(phase * 0.13F) * 0.14F : 0F;
        for (String leaf : new String[]{"sprout_left", "sprout_right", "leaf_left", "leaf_right", "ear_left", "ear_right"}) {
            if (head.hasChild(leaf)) {
                ModelPart part = head.getChild(leaf);
                part.zRot += Mth.sin(phase * 0.11F) * 0.045F;
            }
        }
    }
}

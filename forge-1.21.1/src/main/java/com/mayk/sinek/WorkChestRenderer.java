package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.core.BlockPos;

/** Native chest footprint/hinges, with original pet-matched skins and lid-attached ornaments. */
public final class WorkChestRenderer implements BlockEntityRenderer<WorkChestBlockEntity> {
    private record Parts(ModelPart lid, ModelPart lock, ModelPart bottom, ResourceLocation texture, ResourceLocation glow) { }
    private final EnumMap<ChestRole, EnumMap<ChestType, Parts>> models = new EnumMap<>(ChestRole.class);
    private final EnumMap<ChestType,Parts> generatorModels=new EnumMap<>(ChestType.class);
    private record MasteryParts(ModelPart bottom,ModelPart lid,ResourceLocation texture) { }
    private final EnumMap<ChestType,MasteryParts[]> mastery=new EnumMap<>(ChestType.class);

    public WorkChestRenderer(BlockEntityRendererProvider.Context context) {
        for(ChestType type:ChestType.values()) {
            ModelPart generator=StoneGeneratorChestArt.create(type).bakeRoot();
            String generatorPath="textures/entity/work_chest/tas_jeneratoru_sandigi_"+type.getSerializedName();
            generatorModels.put(type,new Parts(generator.getChild("lid"),generator.getChild("lock"),generator.getChild("bottom"),Sinek.id(generatorPath+".png"),Sinek.id(generatorPath+"_glow.png")));
            MasteryParts[] tiers=new MasteryParts[4];
            for(int tier=1;tier<=3;tier++) {
                ModelPart model=ChestMasteryArt.create(type,tier).bakeRoot();
                tiers[tier]=new MasteryParts(model.getChild("bottom"),model.getChild("lid"),
                    ResourceLocation.fromNamespaceAndPath("pet","textures/entity/work_chest/mastery_t"+tier+"_"+type.getSerializedName()+".png"));
            }
            mastery.put(type,tiers);
        }
        for (ChestRole role : ChestRole.values()) {
            if (role == ChestRole.FOOD) continue;
            EnumMap<ChestType, Parts> variants = new EnumMap<>(ChestType.class);
            for (ChestType type : ChestType.values()) {
                ModelPart model = WorkChestArt.create(role, type).bakeRoot();
                String path = "textures/entity/work_chest/" + role.id + "_" + type.getSerializedName();
                ResourceLocation glow = role == ChestRole.MINER || role == ChestRole.ALCHEMIST || role == ChestRole.ALCHEMIST_OUTPUT
                    ? ResourceLocation.fromNamespaceAndPath("pet", path + "_glow.png") : null;
                variants.put(type, new Parts(model.getChild("lid"), model.getChild("lock"), model.getChild("bottom"),
                    ResourceLocation.fromNamespaceAndPath("pet", path + ".png"), glow));
            }
            models.put(role, variants);
        }
    }

    @Override public void render(WorkChestBlockEntity chest, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        if (!(chest.getBlockState().getBlock() instanceof WorkChestBlock block)) return;
        if (block.role() == ChestRole.FOOD) return; // The open woven basket uses its own baked block/item model.
        ChestType type = chest.getBlockState().getValue(WorkChestBlock.TYPE);
        Parts parts = block.role()==ChestRole.MINER && chest.stoneGenerator()?generatorModels.get(type):models.get(block.role()).get(type);
        ModelPart lid = parts.lid(), lock = parts.lock(), bottom = parts.bottom();
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-chest.getBlockState().getValue(WorkChestBlock.FACING).toYRot()));
        pose.translate(-0.5, -0.5, -0.5);
        float openness = chest.getOpenNess(partialTick);
        if (chest.getLevel() != null) {
            BlockPos partner = WorkChestAccess.partner(chest.getLevel(), chest.getBlockPos());
            if (partner != null && chest.getLevel().getBlockEntity(partner) instanceof WorkChestBlockEntity second)
                openness = Math.max(openness, second.getOpenNess(partialTick));
        }
        float opening = 1F - openness;
        opening = 1F - opening * opening * opening;
        lid.xRot = -opening * ((float) Math.PI / 2F);
        lock.xRot = lid.xRot;
        var vertices = buffers.getBuffer(RenderType.entityCutout(parts.texture()));
        bottom.render(pose, vertices, light, overlay);
        lid.render(pose, vertices, light, overlay);
        lock.render(pose, vertices, light, overlay);
        if (parts.glow() != null) {
            var emission = buffers.getBuffer(RenderType.eyes(parts.glow()));
            bottom.render(pose, emission, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, overlay);
            lid.render(pose, emission, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, overlay);
            lock.render(pose, emission, net.minecraft.client.renderer.LightTexture.FULL_BRIGHT, overlay);
        }
        int tier=chest.tier();
        if(tier>0) {
            MasteryParts detail=mastery.get(type)[tier];
            detail.lid().xRot=lid.xRot;
            var trim=buffers.getBuffer(RenderType.entityCutout(detail.texture()));
            detail.bottom().render(pose,trim,light,overlay);
            detail.lid().render(pose,trim,light,overlay);
        }
        pose.popPose();
    }
}

package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.EnumMap;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Native chest footprint/hinges, with original pet-matched skins and lid-attached ornaments. */
public final class WorkChestRenderer implements BlockEntityRenderer<WorkChestBlockEntity, WorkChestRenderer.State> {
    /** Bottom, lid and lock of one baked chest; the lid pose comes from the queued openness, not shared state. */
    static final class LidModel extends Model<Float> {
        private final ModelPart lid;
        private final ModelPart lock;
        LidModel(ModelPart root) {
            // 1.20/1.21 RenderType.entityCutout culled back faces; in 26.x that is entityCutoutCull.
            super(root, RenderTypes::entityCutoutCull);
            lid=root.getChild("lid");
            lock=root.hasChild("lock")?root.getChild("lock"):null;
        }
        @Override public void setupAnim(Float opening) {
            super.setupAnim(opening);
            lid.xRot=-opening*((float)Math.PI/2F);
            if(lock!=null) lock.xRot=lid.xRot;
        }
    }
    private record Parts(LidModel model, Identifier texture, Identifier glow) { }
    private final EnumMap<ChestRole, EnumMap<ChestType, Parts>> models = new EnumMap<>(ChestRole.class);
    private final EnumMap<ChestType,Parts> generatorModels=new EnumMap<>(ChestType.class);
    private record MasteryParts(LidModel model,Identifier texture) { }
    private final EnumMap<ChestType,MasteryParts[]> mastery=new EnumMap<>(ChestType.class);

    public static final class State extends BlockEntityRenderState {
        Parts parts;
        float yaw, opening;
        int tier;
        ChestType type=ChestType.SINGLE;
    }

    public WorkChestRenderer(BlockEntityRendererProvider.Context context) {
        for(ChestType type:ChestType.values()) {
            ModelPart generator=StoneGeneratorChestArt.create(type).bakeRoot();
            String generatorPath="textures/entity/work_chest/tas_jeneratoru_sandigi_"+type.getSerializedName();
            generatorModels.put(type,new Parts(new LidModel(generator),Sinek.id(generatorPath+".png"),Sinek.id(generatorPath+"_glow.png")));
            MasteryParts[] tiers=new MasteryParts[4];
            for(int tier=1;tier<=3;tier++) {
                ModelPart model=ChestMasteryArt.create(type,tier).bakeRoot();
                tiers[tier]=new MasteryParts(new LidModel(model),
                    Identifier.fromNamespaceAndPath("pet","textures/entity/work_chest/mastery_t"+tier+"_"+type.getSerializedName()+".png"));
            }
            mastery.put(type,tiers);
        }
        for (ChestRole role : ChestRole.values()) {
            if (role == ChestRole.FOOD) continue;
            EnumMap<ChestType, Parts> variants = new EnumMap<>(ChestType.class);
            for (ChestType type : ChestType.values()) {
                ModelPart model = WorkChestArt.create(role, type).bakeRoot();
                String path = "textures/entity/work_chest/" + role.id + "_" + type.getSerializedName();
                Identifier glow = role == ChestRole.MINER || role == ChestRole.ALCHEMIST || role == ChestRole.ALCHEMIST_OUTPUT
                    ? Identifier.fromNamespaceAndPath("pet", path + "_glow.png") : null;
                variants.put(type, new Parts(new LidModel(model), Identifier.fromNamespaceAndPath("pet", path + ".png"), glow));
            }
            models.put(role, variants);
        }
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(WorkChestBlockEntity chest, State state, float partialTick, Vec3 camera,
                                             ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(chest, state, partialTick, camera, breakProgress);
        state.parts = null;
        if (!(chest.getBlockState().getBlock() instanceof WorkChestBlock block)) return;
        if (block.role() == ChestRole.FOOD) return; // The open woven basket uses its own baked block/item model.
        state.type = chest.getBlockState().getValue(WorkChestBlock.TYPE);
        state.parts = block.role()==ChestRole.MINER && chest.stoneGenerator()?generatorModels.get(state.type):models.get(block.role()).get(state.type);
        state.yaw = -chest.getBlockState().getValue(WorkChestBlock.FACING).toYRot();
        float openness = chest.getOpenNess(partialTick);
        if (chest.getLevel() != null) {
            BlockPos partner = WorkChestAccess.partner(chest.getLevel(), chest.getBlockPos());
            if (partner != null && chest.getLevel().getBlockEntity(partner) instanceof WorkChestBlockEntity second)
                openness = Math.max(openness, second.getOpenNess(partialTick));
        }
        float opening = 1F - openness;
        state.opening = 1F - opening * opening * opening;
        state.tier = chest.tier();
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        Parts parts = state.parts;
        if (parts == null) return;
        int light = state.lightCoords, overlay = OverlayTexture.NO_OVERLAY;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.rotate(Axis.YP.rotationDegrees(state.yaw));
        pose.translate(-0.5, -0.5, -0.5);
        collector.submitModel(parts.model(), state.opening, pose, RenderTypes.entityCutoutCull(parts.texture()), light, overlay, -1, null, 0);
        if (parts.glow() != null)
            collector.submitModel(parts.model(), state.opening, pose, RenderTypes.eyes(parts.glow()), LightCoordsUtil.FULL_BRIGHT, overlay, -1, null, 0);
        if(state.tier>0) {
            MasteryParts detail=mastery.get(state.type)[state.tier];
            collector.submitModel(detail.model(), state.opening, pose, RenderTypes.entityCutoutCull(detail.texture()), light, overlay, -1, null, 0);
        }
        pose.popPose();
    }
}

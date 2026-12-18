package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.function.Consumer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.properties.ChestType;
import org.joml.Vector3fc;

/**
 * Item form of a work chest: the closed single chest, facing south, drawn like the old
 * BuiltinItemRenderer that rendered a SOUTH-facing WorkChestBlockEntity (no tier, no generator skin).
 */
final class WorkChestItemRenderer implements NoDataSpecialModelRenderer {
    static final Identifier TYPE_ID = Sinek.id("work_chest");
    private final WorkChestRenderer.LidModel model;
    private final Identifier texture;
    private final Identifier glow;

    private WorkChestItemRenderer(ChestRole role) {
        model = new WorkChestRenderer.LidModel(WorkChestArt.create(role, ChestType.SINGLE).bakeRoot());
        String path = "textures/entity/work_chest/" + role.id + "_" + ChestType.SINGLE.getSerializedName();
        texture = Sinek.id(path + ".png");
        glow = role == ChestRole.MINER || role == ChestRole.ALCHEMIST || role == ChestRole.ALCHEMIST_OUTPUT ? Sinek.id(path + "_glow.png") : null;
    }

    @Override public void submit(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
        collector.submitModel(model, 0F, pose, RenderTypes.entityCutoutCull(texture), light, overlay, -1, null, outline);
        if (glow != null) collector.submitModel(model, 0F, pose, RenderTypes.eyes(glow), LightCoordsUtil.FULL_BRIGHT, overlay, -1, null, 0);
    }

    @Override public void getExtents(Consumer<Vector3fc> output) {
        model.setupAnim(0F);
        model.root().getExtentsForGui(new PoseStack(), output);
    }

    record Unbaked(ChestRole role) implements NoDataSpecialModelRenderer.Unbaked {
        private static final Codec<ChestRole> ROLE = Codec.STRING.comapFlatMap(id -> Arrays.stream(ChestRole.values())
            .filter(role -> role != ChestRole.FOOD && role.id.equals(id)).findFirst()
            .map(DataResult::success).orElseGet(() -> DataResult.error(() -> "Unknown work chest role " + id)), role -> role.id);
        static final MapCodec<Unbaked> MAP_CODEC = ROLE.fieldOf("role").xmap(Unbaked::new, Unbaked::role);
        @Override public MapCodec<Unbaked> type() { return MAP_CODEC; }
        @Override public WorkChestItemRenderer bake(SpecialModelRenderer.BakingContext context) { return new WorkChestItemRenderer(role); }
    }
}

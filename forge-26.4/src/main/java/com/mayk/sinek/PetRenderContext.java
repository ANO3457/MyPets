package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;

/** What KeeperBorders/CopierPreview need from a frame; filled by LevelRendererSubmitMixin (Forge has no custom-geometry event). */
public final class PetRenderContext {
    private final PoseStack poseStack;
    private final LevelRenderState levelRenderState;
    private final SubmitNodeCollector collector;

    public PetRenderContext(PoseStack poseStack, LevelRenderState levelRenderState, SubmitNodeCollector collector) {
        this.poseStack = poseStack;
        this.levelRenderState = levelRenderState;
        this.collector = collector;
    }

    PoseStack getPoseStack() { return poseStack; }
    LevelRenderState getLevelRenderState() { return levelRenderState; }
    SubmitNodeCollector getSubmitNodeCollector() { return collector; }

    public static void submit(PetRenderContext context) {
        CopierPreview.render(context);
        KeeperBorders.render(context);
    }
}

package com.mayk.sinek.mixin;

import com.mayk.sinek.PetRenderContext;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Same frame point NeoForge's SubmitCustomGeometryEvent and Fabric's COLLECT_SUBMITS use: after world features, before gizmos. */
@Mixin(LevelRenderer.class)
abstract class LevelRendererSubmitMixin {
    @Inject(method = "submitFeatures", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/renderer/LevelRenderer;finalizeGizmoCollection()V"))
    private void mypets$submitPetGeometry(LevelRenderState levelRenderState, SubmitNodeCollector collector, boolean renderOutline, CallbackInfo ci) {
        // The vanilla pose stack of this method is a fresh identity stack, so a new one is equivalent.
        PetRenderContext.submit(new PetRenderContext(new PoseStack(), levelRenderState, collector));
    }
}

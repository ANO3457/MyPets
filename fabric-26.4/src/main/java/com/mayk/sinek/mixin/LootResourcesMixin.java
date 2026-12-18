package com.mayk.sinek.mixin;

import com.mayk.sinek.PetEggLoot;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.server.RegistryLayer;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ReloadableServerRegistries.class)
final class LootResourcesMixin {
    @Inject(method = "reload", at = @At("HEAD"))
    private static void mypets$collectBonusTables(LayeredRegistryAccess<RegistryLayer> registries,
        java.util.List<net.minecraft.core.Registry.PendingTags<?>> updatedTags, ResourceManager manager, Executor executor,
        CallbackInfoReturnable<CompletableFuture<ReloadableServerRegistries.LoadResult>> callback) {
        PetEggLoot.beginReload(manager);
    }
}

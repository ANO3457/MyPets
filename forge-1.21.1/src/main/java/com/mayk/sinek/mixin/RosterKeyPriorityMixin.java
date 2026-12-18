package com.mayk.sinek.mixin;

import com.mayk.sinek.SinekClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class RosterKeyPriorityMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"))
    private void pet$prioritizeRosterKey(CallbackInfo callback) {
        SinekClient.prioritizeRosterKey((Minecraft) (Object) this);
    }
}

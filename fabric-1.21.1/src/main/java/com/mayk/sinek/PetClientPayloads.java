package com.mayk.sinek;

import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

final class PetClientPayloads {
    private PetClientPayloads() {
    }

    static void receive(ResourceLocation id, BiConsumer<Minecraft, FriendlyByteBuf> receiver) {
        ClientPlayNetworking.registerGlobalReceiver(PetPayloads.type(id), (payload, context) -> {
            var buffer = payload.buffer();
            try {
                receiver.accept(context.client(), buffer);
            } finally {
                buffer.release();
            }
        });
    }

    static void send(ResourceLocation id, FriendlyByteBuf buffer) {
        ClientPlayNetworking.send(PetPayloads.encode(id, buffer));
    }
}

package com.mayk.sinek;

import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

final class PetPayloads {
    private static final Map<ResourceLocation, CustomPacketPayload.Type<Payload>> TYPES = new HashMap<>();

    record Payload(CustomPacketPayload.Type<Payload> type, byte[] data) implements CustomPacketPayload {
        FriendlyByteBuf buffer() {
            return new FriendlyByteBuf(Unpooled.wrappedBuffer(data));
        }
    }

    @FunctionalInterface
    interface ServerReceiver {
        void receive(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buffer);
    }

    private PetPayloads() {
    }

    static CustomPacketPayload.Type<Payload> type(ResourceLocation id) {
        return TYPES.computeIfAbsent(id, CustomPacketPayload.Type::new);
    }

    static Payload encode(ResourceLocation id, FriendlyByteBuf buffer) {
        try {
            return new Payload(type(id), ByteBufUtil.getBytes(buffer));
        } finally {
            buffer.release();
        }
    }

    private static StreamCodec<RegistryFriendlyByteBuf, Payload> codec(ResourceLocation id, int limit) {
        return StreamCodec.of((buffer, packet) -> buffer.writeByteArray(packet.data()),
            buffer -> new Payload(type(id), buffer.readByteArray(limit)));
    }

    static void registerClientbound() {
        for (var id : List.of(CopierPackets.CHOOSE, CopierPackets.OVERWRITE, CopierPackets.RESET_CONFIRM,
            CopierPackets.SAVED, CopierPackets.MODE_STARTED, CopierPackets.SHEET, PetPouchPackets.OPEN,
            PetRosterPackets.OPEN, PetRosterPackets.HIGHLIGHTS, PetRosterPackets.KEEPER_REGION,
            PetPackets.OPEN, PetPackets.INVENTORY)) {
            PayloadTypeRegistry.playS2C().register(type(id), codec(id, 1024 * 1024 - 8));
        }
    }

    static void receive(ResourceLocation id, ServerReceiver receiver) {
        PayloadTypeRegistry.playC2S().register(type(id), codec(id, 32760));
        ServerPlayNetworking.registerGlobalReceiver(type(id), (payload, context) -> {
            var buffer = payload.buffer();
            try {
                receiver.receive(context.player().server, context.player(), buffer);
            } finally {
                buffer.release();
            }
        });
    }

    static void send(ServerPlayer player, ResourceLocation id, FriendlyByteBuf buffer) {
        var payload = encode(id, buffer);
        if (ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}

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
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

final class PetPayloads {
    private static final Map<Identifier, CustomPacketPayload.Type<Payload>> TYPES = new HashMap<>();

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

    static CustomPacketPayload.Type<Payload> type(Identifier id) {
        return TYPES.computeIfAbsent(id, CustomPacketPayload.Type::new);
    }

    static Payload encode(Identifier id, FriendlyByteBuf buffer) {
        try {
            return new Payload(type(id), ByteBufUtil.getBytes(buffer));
        } finally {
            buffer.release();
        }
    }

    private static StreamCodec<RegistryFriendlyByteBuf, Payload> codec(Identifier id, int limit) {
        return StreamCodec.of((buffer, packet) -> buffer.writeByteArray(packet.data()),
            buffer -> new Payload(type(id), buffer.readByteArray(limit)));
    }

    static void registerClientbound() {
        for (var id : List.of(CopierPackets.CHOOSE, CopierPackets.OVERWRITE, CopierPackets.RESET_CONFIRM,
            CopierPackets.SAVED, CopierPackets.MODE_STARTED, CopierPackets.SHEET, PetPouchPackets.OPEN,
            PetRosterPackets.OPEN, PetRosterPackets.HIGHLIGHTS, PetRosterPackets.KEEPER_REGION,
            PetPackets.OPEN, PetPackets.INVENTORY)) {
            PayloadTypeRegistry.clientboundPlay().register(type(id), codec(id, 1024 * 1024 - 8));
        }
    }

    static void receive(Identifier id, ServerReceiver receiver) {
        PayloadTypeRegistry.serverboundPlay().register(type(id), codec(id, 32760));
        ServerPlayNetworking.registerGlobalReceiver(type(id), (payload, context) -> {
            var buffer = payload.buffer();
            try {
                receiver.receive(context.player().level().getServer(), context.player(), buffer);
            } finally {
                buffer.release();
            }
        });
    }

    static void send(ServerPlayer player, Identifier id, FriendlyByteBuf buffer) {
        var payload = encode(id, buffer);
        if (ServerPlayNetworking.canSend(player, payload.type())) {
            ServerPlayNetworking.send(player, payload);
        }
    }
}

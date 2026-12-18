package com.mayk.sinek;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

public final class SinekNetwork {
    private SinekNetwork() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(S2CNbtPacket.TYPE, StreamCodec.ofMember(S2CNbtPacket::encode, S2CNbtPacket::decode), S2CNbtPacket::handle);
        registrar.playToServer(C2SPetAction.TYPE, StreamCodec.ofMember(C2SPetAction::encode, C2SPetAction::decode), C2SPetAction::handle);
        registrar.playToServer(C2SPouchSelect.TYPE, StreamCodec.ofMember(C2SPouchSelect::encode, C2SPouchSelect::decode), C2SPouchSelect::handle);
        registrar.playToServer(C2SRosterRequest.TYPE, StreamCodec.ofMember(C2SRosterRequest::encode, C2SRosterRequest::decode), C2SRosterRequest::handle);
        registrar.playToServer(C2SRosterAction.TYPE, StreamCodec.ofMember(C2SRosterAction::encode, C2SRosterAction::decode), C2SRosterAction::handle);
        registrar.playToServer(C2SCopierManage.TYPE, StreamCodec.ofMember(C2SCopierManage::encode, C2SCopierManage::decode), C2SCopierManage::handle);
        registrar.playToServer(C2SCopierAction.TYPE, StreamCodec.ofMember(C2SCopierAction::encode, C2SCopierAction::decode), C2SCopierAction::handle);
        registrar.playToServer(C2SCopierRename.TYPE, StreamCodec.ofMember(C2SCopierRename::encode, C2SCopierRename::decode), C2SCopierRename::handle);
        registrar.playToServer(C2SChestSort.TYPE, StreamCodec.ofMember(C2SChestSort::encode, C2SChestSort::decode), C2SChestSort::handle);
    }

    public static void sendToPlayer(ServerPlayer player, ResourceLocation channel, CompoundTag data) {
        PacketDistributor.sendToPlayer(player, new S2CNbtPacket(channel, data));
    }

    public static void sendToServer(CustomPacketPayload packet) {
        PacketDistributor.sendToServer(packet);
    }

    public record S2CNbtPacket(ResourceLocation channel, CompoundTag data) implements CustomPacketPayload {
        private static final Type<S2CNbtPacket> TYPE = new Type<>(Sinek.id("ui"));

        @Override
        public Type<S2CNbtPacket> type() {
            return TYPE;
        }

        static void encode(S2CNbtPacket msg, FriendlyByteBuf buf) {
            buf.writeResourceLocation(msg.channel);
            buf.writeNbt(msg.data);
        }

        static S2CNbtPacket decode(FriendlyByteBuf buf) {
            return new S2CNbtPacket(buf.readResourceLocation(), buf.readNbt());
        }

        static void handle(S2CNbtPacket msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> SinekClient.handlePacket(msg.channel, msg.data));

        }
    }

    public record C2SPetAction(int entityId, String action, String key) implements CustomPacketPayload {
        private static final Type<C2SPetAction> TYPE = new Type<>(Sinek.id("pet_action"));

        @Override
        public Type<C2SPetAction> type() {
            return TYPE;
        }

        static void encode(C2SPetAction msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.entityId);
            buf.writeUtf(msg.action, 32);
            buf.writeUtf(msg.key, 128);
        }

        static C2SPetAction decode(FriendlyByteBuf buf) {
            return new C2SPetAction(buf.readVarInt(), buf.readUtf(32), buf.readUtf(128));
        }

        static void handle(C2SPetAction msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) PetPackets.handleAction(player, msg.entityId, msg.action, msg.key);
            });

        }
    }

    public record C2SPouchSelect(boolean offhand, UUID bag, UUID pet) implements CustomPacketPayload {
        private static final Type<C2SPouchSelect> TYPE = new Type<>(Sinek.id("pouch_select"));

        @Override
        public Type<C2SPouchSelect> type() {
            return TYPE;
        }

        static void encode(C2SPouchSelect msg, FriendlyByteBuf buf) {
            buf.writeBoolean(msg.offhand);
            buf.writeUUID(msg.bag);
            buf.writeUUID(msg.pet);
        }

        static C2SPouchSelect decode(FriendlyByteBuf buf) {
            return new C2SPouchSelect(buf.readBoolean(), buf.readUUID(), buf.readUUID());
        }

        static void handle(C2SPouchSelect msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) PetPouchPackets.handleSelect(player, msg.offhand, msg.bag, msg.pet);
            });

        }
    }

    public record C2SRosterRequest() implements CustomPacketPayload {
        private static final Type<C2SRosterRequest> TYPE = new Type<>(Sinek.id("roster_request"));

        @Override
        public Type<C2SRosterRequest> type() {
            return TYPE;
        }

        static void encode(C2SRosterRequest msg, FriendlyByteBuf buf) { }

        static C2SRosterRequest decode(FriendlyByteBuf buf) {
            return new C2SRosterRequest();
        }

        static void handle(C2SRosterRequest msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) PetRosterPackets.open(player);
            });

        }
    }

    public record C2SRosterAction(UUID id, String action) implements CustomPacketPayload {
        private static final Type<C2SRosterAction> TYPE = new Type<>(Sinek.id("roster_action"));

        @Override
        public Type<C2SRosterAction> type() {
            return TYPE;
        }

        static void encode(C2SRosterAction msg, FriendlyByteBuf buf) {
            buf.writeUUID(msg.id);
            buf.writeUtf(msg.action, 256);
        }

        static C2SRosterAction decode(FriendlyByteBuf buf) {
            return new C2SRosterAction(buf.readUUID(), buf.readUtf(256));
        }

        static void handle(C2SRosterAction msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) PetRosterPackets.handleAction(player, msg.id, msg.action);
            });

        }
    }

    public record C2SCopierManage(String action, UUID token, UUID id, boolean offhand) implements CustomPacketPayload {
        private static final Type<C2SCopierManage> TYPE = new Type<>(Sinek.id("copier_manage"));

        @Override
        public Type<C2SCopierManage> type() {
            return TYPE;
        }

        static void encode(C2SCopierManage msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.action, 24);
            buf.writeUUID(msg.token);
            buf.writeUUID(msg.id);
            buf.writeBoolean(msg.offhand);
        }

        static C2SCopierManage decode(FriendlyByteBuf buf) {
            return new C2SCopierManage(buf.readUtf(24), buf.readUUID(), buf.readUUID(), buf.readBoolean());
        }

        static void handle(C2SCopierManage msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) CopierPackets.handleManage(player, msg.action, msg.token, msg.id, msg.offhand);
            });

        }
    }

    public record C2SCopierAction(UUID id, String action, String key) implements CustomPacketPayload {
        private static final Type<C2SCopierAction> TYPE = new Type<>(Sinek.id("copier_action"));

        @Override
        public Type<C2SCopierAction> type() {
            return TYPE;
        }

        static void encode(C2SCopierAction msg, FriendlyByteBuf buf) {
            buf.writeUUID(msg.id);
            buf.writeUtf(msg.action, 24);
            buf.writeUtf(msg.key, 80);
        }

        static C2SCopierAction decode(FriendlyByteBuf buf) {
            return new C2SCopierAction(buf.readUUID(), buf.readUtf(24), buf.readUtf(80));
        }

        static void handle(C2SCopierAction msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) CopierPackets.apply(player, msg.id, msg.action, msg.key);
            });

        }
    }

    public record C2SCopierRename(boolean offhand, UUID id, String name) implements CustomPacketPayload {
        private static final Type<C2SCopierRename> TYPE = new Type<>(Sinek.id("blueprint_rename"));

        @Override
        public Type<C2SCopierRename> type() {
            return TYPE;
        }

        static void encode(C2SCopierRename msg, FriendlyByteBuf buf) {
            buf.writeBoolean(msg.offhand);
            buf.writeUUID(msg.id);
            buf.writeUtf(msg.name, 40);
        }

        static C2SCopierRename decode(FriendlyByteBuf buf) {
            return new C2SCopierRename(buf.readBoolean(), buf.readUUID(), buf.readUtf(40));
        }

        static void handle(C2SCopierRename msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) CopierPackets.handleRename(player, msg.offhand, msg.id, msg.name);
            });

        }
    }

    public record C2SChestSort(int menuId) implements CustomPacketPayload {
        private static final Type<C2SChestSort> TYPE = new Type<>(Sinek.id("chest_sort"));

        @Override
        public Type<C2SChestSort> type() {
            return TYPE;
        }

        static void encode(C2SChestSort msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.menuId);
        }

        static C2SChestSort decode(FriendlyByteBuf buf) {
            return new C2SChestSort(buf.readVarInt());
        }

        static void handle(C2SChestSort msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)) return;
                if (player != null) ChestSortPackets.sortOpen(player, msg.menuId);
            });

        }
    }
}

package com.mayk.sinek;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

public final class SinekNetwork {
    private static final int PROTOCOL = 1;
    public static final SimpleChannel CHANNEL = ChannelBuilder.named(Sinek.id("main"))
        .networkProtocolVersion(PROTOCOL)
        .simpleChannel();
    private static boolean registered;

    private SinekNetwork() {
    }

    public static void register() {
        if (registered) return;
        registered = true;
        CHANNEL.messageBuilder(S2CNbtPacket.class, NetworkDirection.PLAY_TO_CLIENT)
            .encoder(S2CNbtPacket::encode).decoder(S2CNbtPacket::decode).consumerMainThread(S2CNbtPacket::handle).add();
        CHANNEL.messageBuilder(C2SPetAction.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SPetAction::encode).decoder(C2SPetAction::decode).consumerMainThread(C2SPetAction::handle).add();
        CHANNEL.messageBuilder(C2SPouchSelect.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SPouchSelect::encode).decoder(C2SPouchSelect::decode).consumerMainThread(C2SPouchSelect::handle).add();
        CHANNEL.messageBuilder(C2SRosterRequest.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SRosterRequest::encode).decoder(C2SRosterRequest::decode).consumerMainThread(C2SRosterRequest::handle).add();
        CHANNEL.messageBuilder(C2SRosterAction.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SRosterAction::encode).decoder(C2SRosterAction::decode).consumerMainThread(C2SRosterAction::handle).add();
        CHANNEL.messageBuilder(C2SCopierManage.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SCopierManage::encode).decoder(C2SCopierManage::decode).consumerMainThread(C2SCopierManage::handle).add();
        CHANNEL.messageBuilder(C2SCopierAction.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SCopierAction::encode).decoder(C2SCopierAction::decode).consumerMainThread(C2SCopierAction::handle).add();
        CHANNEL.messageBuilder(C2SCopierRename.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SCopierRename::encode).decoder(C2SCopierRename::decode).consumerMainThread(C2SCopierRename::handle).add();
        CHANNEL.messageBuilder(C2SChestSort.class, NetworkDirection.PLAY_TO_SERVER)
            .encoder(C2SChestSort::encode).decoder(C2SChestSort::decode).consumerMainThread(C2SChestSort::handle).add();
    }

    public static void sendToPlayer(ServerPlayer player, Identifier channel, CompoundTag data) {
        // Same guard as the Fabric build: skip players whose connection did not negotiate the channel (fake/mock players).
        if (player.connection == null || player.connection.getConnection() == null || !CHANNEL.isRemotePresent(player.connection.getConnection())) return;
        CHANNEL.send(new S2CNbtPacket(channel, data), PacketDistributor.PLAYER.with(player));
    }

    public static void sendToServer(Object packet) {
        CHANNEL.send(packet, PacketDistributor.SERVER.noArg());
    }

    public record S2CNbtPacket(Identifier channel, CompoundTag data) {
        static void encode(S2CNbtPacket msg, FriendlyByteBuf buf) {
            buf.writeIdentifier(msg.channel);
            buf.writeNbt(msg.data);
        }

        static S2CNbtPacket decode(FriendlyByteBuf buf) {
            return new S2CNbtPacket(buf.readIdentifier(), buf.readNbt());
        }

        static void handle(S2CNbtPacket msg, CustomPayloadEvent.Context ctx) {
            SinekClient.handlePacket(msg.channel, msg.data);

        }
    }

    public record C2SPetAction(int entityId, String action, String key) {
        static void encode(C2SPetAction msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.entityId);
            buf.writeUtf(msg.action, 32);
            buf.writeUtf(msg.key, 128);
        }

        static C2SPetAction decode(FriendlyByteBuf buf) {
            return new C2SPetAction(buf.readVarInt(), buf.readUtf(32), buf.readUtf(128));
        }

        static void handle(C2SPetAction msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) PetPackets.handleAction(player, msg.entityId, msg.action, msg.key);

        }
    }

    public record C2SPouchSelect(boolean offhand, UUID bag, UUID pet) {
        static void encode(C2SPouchSelect msg, FriendlyByteBuf buf) {
            buf.writeBoolean(msg.offhand);
            buf.writeUUID(msg.bag);
            buf.writeUUID(msg.pet);
        }

        static C2SPouchSelect decode(FriendlyByteBuf buf) {
            return new C2SPouchSelect(buf.readBoolean(), buf.readUUID(), buf.readUUID());
        }

        static void handle(C2SPouchSelect msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) PetPouchPackets.handleSelect(player, msg.offhand, msg.bag, msg.pet);

        }
    }

    public record C2SRosterRequest() {
        static void encode(C2SRosterRequest msg, FriendlyByteBuf buf) { }

        static C2SRosterRequest decode(FriendlyByteBuf buf) {
            return new C2SRosterRequest();
        }

        static void handle(C2SRosterRequest msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) PetRosterPackets.open(player);

        }
    }

    public record C2SRosterAction(UUID id, String action) {
        static void encode(C2SRosterAction msg, FriendlyByteBuf buf) {
            buf.writeUUID(msg.id);
            buf.writeUtf(msg.action, 256);
        }

        static C2SRosterAction decode(FriendlyByteBuf buf) {
            return new C2SRosterAction(buf.readUUID(), buf.readUtf(256));
        }

        static void handle(C2SRosterAction msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) PetRosterPackets.handleAction(player, msg.id, msg.action);

        }
    }

    public record C2SCopierManage(String action, UUID token, UUID id, boolean offhand) {
        static void encode(C2SCopierManage msg, FriendlyByteBuf buf) {
            buf.writeUtf(msg.action, 24);
            buf.writeUUID(msg.token);
            buf.writeUUID(msg.id);
            buf.writeBoolean(msg.offhand);
        }

        static C2SCopierManage decode(FriendlyByteBuf buf) {
            return new C2SCopierManage(buf.readUtf(24), buf.readUUID(), buf.readUUID(), buf.readBoolean());
        }

        static void handle(C2SCopierManage msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) CopierPackets.handleManage(player, msg.action, msg.token, msg.id, msg.offhand);

        }
    }

    public record C2SCopierAction(UUID id, String action, String key) {
        static void encode(C2SCopierAction msg, FriendlyByteBuf buf) {
            buf.writeUUID(msg.id);
            buf.writeUtf(msg.action, 24);
            buf.writeUtf(msg.key, 80);
        }

        static C2SCopierAction decode(FriendlyByteBuf buf) {
            return new C2SCopierAction(buf.readUUID(), buf.readUtf(24), buf.readUtf(80));
        }

        static void handle(C2SCopierAction msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) CopierPackets.apply(player, msg.id, msg.action, msg.key);

        }
    }

    public record C2SCopierRename(boolean offhand, UUID id, String name) {
        static void encode(C2SCopierRename msg, FriendlyByteBuf buf) {
            buf.writeBoolean(msg.offhand);
            buf.writeUUID(msg.id);
            buf.writeUtf(msg.name, 40);
        }

        static C2SCopierRename decode(FriendlyByteBuf buf) {
            return new C2SCopierRename(buf.readBoolean(), buf.readUUID(), buf.readUtf(40));
        }

        static void handle(C2SCopierRename msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) CopierPackets.handleRename(player, msg.offhand, msg.id, msg.name);

        }
    }

    public record C2SChestSort(int menuId) {
        static void encode(C2SChestSort msg, FriendlyByteBuf buf) {
            buf.writeVarInt(msg.menuId);
        }

        static C2SChestSort decode(FriendlyByteBuf buf) {
            return new C2SChestSort(buf.readVarInt());
        }

        static void handle(C2SChestSort msg, CustomPayloadEvent.Context ctx) {
            ServerPlayer player = ctx.getSender();
            if (player != null) ChestSortPackets.sortOpen(player, msg.menuId);

        }
    }
}

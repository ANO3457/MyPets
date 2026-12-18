package com.mayk.sinek;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

final class PortTestPlayer {
    private PortTestPlayer() {}

    private static EmbeddedChannel silentChannel(Connection connection) {
        return new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
                ReferenceCountUtil.release(msg);
                promise.setSuccess();
            }
        }, connection);
    }

    static ServerPlayer owner(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        var id = UUID.randomUUID();
        var player = new ServerPlayer(server, level, new GameProfile(id, "pet-owner-" + id.toString().substring(0, 6)));
        var connection = new Connection(PacketFlow.SERVERBOUND);
        silentChannel(connection);
        player.connection = new ServerGamePacketListenerImpl(server, connection, player);
        var pos = helper.absolutePos(new net.minecraft.core.BlockPos(0, 0, 0));
        player.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        return player;
    }

    static ServerPlayer online(GameTestHelper helper) {
        return online(helper, 2);
    }

    static ServerPlayer online(GameTestHelper helper, int viewDistance) {
        var level = helper.getLevel();
        var server = level.getServer();
        var id = UUID.randomUUID();
        var player = new ServerPlayer(server, level, new GameProfile(id, "pet-" + id.toString().substring(0, 8)));
        var connection = new Connection(PacketFlow.SERVERBOUND);
        silentChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player);
        return player;
    }

    static void disconnect(ServerPlayer player) {
        if (player == null || player.server == null) return;
        if (player.server.getPlayerList().getPlayer(player.getUUID()) != null) {
            player.server.getPlayerList().remove(player);
        }
    }
}

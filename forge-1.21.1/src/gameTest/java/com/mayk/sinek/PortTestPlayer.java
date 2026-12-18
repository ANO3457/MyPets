package com.mayk.sinek;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;

final class PortTestPlayer {
    private PortTestPlayer() {}

    static ServerPlayer owner(GameTestHelper helper) {
        return helper.makeMockServerPlayer();
    }

    static ServerPlayer online(GameTestHelper helper) {
        return online(helper, 2);
    }

    static ServerPlayer online(GameTestHelper helper, int viewDistance) {
        var level = helper.getLevel();
        var server = level.getServer();
        var id = UUID.randomUUID();
        var defaultOptions = net.minecraft.server.level.ClientInformation.createDefault();
        var options = new net.minecraft.server.level.ClientInformation(defaultOptions.language(), viewDistance,
            defaultOptions.chatVisibility(), defaultOptions.chatColors(), defaultOptions.modelCustomisation(),
            defaultOptions.mainHand(), defaultOptions.textFilteringEnabled(), defaultOptions.allowsListing());
        var cookie = new CommonListenerCookie(new GameProfile(id, "pet-" + id.toString().substring(0, 8)), 0, options, false);
        var player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation());
        var connection = new Connection(PacketFlow.SERVERBOUND);
        var channel = new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, player, cookie);
        if (viewDistance > 2) helper.onEachTick(() -> {
            player.connection.chunkSender.sendNextChunks(player);
            Object packet;
            while ((packet = channel.readOutbound()) != null) {
                if (packet instanceof net.minecraft.network.protocol.game.ClientboundChunkBatchFinishedPacket) {
                    player.connection.chunkSender.onChunkBatchReceivedByClient(64);
                }
                io.netty.util.ReferenceCountUtil.release(packet);
            }
        });
        helper.addCleanup(success -> {
            if (server.getPlayerList().getPlayer(id) != null) server.getPlayerList().remove(player);
            channel.finishAndReleaseAll();
        });
        return player;
    }
}

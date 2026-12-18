package com.mayk.sinek;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;

/** Offline game tests: log out the mock players that earlier test batches left on the server, once per test. */
final class TestPlayers {
    private static final java.util.Map<GameTestHelper,Boolean> CLEARED=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private TestPlayers() {}

    static boolean none(GameTestHelper h,ServerLevel level) {
        if(CLEARED.put(h,Boolean.TRUE)==null) {
            var list=level.getServer().getPlayerList();
            for(var player:new java.util.ArrayList<>(list.getPlayers())) list.remove(player);
        }
        return level.players().isEmpty();
    }
}

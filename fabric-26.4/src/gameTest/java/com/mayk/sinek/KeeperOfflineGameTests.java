package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Run alone: prove that there are no other mock players keeping the dimension awake. */
public class KeeperOfflineGameTests {
    @GameTest(skyAccess=true,maxTicks=600)
    public void keeperSustainsHopperAndRandomTicksWithZeroPlayersInDimension(GameTestHelper h) {
        new KeeperGameTests().offlineOwnersFarmHasRealHopperAndRandomTicksAndReleasesTickets(h);
        h.onEachTick(()->h.assertTrue(TestPlayers.none(h,h.getLevel()),"no players remain in keeper dimension during offline farm test"));
    }
}

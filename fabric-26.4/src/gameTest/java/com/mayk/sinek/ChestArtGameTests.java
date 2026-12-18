package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Focus on the saved/synchronized tier consumed by the new chest renderer. */
public class ChestArtGameTests {
    @GameTest(skyAccess=true,maxTicks=100)
    public void everyJobChestSyncsTierPreservesContentsAndRejectsNovices(GameTestHelper h) {
        new BalanceGameTests().allJobChestTiersGrowAndPersistLastSlotsAndRejectNovices(h);
    }
    @GameTest(skyAccess=true,maxTicks=160)
    public void upgradedDoubleChestRestoresNormalChestAndPreservesOverflow(GameTestHelper h) {
        new BalanceGameTests().tierThreeDoubleBreakRestoresSurvivorAndConservesOverflow(h);
    }
}

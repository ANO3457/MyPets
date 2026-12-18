package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Focus on the saved/synchronized tier consumed by the new chest renderer. */
public class ChestArtGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE)
    public void everyJobChestSyncsTierPreservesContentsAndRejectsNovices(GameTestHelper h) {
        new BalanceGameTests().allJobChestTiersGrowAndPersistLastSlotsAndRejectNovices(h);
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void upgradedDoubleChestRestoresNormalChestAndPreservesOverflow(GameTestHelper h) {
        new BalanceGameTests().tierThreeDoubleBreakRestoresSurvivorAndConservesOverflow(h);
    }
}

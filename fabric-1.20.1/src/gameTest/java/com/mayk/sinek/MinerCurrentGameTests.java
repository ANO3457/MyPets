package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Reuse the miner cases from mixed-profession suites without running unrelated jobs. */
public class MinerCurrentGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE)
    public void forwardSight24Blocks(GameTestHelper h) {new Feature1174GameTests().forwardEyesReach24BlocksButRejectBehindOccludedAndDisabledOre(h);}
    @GameTest(template=EMPTY_STRUCTURE)
    public void hiddenOreSensor11Cube(GameTestHelper h) {new Feature1174GameTests().local11CubeStillFindsHiddenOreInAllSixDirections(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=650)
    public void actualFlightToDistantIron(GameTestHelper h) {new Feature1174GameTests().actualMinerFliesToExposedFarIronWithoutLosingLocalBehaviour(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void areaWithoutChestDoesNotMine(GameTestHelper h) {new AreaOnlyGameTests().minerAreaWithoutChestNeverDigsOrStartsReturn(h);}
    @GameTest(template=EMPTY_STRUCTURE)
    public void noChestMeansPausedTripClock(GameTestHelper h) {new AreaOnlyGameTests().settingMinerTripMinutesWithoutChestMustNotShowRunningClock(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1100)
    public void chestAssignmentAndRemoval(GameTestHelper h) {new AreaOnlyGameTests().minerStartsAfterChestAssignmentAndSafelyStopsWhenChestIsBroken(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void chestlessHungerWaitsThenEatsOwnFood(GameTestHelper h) {new AreaOnlyGameTests().hungryChestlessMinerWaitsSafelyAndCanEatItsOwnFood(h);}
}

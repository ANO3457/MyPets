package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Reuse the miner cases from mixed-profession suites without running unrelated jobs. */
public class MinerCurrentGameTests {
    @GameTest(skyAccess=true,maxTicks=100)
    public void forwardSight24Blocks(GameTestHelper h) {new Feature1174GameTests().forwardEyesReach24BlocksButRejectBehindOccludedAndDisabledOre(h);}
    @GameTest(skyAccess=true,maxTicks=100)
    public void hiddenOreSensor11Cube(GameTestHelper h) {new Feature1174GameTests().local11CubeStillFindsHiddenOreInAllSixDirections(h);}
    @GameTest(skyAccess=true,maxTicks=650)
    public void actualFlightToDistantIron(GameTestHelper h) {new Feature1174GameTests().actualMinerFliesToExposedFarIronWithoutLosingLocalBehaviour(h);}
    @GameTest(skyAccess=true,maxTicks=500)
    public void areaWithoutChestDoesNotMine(GameTestHelper h) {new AreaOnlyGameTests().minerAreaWithoutChestNeverDigsOrStartsReturn(h);}
    @GameTest(skyAccess=true,maxTicks=100)
    public void noChestMeansPausedTripClock(GameTestHelper h) {new AreaOnlyGameTests().settingMinerTripMinutesWithoutChestMustNotShowRunningClock(h);}
    @GameTest(skyAccess=true,maxTicks=1100)
    public void chestAssignmentAndRemoval(GameTestHelper h) {new AreaOnlyGameTests().minerStartsAfterChestAssignmentAndSafelyStopsWhenChestIsBroken(h);}
    @GameTest(skyAccess=true,maxTicks=500)
    public void chestlessHungerWaitsThenEatsOwnFood(GameTestHelper h) {new AreaOnlyGameTests().hungryChestlessMinerWaitsSafelyAndCanEatItsOwnFood(h);}
}

package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Run with only other zero-player tests: all professions recover after stock is filled offline. */
public class OfflineFoodRefillGameTests {
    @GameTest(skyAccess=true,maxTicks=1800) public void farmerRecoversOffline(GameTestHelper h) {PetFoodRefillGameTests.offline(h,0,PetKind.FARMER);}
    @GameTest(skyAccess=true,maxTicks=1800) public void woodcutterRecoversOffline(GameTestHelper h) {PetFoodRefillGameTests.offline(h,1,PetKind.WOODCUTTER);}
    @GameTest(skyAccess=true,maxTicks=1800) public void minerRecoversOffline(GameTestHelper h) {PetFoodRefillGameTests.offline(h,2,PetKind.MINER);}
    @GameTest(skyAccess=true,maxTicks=1800) public void caretakerRecoversOffline(GameTestHelper h) {PetFoodRefillGameTests.offline(h,3,PetKind.CARETAKER);}
    @GameTest(skyAccess=true,maxTicks=1800) public void courierRecoversOffline(GameTestHelper h) {PetFoodRefillGameTests.offline(h,4,PetKind.COURIER);}
    @GameTest(skyAccess=true,maxTicks=1800) public void alchemistRecoversOffline(GameTestHelper h) {PetFoodRefillGameTests.offline(h,5,PetKind.ALCHEMIST);}
    @GameTest(skyAccess=true,maxTicks=1800) public void keeperRecoversOffline(GameTestHelper h) {PetFoodRefillGameTests.offline(h,6,PetKind.LOADER);}
}

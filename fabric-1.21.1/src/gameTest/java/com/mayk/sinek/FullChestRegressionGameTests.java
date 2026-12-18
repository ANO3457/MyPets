package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Normal delivery, route recovery and hunger gates for the changed work loops. */
public class FullChestRegressionGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void foodBasket260Blocks(GameTestHelper h) {new MinerFoodGameTests().foodTripBeyondOld192BlockSearchRadiusStillReachesBasket(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void hungryMinerSingleEntrance(GameTestHelper h) {new MinerFoodGameTests().starvingMinerReturnsCargoThenReachesFarBasketThroughSingleEntrance(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void emptyBasketResumesWhenFilled(GameTestHelper h) {new MinerFoodGameTests().emptyRemoteBasketWaitsAtHomeThenResumesWhenFoodIsAdded(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void changedReturnWall(GameTestHelper h) {new MinerReturnGameTests().wallAppearingDuringReturnTriggersNewRoute(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void lavaReturn(GameTestHelper h) {new MinerReturnGameTests().flowingLavaDuringReturnIsAvoidedWithoutPlayerPush(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void reloadMidReturn(GameTestHelper h) {new MinerReturnGameTests().savedMinerReloadedMidReturnRebuildsTransientRouteAndKeepsCargo(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3200)
    public void woodNormalHarvest(GameTestHelper h) {new WoodOverlapGameTests().fourCherryTreesWithInterleavedBranchesAreFinished(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3200)
    public void farmerNormalHarvest(GameTestHelper h) {new FarmerSoilGameTests().fencedHarvestReplantAndDeliveryPreserveEverySoilBlock(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600)
    public void caretakerNormalBatch(GameTestHelper h) {new CaretakerBatchGameTests().fourCutsShareOneReturnTripThenAllLootIsDeposited(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=6000)
    public void courierNormalDelivery(GameTestHelper h) {new CourierTravelGameTests().oneBlockWideTunnelUsesDistantDoorAndBringsTwoStacksHome(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=4000)
    public void alchemistNormalDelivery(GameTestHelper h) {new AlchemyTravelGameTests().distantChestsProcessAndDeliverTwoBatches(h);}
}

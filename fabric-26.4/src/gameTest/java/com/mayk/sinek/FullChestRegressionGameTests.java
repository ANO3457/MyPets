package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

/** Normal delivery, route recovery and hunger gates for the changed work loops. */
public class FullChestRegressionGameTests {
    @GameTest(skyAccess=true,maxTicks=1800)
    public void foodBasket260Blocks(GameTestHelper h) {new MinerFoodGameTests().foodTripBeyondOld192BlockSearchRadiusStillReachesBasket(h);}
    @GameTest(skyAccess=true,maxTicks=1800)
    public void hungryMinerSingleEntrance(GameTestHelper h) {new MinerFoodGameTests().starvingMinerReturnsCargoThenReachesFarBasketThroughSingleEntrance(h);}
    @GameTest(skyAccess=true,maxTicks=1800)
    public void emptyBasketResumesWhenFilled(GameTestHelper h) {new MinerFoodGameTests().emptyRemoteBasketWaitsAtHomeThenResumesWhenFoodIsAdded(h);}
    @GameTest(skyAccess=true,maxTicks=1000)
    public void changedReturnWall(GameTestHelper h) {new MinerReturnGameTests().wallAppearingDuringReturnTriggersNewRoute(h);}
    @GameTest(skyAccess=true,maxTicks=1000)
    public void lavaReturn(GameTestHelper h) {new MinerReturnGameTests().flowingLavaDuringReturnIsAvoidedWithoutPlayerPush(h);}
    @GameTest(skyAccess=true,maxTicks=1000)
    public void reloadMidReturn(GameTestHelper h) {new MinerReturnGameTests().savedMinerReloadedMidReturnRebuildsTransientRouteAndKeepsCargo(h);}
    @GameTest(skyAccess=true,maxTicks=3200)
    public void woodNormalHarvest(GameTestHelper h) {new WoodOverlapGameTests().fourCherryTreesWithInterleavedBranchesAreFinished(h);}
    @GameTest(skyAccess=true,maxTicks=3200)
    public void farmerNormalHarvest(GameTestHelper h) {new FarmerSoilGameTests().fencedHarvestReplantAndDeliveryPreserveEverySoilBlock(h);}
    @GameTest(skyAccess=true,maxTicks=1600)
    public void caretakerNormalBatch(GameTestHelper h) {new CaretakerBatchGameTests().fourCutsShareOneReturnTripThenAllLootIsDeposited(h);}
    @GameTest(skyAccess=true,maxTicks=6000)
    public void courierNormalDelivery(GameTestHelper h) {new CourierTravelGameTests().oneBlockWideTunnelUsesDistantDoorAndBringsTwoStacksHome(h);}
    @GameTest(skyAccess=true,maxTicks=4000)
    public void alchemistNormalDelivery(GameTestHelper h) {new AlchemyTravelGameTests().distantChestsProcessAndDeliverTwoBatches(h);}
}

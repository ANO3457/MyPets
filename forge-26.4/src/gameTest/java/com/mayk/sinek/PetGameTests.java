package com.mayk.sinek;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

/**
 * 26.x game tests are registry entries: a test function plus a test instance.
 * Same structure as Fabric's default (8x8x8 empty) and the same tick limits as the Fabric 26.4 suite.
 */
@Mod.EventBusSubscriber(modid = Sinek.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class PetGameTests {
    private record Spec(Consumer<GameTestHelper> body, int maxTicks, boolean skyAccess) {}
    private static final Map<String, Spec> TESTS = new LinkedHashMap<>();

    private static void add(String name, Consumer<GameTestHelper> body, int maxTicks, boolean skyAccess) {
        TESTS.put(name, new Spec(body, maxTicks, skyAccess));
    }

    static {
        add("riftfruit_xp_and_high_shelf", h -> new RiftfruitGameTests().fruitGivesXpAndFillsTheHighestShelf(h), 100, false);
        var bottle = new ConcentratedBottleGameTests();
        add("bottle_crafting_round_trip", bottle::craftingRoundTripConsumesInputs, 100, false);
        add("bottle_survival_both_hands", bottle::survivalUseFromBothHandsGrantsNineVanillaRolls, 100, false);
        add("bottle_creative_keeps", bottle::creativeUseKeepsBottle, 100, false);
        add("registry_ids", bottle::myPetsPublishesNewRegistryIds, 100, false);
        var miner = new MinerReturnGameTests();
        add("miner_airborne_far_outside_cave", miner::airborneFarOutsideCaveReturnsDiagonallyWithLostTrail, 1000, true);
        add("miner_distant_blocked_old_trail", miner::distantBlockedOldTrailCannotWaitForeverForUnreachableDiggingPosition, 1000, true);
        add("miner_wall_appears_during_return", miner::wallAppearingDuringReturnTriggersNewRoute, 1000, true);
        add("miner_flowing_water", miner::flowingWaterDuringReturnIsSwumThroughWithoutDrowning, 1000, true);
        add("miner_flowing_lava", miner::flowingLavaDuringReturnIsAvoidedWithoutPlayerPush, 1000, true);
        add("miner_displacement", miner::displacementAndLostTransientPlanBuildReturnFromActualPosition, 1000, true);
        add("miner_sealed_cave_retries", miner::sealedCaveRetriesAndRecoversWhenPassageReopens, 1000, true);
        add("miner_reassigned_chest", miner::reassignedChestDuringReturnReceivesCargoInsteadOfOldChest, 1000, true);
        add("miner_reload_mid_return", miner::savedMinerReloadedMidReturnRebuildsTransientRouteAndKeepsCargo, 1000, true);
        add("miner_low_roof_over_fence", miner::lowRoofOverFenceRequiresDetour, 1000, true);
        add("miner_closed_door_round_trip", miner::closedDoorRequiresDetourOnRoundTrip, 1000, true);
        add("miner_stall_tries_other_waypoint", miner::stalledMineboundMinerTriesDifferentWaypoint, 1000, true);
        add("stone_wand_one_click", new StoneWandGameTests()::oneWandClickSelectsGeneratorOutputsAndFallsBackToTwoCorners, 100, false);
        add("caretaker_breeds_two_pairs", new CaretakerBreedingGameTests()::fourFedSheepBreedTwoBabiesFromOneChestVisit, 100, false);
    }

    private PetGameTests() {}

    /** Test functions are a built-in registry; the matching test instances are JSON files under data/pet/test_instance. */
    @SubscribeEvent
    static void registerFunctions(RegisterEvent event) {
        event.register(Registries.TEST_FUNCTION, helper -> TESTS.forEach((name, spec) -> helper.register(Sinek.id(name), spec.body())));
    }
}

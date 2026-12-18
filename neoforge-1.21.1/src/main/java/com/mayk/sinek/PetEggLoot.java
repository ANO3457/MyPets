package com.mayk.sinek;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.LootTableLoadEvent;

/** Add one rare egg pool alongside existing chest loot, never replace the original loot. */
final class PetEggLoot {
    private static volatile Set<ResourceLocation> excludedBonusTables = Set.of();

    static void onAddReloadListener(AddReloadListenerEvent event) {
        PreparableReloadListener listener = (barrier, manager, prepProfiler, applyProfiler, bgExecutor, gameExecutor) ->
            CompletableFuture.supplyAsync(() -> scanBonusTables(manager), bgExecutor)
                .thenCompose(barrier::wait)
                .thenAcceptAsync(result -> excludedBonusTables = result, gameExecutor);
        event.addListener(listener);
    }

    private static Set<ResourceLocation> scanBonusTables(ResourceManager manager) {
        var excluded = new HashSet<ResourceLocation>();
        // Forge-style global loot modifiers can call a second CHEST table inside the
        // original chest roll. Those are supplements, not independent structure chests.
        manager.listResources("loot_modifiers", id -> id.getPath().endsWith(".json")).values().forEach(resource -> {
            try (var reader = resource.openAsReader()) {
                var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                if (json.has("type") && json.get("type").getAsString().endsWith(":add_loot_table") && json.has("lootTable")) {
                    var id = ResourceLocation.tryParse(json.get("lootTable").getAsString());
                    if (id != null) excluded.add(id);
                }
            } catch (java.io.IOException | RuntimeException ignored) { }
        });
        excludedBonusTables = Set.copyOf(excluded);
        return excludedBonusTables;
    }

    static final float CHANCE = .08F;
    static final int KEEPER_WEIGHT = 2;
    static final float NETHER_EGG_CHANCE = .10F; // Keeper: .10 * 6/(9+6) = 4%.
    static final float END_EGG_CHANCE = .14F; // Keeper: .14 * 9/(9+9) = 7%.
    static final Set<ResourceLocation> NETHER_CHESTS = Set.of(
        chest("nether_bridge"), chest("bastion_treasure"), chest("bastion_other"), chest("bastion_bridge"), chest("bastion_hoglin_stable"));
    static final ResourceLocation END_CITY = chest("end_city_treasure");
    static final Map<ResourceLocation, List<PetKind>> CHESTS = Map.ofEntries(
        entry("simple_dungeon", PetKind.values()),
        entry("abandoned_mineshaft", PetKind.MINER, PetKind.LOADER, PetKind.ENERGY),
        entry("woodland_mansion", PetKind.WOODCUTTER, PetKind.ALCHEMIST, PetKind.LOADER, PetKind.COPIER),
        entry("jungle_temple", PetKind.WOODCUTTER, PetKind.ALCHEMIST, PetKind.LOADER),
        entry("desert_pyramid", PetKind.COURIER, PetKind.ALCHEMIST, PetKind.LOADER),
        entry("buried_treasure", PetKind.COURIER),
        entry("village/village_plains_house", PetKind.FARMER, PetKind.BUILDER),
        entry("village/village_taiga_house", PetKind.WOODCUTTER),
        entry("village/village_shepherd", PetKind.CARETAKER),
        entry("village/village_butcher", PetKind.CARETAKER),
        entry("village/village_cartographer", PetKind.COURIER),
        entry("village/village_temple", PetKind.ALCHEMIST));

    private static ResourceLocation chest(String path) { return ResourceLocation.fromNamespaceAndPath("minecraft", "chests/" + path); }
    private static Map.Entry<ResourceLocation, List<PetKind>> entry(String path, PetKind... kinds) {
        return Map.entry(ResourceLocation.fromNamespaceAndPath("minecraft", "chests/" + path), List.of(kinds));
    }

    static void onLootTableLoad(LootTableLoadEvent event) {
        var id = event.getName();
        var table = event.getTable();
        if (excludedBonusTables.contains(id)) return;
        if (table.getParamSet() != net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST) return;
        if (NETHER_CHESTS.contains(id) || END_CITY.equals(id)) {
            var kinds = List.of(PetKind.MINER, PetKind.COURIER, PetKind.ALCHEMIST, PetKind.LOADER);
            boolean end = END_CITY.equals(id);
            table.addPool(pool(kinds, end ? END_EGG_CHANCE : NETHER_EGG_CHANCE, end ? 9 : 6)
                .name(end ? "sinek_eggs_end" : "sinek_eggs_nether").build());
            return;
        }
        List<PetKind> kinds = CHESTS.get(id);
        // Mod structures can use their own names and directories. The loot context,
        // rather than a guessed name, identifies a real chest table.
        if (kinds == null && !id.getNamespace().equals("minecraft")) kinds = List.of(PetKind.values());
        if (kinds == null) return;
        if (kinds.contains(PetKind.ENERGY) && !EnergySystem.isAe2Loaded()) {
            kinds = kinds.stream().filter(kind -> kind != PetKind.ENERGY).toList();
            if (kinds.isEmpty()) return;
        }
        if (kinds.contains(PetKind.LOADER)) {
            int otherWeight = (kinds.size() - 1) * 3;
            var nether = net.minecraft.world.level.storage.loot.predicates.LocationCheck.checkLocation(
                net.minecraft.advancements.critereon.LocationPredicate.Builder.location().setDimension(net.minecraft.world.level.Level.NETHER));
            var end = net.minecraft.world.level.storage.loot.predicates.LocationCheck.checkLocation(
                net.minecraft.advancements.critereon.LocationPredicate.Builder.location().setDimension(net.minecraft.world.level.Level.END));
            // Mutually exclusive dimension pools: at most one pet egg per chest.
            // No biome/structure ID assumptions, including mod replacement tables.
            table.addPool(pool(kinds, NETHER_EGG_CHANCE, otherWeight * 2 / 3).name("sinek_eggs_nether").when(nether).build());
            table.addPool(pool(kinds, END_EGG_CHANCE, otherWeight).name("sinek_eggs_end").when(end).build());
            table.addPool(pool(kinds, CHANCE, KEEPER_WEIGHT)
                .name("sinek_eggs_overworld")
                .when(net.minecraft.world.level.storage.loot.predicates.InvertedLootItemCondition.invert(nether))
                .when(net.minecraft.world.level.storage.loot.predicates.InvertedLootItemCondition.invert(end))
                .build());
            return;
        }
        table.addPool(pool(kinds, CHANCE, KEEPER_WEIGHT).name("sinek_eggs").build());
    }

    private static LootPool.Builder pool(List<PetKind> kinds, float chance, int keeperWeight) {
        var pool = LootPool.lootPool().setRolls(ConstantValue.exactly(1))
            .when(LootItemRandomChanceCondition.randomChance(chance));
        for (PetKind kind : withCopier(kinds))
            pool.add(LootItem.lootTableItem(Sinek.PET_EGGS.get(kind)).setWeight(eggWeight(kind, keeperWeight)));
        return pool;
    }

    static int eggWeight(PetKind kind, int keeperWeight) { return kind == PetKind.LOADER || kind == PetKind.COPIER ? keeperWeight : 3; }

    static List<PetKind> withCopier(List<PetKind> kinds) {
        var result = new java.util.ArrayList<>(kinds);
        result.removeIf(kind -> kind == PetKind.COPIER);
        if (result.contains(PetKind.LOADER)) result.add(PetKind.COPIER);
        return result;
    }
}

package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Sinek.MOD_ID)
@PrefixGameTestTemplate(false)
public class EnergyPetAvailabilityGameTests {
    @GameTest(template = "empty")
    public void ae2ControlsBiomeSpawnsAndMineshaftEggs(GameTestHelper helper) {
        var level = helper.getLevel();
        var energyType = Sinek.PET_TYPES.get(PetKind.ENERGY);
        var energyEgg = Sinek.PET_EGGS.get(PetKind.ENERGY);
        boolean ae2Loaded = ModList.get().isLoaded("ae2");

        var taggedBiomes = level.registryAccess().registryOrThrow(Registries.BIOME)
            .getTag(PetSpawning.biome(PetKind.ENERGY)).orElseThrow();
        helper.assertTrue(taggedBiomes.size() > 0, "energy spawn tag still resolves");
        for (var biome : taggedBiomes) {
            boolean hasEnergySpawn = biome.value().getMobSettings().getMobs(MobCategory.CREATURE)
                .unwrap().stream().anyMatch(spawn -> spawn.type == energyType);
            helper.assertTrue(hasEnergySpawn == ae2Loaded, "the loaded biome modifier follows AE2");
        }
        helper.assertTrue(PetSpawning.natural(PetKind.ENERGY) == ae2Loaded, "the manual natural spawner follows AE2");

        var table = level.getServer().getLootData().getLootTable(new ResourceLocation("minecraft:chests/abandoned_mineshaft"));
        var params = new LootParams.Builder(level)
            .withParameter(LootContextParams.ORIGIN, helper.absolutePos(BlockPos.ZERO).getCenter())
            .create(LootContextParamSets.CHEST);
        int energyEggs = 0;
        int otherLoot = 0;
        for (int sample = 1; sample <= 2048; sample++) {
            for (var item : table.getRandomItems(params, sample * 341873128712L)) {
                if (item.is(energyEgg)) energyEggs++;
                else otherLoot += item.getCount();
            }
        }
        helper.assertTrue((energyEggs > 0) == ae2Loaded && otherLoot > 0, "energy eggs require AE2 and ordinary loot remains");
        helper.succeed();
    }
}

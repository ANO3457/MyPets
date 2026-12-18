package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** Optional real BWG 1.20.1 integration, never a production dependency. */
public class BWGCompatibilityGameTests implements FabricGameTest {
    private static boolean available(GameTestHelper h) {if(FabricLoader.getInstance().isModLoaded("biomeswevegone")) return true;h.succeed();return false;}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=300)
    public void actualForestNaturallySpawnsWoodcutter(GameTestHelper h) {if(available(h)) PetSpawnGameTests.compatibilityController(h,20,"aspen_boreal",PetKind.WOODCUTTER,null);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=300)
    public void actualPrairieNaturallySpawnsFarmer(GameTestHelper h) {if(available(h)) PetSpawnGameTests.compatibilityController(h,21,"prairie",PetKind.FARMER,null);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=300)
    public void actualShrublandNaturallySpawnsCaretaker(GameTestHelper h) {if(available(h)) PetSpawnGameTests.compatibilityController(h,22,"allium_shrubland",PetKind.CARETAKER,null);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=300)
    public void actualWetlandsNaturallySpawnsAlchemist(GameTestHelper h) {if(available(h)) PetSpawnGameTests.compatibilityController(h,23,"cypress_wetlands",PetKind.ALCHEMIST,null);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=300)
    public void actualOverworldCaveNaturallySpawnsMiner(GameTestHelper h) {if(available(h)) PetSpawnGameTests.compatibilityController(h,24,"crag_gardens",PetKind.MINER,null);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=300)
    public void actualSkyrisVillageTagNaturallySpawnsCourier(GameTestHelper h) {if(available(h)) PetSpawnGameTests.compatibilityController(h,25,"skyris_vale",PetKind.COURIER,"village/skyris");}
    @GameTest(template=EMPTY_STRUCTURE)
    public void allBWGVillagesAndBiomeHabitatsResolveInRealRegistries(GameTestHelper h) {
        if(!available(h)) return;
        var biomes=h.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        for(PetKind kind:PetKind.values()) {
            long matching=biomes.holders().filter(holder->holder.key().location().getNamespace().equals("biomeswevegone") && holder.is(PetSpawning.biome(kind))).count();
            h.assertTrue(kind==PetKind.LOADER?matching==0:matching>0,"habitat coverage for "+kind);
            System.out.println("BWG_HABITATS "+kind+" biomes="+matching);
        }
        var structures=h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        for(String village:new String[]{"forgotten","pumpkin_patch","red_rock","salem","skyris","swamp"})
            h.assertTrue(structures.getHolderOrThrow(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE,ResourceLocation.fromNamespaceAndPath("biomeswevegone","village/"+village))).is(PetSpawning.VILLAGES),"real mod village classified: "+village);
        var pos=h.absolutePos(new BlockPos(2,2,2));
        h.assertTrue(!PetSpawning.check(Sinek.PET_TYPES.get(PetKind.LOADER),h.getLevel(),net.minecraft.world.entity.MobSpawnType.NATURAL,pos,net.minecraft.util.RandomSource.create(1)),"keeper never starts spawning naturally with BWG");
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=300)
    public void everyRealBWGVillageChestYieldsAllPetEggsIncludingKeeper(GameTestHelper h) {
        if(!available(h)) return;var level=h.getLevel();var pos=h.absolutePos(new BlockPos(2,2,2));
        var params=new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,Vec3.atCenterOf(pos)).create(LootContextParamSets.CHEST);
        var resources=level.getServer().getResourceManager().listResources("loot_tables/chests/village",id->id.getNamespace().equals("biomeswevegone") && id.getPath().endsWith(".json"));
        h.assertTrue(resources.size()==17,"all 17 actual BWG 1.8.0 village chest tables present");
        for(var resource:resources.keySet()) {
            var tableId=ResourceLocation.fromNamespaceAndPath(resource.getNamespace(),resource.getPath().substring("loot_tables/".length(),resource.getPath().length()-5));
            var table=level.getServer().reloadableRegistries().getLootTable(GT.lootKey(tableId));h.assertTrue(table.getParamSet()==LootContextParamSets.CHEST,"actual BWG chest context: "+tableId);
            var seen=java.util.EnumSet.noneOf(PetKind.class);int keepers=0,normal=0;
            for(int sample=1;sample<=8192;sample++) {
                int eggs=0;
                for(ItemStack stack:table.getRandomItems(params,sample*341873128712L)) {
                    var kind=Sinek.PET_EGGS.entrySet().stream().filter(e->stack.is(e.getValue())).map(java.util.Map.Entry::getKey).findFirst().orElse(null);
                    if(kind==null) normal+=stack.getCount();else {seen.add(kind);eggs+=stack.getCount();if(kind==PetKind.LOADER) keepers+=stack.getCount();}
                }
                h.assertTrue(eggs<=1,"one egg maximum in "+tableId);
            }
            h.assertTrue(seen.size()==PetKind.values().length && normal>0,"every profession plus keeper and original supplies in "+tableId);
            double expected=8192*.008;h.assertTrue(Math.abs(keepers-expected)<5*Math.sqrt(expected*.992),"keeper stays near 0.8% in Overworld mod chest");
            System.out.println("BWG_CHEST "+tableId+" samples=8192 keeper="+keepers);
        }
        h.succeed();
    }
}

package com.mayk.sinek;

import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** Roll the registered production loot, then unpack actual generated chest inventories. */
public class KeeperLootGameTests implements FabricGameTest {
    private static final List<String> SUPPORTED = List.of("simple_dungeon", "abandoned_mineshaft",
        "woodland_mansion", "jungle_temple", "desert_pyramid");
    private static ResourceLocation vanilla(String path) { return ResourceLocation.fromNamespaceAndPath("minecraft", "chests/" + path); }
    private static LootParams params(GameTestHelper h) {
        return new LootParams.Builder(h.getLevel()).withParameter(LootContextParams.ORIGIN,
            Vec3.atCenterOf(h.absolutePos(new BlockPos(2,2,2)))).create(LootContextParamSets.CHEST);
    }
    @GameTest(template=EMPTY_STRUCTURE, timeoutTicks=200)
    public void keeperOccursInEverySupportedVanillaChestAndKeepsNormalLoot(GameTestHelper h) {
        var manager=h.getLevel().getServer().reloadableRegistries(); var params=params(h);
        for (String path:SUPPORTED) {
            var table=manager.getLootTable(GT.lootKey(vanilla(path)));
            h.assertTrue(table!=LootTable.EMPTY,"real vanilla table exists: "+path);
            int keepers=0,eggs=0,normal=0;
            for (int sample=1;sample<=8192;sample++) {
                int perChest=0;
                for (ItemStack stack:table.getRandomItems(params,sample*341873128712L)) {
                    if (stack.is(Sinek.PET_EGGS.get(PetKind.LOADER))) keepers+=stack.getCount();
                    if (Sinek.PET_EGGS.values().stream().anyMatch(stack::is)) perChest+=stack.getCount();
                    else normal+=stack.getCount();
                }
                h.assertTrue(perChest<=1,"no duplicate egg pool in "+path);eggs+=perChest;
            }
            h.assertTrue(keepers>0 && eggs>keepers && normal>0,"keeper and other eggs coexist with original loot: "+path);
            h.assertTrue(keepers<8192*.05 && eggs<8192*.12,"eggs remain rare: "+path);
            int weights=PetEggLoot.CHESTS.get(vanilla(path)).stream().mapToInt(kind->kind==PetKind.LOADER?PetEggLoot.KEEPER_WEIGHT:3).sum();
            double expected=8192D*PetEggLoot.CHANCE*PetEggLoot.KEEPER_WEIGHT/weights;
            h.assertTrue(Math.abs(keepers-expected)<5*Math.sqrt(expected),"observed keeper rate agrees with the configured increased weight: "+path);
            System.out.println("KEEPER_LOOT "+path+" samples=8192 keeper="+keepers+" all_eggs="+eggs);
        }
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE, timeoutTicks=200)
    public void generatedMineshaftChestActuallyContainsUsableKeeperEgg(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(2,2,2));var level=h.getLevel();
        level.setBlock(pos,Blocks.CHEST.defaultBlockState(),3);
        var chest=(ChestBlockEntity)level.getBlockEntity(pos); int keepers=0,normal=0;
        for (int sample=1;sample<=2048;sample++) {
            chest.clearContent();chest.setLootTable(GT.lootKey(vanilla("abandoned_mineshaft")),sample*341873128712L);
            // getItem uses the same lazy loot-table unpacking as opening a structure chest.
            for (int slot=0;slot<chest.getContainerSize();slot++) {
                var stack=chest.getItem(slot);
                if (stack.is(Sinek.PET_EGGS.get(PetKind.LOADER))) {
                    keepers+=stack.getCount();
                    h.assertTrue(stack.getItem() instanceof net.minecraft.world.item.SpawnEggItem,
                        "the actual loot item is a spawn egg, not an unrelated cosmetic item");
                } else if (Sinek.PET_EGGS.values().stream().noneMatch(stack::is)) normal+=stack.getCount();
            }
            int existing=chest.countItem(Sinek.PET_EGGS.get(PetKind.LOADER));chest.getItem(0);
            h.assertTrue(chest.countItem(Sinek.PET_EGGS.get(PetKind.LOADER))==existing,"reopening never rerolls existing loot");
        }
        h.assertTrue(keepers>0 && normal>0,"generated chest inventory really yields keeper eggs and normal supplies");
        System.out.println("KEEPER_CHEST samples=2048 keeper="+keepers);h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE, timeoutTicks=200)
    public void modStructureChestsIncludeKeeperAndPreserveOverworldRate(GameTestHelper h) {
        var manager=h.getLevel().getServer().reloadableRegistries();var params=params(h);
        var mod=manager.getLootTable(GT.lootKey(ResourceLocation.fromNamespaceAndPath("sinek_test","structures/ruins_supply")));int keepers=0;
        for (int sample=1;sample<=8192;sample++) {
            var drops=mod.getRandomItems(params,sample*341873128712L);
            h.assertTrue(drops.stream().anyMatch(stack->stack.is(Items.GOLD_INGOT)),"mod structure's original loot survives");
            for (var stack:drops) if (stack.is(Sinek.PET_EGGS.get(PetKind.LOADER))) keepers+=stack.getCount();
        }
        h.assertTrue(keepers>0,"production event adds keeper even to nonstandard mod chest table paths");
        System.out.println("KEEPER_MOD_LOOT samples=8192 keeper="+keepers);h.succeed();
    }
    private static int sample(GameTestHelper h,ResourceLocation id,net.minecraft.server.level.ServerLevel level,double expectedChance,boolean mod) {
        var pos=h.absolutePos(new BlockPos(2,2,2));level.getChunk(pos);
        var params=new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN,Vec3.atCenterOf(pos)).create(LootContextParamSets.CHEST);
        var table=level.getServer().reloadableRegistries().getLootTable(GT.lootKey(id));h.assertTrue(table!=LootTable.EMPTY,"real table exists: "+id);
        int keeper=0,normal=0,netherite=0;
        for(int seed=1;seed<=8192;seed++) {
            int eggs=0;
            for(var stack:table.getRandomItems(params,seed*341873128712L)) {
                if(stack.is(Sinek.PET_EGGS.get(PetKind.LOADER))) keeper+=stack.getCount();
                if(stack.is(Items.NETHERITE_SCRAP)) netherite+=stack.getCount();
                if(Sinek.PET_EGGS.values().stream().anyMatch(stack::is)) eggs+=stack.getCount();else normal+=stack.getCount();
                if(mod && !Sinek.PET_EGGS.values().stream().anyMatch(stack::is)) h.assertTrue(stack.is(Items.GOLD_INGOT),"original mod supplies untouched");
            }
            h.assertTrue(eggs<=1,"dimension pools never duplicate a pet egg");
        }
        double expected=8192*expectedChance;
        h.assertTrue(Math.abs(keeper-expected)<5*Math.sqrt(expected*(1-expectedChance)),"keeper rate matches dimension: "+id+" in "+level.dimension().location()+" count="+keeper);
        h.assertTrue(keeper>0 && keeper<8192 && normal>0,"keeper is rare and normal loot remains");
        System.out.println("KEEPER_DIMENSION "+level.dimension().location()+" "+id+" samples=8192 keeper="+keeper+" netherite_scrap="+netherite);return keeper;
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=200)
    public void vanillaNetherLootHasFourPercentKeeperAndEndCitySevenPercent(GameTestHelper h) {
        var server=h.getLevel().getServer();var nether=server.getLevel(net.minecraft.world.level.Level.NETHER);var end=server.getLevel(net.minecraft.world.level.Level.END);
        for(String path:List.of("nether_bridge","bastion_treasure","bastion_other","bastion_bridge","bastion_hoglin_stable")) sample(h,vanilla(path),nether,keeperChance(null,1,true),false);
        sample(h,vanilla("end_city_treasure"),end,keeperChance(null,2,true),false);
        h.assertTrue(keeperChance(null,1,true)<4D/89,"Nether keeper is slightly rarer than 1.20.1 bastion-other netherite scrap");
        for(String path:List.of("spawn_bonus_chest","igloo_chest","shipwreck_supply","village/village_weaponsmith"))
            for(int seed=1;seed<=256;seed++) h.assertTrue(server.reloadableRegistries().getLootTable(GT.lootKey(vanilla(path))).getRandomItems(params(h),seed).stream().noneMatch(s->s.is(Sinek.PET_EGGS.get(PetKind.LOADER))),"unselected ordinary chests do not receive keepers");
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=200)
    public void sameModStructureTableAdaptsToItsActualDimensionWithoutNameGuesses(GameTestHelper h) {
        var id=ResourceLocation.fromNamespaceAndPath("sinek_test","structures/ruins_supply");var server=h.getLevel().getServer();
        int overworld=sample(h,id,h.getLevel(),keeperChance(java.util.List.of(PetKind.values()),0,false),true);
        int nether=sample(h,id,server.getLevel(net.minecraft.world.level.Level.NETHER),keeperChance(java.util.List.of(PetKind.values()),1,false),true);
        int end=sample(h,id,server.getLevel(net.minecraft.world.level.Level.END),keeperChance(java.util.List.of(PetKind.values()),2,false),true);
        h.assertTrue(overworld<nether && nether<end,"End mod structure is easier than Nether, Nether easier than Overworld");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=200)
    public void modStructureReusingVanillaMineshaftLootStillGetsItsDimensionRate(GameTestHelper h) {
        var id=vanilla("abandoned_mineshaft");var server=h.getLevel().getServer();
        sample(h,id,h.getLevel(),keeperChance(java.util.List.of(PetKind.MINER,PetKind.LOADER,PetKind.ENERGY),0,false),false);
        sample(h,id,server.getLevel(net.minecraft.world.level.Level.NETHER),keeperChance(java.util.List.of(PetKind.MINER,PetKind.LOADER,PetKind.ENERGY),1,false),false);
        sample(h,id,server.getLevel(net.minecraft.world.level.Level.END),keeperChance(java.util.List.of(PetKind.MINER,PetKind.LOADER,PetKind.ENERGY),2,false),false);h.succeed();
    }

    /** Keeper share of the shipped egg pool: dimension 0 overworld, 1 nether, 2 end; vanillaDimensionTable for the fixed Nether/End lists. */
    static double keeperChance(java.util.List<PetKind> configured,int dimension,boolean vanillaDimensionTable) {
        java.util.List<PetKind> kinds;int keeperWeight;double chance;
        if(vanillaDimensionTable) {kinds=java.util.List.of(PetKind.MINER,PetKind.COURIER,PetKind.ALCHEMIST,PetKind.LOADER);keeperWeight=dimension==2?9:6;chance=dimension==2?PetEggLoot.END_EGG_CHANCE:PetEggLoot.NETHER_EGG_CHANCE;}
        else {
            kinds=configured.stream().filter(kind->kind!=PetKind.ENERGY || EnergySystem.isAe2Loaded()).toList();
            int other=(kinds.size()-1)*3;
            keeperWeight=dimension==1?other*2/3:dimension==2?other:PetEggLoot.KEEPER_WEIGHT;
            chance=dimension==1?PetEggLoot.NETHER_EGG_CHANCE:dimension==2?PetEggLoot.END_EGG_CHANCE:PetEggLoot.CHANCE;
        }
        int total=0;for(PetKind kind:PetEggLoot.withCopier(kinds)) total+=PetEggLoot.eggWeight(kind,keeperWeight);
        return chance*keeperWeight/total;
    }
}

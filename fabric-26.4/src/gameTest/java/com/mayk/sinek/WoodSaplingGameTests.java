package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

public class WoodSaplingGameTests {
    private static final String ORCHARD="biomeswevegone:orchard_sapling",OAK="minecraft:oak_sapling";
    private record Setup(PetEntity wood,ServerPlayer owner,BlockPos site,Item orchard) { }
    private static Setup setup(GameTestHelper h,int zone) {
        if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("biomeswevegone")){h.succeed();return null;}
        Item orchard=BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(ORCHARD));
        h.assertTrue(orchard!=Items.AIR && WoodReplanting.plant(new ItemStack(orchard))!=null,"real BWG Orchard Sapling is installed and plantable");
        var level=h.getLevel();var site=new BlockPos(286720+zone*1024,80,286720);var chunk=PetCompat.chunk(site);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) level.getChunk(chunk.x()+x,chunk.z()+z);
        for(var p:BlockPos.betweenClosed(site.offset(-5,-1,-5),site.offset(16,3,8))) level.setBlock(p,(p.getY()==site.getY()-1?Blocks.DIRT:Blocks.AIR).defaultBlockState(),2);
        var owner=h.makeMockServerPlayerInLevel();var home=site.west();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.WOODCUTTER);
        var wood=Sinek.PET_TYPES.get(PetKind.WOODCUTTER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);wood.tame(owner);wood.setNoAi(true);wood.setFollowing(false);wood.setWorkEnabled(false);
        var tag=new CompoundTag();GT.saveAdditional(wood, tag);tag.getCompoundOrEmpty("Experience").putInt("WorkExperience",600);GT.readAdditional(wood, tag);
        wood.setChest(home);wood.setArea(site,site.offset(12,0,3));wood.setPos(site.getX()+.5,site.getY()+.5,site.getZ()+.5);wood.discover("oak_log");
        return new Setup(wood,owner,site,orchard);
    }
    private static boolean listed(CompoundTag data,String key) {
        var rows=data.getListOrEmpty("Saplings");for(int i=0;i<rows.size();i++) if(key.equals(rows.getCompoundOrEmpty(i).getStringOr("Key", "")))return true;return false;
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void orchardAndOakHaveIndependentRightClickAndRosterControls(GameTestHelper h) {
        var f=setup(h,0);if(f==null)return;var wood=f.wood();wood.inventory().setItem(0,new ItemStack(f.orchard(),3));
        var data=WoodSettings.snapshot(wood);
        h.assertTrue(listed(data,ORCHARD) && listed(data,OAK) && !listed(data,"oak_log"),"actual sapling item identities are separate from cut-log identities");
        h.assertTrue(wood.discoveries().size()==1 && wood.discoveries().containsKey("oak_log"),"sapling discovery does not alter cutting targets or priority");
        h.getLevel().addFreshEntity(wood);var roster=PetRosterData.get(h.getLevel().getServer());roster.track(wood);
        h.assertTrue(roster.setWoodSetting(f.owner(),wood.getUUID(),"sapling_type",ORCHARD),"P accepts the actual mod sapling ID");
        h.assertTrue(!WoodReplanting.allowed(wood,new ItemStack(f.orchard())) && WoodReplanting.allowed(wood,new ItemStack(Items.OAK_SAPLING)),"disabling Orchard leaves vanilla oak enabled");
        PetPackets.apply(wood,"sapling_type",OAK);PetPackets.apply(wood,"sapling_type",ORCHARD);
        h.assertTrue(!WoodReplanting.allowed(wood,new ItemStack(Items.OAK_SAPLING)) && WoodReplanting.allowed(wood,new ItemStack(f.orchard())),"right-click can independently reverse both settings");
        h.assertTrue(!WoodSettings.change(WoodSettings.snapshot(wood),"sapling_type","minecraft:diamond"),"non-seeds cannot be inserted as planting controls");
        wood.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void disabledOrchardFromInventoryChestAndGroundNeverGetsPlanted(GameTestHelper h) {
        var f=setup(h,1);if(f==null)return;var wood=f.wood();var level=h.getLevel();
        wood.inventory().setItem(0,new ItemStack(f.orchard(),4));wood.chest().setItem(0,new ItemStack(f.orchard(),5));
        var fallen=new ItemEntity(level,f.site().getX()+.5,f.site().getY()+.5,f.site().getZ()+.5,new ItemStack(f.orchard(),3));fallen.setNoPickUpDelay();level.addFreshEntity(fallen);
        PetPackets.apply(wood,"sapling_type",ORCHARD);wood.woodPlantingSites().add(f.site().asLong());
        for(int i=0;i<20;i++) h.assertTrue(!WoodReplanting.tick(wood,level),"disabled mod seed skipped regardless of source");
        h.assertTrue(level.getBlockState(f.site()).isAir() && wood.inventory().countItem(f.orchard())==4 && wood.chest().countItem(f.orchard())==5 && fallen.getItem().getCount()==3,"disabled Orchard is neither consumed nor planted");
        wood.inventory().setItem(1,new ItemStack(Items.OAK_SAPLING,2));
        h.assertTrue(WoodReplanting.tick(wood,level) && level.getBlockState(f.site()).is(Blocks.OAK_SAPLING),"permitted oak plants even with Orchard stock present");
        fallen.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void modSeedsAreDiscoveredInAreaChestAndDropsWithoutModLogs(GameTestHelper h) {
        var f=setup(h,2);if(f==null)return;var wood=f.wood();var level=h.getLevel();wood.discoveries().clear();
        level.setBlock(f.site().east(6),WoodReplanting.plant(new ItemStack(f.orchard())),3);
        h.assertTrue(listed(WoodSettings.snapshot(wood),ORCHARD),"growing mod sapling is identified without a matching log");
        level.setBlock(f.site().east(6),Blocks.AIR.defaultBlockState(),3);wood.knownSaplings().clear();wood.chest().setItem(0,new ItemStack(f.orchard()));
        h.assertTrue(listed(WoodSettings.snapshot(wood),ORCHARD),"chest seeds appear before planting");
        wood.chest().clearContent();wood.knownSaplings().clear();
        var fallen=new ItemEntity(level,f.site().getX()+.5,f.site().getY()+.5,f.site().getZ()+.5,new ItemStack(f.orchard(),2));fallen.setNoPickUpDelay();level.addFreshEntity(fallen);
        h.assertTrue(listed(WoodSettings.snapshot(wood),ORCHARD),"fallen mod seeds appear before pickup");
        h.assertTrue(WoodStock.collect(wood,level) && wood.inventory().countItem(f.orchard())==2,"existing seed stocking still collects actual Orchard items");
        wood.disabledSaplings().add(ORCHARD);var saved=new CompoundTag();GT.saveAdditional(wood, saved);wood.knownSaplings().clear();wood.disabledSaplings().clear();GT.readAdditional(wood, saved);
        h.assertTrue(listed(WoodSettings.snapshot(wood),ORCHARD) && !WoodReplanting.allowed(wood,new ItemStack(f.orchard())),"seed discoveries and exclusions survive a save/load");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void oldLogFiltersAndUnloadedRosterActionsMigrateToOnlyTheirOwnSeed(GameTestHelper h) {
        var f=setup(h,3);if(f==null)return;var wood=f.wood();var saved=new CompoundTag();GT.saveAdditional(wood, saved);
        var oldFilters=new ListTag();oldFilters.add(StringTag.valueOf("oak_log"));saved.put("DisabledSaplings",oldFilters);saved.remove("KnownSaplings");GT.readAdditional(wood, saved);
        h.assertTrue(wood.disabledSaplings().contains(OAK) && !wood.disabledSaplings().contains("oak_log"),"legacy log exclusion is migrated to canonical sapling item ID");
        h.assertTrue(!WoodReplanting.allowed(wood,new ItemStack(Items.OAK_SAPLING)) && WoodReplanting.allowed(wood,new ItemStack(f.orchard())),"legacy oak exclusion does not disable a different oak-producing seed");
        var legacy=new CompoundTag();legacy.putInt("WorkLevel",1);var found=new ListTag();var row=new CompoundTag();row.putString("Key","oak_log");row.putBoolean("CanPlant",true);row.putBoolean("SaplingDisabled",true);found.add(row);legacy.put("Found",found);
        var display=legacy.copy();WoodSettings.upgrade(display);h.assertTrue(listed(display,OAK) && !listed(display,ORCHARD),"old unloaded P menu exposes its migrated sapling controls before pet reload");
        h.assertTrue(WoodSettings.change(legacy,"sapling_type","oak_log"),"saved old roster row remains usable before pet reload");
        WoodSettings.applyQueued(wood,legacy.getCompoundOrEmpty("Pending"));h.assertTrue(WoodReplanting.allowed(wood,new ItemStack(Items.OAK_SAPLING)),"queued legacy enable removes the migrated exclusion");
        wood.inventory().setItem(0,new ItemStack(f.orchard()));var snapshot=WoodSettings.snapshot(wood);
        h.assertTrue(WoodSettings.change(snapshot,"sapling_type",ORCHARD),"unloaded P snapshot records the actual mod seed");
        var pending=snapshot.getCompoundOrEmpty("Pending").copy();wood.inventory().clearContent();wood.knownSaplings().clear();WoodSettings.applyQueued(wood,pending);
        h.assertTrue(wood.knownSaplings().contains(ORCHARD) && !WoodReplanting.allowed(wood,new ItemStack(f.orchard())) && WoodReplanting.allowed(wood,new ItemStack(Items.OAK_SAPLING)),"queued mod setting applies independently when pet reloads");h.succeed();
    }
}

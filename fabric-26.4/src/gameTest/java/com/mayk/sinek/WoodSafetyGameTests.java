package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

public class WoodSafetyGameTests {
    private static void mastery(PetEntity wood) {
        var tag=new CompoundTag();GT.saveAdditional(wood,tag);tag.getCompoundOrEmpty("Experience").putInt("WorkExperience",600);GT.readAdditional(wood,tag);
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void disabledSeedsFromInventoryChestAndGroundNeverGetPlanted(GameTestHelper h) {
        var level=h.getLevel();var site=h.absolutePos(new BlockPos(2,2,2));
        for(var p:BlockPos.betweenClosed(site.offset(-1,-1,-1),site.offset(12,-1,3))) level.setBlock(p,Blocks.DIRT.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(-1,0,-1),site.offset(12,3,3))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        var owner=h.makeMockServerPlayerInLevel();var home=site.west();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.WOODCUTTER);
        var wood=Sinek.PET_TYPES.get(PetKind.WOODCUTTER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);wood.tame(owner);wood.setNoAi(true);wood.setFollowing(false);wood.setWorkEnabled(false);mastery(wood);
        wood.setChest(home);wood.setArea(site,site.offset(12,0,3));wood.setPos(site.getX()+.5,site.getY()+.5,site.getZ()+.5);
        wood.discover("minecraft:oak_log");wood.discover("minecraft:cherry_log");wood.discover("minecraft:birch_log");
        PetPackets.apply(wood,"sapling_type","minecraft:oak_log");PetPackets.apply(wood,"sapling_type","minecraft:cherry_log");
        wood.inventory().setItem(0,new ItemStack(Items.OAK_SAPLING,4));wood.chest().setItem(0,new ItemStack(Items.OAK_SAPLING,5));
        var fallen=new ItemEntity(level,site.getX()+.5,site.getY()+.5,site.getZ()+.5,new ItemStack(Items.CHERRY_SAPLING,3));fallen.setNoPickUpDelay();level.addFreshEntity(fallen);
        wood.woodPlantingSites().add(site.asLong());
        for(int i=0;i<20;i++) h.assertTrue(!WoodReplanting.tick(wood,level),"all three sources respect disabled planting types");
        h.assertTrue(level.getBlockState(site).isAir() && wood.inventory().countItem(Items.OAK_SAPLING)==4 && wood.chest().countItem(Items.OAK_SAPLING)==5 && fallen.getItem().getCount()==3,"disabled carried/chest/fallen seeds remain intact");
        wood.inventory().setItem(1,new ItemStack(Items.BIRCH_SAPLING,2));
        h.assertTrue(WoodReplanting.tick(wood,level) && level.getBlockState(site).is(Blocks.BIRCH_SAPLING),"allowed species can still be planted beside disabled inventory");
        var saved=new CompoundTag();GT.saveAdditional(wood,saved);wood.disabledSaplings().clear();GT.readAdditional(wood,saved);
        h.assertTrue(!WoodReplanting.allowed(wood,new ItemStack(Items.OAK_SAPLING)) && !WoodReplanting.allowed(wood,new ItemStack(Items.CHERRY_SAPLING)),"per-species exclusions survive reload");
        level.addFreshEntity(wood);var roster=PetRosterData.get(level.getServer());roster.track(wood);
        h.assertTrue(roster.setWoodSetting(owner,wood.getUUID(),"sapling_type","minecraft:oak_sapling") && WoodReplanting.allowed(wood,new ItemStack(Items.OAK_SAPLING)),"P species toggle controls same native planting filter");
        PetPackets.apply(wood,"saplings","");h.assertTrue(!WoodReplanting.tick(wood,level),"global planting off overrides carried allowed seeds");fallen.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=400)
    public void woodcutterEscapesNewTrunkWithoutDamageLosingCargoOrBreakingIt(GameTestHelper h) { embedded(h,0,false); }
    @GameTest(skyAccess=true,maxTicks=400)
    public void fullyEnclosedWoodcutterSurvivesSuffocationButOrdinaryDamageStillWorks(GameTestHelper h) { embedded(h,1,true); }
    private static void embedded(GameTestHelper h,int zone,boolean enclosed) {
        var level=h.getLevel();var site=new BlockPos(245760+zone*1024,80,245760);var chunk=PetCompat.chunk(site);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){level.getChunk(chunk.x()+x,chunk.z()+z);level.setChunkForced(chunk.x()+x,chunk.z()+z,true);}
        boolean[] started={false};h.onEachTick(()-> {
            if(started[0] || !level.isPositionEntityTicking(site))return;started[0]=true;
            for(var p:BlockPos.betweenClosed(site.offset(-3,-3,-3),site.offset(3,3,3)))level.setBlock(p,(enclosed?Blocks.STONE:Blocks.AIR).defaultBlockState(),2);
            var owner=h.makeMockServerPlayerInLevel();var home=site.east(4);level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.WOODCUTTER);
            var wood=Sinek.PET_TYPES.get(PetKind.WOODCUTTER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);wood.tame(owner);wood.setNoAi(true);wood.setFollowing(false);wood.setWorkEnabled(false);mastery(wood);
            wood.setChest(home);wood.setArea(site.offset(-2,-2,-2),site.offset(5,3,3));wood.disabledSaplings().add("minecraft:oak_log");wood.inventory().setItem(0,new ItemStack(Items.CHERRY_LOG,11));
            wood.setPos(site.getX()+.5,site.getY()+.18,site.getZ()+.5);wood.setHealth(2);wood.satiety(50);level.addFreshEntity(wood);
            level.setBlock(site,Blocks.CHERRY_LOG.defaultBlockState(),2);h.assertTrue(wood.isInWall(),"real trunk encloses woodcutter");var before=wood.position();
            h.runAfterDelay(100,()-> {
                h.assertTrue(wood.isAlive() && wood.getHealth()==2,"native suffocation does not damage trapped woodcutter");
                if(!enclosed) h.assertTrue(!wood.isInWall() && level.noCollision(wood,wood.getBoundingBox()) && wood.position().distanceToSqr(before)<=4,"local recovery picks a genuinely free cell at most two blocks away");
                else h.assertTrue(wood.isInWall(),"no escape destination exists in fully sealed fixture");
                h.assertTrue(wood.inventory().countItem(Items.CHERRY_LOG)==11 && wood.chestPos().equals(home) && wood.disabledSaplings().contains("minecraft:oak_sapling"),"escape preserves cargo, home and planting exclusions");
                h.assertTrue(level.getBlockState(site).is(Blocks.CHERRY_LOG),"escape never destroys player blocks");
                h.assertTrue(wood.hurtServer(level,wood.damageSources().generic(),1) && wood.getHealth()==1,"normal combat damage remains effective");wood.discard();
                for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setChunkForced(chunk.x()+x,chunk.z()+z,false);h.succeed();
            });
        });
    }
}

package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

public class MinerSafetyGameTests {
    @GameTest(skyAccess=true,maxTicks=650)
    public void lavaAcrossSavedReturnTrailIsDetouredWithoutPlayerPush(GameTestHelper h) {
        lavaReturn(h,2,false);
    }
    @GameTest(skyAccess=true,maxTicks=650)
    public void offCenterMinerBesideLavaFindsHomeWithoutPlayerPush(GameTestHelper h) {
        lavaReturn(h,3,true);
    }
    @GameTest(skyAccess=true,maxTicks=650)
    public void hungryMinerOutsideSmallWorkAreaBuildsNewReturnRoute(GameTestHelper h) {
        var level=h.getLevel();var site=loadedSite(h,4);var live=new PetEntity[1];
        h.onEachTick(()-> {
            if(live[0]!=null || !level.isPositionEntityTicking(site)) return;
            for(BlockPos p:BlockPos.betweenClosed(site.offset(-10,0,-4),site.offset(14,24,4))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(BlockPos p:BlockPos.betweenClosed(site.offset(-3,0,-1),site.offset(-3,24,1))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
            level.setBlock(site,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();
            WorkChestAccess.mark(level,site,owner.getUUID(),ChestRole.MINER);
            var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);miner.tame(owner);miner.setFollowing(true);miner.setChest(site);
            miner.setArea(site.offset(-5,-5,-5),site.offset(-6,0,-4));
            var displaced=site.offset(-8,18,0);miner.setPos(displaced.getX()+.5,displaced.getY()+.18,displaced.getZ()+.5);
            miner.satiety(17);miner.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));miner.miningTripMode(1);miner.miningTripCursor(-1);miner.setWorkEnabled(true);
            level.addFreshEntity(miner);PetWorkChunks.track(miner);live[0]=miner;
        });
        h.succeedWhen(()-> {
            var miner=live[0];h.assertTrue(miner!=null,"waiting for ticking chunk");
            h.assertTrue(miner.chest().countItem(Items.DIAMOND)==7,"empty old trail and outside-area hunger return: "+miner.position()+" "+miner.status());
            h.assertTrue(miner.inventory().countItem(Items.DIAMOND)==0,"all cargo deposited before food stop");
            miner.setWorkEnabled(false);miner.discard();cleanup(h,site);h.succeed();
        });
    }
    private static void lavaReturn(GameTestHelper h,int zone,boolean offCenter) {
        var level=h.getLevel();var start=loadedSite(h,zone);
        var live=new PetEntity[1];var ticks=new int[1];
        h.onEachTick(()-> {
            if(live[0]!=null) {
                h.assertTrue(live[0].isAlive() && !live[0].isInLava(),"miner avoids lava during actual flight: "+live[0].position()+" "+live[0].status());
                ticks[0]++;return;
            }
            if(!level.isPositionEntityTicking(start)) return;
            for(BlockPos p:BlockPos.betweenClosed(start.offset(-2,0,-4),start.offset(14,6,4))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(BlockPos p:BlockPos.betweenClosed(start.offset(-2,-1,-4),start.offset(14,-1,4))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
            var owner=h.makeMockServerPlayerInLevel();var chest=start.east(12);
            level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.MINER);
            // A contained real lava source blocks the old route, with safe space around it.
            BlockPos lava=offCenter?start.south():start.east(5);
            for(var direction:net.minecraft.core.Direction.values()) level.setBlock(lava.relative(direction),Blocks.BEDROCK.defaultBlockState(),2);
            level.setBlock(lava,Blocks.LAVA.defaultBlockState(),3);
            var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);miner.tame(owner);miner.setFollowing(false);miner.setChest(chest);
            miner.setArea(start.offset(-2,0,-4),start.offset(14,6,4));miner.satiety(60);
            miner.setPos(start.getX()+.5,start.getY()+.18,start.getZ()+(offCenter?.72:.5));
            miner.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));
            for(int x=12;x>=0;x--) miner.miningTrail().add(start.east(x));
            miner.miningTripMode(1);miner.miningTripCursor(12);miner.setWorkEnabled(true);
            level.addFreshEntity(miner);PetWorkChunks.track(miner);live[0]=miner;
        });
        h.succeedWhen(()-> {
            var miner=live[0];h.assertTrue(miner!=null && ticks[0]>0,"waiting for real entity ticking");
            h.assertTrue(miner.chest().countItem(Items.DIAMOND)==7,"lava return never needs pushing: ticks="+ticks[0]+" position="+miner.position()+" target="+MinerWork.chunkTarget(miner)+" "+miner.status());
            h.assertTrue(miner.inventory().countItem(Items.DIAMOND)==0 && miner.getHealth()==miner.getMaxHealth(),"all cargo delivered without lava damage or duplication");
            miner.setWorkEnabled(false);miner.discard();cleanup(h,start);h.succeed();
        });
    }
    private static BlockPos loadedSite(GameTestHelper h,int zone) {
        BlockPos spot=h.absolutePos(new BlockPos(2,16,2)).offset(16384+zone*1024,0,16384);var chunk=PetCompat.chunk(spot);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {h.getLevel().getChunk(chunk.x()+x,chunk.z()+z);h.getLevel().setChunkForced(chunk.x()+x,chunk.z()+z,true);}
        return spot;
    }
    private static void cleanup(GameTestHelper h,BlockPos spot) {
        var chunk=PetCompat.chunk(spot);for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)h.getLevel().setChunkForced(chunk.x()+x,chunk.z()+z,false);
    }
    @GameTest(skyAccess=true,maxTicks=500)
    public void nativeSuffocationCannotKillMinerButOtherPetsAndOtherDamageRemainNormal(GameTestHelper h) {
        var level=h.getLevel();var spot=loadedSite(h,0);var setup=new java.util.concurrent.atomic.AtomicBoolean();
        h.onEachTick(()-> {
            if(!level.isPositionEntityTicking(spot) || !setup.compareAndSet(false,true)) return;
            for(BlockPos wall:BlockPos.betweenClosed(spot.offset(-2,-2,-2),spot.offset(2,2,2))) level.setBlock(wall,Blocks.STONE.defaultBlockState(),3);
            var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);miner.setNoAi(true);miner.setHealth(2);miner.setPos(spot.getX()+.5,spot.getY()+.18,spot.getZ()+.5);level.addFreshEntity(miner);
            var control=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);control.setNoAi(true);control.setHealth(2);control.setPos(miner.getX(),miner.getY(),miner.getZ());level.addFreshEntity(control);
            h.assertTrue(miner.isInWall() && control.isInWall(),"both fixtures really intersect a suffocating stone wall");
            h.runAfterDelay(100,()-> {
                h.assertTrue(!control.isAlive(),"native LivingEntity ticks suffocate the ordinary pet");
                h.assertTrue(miner.isAlive() && miner.getHealth()==2 && miner.isInWall(),"trapped miner keeps its health through native suffocation ticks even without an escape cell");
                h.assertTrue(miner.hurtServer((net.minecraft.server.level.ServerLevel)miner.level(),miner.damageSources().generic(),1) && miner.getHealth()==1,"normal damage still works; the miner is not generally invulnerable");
                miner.discard();control.discard();cleanup(h,spot);h.succeed();
            });
        });
    }
    @GameTest(skyAccess=true,maxTicks=500)
    public void newlyPlacedCaveBlockTriggersLocalEscapePreservingCargoAndReturnState(GameTestHelper h) {
        var level=h.getLevel();var spot=loadedSite(h,1);var setup=new java.util.concurrent.atomic.AtomicBoolean();
        h.onEachTick(()-> {
            if(!level.isPositionEntityTicking(spot) || !setup.compareAndSet(false,true)) return;
            for(BlockPos air:BlockPos.betweenClosed(spot.offset(-2,-2,-2),spot.offset(2,2,2))) level.setBlock(air,Blocks.AIR.defaultBlockState(),3);
            var owner=h.makeMockServerPlayerInLevel();var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);miner.tame(owner);miner.setNoAi(true);miner.setFollowing(false);miner.setWorkEnabled(false);
            var chest=spot.east(3);level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.MINER);
            miner.setChest(chest);miner.setArea(spot.offset(-2,-2,-2),spot.offset(5,3,3));miner.setPos(spot.getX()+.5,spot.getY()+.18,spot.getZ()+.5);miner.setHealth(5);miner.satiety(50);
            miner.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));miner.miningTrail().add(spot);miner.miningTrail().add(spot.east());miner.miningTripMode(1);miner.miningTripCursor(1);level.addFreshEntity(miner);
            var before=miner.position();level.setBlock(spot.below(),Blocks.STONE.defaultBlockState(),3);level.setBlock(spot,Blocks.GRAVEL.defaultBlockState(),2);
            h.assertTrue(miner.isInWall(),"a real gravel block now encloses the miner's eye/body");
            h.runAfterDelay(30,()-> {
                h.assertTrue(miner.isAlive() && miner.getHealth()==5 && !miner.isInWall() && level.noCollision(miner,miner.getBoundingBox()),"native pet tick escapes into a genuinely free local cell without losing health");
                h.assertTrue(miner.position().distanceToSqr(before)<=4 && miner.inventory().countItem(Items.DIAMOND)==7,"escape is at most two blocks and keeps all carried loot");
                h.assertTrue(miner.chestPos().equals(chest) && miner.miningTripMode()==1 && miner.miningTripCursor()==1 && miner.miningTrail().size()==2,"job chest, saved trail and ongoing return leg remain assigned");
                h.assertTrue(level.getBlockState(spot).is(Blocks.GRAVEL),"local escape does not destroy or duplicate the blocking block");miner.discard();cleanup(h,spot);h.succeed();
            });
        });
    }
}

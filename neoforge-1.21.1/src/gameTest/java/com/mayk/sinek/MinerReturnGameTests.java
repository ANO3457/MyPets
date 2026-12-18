package com.mayk.sinek;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Exercises a ticking miner in a server world, including recovery from forced immobility. */
@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class MinerReturnGameTests {
    @GameTest(template="empty",timeoutTicks=1000)
    public void airborneFarOutsideCaveReturnsDiagonallyWithLostTrail(GameTestHelper h) { run(h,0); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void distantBlockedOldTrailCannotWaitForeverForUnreachableDiggingPosition(GameTestHelper h) { run(h,1); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void wallAppearingDuringReturnTriggersNewRoute(GameTestHelper h) { run(h,2); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void flowingWaterDuringReturnIsSwumThroughWithoutDrowning(GameTestHelper h) { run(h,3); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void flowingLavaDuringReturnIsAvoidedWithoutPlayerPush(GameTestHelper h) { run(h,4); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void displacementAndLostTransientPlanBuildReturnFromActualPosition(GameTestHelper h) { run(h,5); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void sealedCaveRetriesAndRecoversWhenPassageReopens(GameTestHelper h) { run(h,6); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void reassignedChestDuringReturnReceivesCargoInsteadOfOldChest(GameTestHelper h) { run(h,7); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void savedMinerReloadedMidReturnRebuildsTransientRouteAndKeepsCargo(GameTestHelper h) { run(h,8); }

    @GameTest(template="empty",timeoutTicks=1000)
    public void lowRoofOverFenceRequiresDetour(GameTestHelper h) { run(h,9); }
    @GameTest(template="empty",timeoutTicks=1000)
    public void closedDoorRequiresDetourOnRoundTrip(GameTestHelper h) { run(h,10); }

    @GameTest(template="empty",timeoutTicks=1000)
    public void stalledMineboundMinerTriesDifferentWaypoint(GameTestHelper h) { run(h,11); }

    private static void run(GameTestHelper h,int zone) {
        var level=h.getLevel();
        BlockPos site=h.absolutePos(new BlockPos(2,16,2)).offset(81920+zone*1024,0,81920);
        BlockPos stalledGoal=site.east(29).above();
        ChunkPos chunk=new ChunkPos(site);
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) {
            level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);
        }
        var live=new PetEntity[1];var age=new int[1];var oldChest=new net.minecraft.world.Container[1];
        var choseDetour=new boolean[1];
        var waterEntered=new boolean[1];var fluidFlowed=new boolean[1];
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site)) return;
                for(BlockPos p:BlockPos.betweenClosed(site.offset(-5,0,-5),site.offset(35,25,29))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(BlockPos p:BlockPos.betweenClosed(site.offset(-5,-1,-5),site.offset(35,-1,29))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
                var owner=new net.neoforged.neoforge.common.util.FakePlayer(level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "miner-test"));
                BlockPos chest=zone==0?site:site.east(30);
                level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.MINER);
                var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level);
                miner.tame(owner);miner.setFollowing(false);miner.setChest(chest);oldChest[0]=miner.chest();
                miner.setArea(site.offset(-1,-4,-1),site.offset(31,2,1));miner.satiety(85);
                BlockPos start=zone==11?chest.above():zone==0?site.offset(28,18,24):site.above();
                miner.setPos(start.getX()+.5,start.getY()+.18,start.getZ()+.5);
                (zone==11?miner.chest():miner.inventory()).setItem(0,new ItemStack(Items.DIAMOND,7));
                if(zone==1) {
                    miner.miningTrail().add(chest.above());miner.miningTrail().add(site.offset(20,1,0));
                    level.setBlock(site.offset(20,1,0),Blocks.STONE.defaultBlockState(),2);
                    wall(h,site,12,0,8,-2,2,Blocks.BEDROCK);
                } else if(zone==11) miner.miningTrail().add(stalledGoal);
                else if(zone!=0) for(int x=30;x>=0;x--) miner.miningTrail().add(site.offset(x,1,0));
                if(zone>=9 && zone<11) {
                    for(BlockPos roof:BlockPos.betweenClosed(site.offset(12,2,-4),site.offset(19,2,4)))
                        level.setBlock(roof,Blocks.BEDROCK.defaultBlockState(),2);
                    if(zone==9) level.setBlock(site.offset(15,0,0),Blocks.OAK_FENCE.defaultBlockState(),3);
                    else {
                        level.setBlock(site.offset(15,0,0),Blocks.OAK_DOOR.defaultBlockState(),2);
                        level.setBlock(site.offset(15,1,0),Blocks.OAK_DOOR.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),2);
                    }
                }
                if(zone==6) for(Direction d:Direction.values()) level.setBlock(start.relative(d),Blocks.BEDROCK.defaultBlockState(),2);
                miner.miningTripMode(zone==11?2:1);miner.miningTripCursor(miner.miningTrail().size()-1);miner.setWorkEnabled(true);
                level.addFreshEntity(miner);PetWorkChunks.track(miner);live[0]=miner;return;
            }
            var miner=live[0];int tick=++age[0];
            h.assertTrue(miner.isAlive() && !miner.isInLava(),"safe native return: "+miner.position()+" "+miner.status());
            if(zone==0) h.assertTrue(tick<600,"open airborne return must use safe long waypoints instead of stopping at every air block");
            if(zone==11 && !choseDetour[0]) {
                BlockPos target=MinerWork.chunkTarget(miner);
                choseDetour[0]=target!=null && !target.equals(stalledGoal);
                if(!choseDetour[0]) {
                    Vec3 held=MinerTravel.feet(site.east(30).above());
                    miner.setPos(held.x,held.y,held.z);
                    miner.setDeltaMovement(Vec3.ZERO);
                }
            }
            waterEntered[0]|=miner.isInWater();
            if(zone==3 || zone==4) fluidFlowed[0]|=!level.getFluidState(site.offset(15,3,0)).isEmpty();
            if(tick==35) {
                if(zone==2) wall(h,site,16,0,7,-2,2,Blocks.BEDROCK);
                if(zone==3 || zone==4) {
                    // Open basin: real fluid ticks spread the source into flowing fluid.
                    wall(h,site,16,0,5,-2,2,Blocks.BEDROCK);
                    level.setBlock(site.offset(15,4,0),(zone==3?Blocks.WATER:Blocks.LAVA).defaultBlockState(),3);
                }
                if(zone==5) {
                    miner.setPos(site.getX()+6.5,site.getY()+18.18,site.getZ()+24.5);
                    miner.setDeltaMovement(Vec3.ZERO);MinerWork.clear(miner);
                }
                if(zone==7) {
                    BlockPos replacement=site.offset(2,0,24);
                    level.setBlock(replacement,Blocks.CHEST.defaultBlockState(),3);
                    WorkChestAccess.mark(level,replacement,miner.getOwnerUUID(),ChestRole.MINER);
                    miner.setChest(replacement);miner.miningTripMode(1);miner.miningTripCursor(-1);
                }
                if(zone==8) {
                    var saved=new net.minecraft.nbt.CompoundTag();miner.saveWithoutId(saved);
                    miner.setWorkEnabled(false);miner.discard();
                    var reloaded=Sinek.PET_TYPES.get(PetKind.MINER).create(level);reloaded.load(saved);
                    level.addFreshEntity(reloaded);PetWorkChunks.track(reloaded);live[0]=reloaded;
                    h.assertTrue(reloaded.miningTripMode()==1 && reloaded.inventory().countItem(Items.DIAMOND)==7,"saved return mode and cargo restored");
                }
            }
            if(zone==6 && tick==160) level.setBlock(site.offset(1,1,0),Blocks.AIR.defaultBlockState(),2);
        });
        h.succeedWhen(()-> {
            var miner=live[0];h.assertTrue(miner!=null && age[0]>40,"waiting for the real movement and route mutation");
            h.assertTrue(miner.chest().countItem(Items.DIAMOND)==7,"cargo must reach home, case="+zone+" ticks="+age[0]+" position="+miner.position()+" target="+MinerWork.chunkTarget(miner)+" "+miner.status());
            h.assertTrue(miner.inventory().countItem(Items.DIAMOND)==0,"cargo conserved exactly");
            if(zone==10) h.assertTrue(miner.getX()<site.getX()+12 && miner.miningTripMode()!=1,
                "miner must pass the structure again on its way to the mine: "+miner.position()+" "+miner.status());
            if(zone==11) h.assertTrue(choseDetour[0] && miner.miningTripMode()==0 && miner.distanceToSqr(MinerTravel.feet(stalledGoal))<1,
                "a stalled route must pick a new waypoint and still reach the original mining goal");
            if(zone>=9 && zone<11) h.assertTrue(h.getLevel().getBlockState(site.offset(15,0,0))
                .is(zone==9?Blocks.OAK_FENCE:Blocks.OAK_DOOR),"player obstacle must stay intact");
            if(zone==7) h.assertTrue(oldChest[0].countItem(Items.DIAMOND)==0,"old assignment receives no cargo");
            if(zone==3) h.assertTrue(miner.getHealth()==miner.getMaxHealth() && waterEntered[0],"real flight enters water without drowning");
            if(zone==3 || zone==4) h.assertTrue(fluidFlowed[0],"native fluid ticks really spread the source");
            Sinek.LOGGER.info("Miner return regression case {} delivered all cargo in {} entity ticks",zone,age[0]);
            miner.setWorkEnabled(false);miner.discard();
            for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++) level.setChunkForced(chunk.x+x,chunk.z+z,false);
            h.succeed();
        });
    }
    private static void wall(GameTestHelper h,BlockPos site,int x,int y0,int y1,int z0,int z1,net.minecraft.world.level.block.Block block) {
        for(BlockPos p:BlockPos.betweenClosed(site.offset(x,y0,z0),site.offset(x,y1,z1))) h.getLevel().setBlock(p,block.defaultBlockState(),2);
    }
}

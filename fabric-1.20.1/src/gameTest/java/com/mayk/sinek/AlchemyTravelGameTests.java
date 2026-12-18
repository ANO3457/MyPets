package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Real AI round trips, including a blocked intermediate destination and unloaded travel chunks. */
public class AlchemyTravelGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=6000)
    public void undergroundMineUsesOnlyDistantShaftForRepeatedRoundTrips(GameTestHelper h) { singleEntrance(h,0,false); }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=6000)
    public void closedBuildingUsesDoorBehindChestInsteadOfFacingWall(GameTestHelper h) { singleEntrance(h,1,false); }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=6500)
    public void closedRememberedEntranceFindsNewExitAndConservesBothBatches(GameTestHelper h) { singleEntrance(h,2,true); }

    private static void singleEntrance(GameTestHelper h,int zone,boolean changeExit) {
        var level=h.getLevel();var site=new BlockPos(143360+zone*1024,40,143360);
        var owner=h.makeMockServerPlayerInLevel();
        int top=zone==1?4:24;
        // Two sealed rooms: the only connecting doorway/shaft is far away
        // from the chests and outside the old 16x12 intermediate search.
        for(var p:BlockPos.betweenClosed(site.offset(-2,-1,-2),site.offset(26,top+5,zone==1?30:18))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        if(zone==1) {
            for(var p:BlockPos.betweenClosed(site.offset(0,0,0),site.offset(10,3,28))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(site.offset(13,0,0),site.offset(24,3,28))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(site.offset(10,0,24),site.offset(13,2,26))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        } else {
            for(var p:BlockPos.betweenClosed(site.offset(0,0,0),site.offset(24,3,16))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(site.offset(0,top,0),site.offset(24,top+3,16))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(site.offset(22,3,14),site.offset(24,top,16))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            if(changeExit) {
                for(var p:BlockPos.betweenClosed(site.offset(22,3,0),site.offset(24,top-1,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(22,top,0),site.offset(24,top,2))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
            }
        }
        var home=site.offset(zone==1?4:1,zone==1?0:top,1);var input=site.offset(zone==1?18:1,0,1);
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);level.setBlock(input,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.reserveOutput(level,home,owner.getUUID());WorkChestAccess.mark(level,input,owner.getUUID(),ChestRole.ALCHEMIST);
        var source=WorkChestAccess.at(level,input);source.setItem(0,new ItemStack(Items.DIAMOND,2));source.setItem(9,new ItemStack(Items.DIAMOND,3));
        PetEntity[] live={null};boolean[] usedExit={false},changed={false},usedReplacement={false};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(home)) {
                    level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new net.minecraft.world.level.ChunkPos(home),3,900+zone);return;
                }
                var pet=Sinek.PET_TYPES.get(PetKind.ALCHEMIST).create(level);pet.tame(owner);pet.setFollowing(false);pet.setChest(home);pet.setIngredientChest(input);pet.satiety(100);
                pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
                level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new net.minecraft.world.level.ChunkPos(home),3,900+zone);
            }
            var pet=(PetEntity)level.getEntity(live[0].getUUID());if(pet==null) return;live[0]=pet;age[0]++;
            usedExit[0]|=zone==1?pet.getZ()>site.getZ()+23:pet.getX()>site.getX()+21 && pet.getZ()>site.getZ()+13 && pet.getY()<site.getY()+top;
            if(changeExit && !changed[0] && pet.getY()<site.getY()+10) {
                for(var p:BlockPos.betweenClosed(site.offset(22,top,14),site.offset(24,top,16))) level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
                for(var p:BlockPos.betweenClosed(site.offset(22,top,0),site.offset(24,top,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
                changed[0]=true;
            }
            usedReplacement[0]|=changed[0] && pet.getX()>site.getX()+21 && pet.getZ()<site.getZ()+3 && pet.getY()>site.getY()+10;
            var output=WorkChestAccess.at(level,home);int delivered=output==null?0:output.countItem(Items.EXPERIENCE_BOTTLE);
            if(age[0]==5900) h.assertTrue(delivered==2,"single entrance stalled: bottles="+delivered+" pos="+pet.position()+" "+PetFlightPath.debug(pet));
            if(delivered!=2) return;
            h.assertTrue(usedExit[0] && (!changeExit || usedReplacement[0]),"native flight uses distant entrance and changed replacement, original="+usedExit[0]+" replacement="+usedReplacement[0]+" final="+pet.position());
            h.assertTrue(pet.isAlive() && pet.ingredientChest().isEmpty() && pet.inventory().isEmpty() && pet.alchemyPoints()==80,"400 points conserved as two 160-point bottles plus 80 remaining");
            h.assertTrue(WorkerRoutes.cacheHits(pet)>0,"learned passage reused on later chest journeys "+WorkerRoutes.debug(pet));
            h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())<=PetWorkChunks.MAX_CENTERS,"route search keeps bounded work tickets");
            pet.setWorkEnabled(false);pet.discard();h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3000)
    public void distantChestsProcessAndDeliverTwoBatches(GameTestHelper h) { roundTrip(h,0,64,0,false); }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3200)
    public void distantChestsDetourOverBlockedIntermediateWaypoint(GameTestHelper h) { roundTrip(h,1,64,8,true); }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=5200)
    public void distantChestsKeepTravelChunksActiveWithoutOwnerNearby(GameTestHelper h) { roundTrip(h,2,128,0,false); }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3200)
    public void caveFormationsVinesAndFlowingWaterDoNotTrapRoundTrip(GameTestHelper h) { roundTrip(h,3,64,0,false); }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=4600)
    public void hungryAlchemistDetoursToBasketAndResumesDistantChestWork(GameTestHelper h) { roundTrip(h,4,64,0,true); }

    private static void roundTrip(GameTestHelper h,int zone,int distance,int rise,boolean wall) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        var home=new BlockPos(114688+zone*1024,80,114688);
        var input=home.offset(distance,rise,0);
        for(int x=-3;x<=distance+3;x++) for(int z=-3;z<=3;z++) {
            level.setBlock(home.offset(x,-1,z),Blocks.STONE.defaultBlockState(),2);
            for(int y=0;y<=rise+6;y++) level.setBlock(home.offset(x,y,z),Blocks.AIR.defaultBlockState(),2);
        }
        if(wall) for(int x=10;x<=14;x++) for(int z=-4;z<=4;z++) for(int y=0;y<=5;y++)
            level.setBlock(home.offset(x,y,z),Blocks.STONE.defaultBlockState(),2);
        if(zone==3) {
            for(int x=20;x<=24;x++) for(int z=-2;z<=2;z++) {
                level.setBlock(home.offset(x,4,z),Blocks.DRIPSTONE_BLOCK.defaultBlockState(),2);
                level.setBlock(home.offset(x,3,z),Blocks.POINTED_DRIPSTONE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION,net.minecraft.core.Direction.DOWN),2);
                level.setBlock(home.offset(x,0,z),Blocks.POINTED_DRIPSTONE.defaultBlockState(),2);
            }
            for(int y=0;y<=3;y++) {
                level.setBlock(home.offset(30,y,1),Blocks.STONE.defaultBlockState(),2);
                level.setBlock(home.offset(30,y,0),Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.SOUTH,true),2);
            }
        }
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
        level.setBlock(input,Blocks.CHEST.defaultBlockState(),3);
        h.assertTrue(WorkChestAccess.reserveOutput(level,home,owner.getUUID()),"output assigned");
        h.assertTrue(WorkChestAccess.mark(level,input,owner.getUUID(),ChestRole.ALCHEMIST),"input assigned");
        var source=WorkChestAccess.at(level,input);
        source.setItem(0,new ItemStack(Items.DIAMOND,2));
        source.setItem(9,new ItemStack(Items.DIAMOND,3));
        var basket=home.offset(40,0,0);
        if(zone==4) {
            level.setBlock(basket,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,basket,owner.getUUID(),ChestRole.FOOD);
            WorkChestAccess.at(level,basket).setItem(0,new ItemStack(Items.CARROT,32));
        }
        boolean[] started={false},changed={false},flowed={false};PetEntity[] worker={null};int[] trips={0};boolean[] leftHome={false};String[] lost={""};
        h.onEachTick(()-> {
            if(!started[0]) {
                if(!level.isPositionEntityTicking(home)) {
                    level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,
                        new net.minecraft.world.level.ChunkPos(home),3,zone+700);return;
                }
                var pet=Sinek.PET_TYPES.get(PetKind.ALCHEMIST).create(level);
                pet.setTame(true);pet.setOwnerUUID(owner.getUUID());pet.setFollowing(true);
                pet.setChest(home);pet.setIngredientChest(input);
                if(zone==4) {pet.setFoodBasket(basket);pet.satiety(15);}
                pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);worker[0]=pet;started[0]=true;
                level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,
                    new net.minecraft.world.level.ChunkPos(home),3,zone+700);
            }
            if(lost[0].isEmpty() && !PetWorkChunks.get(level).remembers(worker[0].getUUID())) {var w=worker[0];lost[0]=" jobLostAtTick="+w.tickCount+" gameTime="+level.getGameTime()+" lostPos="+w.position()+" tame="+w.isTame()+" owner="+(w.getOwnerUUID()!=null)+" work="+w.workEnabled()+" location="+w.hasWorkLocation()+" alive="+w.isAlive()+" removed="+w.getRemovalReason()+" visible="+(level.getEntity(w.getUUID())!=null)+" ticking="+level.isPositionEntityTicking(w.blockPosition());}
            var pet=(PetEntity)level.getEntity(worker[0].getUUID());if(pet==null) return;worker[0]=pet;
            if(zone==3) {
                if(!changed[0] && pet.getX()>home.getX()+8) {
                    level.setBlock(home.offset(12,3,0),Blocks.WATER.defaultBlockState(),3);changed[0]=true;
                }
                flowed[0]|=!level.getFluidState(home.offset(12,2,0)).isEmpty();
                h.assertTrue(pet.isAlive() && pet.getAirSupply()>0,"safe travel through cave obstacles and fluid changes");
            }
            if(pet.getX()>home.getX()+distance/2) leftHome[0]=true;
            var output=WorkChestAccess.at(level,home);if(output==null) return;
            int delivered=output.countItem(Items.EXPERIENCE_BOTTLE);
            trips[0]=Math.max(trips[0],delivered);
            if(delivered!=2) return;
            h.assertTrue(leftHome[0],"actual entity travelled to the distant input");
            h.assertTrue(pet.inventory().isEmpty() && pet.ingredientChest().isEmpty() && pet.alchemyPoints()==80,"two rows consumed once, two bottles deposited and remaining 80 points conserved");
            h.assertTrue(pet.distanceToSqr(owner)>512*512,"owner remains far away");
            for(int x=home.getX()>>4;x<=input.getX()>>4;x++)
                h.assertTrue(!level.getForcedChunks().contains(new net.minecraft.world.level.ChunkPos(x,home.getZ()>>4).toLong()),"travel uses bounded work tickets, no vanilla forceloads");
            h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())<=PetWorkChunks.MAX_CENTERS,"bounded ticket count");
            if(zone==3) h.assertTrue(flowed[0] && level.getBlockState(home.offset(22,3,0)).is(Blocks.POINTED_DRIPSTONE)
                && level.getBlockState(home.offset(30,1,0)).is(Blocks.VINE),"real water spread and cave decorations remain intact");
            if(zone==4) h.assertTrue(pet.satiety()>20 && pet.foodInventory().countItem(Items.CARROT)>0
                && WorkChestAccess.at(level,basket).isEmpty(),"food basket visited, hunger refilled and interrupted work resumed");
            pet.setWorkEnabled(false);pet.discard();h.succeed();
        });
        h.runAfterDelay(zone==4?4590:wall || zone==3?3190:distance==128?5190:2990,()-> {
            var pet=worker[0];h.assertTrue(trips[0]==2,"round trip stalled: delivered="+trips[0]+" pos="+(pet==null?"missing":pet.position())+" status="+(pet==null?"missing":pet.status())+" input="+(pet==null?null:pet.ingredientPos())+" output="+(pet==null?null:pet.chestPos())+" flight="+(pet==null?"missing":PetFlightPath.debug(pet))+(pet==null?"":" ticks="+pet.tickCount+" entityTicking="+level.isPositionEntityTicking(pet.blockPosition())+" aheadLoaded="+(level.getChunkSource().getChunkNow((pet.getBlockX()+16)>>4,pet.getBlockZ()>>4)!=null)+" aheadTicking="+level.isPositionEntityTicking(pet.blockPosition().east(16))+" job="+PetWorkChunks.get(level).remembers(pet.getUUID())+" centers="+PetWorkChunks.get(level).centerCount(pet.getUUID())+" visible="+(level.getEntity(pet.getUUID())!=null))+lost[0]);
        });
    }
}

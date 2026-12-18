package com.mayk.sinek;

import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Actual loaded entity flights and transfers, with no simulated path following. */
@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class CourierTravelGameTests {
    @GameTest(template="empty",timeoutTicks=6000,batch="courierTravel")
    public void oneBlockWideTunnelUsesDistantDoorAndBringsTwoStacksHome(GameTestHelper h) { trip(h,0); }
    @GameTest(template="empty",timeoutTicks=6000,batch="courierTravel")
    public void fenceAndCarpetInOnlyPassageDoNotTrapCourier(GameTestHelper h) { trip(h,1); }
    @GameTest(template="empty",timeoutTicks=6000,batch="courierTravel")
    public void rememberedDoorClosesAndReplacementDoorIsUsed(GameTestHelper h) { trip(h,2); }
    @GameTest(template="empty",timeoutTicks=6000,batch="courierTravel")
    public void sharedFoodBasketAcrossClosedRoomsReceivesRealFood(GameTestHelper h) { trip(h,3); }
    @GameTest(template="empty",timeoutTicks=6500,batch="courierTravel")
    public void undergroundSourceHasOnlyOneDistantShaftToSurfaceDepot(GameTestHelper h) { trip(h,4); }
    @GameTest(template="empty",timeoutTicks=6500,batch="courierTravel")
    public void flowingWaterFloodsCourierAndShipmentStillGetsHome(GameTestHelper h) { trip(h,5); }
    @GameTest(template="empty",timeoutTicks=6500,batch="courierTravel")
    public void hungryCourierKeepsCargoWhileDetouringToSharedFoodBasket(GameTestHelper h) { trip(h,6); }
    @GameTest(template="empty",timeoutTicks=6500,batch="courierTravel")
    public void floodedRememberedDoorFindsDryReplacementForReturnTrip(GameTestHelper h) { trip(h,7); }

    private static void trip(GameTestHelper h,int zone) {
        var level=h.getLevel();var site=new BlockPos(155648+zone*1024,40,155648);
        var owner=PortTestPlayer.owner(h);var other=PortTestPlayer.owner(h);
        boolean mine=zone==4,food=zone==3;int ceiling=zone==0?2:4;
        if(mine) {
            for(var p:BlockPos.betweenClosed(site.offset(-2,-1,-2),site.offset(26,29,18))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(site.offset(0,0,0),site.offset(24,3,16))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(site.offset(0,24,0),site.offset(24,27,16))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(site.offset(22,3,14),site.offset(24,24,16))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        } else {
            for(var p:BlockPos.betweenClosed(site.offset(-2,-1,-2),site.offset(38,ceiling,30))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
            if(zone==0) {
                for(var p:BlockPos.betweenClosed(site.offset(0,0,1),site.offset(15,1,1))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(15,0,1),site.offset(15,1,25))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(15,0,25),site.offset(20,1,25))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(20,0,1),site.offset(20,1,25))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(20,0,1),site.offset(36,1,1))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            } else {
                for(var p:BlockPos.betweenClosed(site.offset(0,0,0),site.offset(16,ceiling-1,28))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(19,0,0),site.offset(36,ceiling-1,28))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(16,0,24),site.offset(19,ceiling-1,26))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                if(zone==1) for(int z=24;z<=26;z++) {
                    level.setBlock(site.offset(18,0,z),Blocks.OAK_FENCE.defaultBlockState(),3);
                    level.setBlock(site.offset(18,1,z),Blocks.WHITE_CARPET.defaultBlockState(),3);
                }
            }
        }
        var home=site.offset(1,mine?24:0,1);var source=site.offset(mine?1:34,0,1);
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.COURIER);
        if(food) {
            WorkChestAccess.mark(level,source,other.getUUID(),ChestRole.FOOD);
            WorkChestAccess.at(level,home).setItem(0,new ItemStack(Items.CARROT,64));WorkChestAccess.at(level,home).setItem(1,new ItemStack(Items.CARROT,64));
        } else {
            ((Container)level.getBlockEntity(source)).setItem(0,new ItemStack(Items.GOLD_INGOT,64));
            ((Container)level.getBlockEntity(source)).setItem(1,new ItemStack(Items.GOLD_INGOT,64));
        }
        if(food) h.assertTrue(WorkChestAccess.at(level,source).isEmpty() && WorkChestAccess.at(level,home).countItem(Items.CARROT)==128,"empty basket and filled depot before movement");
        var meal=source.south(8);
        if(zone==6) {
            level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,other.getUUID(),ChestRole.FOOD);
            WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.CARROT,32));
        }
        PetEntity[] live={null};boolean[] crossed={false},changed={false},newDoor={false},aboveFence={false};int[] age={0};
        boolean[] submerged={false},escaped={false},fed={false};BlockPos[] flood={null};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(home)) {level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new net.minecraft.world.level.ChunkPos(home),3,1100+zone);return;}
                var pet=Sinek.PET_TYPES.get(PetKind.COURIER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setChest(home);pet.satiety(100);
                if(zone==6) pet.setFoodBasket(meal);
                pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);
                var roster=PetRosterData.get(level.getServer());roster.track(pet);
                if(food) h.assertTrue(roster.toggleCourierBasket(owner,pet.getUUID(),source.asLong()),"shared target selected");
                else h.assertTrue(roster.selectCourierChest(owner,pet.getUUID(),source).success(),"arbitrary source explicitly selected");
                live[0]=pet;level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new net.minecraft.world.level.ChunkPos(home),3,1100+zone);
            }
            var pet=(PetEntity)level.getEntity(live[0].getUUID());if(pet==null) return;live[0]=pet;age[0]++;
            crossed[0]|=mine?pet.getX()>site.getX()+21 && pet.getZ()>site.getZ()+13 && pet.getY()<site.getY()+24:pet.getZ()>site.getZ()+23;
            aboveFence[0]|=pet.getX()>site.getX()+17 && pet.getX()<site.getX()+20 && pet.getZ()>site.getZ()+23 && pet.getY()>site.getY()+1.5;
            if(zone==5 && !changed[0] && pet.inventory().countItem(Items.GOLD_INGOT)==64 && pet.getZ()>site.getZ()+15 && pet.getZ()<site.getZ()+22) {
                flood[0]=pet.blockPosition().immutable();level.setBlock(flood[0],Blocks.WATER.defaultBlockState(),3);changed[0]=true;
            }
            if(zone==5 && changed[0]) {
                boolean wet=pet.isInWater() || level.getFluidState(pet.blockPosition()).is(net.minecraft.tags.FluidTags.WATER);
                submerged[0]|=wet;escaped[0]|=submerged[0] && !wet;
                h.assertTrue(pet.isAlive() && pet.getAirSupply()>0,"courier escapes real flowing water before drowning");
            }
            if(zone==6 && !changed[0] && pet.inventory().countItem(Items.GOLD_INGOT)==64 && pet.getZ()>site.getZ()+15) {pet.satiety(15);changed[0]=true;}
            if(zone==6) fed[0]|=changed[0] && pet.satiety()>=99;
            if(zone==7 && !changed[0] && pet.inventory().countItem(Items.GOLD_INGOT)==64) {
                for(var p:BlockPos.betweenClosed(site.offset(17,0,24),site.offset(18,ceiling-1,26))) level.setBlock(p,Blocks.WATER.defaultBlockState(),3);
                for(var p:BlockPos.betweenClosed(site.offset(16,0,0),site.offset(19,ceiling-1,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);changed[0]=true;
            }
            if(zone==2 && !changed[0] && pet.getX()>site.getX()+20 && pet.getZ()<site.getZ()+10) {
                for(var p:BlockPos.betweenClosed(site.offset(17,0,24),site.offset(18,ceiling-1,26))) level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
                for(var p:BlockPos.betweenClosed(site.offset(16,0,0),site.offset(19,ceiling-1,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);changed[0]=true;
            }
            newDoor[0]|=changed[0] && pet.getX()>site.getX()+16 && pet.getX()<site.getX()+20 && pet.getZ()<site.getZ()+3;
            var destination=WorkChestAccess.at(level,food?source:home);int count=destination==null?0:destination.countItem(food?Items.CARROT:Items.GOLD_INGOT);
            if(age[0]==5900) h.assertTrue(count==128,"courier stalled: delivered="+count+" "+pet.position()+" "+PetFlightPath.debug(pet));
            if(count!=128) return;
            h.assertTrue(pet.inventory().isEmpty() && (food?pet.chest():((Container)level.getBlockEntity(source))).isEmpty(),"128 items transferred exactly once across two trips");
            h.assertTrue(crossed[0] && (zone!=1 || aboveFence[0]) && (zone!=2 && zone!=7 || newDoor[0]),"real flight used required passage, crossed="+crossed[0]+" fence="+aboveFence[0]+" newDoor="+newDoor[0]+" pos="+pet.position());
            if(zone==5) h.assertTrue(changed[0] && submerged[0] && escaped[0] && !level.getFluidState(flood[0]).isEmpty(),"courier genuinely enters and escapes water, with source left in world");
            if(zone==6) h.assertTrue(fed[0] && pet.foodInventory().countItem(Items.CARROT)>0 && WorkChestAccess.at(level,meal).isEmpty(),"shared food stop refills hunger and carried goods still arrive intact");
            h.assertTrue(pet.isAlive() && pet.distanceToSqr(owner)>512*512 && WorkerRoutes.cacheHits(pet)>0,"remote worker remains alive and reuses learned travel path");
            h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())<=PetWorkChunks.MAX_CENTERS,"bounded route chunk tickets");
            pet.setWorkEnabled(false);pet.discard();h.succeed();
        });
    }
}

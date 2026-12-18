package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Live output transfers from outside a sealed assigned chest. */
public class ChestDepositGameTests implements FabricGameTest {
    private static BlockPos site(int zone) {return new BlockPos(720896+zone*512,-40,720896);}
    private static void force(GameTestHelper h,int zone,boolean on) {
        var c=new ChunkPos(site(zone));for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
            if(on)h.getLevel().getChunk(c.x+x,c.z+z);h.getLevel().setChunkForced(c.x+x,c.z+z,on);
        }
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500) public void farmerThroughWall(GameTestHelper h) {run(h,0,PetKind.FARMER,Items.WHEAT,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500) public void woodcutterThroughWall(GameTestHelper h) {run(h,1,PetKind.WOODCUTTER,Items.OAK_LOG,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500) public void minerThroughWall(GameTestHelper h) {run(h,2,PetKind.MINER,Items.RAW_IRON,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500) public void caretakerThroughWall(GameTestHelper h) {run(h,3,PetKind.CARETAKER,Items.LEATHER,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500) public void courierThroughWall(GameTestHelper h) {run(h,4,PetKind.COURIER,Items.DIAMOND,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500) public void alchemistThroughWall(GameTestHelper h) {run(h,5,PetKind.ALCHEMIST,Items.EXPERIENCE_BOTTLE,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void courierApproachesFromTenBlocksOutsideWall(GameTestHelper h) {run(h,6,PetKind.COURIER,Items.DIAMOND,true,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void fullFarmerChestResumesThroughWall(GameTestHelper h) {run(h,7,PetKind.FARMER,Items.WHEAT,false,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void hungryMinerUnloadsAtNewRangeThenReachesFood(GameTestHelper h) {run(h,8,PetKind.MINER,Items.RAW_IRON,false,false);}
    private static void run(GameTestHelper h,int zone,PetKind kind,Item item,boolean distant,boolean full) {
        force(h,zone,true);var level=h.getLevel();var base=site(zone);var live=new PetEntity[1];int[] age={0};boolean[] delivered={false};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-3,-2,-3),base.offset(14,5,3)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(1,2,1)))level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();
                if(kind==PetKind.ALCHEMIST)WorkChestAccess.reserveOutput(level,base,owner.getUUID());
                else WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.forPet(kind));
                var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                pet.setChest(base);pet.setArea(base.east(3),base.offset(12,3,2));pet.satiety(100);
                boolean longer=kind==PetKind.FARMER || kind==PetKind.WOODCUTTER || kind==PetKind.MINER;
                pet.setPos(base.getX()+.5+(distant?10:longer?4.2:3.8),base.getY()+1,base.getZ()+.5);
                h.assertTrue(!PetFlightPath.chestReachableAt(pet,level,pet.position(),base,200),"chest is hidden by solid wall");
                h.assertTrue(pet.distanceToSqr(base.getX()+.5,base.getY()+1,base.getZ()+.5)>(longer?12:9),"starts beyond old delivery range");
                if(full)for(int i=0;i<pet.chest().getContainerSize();i++)pet.chest().setItem(i,new ItemStack(Items.DIRT,64));
                var cargo=new ItemStack(item,64);GT.named(cargo,net.minecraft.network.chat.Component.literal("wall delivery"));
                pet.inventory().setItem(kind==PetKind.ALCHEMIST?9:0,cargo);if(kind==PetKind.MINER)pet.miningTripMode(1);
                if(zone==8) {
                    var meal=base.east(10);level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);
                    WorkChestAccess.mark(level,meal,owner.getUUID(),ChestRole.FOOD);
                    WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,64));pet.setFoodBasket(meal);pet.satiety(0);
                }
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;
            h.assertTrue(pet.isAlive() && level.noCollision(pet,pet.getBoundingBox()),"pet remains outside solid blocks");
            h.assertTrue(pet.chest().countItem(item)+pet.inventory().countItem(item)==64,"cargo conserved");
            for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(1,2,1)))if(!p.equals(base))
                h.assertTrue(level.getBlockState(p).is(Blocks.BEDROCK),"wall preserved");
            if(pet.chest().countItem(item)>0 && !delivered[0]) {
                h.assertTrue(PetFlightPath.depositReachableAt(pet,level,pet.position(),base,PetFlightPath.depositRangeSquared(pet)),"transfer occurs within new finite distance");delivered[0]=true;
            }
            if(full && age[0]>=60 && age[0]<120)h.assertTrue(pet.inventory().countItem(item)==64 && !level.getBlockState(base).getValue(WorkChestBlock.OPEN),"full chest keeps cargo and remains closed");
            if(full && age[0]==120)pet.chest().setItem(0,ItemStack.EMPTY);
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && pet.chest().countItem(item)==64 && pet.inventory().countItem(item)==0 && (!full || age[0]>120) && (zone!=8 || pet.satiety()==100),
                "wall delivery completes "+kind+" "+(pet==null?"loading":pet.position()+" "+pet.status()+" "+PetFlightPath.debug(pet)));
            boolean named=false;for(int i=0;i<pet.chest().getContainerSize();i++) {
                var stack=pet.chest().getItem(i);if(stack.is(item) && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) && stack.getHoverName().getString().equals("wall delivery"))named=stack.getCount()==64;
            }
            h.assertTrue(named,"item data preserved");pet.setWorkEnabled(false);PetWork.cancelAnimations(pet);pet.discard();force(h,zone,false);h.succeed();
        });
    }
}

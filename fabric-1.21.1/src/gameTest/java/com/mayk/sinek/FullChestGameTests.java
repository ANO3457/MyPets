package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Live work loops: full output, interrupted/partial transfer and recovery without reassigning. */
public class FullChestGameTests implements FabricGameTest {
    private static BlockPos site(int zone) {return new BlockPos(622592+zone*512,-40,622592);}
    private static void force(GameTestHelper h,int zone,boolean forced) {
        var c=new ChunkPos(site(zone));for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
            if(forced) h.getLevel().getChunk(c.x+x,c.z+z);h.getLevel().setChunkForced(c.x+x,c.z+z,forced);
        }
    }
    private static PetEntity setup(GameTestHelper h,int zone,PetKind kind) {
        var level=h.getLevel();var home=site(zone);
        for(var p:BlockPos.betweenClosed(home.offset(-3,-1,-3),home.offset(14,4,4)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        var owner=h.makeMockServerPlayerInLevel();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
        if(kind==PetKind.ALCHEMIST) WorkChestAccess.reserveOutput(level,home,owner.getUUID());
        else WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.forPet(kind));
        var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
        pet.setChest(home);pet.setArea(home.offset(-2,0,-2),home.offset(14,3,3));pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);pet.satiety(100);
        return pet;
    }
    private static void full(net.minecraft.world.Container container) {
        for(int i=0;i<container.getContainerSize();i++)container.setItem(i,new ItemStack(Items.DIRT,64));
    }
    private static void start(GameTestHelper h,PetEntity pet) {
        h.getLevel().addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);
    }
    private static void finish(GameTestHelper h,int zone,PetEntity pet) {
        pet.setWorkEnabled(false);PetWork.cancelAnimations(pet);pet.discard();force(h,zone,false);h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void minerWaitsAndResumesWhenSpaceOpens(GameTestHelper h) {wait(h,0,PetKind.MINER,Items.RAW_IRON);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void farmerWaitsAndResumesWhenSpaceOpens(GameTestHelper h) {wait(h,1,PetKind.FARMER,Items.WHEAT);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void woodcutterWaitsAndResumesWhenSpaceOpens(GameTestHelper h) {wait(h,2,PetKind.WOODCUTTER,Items.OAK_LOG);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void caretakerWaitsAndResumesWhenSpaceOpens(GameTestHelper h) {wait(h,3,PetKind.CARETAKER,Items.LEATHER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void courierWaitsAndResumesWhenSpaceOpens(GameTestHelper h) {wait(h,4,PetKind.COURIER,Items.DIAMOND);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void alchemistWaitsAndResumesWhenSpaceOpens(GameTestHelper h) {wait(h,5,PetKind.ALCHEMIST,Items.EXPERIENCE_BOTTLE);}
    private static void wait(GameTestHelper h,int zone,PetKind kind,net.minecraft.world.item.Item item) {
        force(h,zone,true);var level=h.getLevel();var live=new PetEntity[1];int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site(zone)))return;var pet=setup(h,zone,kind);full(pet.chest());
                pet.inventory().setItem(kind==PetKind.ALCHEMIST?9:0,new ItemStack(item,64));if(kind==PetKind.MINER)pet.miningTripMode(1);
                start(h,pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;
            if(age[0]>=60 && age[0]<180) {
                h.assertTrue(pet.inventory().countItem(item)==64 && pet.chest().countItem(item)==0,"full output conserves cargo "+kind);
                h.assertTrue(!level.getBlockState(pet.chestPos()).getValue(WorkChestBlock.OPEN),"full chest stays closed instead of repeated opening "+kind+" "+pet.status());
                h.assertTrue(pet.status().contains("dolu"),"stable full storage status "+kind+" "+pet.status());
            }
            if(age[0]==180)pet.chest().setItem(0,ItemStack.EMPTY);
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && age[0]>180 && pet.chest().countItem(item)==64 && pet.inventory().countItem(item)==0
                && (kind!=PetKind.MINER || pet.miningTripMode()!=1),"resumes after a slot is freed "+kind);
            finish(h,zone,pet);
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700)
    public void minerPartiallyMergesThenWaitsAndKeepsNamedCargoSeparate(GameTestHelper h) {
        int zone=6;force(h,zone,true);var level=h.getLevel();var live=new PetEntity[1];int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site(zone)))return;var pet=setup(h,zone,PetKind.MINER);full(pet.chest());
                pet.chest().setItem(0,new ItemStack(Items.RAW_IRON,63));pet.inventory().setItem(0,new ItemStack(Items.RAW_IRON,4));
                var named=new ItemStack(Items.RAW_IRON,9);GT.named(named,net.minecraft.network.chat.Component.literal("Named ore"));pet.inventory().setItem(1,named);
                pet.miningTripMode(1);start(h,pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;
            h.assertTrue(pet.chest().countItem(Items.RAW_IRON)+pet.inventory().countItem(Items.RAW_IRON)==76,"partial insertion conserves all items");
            if(age[0]>=80 && age[0]<180) {
                h.assertTrue(pet.chest().countItem(Items.RAW_IRON)==64 && pet.inventory().countItem(Items.RAW_IRON)==12,"one available place used only once");
                h.assertTrue(!level.getBlockState(pet.chestPos()).getValue(WorkChestBlock.OPEN),"partial transfer also stops repeated opening");
            }
            if(age[0]==180) {pet.chest().setItem(1,ItemStack.EMPTY);pet.chest().setItem(2,ItemStack.EMPTY);}
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && age[0]>180 && pet.inventory().countItem(Items.RAW_IRON)==0 && pet.miningTripMode()!=1,"all remaining ore delivered and return state finished");
            boolean named=false;for(int i=0;i<pet.chest().getContainerSize();i++) {var stack=pet.chest().getItem(i);if(stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) && stack.getHoverName().getString().equals("Named ore")) named=stack.getCount()==9;}
            h.assertTrue(named,"named ore remains separate and unchanged");finish(h,zone,pet);
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700)
    public void chestBecomesFullWhileMinerIsOpeningThenRecovers(GameTestHelper h) {
        int zone=7;force(h,zone,true);var level=h.getLevel();var live=new PetEntity[1];int[] age={0};boolean[] filled={false};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site(zone)))return;var pet=setup(h,zone,PetKind.MINER);full(pet.chest());pet.chest().setItem(0,ItemStack.EMPTY);
                pet.inventory().setItem(0,new ItemStack(Items.RAW_IRON,16));pet.miningTripMode(1);start(h,pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;
            if(!filled[0] && level.getBlockState(pet.chestPos()).getValue(WorkChestBlock.OPEN)) {pet.chest().setItem(0,new ItemStack(Items.DIRT,64));filled[0]=true;}
            if(age[0]>=80 && age[0]<180) {
                h.assertTrue(filled[0] && pet.inventory().countItem(Items.RAW_IRON)==16,"race never deletes cargo");
                h.assertTrue(!level.getBlockState(pet.chestPos()).getValue(WorkChestBlock.OPEN),"race leaves chest closed");
            }
            if(age[0]==180)pet.chest().setItem(0,ItemStack.EMPTY);
        });
        h.succeedWhen(()-> {var pet=live[0];h.assertTrue(pet!=null && age[0]>180 && pet.chest().countItem(Items.RAW_IRON)==16 && pet.miningTripMode()!=1,"race resumes after capacity returns");finish(h,zone,pet);});
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700)
    public void masterMinerUsesFreeSlotInFarHalfOfFullDoubleChest(GameTestHelper h) {
        int zone=9;force(h,zone,true);var level=h.getLevel();var live=new PetEntity[1];int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site(zone)))return;var pet=setup(h,zone,PetKind.MINER);var home=site(zone);
                level.setBlock(home.east(),net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(),3);
                WorkChestAccess.mark(level,home.east(),pet.getOwnerUUID(),ChestRole.MINER);
                var chestBlock=Sinek.WORK_CHESTS.get(ChestRole.MINER);
                level.setBlock(home,chestBlock.defaultBlockState().setValue(WorkChestBlock.FACING,net.minecraft.core.Direction.NORTH)
                    .setValue(WorkChestBlock.TYPE,net.minecraft.world.level.block.state.properties.ChestType.LEFT),2);
                level.setBlock(home.east(),chestBlock.defaultBlockState().setValue(WorkChestBlock.FACING,net.minecraft.core.Direction.NORTH)
                    .setValue(WorkChestBlock.TYPE,net.minecraft.world.level.block.state.properties.ChestType.RIGHT),2);
                var saved=new net.minecraft.nbt.CompoundTag();pet.addAdditionalSaveData(saved);saved.getCompound("Experience").putInt("WorkExperience",3000);pet.readAdditionalSaveData(saved);ChestMastery.sync(pet);
                h.assertTrue(pet.workLevel()==3 && pet.chest().getContainerSize()==108,"real mastery-three double chest");full(pet.chest());
                pet.inventory().setItem(0,new ItemStack(Items.RAW_GOLD,64));pet.miningTripMode(1);start(h,pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;
            if(age[0]>=60 && age[0]<180) {
                h.assertTrue(pet.inventory().countItem(Items.RAW_GOLD)==64 && !level.getBlockState(pet.chestPos()).getValue(WorkChestBlock.OPEN)
                    && !level.getBlockState(pet.chestPos().east()).getValue(WorkChestBlock.OPEN),"full upgraded pair stays closed and keeps ore");
            }
            if(age[0]==180)pet.chest().setItem(pet.chest().getContainerSize()-1,ItemStack.EMPTY);
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && age[0]>180 && pet.inventory().countItem(Items.RAW_GOLD)==0 && pet.chest().countItem(Items.RAW_GOLD)==64 && pet.miningTripMode()!=1,"free slot in distant half resumes delivery");
            finish(h,zone,pet);
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void hungryMinerWithFullChestStillEatsAndKeepsUndeliveredCargo(GameTestHelper h) {
        int zone=8;force(h,zone,true);var level=h.getLevel();var live=new PetEntity[1];
        h.onEachTick(()-> {
            if(live[0]!=null || !level.isPositionEntityTicking(site(zone)))return;var pet=setup(h,zone,PetKind.MINER);full(pet.chest());
            pet.inventory().setItem(0,new ItemStack(Items.RAW_IRON,64));pet.miningTripMode(1);pet.satiety(0);
            var meal=site(zone).east(10);level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,pet.getOwnerUUID(),ChestRole.FOOD);
            WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,64));pet.setFoodBasket(meal);start(h,pet);live[0]=pet;
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && pet.satiety()==100,"full output must not block food trip");
            h.assertTrue(pet.isAlive() && pet.inventory().countItem(Items.RAW_IRON)==64 && pet.chest().countItem(Items.RAW_IRON)==0,"food trip preserves undelivered ore");finish(h,zone,pet);
        });
    }
}

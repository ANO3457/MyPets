package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Actual wand assignments: second basket replaces first; it is not a fallback list. */
public class TwoBasketBindingGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600) public void farmer(GameTestHelper h) {run(h,0,PetKind.FARMER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600) public void woodcutter(GameTestHelper h) {run(h,1,PetKind.WOODCUTTER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600) public void miner(GameTestHelper h) {run(h,2,PetKind.MINER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600) public void caretaker(GameTestHelper h) {run(h,3,PetKind.CARETAKER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600) public void courier(GameTestHelper h) {run(h,4,PetKind.COURIER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600) public void alchemist(GameTestHelper h) {run(h,5,PetKind.ALCHEMIST);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600) public void keeper(GameTestHelper h) {run(h,6,PetKind.LOADER);}
    private static void run(GameTestHelper h,int zone,PetKind kind) {
        var level=h.getLevel();var base=new BlockPos(868352+zone*512,-40,868352);var c=new ChunkPos(base);var old=base.east(2);var last=base.east(24);
        for(int x=-1;x<=2;x++)for(int z=-1;z<=1;z++){level.getChunk(c.x+x,c.z+z);level.setChunkForced(c.x+x,c.z+z,true);}
        PetEntity[] live={null};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(26,3,1)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(base,base.offset(25,2,0)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var owner=h.makeMockServerPlayerInLevel();level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);
                if(kind==PetKind.ALCHEMIST)WorkChestAccess.reserveOutput(level,base,owner.getUUID());
                else if(kind!=PetKind.LOADER)WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.forPet(kind));
                for(var p:new BlockPos[]{old,last}){level.setBlock(p,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,p,owner.getUUID(),ChestRole.FOOD);}
                WorkChestAccess.at(level,old).setItem(0,new ItemStack(Items.APPLE,64));
                var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                pet.setChest(base);pet.setArea(base.east(3),base.offset(22,2,0));if(kind==PetKind.LOADER)pet.keeper().chunks.add(c.toLong());
                pet.setPos(base.getX()+1.5,base.getY()+1.18,base.getZ()+.5);pet.satiety(0);level.addFreshEntity(pet);
                var wand=new ItemStack(Sinek.FOOD_WAND);owner.setItemInHand(InteractionHand.MAIN_HAND,wand);FoodWandItem.bind(pet,owner,wand);
                for(var p:new BlockPos[]{old,last})Sinek.FOOD_WAND.useOn(new UseOnContext(owner,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(p),net.minecraft.core.Direction.UP,p,false)));
                var roster=PetRosterData.get(level.getServer());h.assertTrue(pet.foodBasketPos().equals(last) && roster.foodUsers(level,old)==0 && roster.foodUsers(level,last)==1,"actual second wand assignment replaces first and updates both basket counts");
                pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;h.assertTrue(WorkChestAccess.at(level,old).countItem(Items.APPLE)==64,"unselected old basket is never used as fallback "+kind);
            if(age[0]<180)h.assertTrue(pet.satiety()==0 && pet.foodInventory().isEmpty(),"empty last basket means wait, even with nearby full previous basket");
            if(age[0]==180)WorkChestAccess.at(level,last).setItem(0,new ItemStack(Items.APPLE,64));
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && age[0]>180 && pet.satiety()==100,"pet feeds from last assigned distant basket "+kind);
            h.assertTrue(WorkChestAccess.at(level,last).countItem(Items.APPLE)+pet.foodInventory().countItem(Items.APPLE)==57,"seven meals came from last basket only");
            pet.setWorkEnabled(false);pet.discard();for(int x=-1;x<=2;x++)for(int z=-1;z<=1;z++)level.setChunkForced(c.x+x,c.z+z,false);h.succeed();
        });
    }
}

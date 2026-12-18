package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Empty stock and later refill, using actual entity movement and food consumption for all seven pets. */
public class PetFoodRefillGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void farmerEmptyBasketThenRefill(GameTestHelper h) {run(h,0,PetKind.FARMER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void woodcutterEmptyBasketThenRefill(GameTestHelper h) {run(h,1,PetKind.WOODCUTTER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void minerEmptyBasketThenRefill(GameTestHelper h) {run(h,2,PetKind.MINER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void caretakerEmptyBasketThenRefill(GameTestHelper h) {run(h,3,PetKind.CARETAKER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void courierEmptyBasketThenRefill(GameTestHelper h) {run(h,4,PetKind.COURIER);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void alchemistEmptyBasketThenRefill(GameTestHelper h) {run(h,5,PetKind.ALCHEMIST);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void keeperEmptyBasketThenRefill(GameTestHelper h) {run(h,6,PetKind.LOADER);}
    private static void run(GameTestHelper h,int zone,PetKind kind) {
        run(h,zone,kind,false);
    }
    static void offline(GameTestHelper h,int zone,PetKind kind) {run(h,zone+16,kind,true);}
    private static void run(GameTestHelper h,int zone,PetKind kind,boolean offline) {
        var level=h.getLevel();var base=new BlockPos(770048+zone*512,-40,770048);var c=new ChunkPos(base);var meal=base.east(24);
        if(!offline)for(int x=-1;x<=2;x++)for(int z=-1;z<=1;z++){level.getChunk(c.x+x,c.z+z);level.setChunkForced(c.x+x,c.z+z,true);}
        PetEntity[] live={null};int[] age={0};boolean[] reached={false};
        h.onEachTick(()-> {
            if(offline && (live[0]==null || age[0]<60))level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,c,3,4100+zone);
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(26,3,1)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(base,base.offset(25,2,0)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);
                var owner=h.makeMockServerPlayerInLevel();if(kind==PetKind.ALCHEMIST)WorkChestAccess.reserveOutput(level,base,owner.getUUID());
                else if(kind!=PetKind.LOADER)WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.forPet(kind));
                WorkChestAccess.mark(level,meal,owner.getUUID(),ChestRole.FOOD);
                var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                pet.setChest(base);pet.setFoodBasket(meal);pet.setArea(base.offset(3,0,0),base.offset(22,2,0));
                if(kind==PetKind.LOADER)pet.keeper().chunks.add(c.toLong());
                pet.setPos(base.getX()+1.5,base.getY()+1.18,base.getZ()+.5);pet.satiety(0);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
                if(offline)level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);return;
            }
            var pet=live[0];age[0]++;
            if(offline) {
                h.assertTrue(TestPlayers.none(h,level),"no owner or other player keeps food recovery ticking");
                if(age[0]==60)level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,c,3,4100+zone);
                if(age[0]>=120)h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())>0,"starving offline worker retains food recovery tickets");
            }
            h.assertTrue(pet.isAlive() && level.noCollision(pet,pet.getBoundingBox()),"live pet remains safe during waiting/refill "+kind);
            int refill=offline?440:300;
            if(age[0]<refill)h.assertTrue(pet.satiety()==0 && pet.workEvents()==0 && pet.foodInventory().isEmpty(),"empty stock stops work without deleting assignment or creating food");
            if(age[0]==refill)WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,64));
            if(age[0]>=refill)h.assertTrue(FoodSupply.foodCount(WorkChestAccess.at(level,meal))+FoodSupply.foodCount(pet.foodInventory())<=64,"refill never duplicates stock");
            reached[0]|=pet.getX()>meal.getX()-3;
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && age[0]>(offline?440:300) && reached[0] && pet.satiety()==100,"refilled food reached without push "+kind+" "+(pet==null?"loading":pet.position()+" "+pet.status()+" "+PetFlightPath.debug(pet)));
            h.assertTrue(pet.workEnabled() && !pet.foodDetour() && !PetHunger.handleNeed(pet,level),"work can resume with original assignment");
            h.assertTrue(FoodSupply.foodCount(WorkChestAccess.at(level,meal))+FoodSupply.foodCount(pet.foodInventory())==57,"seven actual apples consumed to reach full satiety");
            pet.setWorkEnabled(false);h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())==0,"stopping food recovery releases tickets");pet.discard();
            if(!offline)for(int x=-1;x<=2;x++)for(int z=-1;z<=1;z++)level.setChunkForced(c.x+x,c.z+z,false);h.succeed();
        });
    }
}

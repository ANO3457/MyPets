package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmlandBlock;

public class FoodWaitRecoveryGameTests {
    @GameTest(skyAccess=true,maxTicks=2600) public void emptyBasketWaitingKeepsLongHomeRouteUntilRefill(GameTestHelper h) {run(h,false);}
    @GameTest(skyAccess=true,maxTicks=2400) public void basketReallyDepletesThenRefillResumesHarvest(GameTestHelper h) {run(h,true);}
    private static void run(GameTestHelper h,boolean cycle) {
        var level=h.getLevel();var base=new BlockPos(cycle?804864:802816,-40,802816);var c=PetCompat.chunk(base);int length=cycle?24:140;
        var home=cycle?base:base.east(length);var meal=cycle?base.east(20):home.west(2);
        for(int x=-1;x<=10;x++)for(int z=-1;z<=1;z++){level.getChunk(c.x()+x,c.z()+z);level.setChunkForced(c.x()+x,c.z()+z,true);}
        PetEntity[] live={null};int[] age={0},phase={0},emptySince={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(length+1,3,1)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(base,base.offset(length,2,0)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(int x=0;x<=length;x++)level.setBlock(base.east(x).above(3),Blocks.GLOWSTONE.defaultBlockState(),2);
                var owner=h.makeMockServerPlayerInLevel();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.FARMER);
                level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,owner.getUUID(),ChestRole.FOOD);
                if(cycle)WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,2));
                var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                pet.setChest(home);pet.setFoodBasket(meal);pet.setArea(base.east(10),base.offset(14,2,0));pet.satiety(0);
                pet.setPos(base.getX()+1.5,base.getY()+1.18,base.getZ()+.5);level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;// The test drops the field into the hovering farmer's cell; it gets 40 ticks to climb out like a player would.
h.assertTrue(pet.isAlive() && (phase[0]==3 && age[0]<=emptySince[0]+40 || level.noCollision(pet,pet.getBoundingBox())),"waiting and refill use safe real movement: age="+age[0]+" phase="+phase[0]+" pos="+pet.position()+" box="+pet.getBoundingBox()+" blocks="+java.util.stream.StreamSupport.stream(level.getBlockCollisions(pet,pet.getBoundingBox()).spliterator(),false).map(s->s.bounds().toString()).toList()+" status="+pet.status()+" "+PetFlightPath.debug(pet));
            var stock=WorkChestAccess.at(level,meal);
            if(!cycle) {
                if(age[0]>=300 && phase[0]==0)h.assertTrue(pet.getX()>base.getX()+3,"waiting route advances across ticks instead of restarting its search each tick");
                if(age[0]>300 && phase[0]==0 && PetFlightPath.depositReachableAt(pet,level,pet.position(),home,PetFlightPath.depositRangeSquared(pet))) {
                    h.assertTrue(stock.isEmpty() && pet.satiety()==0,"pet actually reached home while basket stayed empty");stock.setItem(0,new ItemStack(Items.APPLE,64));phase[0]=2;
                }
            } else {
                if(phase[0]==0 && stock.isEmpty() && pet.foodInventory().isEmpty() && pet.satiety()>=30) {
                    // Advance hunger near its natural next drain without moving the entity or changing its job.
                    pet.satiety(1);pet.hungerTicks(239);phase[0]=1;emptySince[0]=age[0];
                }
                if(phase[0]==1 && age[0]>emptySince[0]+200) {
                    h.assertTrue(pet.satiety()==0 && pet.workEvents()==0,"real depletion leaves farmer waiting with its job intact");
                    stock.setItem(0,new ItemStack(Items.APPLE,64));phase[0]=2;
                }
                if(phase[0]==2 && pet.satiety()==100) {
                    for(int x=10;x<=14;x++) {
                        level.setBlock(base.east(x),Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE,7),2);
                        level.setBlock(base.east(x).above(),Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),2);
                    }
                    phase[0]=3;emptySince[0]=age[0];
                }
            }
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && (cycle?phase[0]==3 && pet.chest().countItem(Items.WHEAT)>=5:phase[0]==2 && pet.satiety()==100),
                "waiting/refill recovery completes "+(pet==null?"loading":pet.position()+" "+pet.status()+" "+PetFlightPath.debug(pet)));
            h.assertTrue(FoodSupply.foodCount(WorkChestAccess.at(level,meal))+FoodSupply.foodCount(pet.foodInventory())==57,"refill conserves remaining apples after seven meals");
            pet.setWorkEnabled(false);pet.discard();for(int x=-1;x<=10;x++)for(int z=-1;z<=1;z++)level.setChunkForced(c.x()+x,c.z()+z,false);h.succeed();
        });
    }
}

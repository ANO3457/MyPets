package com.mayk.sinek;

import java.util.ArrayList;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TrapDoorBlock;

/** Real food flights through wool enclosure, fence/carpet and partial block collisions. */
public class KeeperMixedObstacleGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3200)
    public void keeperCrossesMixedObstaclesEatsAndReturnsWithoutPlayer(GameTestHelper h) {trip(h,0,1);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=4000)
    public void threeKeepersShareMixedObstaclePassageAndFoodWithoutPlayer(GameTestHelper h) {trip(h,1,3);}

    private static void air(GameTestHelper h,BlockPos a,BlockPos b) {
        for(var p:BlockPos.betweenClosed(a,b))h.getLevel().setBlock(p,Blocks.AIR.defaultBlockState(),2);
    }
    private static void trip(GameTestHelper h,int zone,int count) {
        var level=h.getLevel();var site=new BlockPos(458752+zone*2048,-40,458752);var chunk=new ChunkPos(site);
        for(int x=-1;x<=2;x++)for(int z=-1;z<=2;z++){level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        for(var p:BlockPos.betweenClosed(site.offset(-1,-1,-1),site.offset(26,4,22)))level.setBlock(p,Blocks.WHITE_WOOL.defaultBlockState(),2);
        air(h,site,site.offset(7,3,6));air(h,site.offset(20,0,0),site.offset(25,3,6));
        air(h,site.offset(7,0,1),site.offset(10,3,1));air(h,site.offset(10,0,1),site.offset(10,3,20));
        air(h,site.offset(10,0,20),site.offset(15,3,20));air(h,site.offset(15,0,1),site.offset(15,3,20));
        air(h,site.offset(15,0,1),site.offset(20,3,1));
        level.setBlock(site.offset(10,0,4),Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN,true).setValue(TrapDoorBlock.FACING,Direction.EAST),3);
        level.setBlock(site.offset(10,0,6),Blocks.STONE_SLAB.defaultBlockState(),3);
        level.setBlock(site.offset(10,0,11),Blocks.OAK_FENCE.defaultBlockState(),3);
        level.setBlock(site.offset(10,1,11),Blocks.RED_CARPET.defaultBlockState(),3);
        level.setBlock(site.offset(10,2,16),Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true),3);
        level.setBlock(site.offset(15,2,15),Blocks.SOUL_LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true),3);
        level.setBlock(site.offset(15,0,9),Blocks.OAK_FENCE_GATE.defaultBlockState(),3);
        level.setBlock(site.offset(15,0,5),Blocks.GLASS_PANE.defaultBlockState(),3);
        level.setBlock(site.offset(15,0,3),Blocks.BLUE_CARPET.defaultBlockState(),3);
        var meal=site.offset(23,0,1);var owner=h.makeMockServerPlayerInLevel();
        level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,owner.getUUID(),ChestRole.FOOD);
        WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,64));
        var pets=new ArrayList<PetEntity>();boolean[] fed=new boolean[count],returned=new boolean[count],fence=new boolean[count],turn=new boolean[count];int[] age={0};
        h.onEachTick(()-> {
            if(pets.isEmpty()) {
                if(!level.isPositionEntityTicking(site))return;
                for(int i=0;i<count;i++) {
                    var pet=Sinek.PET_TYPES.get(PetKind.LOADER).create(level);pet.tame(owner);pet.setFollowing(false);pet.satiety(0);
                    pet.setFoodBasket(meal);pet.setPos(site.getX()+4.5+i,site.getY()+.18,site.getZ()+1.5);level.addFreshEntity(pet);
                    h.assertTrue(pet.keeper().select(pet,site)==null,"keeper chunk selected");PetWorkChunks.track(pet);pets.add(pet);
                }
                level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);return;
            }
            age[0]++;boolean done=true;
            for(int i=0;i<count;i++) {
                var pet=pets.get(i);h.assertTrue(pet.isAlive() && pet.getHealth()==pet.getMaxHealth(),"mixed obstacles do not damage keeper");
                h.assertTrue(level.noCollision(pet,pet.getBoundingBox()),"pet body does not intersect wool, lantern or other solid collision shapes");
                fence[i]|=pet.getX()>site.getX()+10 && pet.getX()<site.getX()+11 && pet.getZ()>site.getZ()+11 && pet.getZ()<site.getZ()+12 && pet.getY()>site.getY()+1.5;
                turn[i]|=pet.getZ()>site.getZ()+19;fed[i]|=pet.satiety()>=99;returned[i]|=fed[i] && pet.getX()<site.getX()+8;
                done&=fence[i] && turn[i] && fed[i] && returned[i];
            }
            if(age[0]==(count==1?3000:3800))h.assertTrue(done,"mixed obstacle stall: "+pets.stream().map(p->p.position()+" hunger="+p.satiety()+" "+p.status()+" "+PetFlightPath.debug(p)).toList());
            if(!done)return;
            for(var pet:pets){h.assertTrue(pet.keeper().chunks.size()==1,"food trip preserves assigned chunk");pet.setWorkEnabled(false);pet.discard();}
            for(int x=-1;x<=2;x++)for(int z=-1;z<=2;z++)level.setChunkForced(chunk.x+x,chunk.z+z,false);h.succeed();
        });
    }
}

package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;

/** Real AE2 machines, low roof, two workers and fence/wall/slab light posts. */
public class FarmerRecoveryGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2400) public void twoFarmersHarvestAroundRealAE2GrowthAccelerators(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("ae2")){h.succeed();return;}run(h,0,true,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2000) public void farmerHarvestsBesideWallSlabAndFencePost(GameTestHelper h) {run(h,1,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2000) public void farmerEscapesPostEdgeAndContinuesHarvesting(GameTestHelper h) {run(h,2,false,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2400) public void healthyTwoFarmersWorkAroundRealAE2BlocksWithoutTeleport(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("ae2")){h.succeed();return;}run(h,3,true,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2400) public void groundedFedFarmersWorkInLowAE2LaneWithWaterBelowMachines(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("ae2")){h.succeed();return;}run(h,4,true,false);}
    private static void run(GameTestHelper h,int zone,boolean ae2,boolean embedded) {
        var level=h.getLevel();var base=new BlockPos(786432+zone*512,-40,786432);var c=new ChunkPos(base);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){level.getChunk(c.x+x,c.z+z);level.setChunkForced(c.x+x,c.z+z,true);}
        var workers=new java.util.ArrayList<PetEntity>();int[] age={0};boolean[] matured={false};
        var previous=new java.util.HashMap<java.util.UUID,net.minecraft.world.phys.Vec3>();
        h.onEachTick(()-> {
            if(workers.isEmpty()) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(14,3,6)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(base,base.offset(13,2,5)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(int x=2;x<=12;x++)for(int z=1;z<=4;z++) {
                    level.setBlock(base.offset(x,3,z),Blocks.GLOWSTONE.defaultBlockState(),2);
                    level.setBlock(base.offset(x,0,z),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7),2);
                }
                if(ae2) {
                    var id=ResourceLocation.parse("ae2:growth_accelerator");h.assertTrue(BuiltInRegistries.BLOCK.containsKey(id),"real installed AE2 loaded");
                    for(int x:new int[]{3,6,9,12}) {
                        if(zone==4)level.setBlock(base.offset(x,0,2),Blocks.WATER.defaultBlockState(),3);
                        level.setBlock(base.offset(x,1,2),BuiltInRegistries.BLOCK.get(id).defaultBlockState(),3);
                    }
                } else {
                    level.setBlock(base.offset(6,1,2),Blocks.STONE_SLAB.defaultBlockState(),3);
                    level.setBlock(base.offset(6,2,2),Blocks.STONE_BRICK_WALL.defaultBlockState(),3);
                    level.setBlock(base.offset(6,3,2),Blocks.CHERRY_FENCE.defaultBlockState(),3);
                }
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.FARMER);
                for(int i=0;i<(ae2?2:1);i++) {
                    var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                    pet.setChest(base);pet.setArea(base.offset(2,0,1),base.offset(12,2,4));pet.satiety(100);
                    pet.setPos(base.getX()+(zone>=3?5.5:embedded?6.8:5.8+i*.1),base.getY()+(zone==4?.9375:embedded?1.3:1),base.getZ()+(zone>=3?3.5:2.5));
                    if(zone==4) {
                        pet.satiety(35);for(int slot=0;slot<3;slot++)pet.foodInventory().setItem(slot,new net.minecraft.world.item.ItemStack(Items.BAKED_POTATO,64));
                    }
                    level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);workers.add(pet);previous.put(pet.getUUID(),pet.position());
                }
                return;
            }
            age[0]++;
            if(age[0]==40) {
                for(int x=2;x<=12;x++)for(int z=1;z<=4;z++) {
                    var p=base.offset(x,1,z);if(level.getBlockState(p).isAir())level.setBlock(p,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),2);
                }
                matured[0]=true;
            }
            for(var pet:workers) {
                if(zone>=3)h.assertTrue(pet.position().distanceToSqr(previous.get(pet.getUUID()))<.8*.8,"healthy farmer crosses real AE2 layout by flight without emergency teleport");
                previous.put(pet.getUUID(),pet.position());
                h.assertTrue(pet.isAlive() && pet.getHealth()==pet.getMaxHealth(),"farmer stays alive and unharmed beside obstacles");
                if(age[0]>30)h.assertTrue(level.noCollision(pet,pet.getBoundingBox()),"body clears actual obstacles without player push");
            }
            for(int x=2;x<=12;x++)for(int z=1;z<=4;z++) {
                if(z==2 && (ae2 && (x==3 || x==6 || x==9 || x==12) || !ae2 && x==6))continue;
                h.assertTrue(level.getBlockState(base.offset(x,0,z)).is(Blocks.FARMLAND),"working farmer preserves field soil beside posts and machines");
            }
            if(ae2)for(int x:new int[]{3,6,9,12})h.assertTrue(BuiltInRegistries.BLOCK.getKey(level.getBlockState(base.offset(x,1,2)).getBlock()).toString().equals("ae2:growth_accelerator"),"AE2 machines preserved");
        });
        h.succeedWhen(()-> {
            h.assertTrue(matured[0] && !workers.isEmpty() && workers.get(0).chest().countItem(Items.WHEAT)>=30
                && workers.stream().allMatch(p->p.workEvents()>=4),"harvest and delivery complete for each farmer "+workers.stream().map(p->p.position()+" "+p.status()+" "+PetFlightPath.debug(p)).toList());
            for(var pet:workers){pet.setWorkEnabled(false);pet.discard();}
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setChunkForced(c.x+x,c.z+z,false);h.succeed();
        });
    }
}

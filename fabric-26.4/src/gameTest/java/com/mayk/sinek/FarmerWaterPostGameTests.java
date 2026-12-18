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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

/** Screenshot geometry: hydrated water/trapdoor hole, stone brick wall, cherry fence, grounded farmer. */
public class FarmerWaterPostGameTests {
    @GameTest(skyAccess=true,maxTicks=1600) public void topTrapdoorWestEdge(GameTestHelper h) {run(h,0,Half.TOP,false);}
    @GameTest(skyAccess=true,maxTicks=1600) public void bottomTrapdoorWestEdge(GameTestHelper h) {run(h,1,Half.BOTTOM,false);}
    @GameTest(skyAccess=true,maxTicks=1600) public void topTrapdoorNorthEdge(GameTestHelper h) {run(h,2,Half.TOP,false);}
    @GameTest(skyAccess=true,maxTicks=1600) public void bottomTrapdoorSouthEdge(GameTestHelper h) {run(h,3,Half.BOTTOM,false);}
    @GameTest(skyAccess=true,maxTicks=1600) public void feetInsideSoilBesideWaterPostRecover(GameTestHelper h) {run(h,4,Half.TOP,true);}
    @GameTest(skyAccess=true,maxTicks=1600) public void barelyClippedFarmlandFootBesideWaterPostRecovers(GameTestHelper h) {run(h,5,Half.TOP,false);}
    private static void run(GameTestHelper h,int zone,Half half,boolean sunk) {
        var level=h.getLevel();var base=new BlockPos(851968+zone*512,40,851968);/* 26.x test worlds are solid far below y=4; crops need open sky, so stay above ground */var c=PetCompat.chunk(base);var post=base.offset(6,0,2);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){level.getChunk(c.x()+x,c.z()+z);level.setChunkForced(c.x()+x,c.z()+z,true);}
        PetEntity[] live={null};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(13,6,6)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(int x=1;x<=12;x++)for(int z=0;z<=5;z++)level.setBlock(base.offset(x,0,z),Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE,7),2);
                level.setBlock(post,Blocks.CHERRY_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HALF,half).setValue(BlockStateProperties.WATERLOGGED,true),3);
                level.setBlock(post.above(),Blocks.STONE_BRICK_WALL.defaultBlockState(),3);
                level.setBlock(post.above(2),Blocks.CHERRY_FENCE.defaultBlockState(),3);
                level.setBlock(post.above(3),Blocks.LANTERN.defaultBlockState(),3);
                for(int z=1;z<=4;z++)level.setBlock(base.offset(8,1,z),Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),2);
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.FARMER);
                var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                pet.setChest(base);pet.setArea(base.offset(1,0,0),base.offset(12,2,5));pet.satiety(35);
                for(int i=0;i<3;i++)pet.foodInventory().setItem(i,new ItemStack(Items.BAKED_POTATO,64));
                double x=zone==5?5.5:zone==2 || zone==3?6.5:5.9,z=zone==2?1.9:zone==3?3.1:2.5;
                pet.setPos(base.getX()+x,base.getY()+(sunk?.7:zone==5?.937495:.9375),base.getZ()+z);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;
            h.assertTrue(pet.isAlive() && pet.getHealth()==pet.getMaxHealth(),"well-fed farmer never suffocates near hydrated post");
            if(age[0]>30)h.assertTrue(level.noCollision(pet,pet.getBoundingBox()),"farmer clears actual water/post/trapdoor/soil collision");
            h.assertTrue(level.getBlockState(post).is(Blocks.CHERRY_TRAPDOOR) && level.getBlockState(post).getValue(BlockStateProperties.WATERLOGGED),"watering trapdoor preserved");
            h.assertTrue(level.getBlockState(post.above()).is(Blocks.STONE_BRICK_WALL),"wall preserved");
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && pet.chest().countItem(Items.WHEAT)>=4,"four crops beyond water post harvested and delivered "+half+" "+(pet==null?"loading":pet.position()+" wet="+pet.isInWater()+" hunger="+pet.satiety()+" "+pet.status()+" "+PetFlightPath.debug(pet)+" | "+((java.util.function.Supplier<String>)()->{var w=base.offset(8,1,1);var st=level.getBlockState(w);return "wheat="+st+" id="+PetWork.cropId(st)+" accepts="+PetWork.acceptsCrop(pet,PetWork.cropId(st))+" mature="+CropCompatibility.mature(level,w,st)+" inArea="+PetWork.inFarmArea(pet,w)+" crop="+pet.crop()+" avoid="+FarmerSafety.avoids(pet,st)+" target="+pet.workTarget()+" cursor="+pet.workCursor()+" c1="+pet.cornerOne()+" c2="+pet.cornerTwo()+" work="+pet.workEnabled()+" chestItems="+pet.chest().countItem(Items.WHEAT)+" chest="+java.util.stream.IntStream.range(0,pet.chest().getContainerSize()).mapToObj(i->pet.chest().getItem(i)).filter(i->!i.isEmpty()).map(Object::toString).toList()+" inv="+java.util.stream.IntStream.range(0,pet.inventory().getContainerSize()).mapToObj(i->pet.inventory().getItem(i)).filter(i->!i.isEmpty()).map(Object::toString).toList()+" ground="+level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(base).inflate(16)).stream().map(e->e.getItem()+"@"+e.blockPosition()).toList()+" light="+level.getMaxLocalRawBrightness(base.offset(8,1,1))+" soil="+java.util.stream.IntStream.rangeClosed(1,4).mapToObj(z->level.getBlockState(base.offset(8,0,z)).getBlock().toString()+"/"+level.getBlockState(base.offset(8,1,z))).toList();}).get()));
            pet.setWorkEnabled(false);pet.discard();for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setChunkForced(c.x()+x,c.z()+z,false);h.succeed();
        });
    }
}

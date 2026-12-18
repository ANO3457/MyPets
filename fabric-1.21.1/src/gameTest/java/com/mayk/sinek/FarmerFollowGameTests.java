package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

public class FarmerFollowGameTests implements FabricGameTest {
    private static BlockPos pos(GameTestHelper h,int x,int y,int z) {return h.absolutePos(new BlockPos(x,y,z));}
    private static PetEntity farmer(GameTestHelper h,BlockPos crop) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        var chest=crop.east();level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.FARMER);
        var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);
        pet.setTame(true,true);pet.setOwnerUUID(owner.getUUID());pet.setFollowing(false);pet.setWorkEnabled(false);
        pet.setChest(chest);pet.setArea(crop.below(),crop.above(3));pet.setCrop("auto");
        pet.setPos(crop.getX()+.5,crop.getY()+.8,crop.getZ()+.5);pet.setNoAi(true);level.addFreshEntity(pet);
        h.assertTrue(pet.chest()!=null,"farmer fixture has its own registered chest");
        level.setBlock(crop.below(),Blocks.FARMLAND.defaultBlockState(),3);return pet;
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void farmerPicksSweetBerriesWithoutRemovingBush(GameTestHelper h) {
        var crop=pos(h,2,2,2);var pet=farmer(h,crop);var level=h.getLevel();
        var learned=new net.minecraft.nbt.CompoundTag();pet.addAdditionalSaveData(learned);learned.getCompound("Experience").putInt("WorkExperience",200);pet.readAdditionalSaveData(learned);
        level.setBlock(crop.below(),Blocks.DIRT.defaultBlockState(),3);
        level.setBlock(crop,Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,3),3);
        pet.workTarget(crop);PetWork.tick(pet);
        h.assertTrue(level.getBlockState(crop).is(Blocks.SWEET_BERRY_BUSH) && level.getBlockState(crop).getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)==1,"ripe berries picked and bush preserved at its native regrowth stage");
        h.assertTrue(pet.inventory().countItem(Items.SWEET_BERRIES)>0,"only picked fruit enters carried inventory");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=120)
    public void farmerWaitsForSameSeedAcrossSaveAndReload(GameTestHelper h) {
        var crop=pos(h,2,2,2);var pet=farmer(h,crop);var level=h.getLevel();
        // An empty dry farmland block can turn into dirt under real random ticks
        // while this test intentionally waits for restocking. Keep the actual soil usable.
        level.setBlock(crop.below().south(),Blocks.WATER.defaultBlockState(),3);
        level.setBlock(crop.below(),Blocks.FARMLAND.defaultBlockState().setValue(net.minecraft.world.level.block.FarmBlock.MOISTURE,7),3);
        pet.chest().setItem(0,new ItemStack(Items.CARROT,8));
        pet.farmerReplants().put(crop.asLong(),Blocks.WHEAT.defaultBlockState());
        var tag=new net.minecraft.nbt.CompoundTag();pet.addAdditionalSaveData(tag);pet.farmerReplants().clear();pet.readAdditionalSaveData(tag);
        h.assertTrue(pet.farmerReplants().get(crop.asLong()).is(Blocks.WHEAT),"same-crop planting memory survives NBT reload");
        h.onEachTick(()->PetWork.tick(pet));
        h.runAfterDelay(20,()-> {
            h.assertTrue(level.getBlockState(crop).isAir(),"missing wheat seed never replaces remembered wheat with available carrots");
            h.assertTrue(level.getBlockState(crop.below()).is(Blocks.FARMLAND),"hydrated restocking fixture retains plantable soil");
            pet.chest().setItem(1,new ItemStack(Items.WHEAT_SEEDS));
            h.succeedWhen(()-> {
                h.assertTrue(level.getBlockState(crop).is(Blocks.WHEAT),"restocking wheat seed plants the same crop in automatic mode");
                h.assertTrue(!pet.farmerReplants().containsKey(crop.asLong()) && pet.chest().countItem(Items.WHEAT_SEEDS)==0,"successful replant consumes exactly one seed and clears pending memory");
            });
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=100)
    public void farmerHarvestsWheatAndImmediatelyPlantsSameCrop(GameTestHelper h) {
        var crop=pos(h,2,2,2);var pet=farmer(h,crop);var level=h.getLevel();
        level.setBlock(crop,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),3);
        pet.chest().setItem(0,new ItemStack(Items.WHEAT_SEEDS));pet.chest().setItem(1,new ItemStack(Items.CARROT,8));
        pet.workTarget(crop);h.onEachTick(()->PetWork.tick(pet));
        h.succeedWhen(()-> {
            h.assertTrue(pet.inventory().countItem(Items.WHEAT)>0,"real mature wheat loot is harvested");
            h.assertTrue(level.getBlockState(crop).is(Blocks.WHEAT) && level.getBlockState(crop).getValue(CropBlock.AGE)<7,"same wheat replanted instead of available carrots");
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=120)
    public void realFarmersDelightVineKeepsAllThreeSegmentsAndRope(GameTestHelper h) {
        if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("farmersdelight")) {h.succeed();return;}
        var crop=pos(h,2,2,2);var pet=farmer(h,crop);var level=h.getLevel();
        var root=(CropBlock)BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("farmersdelight","tomatoes"));
        var vine=(CropBlock)BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("farmersdelight","tomatoes_on_rope"));
        var ripe=vine.getStateForAge(vine.getMaxAge());
        level.setBlock(crop,root.getStateForAge(0),3);level.setBlock(crop.above(),ripe,3);level.setBlock(crop.above(2),vine.getStateForAge(0),3);
        pet.setPos(crop.getX()+.5,crop.getY()+1.8,crop.getZ()+.5);pet.workTarget(crop.above());
        h.onEachTick(()->PetWork.tick(pet));
        h.succeedWhen(()-> {
            var tomato=BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("farmersdelight","tomato"));
            h.assertTrue(pet.inventory().countItem(tomato)>0,"actual Farmer's Delight use method provides tomato loot");
            h.assertTrue(level.getBlockState(crop).is(root) && level.getBlockState(crop.above()).is(vine) && level.getBlockState(crop.above(2)).is(vine),"root, rope vine and upper segment remain intact");
            h.assertTrue(vine.getAge(level.getBlockState(crop.above()))==0,"native vine fruit stage resets without replanting the structure");
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=120)
    public void realFarmersDelightCabbageIsHarvestedAndReplantedWithItsOwnSeed(GameTestHelper h) {
        if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("farmersdelight")) {h.succeed();return;}
        var crop=pos(h,2,2,2);var pet=farmer(h,crop);var level=h.getLevel();
        var cabbage=(CropBlock)BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("farmersdelight","cabbages"));
        var seed=BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("farmersdelight","cabbage_seeds"));
        level.setBlock(crop,cabbage.getStateForAge(cabbage.getMaxAge()),3);
        pet.chest().setItem(0,new ItemStack(seed));pet.chest().setItem(1,new ItemStack(Items.CARROT,8));pet.workTarget(crop);
        h.onEachTick(()->PetWork.tick(pet));
        h.succeedWhen(()-> {
            h.assertTrue(pet.inventory().countItem(BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("farmersdelight","cabbage")))>0,"actual mature cabbage loot collected");
            h.assertTrue(level.getBlockState(crop).is(cabbage) && cabbage.getAge(level.getBlockState(crop))<cabbage.getMaxAge(),"actual cabbage seed replants cabbage in automatic mode");
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=180)
    public void allProfessionsKeepUpWithMovingOwnerWithoutTeleporting(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var start=pos(h,2,16,2);
        // The pets start 10 blocks behind and the owner walks ~31 blocks east: keep that whole strip ticking.
        for(int cx=-2;cx<=4;cx++)for(int cz=-1;cz<=1;cz++)level.setChunkForced((start.getX()>>4)+cx,(start.getZ()>>4)+cz,true);
        owner.setPos(start.getX()+.5,start.getY(),start.getZ()+.5);
        var pets=new java.util.ArrayList<PetEntity>();
        var last=new java.util.HashMap<PetEntity,net.minecraft.world.phys.Vec3>();
        for(PetKind kind:PetKind.values()) {
            var pet=Sinek.PET_TYPES.get(kind).create(level);pet.setTame(true,true);pet.setOwnerUUID(owner.getUUID());pet.setWorkEnabled(false);pet.setFollowing(true);
            pet.setPos(owner.getX()-10,owner.getY()+1.5,owner.getZ()-3+kind.ordinal());level.addFreshEntity(pet);pets.add(pet);last.put(pet,pet.position());
        }
        var ticks=new java.util.concurrent.atomic.AtomicInteger();
        h.onEachTick(()-> {
            if(ticks.get()==0 && !pets.stream().allMatch(p->level.isPositionEntityTicking(p.blockPosition()))) {pets.forEach(p->last.put(p,p.position()));return;}
            int tick=ticks.incrementAndGet();owner.setPos(start.getX()+.5+tick*.26,start.getY(),start.getZ()+.5);
            for(var pet:pets) {
                h.assertTrue(pet.position().distanceTo(last.get(pet))<8,"open-field following must use flight, not emergency teleport: "+pet.kind());
                last.put(pet,pet.position());
            }
            if(tick>=120) {
                for(var pet:pets) h.assertTrue(pet.distanceToSqr(owner)<12*12,"follower keeps up with moving owner: "+pet.kind()+" gap="+pet.distanceTo(owner));
                for(var pet:pets) pet.discard();for(int cx=-2;cx<=4;cx++)for(int cz=-1;cz<=1;cz++)level.setChunkForced((start.getX()>>4)+cx,(start.getZ()>>4)+cz,false);h.succeed();
            }
        });
    }
}

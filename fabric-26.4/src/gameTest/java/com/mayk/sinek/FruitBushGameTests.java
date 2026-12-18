package com.mayk.sinek;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public class FruitBushGameTests {
    private static BlockPos p(GameTestHelper h,int x,int y,int z) {return h.absolutePos(new BlockPos(x,y,z));}
    private static IntegerProperty age(BlockState state) {
        return (IntegerProperty)state.getProperties().stream().filter(v->v.getName().equals("age")).findFirst().orElseThrow();
    }
    private static PetEntity farmer(GameTestHelper h,BlockPos crop) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var home=crop.east(3);
        level.setBlock(crop.above(2),Blocks.GLOWSTONE.defaultBlockState(),3);
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.FARMER);
        var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);pet.setWorkEnabled(false);
        pet.setChest(home);pet.setArea(crop,crop);pet.setPos(crop.getX()+.5,crop.getY()+1,crop.getZ()+.5);pet.satiety(100);
        var data=new net.minecraft.nbt.CompoundTag();GT.saveAdditional(pet, data);data.getCompoundOrEmpty("Experience").putInt("WorkExperience",200);GT.readAdditional(pet, data);
        level.addFreshEntity(pet);return pet;
    }
    private static boolean vinery(GameTestHelper h) {if(FabricLoader.getInstance().isModLoaded("vinery")) return true;h.succeed();return false;}
    private static BlockState vine(String id,int stage) {
        var block=BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("vinery",id));
        if(block==Blocks.AIR) throw new IllegalStateException("missing real vinery block "+id);
        var state=block.defaultBlockState();return state.setValue(age(state),stage);
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void realVineryEightGrapeVariantsAreRecognizedAndDiscoveredBeforeMaturity(GameTestHelper h) {
        if(!vinery(h)) return;
        int i=0;
        for(String id:new String[]{"red_grape_bush","white_grape_bush","taiga_grape_bush_red","taiga_grape_bush_white","savanna_grape_bush_red","savanna_grape_bush_white","jungle_grape_bush_red","jungle_grape_bush_white"}) {
            var pos=p(h,2,2,2);var state=vine(id,0);h.getLevel().setBlock(pos.below(),Blocks.DIRT.defaultBlockState(),3);
            var pet=farmer(h,pos);h.getLevel().setBlock(pos,state,2);
            FarmerSettings.scan(pet,h.getLevel());
            h.assertTrue(("vinery:"+id).equals(PetWork.cropId(state)) && pet.discoveries().containsKey("vinery:"+id),"real immature grapes recognized in farmer menus: "+id);
            h.assertTrue(!CropCompatibility.mature(state) && CropCompatibility.mature(vine(id,3)),"maturity from the real mod age range: "+id);
            pet.discard();i++;
        }
        h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void realVineryRipeGrapeHarvestKeepsBushAndDoesNotDuplicateFruit(GameTestHelper h) {
        if(!vinery(h)) return;
        var pos=p(h,2,2,2);var level=h.getLevel();var state=vine("red_grape_bush",3);level.setBlock(pos.below(),Blocks.DIRT.defaultBlockState(),3);level.setBlock(pos,state,2);
        var pet=farmer(h,pos);pet.workTarget(pos);PetWork.tick(pet);
        h.assertTrue(level.getBlockState(pos).is(state.getBlock()) && level.getBlockState(pos).getValue(age(state))==1,"native right-click harvest leaves grape bush at age one");
        var fruit=BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("vinery","red_grape"));int n=pet.inventory().countItem(fruit);
        h.assertTrue(n>0,"real mod grapes captured into pet inventory");
        for(int i=0;i<10;i++) {pet.workTarget(pos);PetWork.tick(pet);}
        h.assertTrue(pet.inventory().countItem(fruit)==n && pet.chest().countItem(fruit)==0,"unripe bush is not harvested repeatedly or converted into a fake crop");
        pet.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void realVinerySeedPlantsAndBoneMealGrowsTheSameBush(GameTestHelper h) {
        if(!vinery(h)) return;
        var pos=p(h,2,2,2);var level=h.getLevel();level.setBlock(pos.below(),Blocks.DIRT.defaultBlockState(),3);var pet=farmer(h,pos);
        var seed=BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("vinery","red_grape_seeds"));pet.chest().setItem(0,new ItemStack(seed,2));pet.chest().setItem(1,new ItemStack(Items.BONE_MEAL,4));
        pet.workTarget(pos);PetWork.tick(pet);
        var state=level.getBlockState(pos);h.assertTrue(state.is(vine("red_grape_bush",0).getBlock()) && pet.chest().countItem(seed)==1,"one real grape seed planted on valid soil");
        pet.inventory().setItem(0,new ItemStack(Items.BONE_MEAL,1));pet.workTarget(pos);PetWork.tick(pet);
        h.assertTrue(level.getBlockState(pos).getValue(age(state))==1 && pet.inventory().countItem(Items.BONE_MEAL)==0,"actual mod BonemealableBlock growth consumes exactly one bone meal");
        pet.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void modBerrySubclassWithoutOurTagIsRecognizedAndPickedWithoutBreaking(GameTestHelper h) {
        var pos=p(h,2,2,2);var level=h.getLevel();var state=CompatibilityFixtures.BERRY.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,3);
        level.setBlock(pos.below(),Blocks.DIRT.defaultBlockState(),3);level.setBlock(pos,state,2);var pet=farmer(h,pos);pet.workTarget(pos);PetWork.tick(pet);
        h.assertTrue(PetWork.cropId(state)!=null && level.getBlockState(pos).is(state.getBlock()) && pet.inventory().countItem(Items.SWEET_BERRIES)>0,"mod sweet-berry subclass uses inherited harvest while keeping its bush");
        pet.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void realVineryAllEightHarvestsPreserveFruitPlantsAndMenuPriority(GameTestHelper h) {
        if(!vinery(h)) return;var pos=p(h,2,2,2);var level=h.getLevel();var pet=farmer(h,pos);
        for(String id:new String[]{"red_grape_bush","white_grape_bush","taiga_grape_bush_red","taiga_grape_bush_white","savanna_grape_bush_red","savanna_grape_bush_white","jungle_grape_bush_red","jungle_grape_bush_white"}) {
            var state=vine(id,3);level.setBlock(pos.below(),Blocks.DIRT.defaultBlockState(),3);
            if(state.getBlock() instanceof net.minecraft.world.level.block.VineBlock) {
                level.setBlock(pos.north(),Blocks.STONE.defaultBlockState(),3);state=state.setValue(net.minecraft.world.level.block.VineBlock.NORTH,true);
            }
            level.setBlock(pos,state,2);FarmerSettings.scan(pet,level);
            var snapshot=FarmerSettings.snapshot(pet);h.assertTrue(FarmerSettings.change(snapshot,"vinery:"+id),"grape appears in shared P/right-click priorities: "+id);
            FarmerSettings.applyQueued(pet,snapshot);h.assertTrue(pet.priority().equals("vinery:"+id),"queued grape priority applied");
            var drops=CropCompatibility.pick(pet,level,pos,state);
            h.assertTrue(drops!=null && drops.stream().mapToInt(ItemStack::getCount).sum()>0,"actual mod fruit drops: "+id);
            h.assertTrue(level.getBlockState(pos).is(state.getBlock()) && level.getBlockState(pos).getValue(age(state))==1,"all grape bodies preserved: "+id);
            if(state.getBlock() instanceof net.minecraft.world.level.block.VineBlock) h.assertTrue(level.getBlockState(pos).getValue(net.minecraft.world.level.block.VineBlock.NORTH),"jungle anchor preserved");
        }
        pet.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void realVineryJungleSeedUsesWallAttachmentInsteadOfFacelessDefault(GameTestHelper h) {
        if(!vinery(h)) return;var pos=p(h,2,2,2);var level=h.getLevel();var pet=farmer(h,pos);
        level.setBlock(pos.north(),Blocks.STONE.defaultBlockState(),3);
        var seed=BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("vinery","jungle_grape_seeds_red"));pet.chest().setItem(0,new ItemStack(seed,1));
        pet.workTarget(pos);PetWork.tick(pet);var state=level.getBlockState(pos);
        h.assertTrue(state.is(vine("jungle_grape_bush_red",0).getBlock()) && state.getValue(net.minecraft.world.level.block.VineBlock.NORTH),"native vine placement attaches to the real wall");
        h.assertTrue(pet.chest().countItem(seed)==0 && state.canSurvive(level,pos),"one seed creates a surviving vine");
        pet.inventory().setItem(0,new ItemStack(Items.BONE_MEAL,1));pet.workTarget(pos);PetWork.tick(pet);
        h.assertTrue(level.getBlockState(pos).getValue(age(state))==1 && level.getBlockState(pos).getValue(net.minecraft.world.level.block.VineBlock.NORTH),"bone meal grows jungle vine without dropping its attachment");
        pet.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=1200)
    public void realVineryNativeWorkerGrowsHarvestsAndDeliversGrapesWithDistantOwner(GameTestHelper h) {
        if(!vinery(h)) return;var level=h.getLevel();var site=p(h,2,16,2).offset(98304,0,98304);var chunk=PetCompat.chunk(site);
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {level.getChunk(chunk.x()+x,chunk.z()+z);level.setChunkForced(chunk.x()+x,chunk.z()+z,true);}
        var live=new PetEntity[1];int[] ticks={0};h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site)) return;
                var owner=h.makeMockServerPlayerInLevel();var crop=site.east(8);
                level.setBlock(site,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,site,owner.getUUID(),ChestRole.FARMER);
                level.setBlock(crop.below(),Blocks.DIRT.defaultBlockState(),3);level.setBlock(crop.above(2),Blocks.GLOWSTONE.defaultBlockState(),3);level.setBlock(crop,vine("red_grape_bush",3),3);
                var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);pet.setChest(site);pet.setArea(crop,crop);pet.satiety(100);pet.setPos(site.getX()+.5,site.getY()+1,site.getZ()+.5);
                pet.chest().setItem(0,new ItemStack(Items.BONE_MEAL,8));pet.setWorkEnabled(true);level.addFreshEntity(pet);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];var crop=site.east(8);ticks[0]++;
            h.assertTrue(pet.isAlive() && level.getBlockState(crop).is(vine("red_grape_bush",0).getBlock()),"native worker keeps grape plant and health");
            var fruit=BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("vinery","red_grape"));
            if(pet.chest().countItem(fruit)>=2 && pet.chest().countItem(Items.BONE_MEAL)<8) {
                h.assertTrue(pet.distanceToSqr(pet.getOwner())>512*512,"owner is distant");
                System.out.println("VINERY_NATIVE ticks="+ticks[0]+" delivered="+pet.chest().countItem(fruit));pet.discard();h.succeed();
            }
        });
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void unsupportedSoilAndMissingVineAnchorDoNotConsumeSeeds(GameTestHelper h) {
        if(!vinery(h)) return;var pos=p(h,2,2,2);var level=h.getLevel();var pet=farmer(h,pos);
        var seed=BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("vinery","red_grape_seeds"));pet.chest().setItem(0,new ItemStack(seed,2));
        pet.workTarget(pos);PetWork.tick(pet);h.assertTrue(level.isEmptyBlock(pos) && pet.chest().countItem(seed)==2,"unsupported grape stays unplanted and seed retained");
        var jungle=BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath("vinery","jungle_grape_seeds_red"));pet.chest().setItem(0,new ItemStack(jungle,2));
        pet.workTarget(pos);PetWork.tick(pet);h.assertTrue(level.isEmptyBlock(pos) && pet.chest().countItem(jungle)==2,"vine cannot be planted in air without an anchor");
        pet.discard();h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void untaggedCustomBushUsesOwnHarvestButEmptySuccessDoesNotAwardWork(GameTestHelper h) {
        var pos=p(h,2,2,2);var level=h.getLevel();var pet=farmer(h,pos);level.setBlock(pos.below(),Blocks.DIRT.defaultBlockState(),3);
        var state=CompatibilityFixtures.FRUIT_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,3);level.setBlock(pos,state,2);
        pet.workTarget(pos);PetWork.tick(pet);
        h.assertTrue(pet.inventory().countItem(CompatibilityFixtures.MOD_FRUIT)==2 && level.getBlockState(pos).is(state.getBlock()),"untagged custom BushBlock fruit is collected without breaking");
        state=CompatibilityFixtures.EMPTY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,3);level.setBlock(pos,state,2);
        int xp=pet.workExperience();for(int i=0;i<20;i++) {pet.workTarget(pos);PetWork.tick(pet);}
        h.assertTrue(pet.workExperience()==xp && level.getBlockState(pos).equals(state),"empty SUCCESS does not grant XP or destroy a mod plant");
        h.assertTrue(!CropCompatibility.pickable(Blocks.OAK_SAPLING.defaultBlockState()),"tree saplings remain outside farmer fruit classification");
        pet.discard();h.succeed();
    }
}

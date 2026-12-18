package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Real installed Create blocks and loot tables, not compatibility stand-ins. */
public class CreateMiningGameTests implements FabricGameTest {
    private static final String KEY="create:zinc_ore";
    private static net.minecraft.world.level.block.Block ore(String path) {
        var id=ResourceLocation.fromNamespaceAndPath("create",path);
        if(!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalStateException("Real Create missing: "+id);
        return BuiltInRegistries.BLOCK.get(id);
    }
    private static PetEntity miner(GameTestHelper h,BlockPos site) {
        var level=h.getLevel();var home=site.south(6);var owner=h.makeMockServerPlayerInLevel();
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.MINER);
        var pet=Sinek.PET_TYPES.get(PetKind.MINER).create(level);pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);
        pet.setWorkEnabled(false);pet.setChest(home);pet.setArea(site.offset(-7,-6,-7),site.offset(27,7,7));
        pet.setPos(site.getX()+.5,site.getY()+.18,site.getZ()+.5);pet.setYRot(-90);pet.satiety(100);return pet;
    }
    private static BlockPos site(GameTestHelper h,int zone) {
        var site=new BlockPos(524288+zone*512,-40,524288);var level=h.getLevel();
        for(var p:BlockPos.betweenClosed(site.offset(-7,-6,-7),site.offset(28,7,7))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        return site;
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void realZincAndDeepslateDropsShareSettingsKey(GameTestHelper h) {
        h.assertTrue(KEY.equals(MinerWork.oreKey(ore("zinc_ore").defaultBlockState())),"Create zinc ore recognized");
        h.assertTrue(KEY.equals(MinerWork.oreKey(ore("deepslate_zinc_ore").defaultBlockState())),"deepslate zinc shares ore key");
        var raw=BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:raw_zinc"));
        h.assertTrue(KEY.equals(MinerWork.materialKey(new ItemStack(raw))),"raw zinc uses same discovery, priority and disabled key");
        h.assertTrue(MinerWork.oreKey(Blocks.STONE.defaultBlockState())==null,"ordinary stone is not an ore");
        h.assertTrue("copper".equals(MinerWork.materialKey(new ItemStack(Blocks.COPPER_ORE))),"vanilla ore block keeps copper key");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void zincPriorityAndCollectionTogglePersist(GameTestHelper h) {
        var site=site(h,4);var level=h.getLevel();var pet=miner(h,site);
        var zinc=site.east(5);var iron=site.west(3);
        level.setBlock(zinc,ore("zinc_ore").defaultBlockState(),3);level.setBlock(iron,Blocks.IRON_ORE.defaultBlockState(),3);
        pet.discover(KEY);PetPackets.apply(pet,"priority",KEY);
        h.assertTrue(KEY.equals(pet.priority()) && MinerWork.sensedOreRoute(pet,level).contains(zinc),"priority picks zinc over closer iron");
        PetPackets.apply(pet,"toggle",KEY);
        h.assertTrue(pet.priority().isEmpty() && pet.disabled().contains(KEY),"turning zinc off clears priority");
        var data=new net.minecraft.nbt.CompoundTag();pet.addAdditionalSaveData(data);var restored=miner(h,site);restored.readAdditionalSaveData(data);
        h.assertTrue(restored.disabled().contains(KEY) && MinerWork.sensedOreRoute(restored,level).contains(iron),"saved toggle excludes zinc and still allows iron");
        PetPackets.apply(restored,"priority",KEY);
        h.assertTrue(!restored.disabled().contains(KEY) && MinerWork.sensedOreRoute(restored,level).contains(zinc),"priority enables zinc again");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void hiddenZincInAllSixDirectionsUses11CubeAndDisabledSetting(GameTestHelper h) {
        var site=site(h,0);var level=h.getLevel();var pet=miner(h,site);
        for(var direction:Direction.values()) {
            var target=site.relative(direction,5);var wall=site.relative(direction,2);
            level.setBlock(target,ore("deepslate_zinc_ore").defaultBlockState(),3);level.setBlock(wall,Blocks.STONE.defaultBlockState(),3);
            var route=MinerWork.sensedOreRoute(pet,level);
            h.assertTrue(route!=null && route.contains(target),"hidden zinc at five blocks in "+direction);
            pet.disabled().add(KEY);h.assertTrue(MinerWork.sensedOreRoute(pet,level)==null,"disabled zinc stays untouched");pet.disabled().clear();
            level.setBlock(target,Blocks.AIR.defaultBlockState(),3);level.setBlock(wall,Blocks.AIR.defaultBlockState(),3);
        }
        level.setBlock(site.east(6),ore("zinc_ore").defaultBlockState(),3);
        h.assertTrue(MinerWork.sensedOreRoute(pet,level)==null,"local sensor still limited to 11 cube");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void zincForwardEyesRespect24BlocksWallsAndSettings(GameTestHelper h) {
        var site=site(h,1);var level=h.getLevel();var pet=miner(h,site);var target=site.east(24);
        level.setBlock(target,ore("zinc_ore").defaultBlockState(),3);
        h.assertTrue(MinerSight.visibleOres(pet,level).contains(target),"zinc visible at 24 blocks");
        pet.setYRot(90);h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"zinc behind ignored");pet.setYRot(-90);
        pet.disabled().add(KEY);h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"disabled zinc ignored");pet.disabled().clear();
        for(var p:BlockPos.betweenClosed(site.offset(10,-2,-2),site.offset(10,3,2))) level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"wall occludes zinc");
        for(var p:BlockPos.betweenClosed(site.offset(10,-2,-2),site.offset(10,3,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
        level.setBlock(target,Blocks.AIR.defaultBlockState(),3);level.setBlock(site.east(25),ore("zinc_ore").defaultBlockState(),3);
        h.assertTrue(!MinerSight.visibleOres(pet,level).contains(site.east(25)),"25 blocks outside sight");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void actualFarZincMiningAndChestReturn(GameTestHelper h) { mineAndReturn(h,2,"zinc_ore",20); }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void actualHiddenDeepslateZincMiningAndChestReturn(GameTestHelper h) { mineAndReturn(h,3,"deepslate_zinc_ore",5); }
    private static void mineAndReturn(GameTestHelper h,int zone,String path,int distance) {
        var level=h.getLevel();var site=new BlockPos(524288+zone*512,-40,524288);var chunk=new ChunkPos(site);
        for(int x=-1;x<=2;x++) for(int z=-1;z<=1;z++) {level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        var live=new PetEntity[1];boolean[] returning={false};var target=site.east(distance);
        var raw=BuiltInRegistries.ITEM.get(ResourceLocation.parse("create:raw_zinc"));
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(target)) return;
                site(h,zone);var pet=miner(h,site);level.setBlock(target,ore(path).defaultBlockState(),3);
                if(distance==5) level.setBlock(site.east(2),Blocks.STONE.defaultBlockState(),3);
                pet.setNoAi(false);level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];h.assertTrue(pet.isAlive(),"miner survives real zinc job");
            if(!returning[0] && level.getBlockState(target).isAir() && pet.inventory().countItem(raw)>0) {
                h.assertTrue(pet.discoveries().containsKey(KEY) && pet.miningMaterials().containsKey(KEY),"zinc discovery and drops agree");
                pet.miningTripMode(1);returning[0]=true;
            }
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && returning[0] && pet.chest().countItem(raw)>0,
                "real zinc mined and delivered to chest: "+(pet==null?"loading":pet.position()+" "+pet.status()));
            pet.setWorkEnabled(false);pet.discard();
            for(int x=-1;x<=2;x++) for(int z=-1;z<=1;z++) level.setChunkForced(chunk.x+x,chunk.z+z,false);h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void vanillaLocalSensorUnchanged(GameTestHelper h) {new Feature1174GameTests().local11CubeStillFindsHiddenOreInAllSixDirections(h);}
    @GameTest(template=EMPTY_STRUCTURE)
    public void vanillaForwardSightUnchanged(GameTestHelper h) {new Feature1174GameTests().forwardEyesReach24BlocksButRejectBehindOccludedAndDisabledOre(h);}
}

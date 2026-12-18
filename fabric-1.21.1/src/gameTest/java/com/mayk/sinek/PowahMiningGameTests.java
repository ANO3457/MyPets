package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Actual installed Powah 5.0.11, with native entity ticks and unchanged loot tables. */
public class PowahMiningGameTests implements FabricGameTest {
    private static final String[] ORES={"uraninite_ore_poor","uraninite_ore","uraninite_ore_dense",
        "deepslate_uraninite_ore_poor","deepslate_uraninite_ore","deepslate_uraninite_ore_dense"};
    private static Block ore(String path) {
        var id=ResourceLocation.fromNamespaceAndPath("powah",path);
        if(!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalStateException("Real Powah missing: "+id);
        return BuiltInRegistries.BLOCK.get(id);
    }
    private static Item raw() {
        var id=ResourceLocation.parse("powah:uraninite_raw");
        if(!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalStateException("Real Powah drop missing");
        return BuiltInRegistries.ITEM.get(id);
    }
    private static String key(String path) {return "powah:"+path.replace("deepslate_","");}
    private static BlockPos location(int zone) {return new BlockPos(557056+zone*512,-40,557056);}
    private static PetEntity setup(GameTestHelper h,int zone) {
        var site=location(zone);var level=h.getLevel();
        for(var p:BlockPos.betweenClosed(site.offset(-7,-6,-7),site.offset(28,7,7))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        var home=site.south(6);var owner=h.makeMockServerPlayerInLevel();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.MINER);
        var pet=Sinek.PET_TYPES.get(PetKind.MINER).create(level);pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);
        pet.setWorkEnabled(false);pet.setChest(home);pet.setArea(site.offset(-7,-6,-7),site.offset(27,7,7));
        pet.setPos(site.getX()+.5,site.getY()+.18,site.getZ()+.5);pet.setYRot(-90);pet.satiety(100);return pet;
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void allSixRealOresRecognizedButMachinesAndStorageNotOre(GameTestHelper h) {
        raw();for(var path:ORES) h.assertTrue(key(path).equals(MinerWork.oreKey(ore(path).defaultBlockState())),"recognized "+path);
        h.assertTrue("powah:uraninite_ore".equals(MinerWork.materialKey(new net.minecraft.world.item.ItemStack(raw()))),"raw suffix recognized");
        h.assertTrue(MinerWork.oreKey(ore("uraninite_block").defaultBlockState())==null,"storage block is not a natural ore");
        h.assertTrue(MinerWork.oreKey(ore("reactor_starter").defaultBlockState())==null,"reactor is not ore");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void actualBlockEntitiesStayProtectedEvenIfOreTagged(GameTestHelper h) {
        var level=h.getLevel();var site=location(9);setup(h,9);
        level.setBlock(site,Blocks.CHEST.defaultBlockState(),3);
        h.assertTrue(level.getBlockEntity(site)!=null && !MinerWork.diggable(level,site,true),"chest block entity protected");
        level.setBlock(site,ore("reactor_starter").defaultBlockState(),3);
        h.assertTrue(level.getBlockEntity(site)!=null && !MinerWork.diggable(level,site,true),"real Powah reactor block entity protected");
        level.setBlock(site,ore(ORES[0]).defaultBlockState(),3);
        h.assertTrue(level.getBlockState(site).hasBlockEntity() && level.getBlockEntity(site)==null && MinerWork.diggable(level,site,true),"null EntityBlock ore allowed");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void allSixHiddenOresFoundInSixDirectionsAndDisabledTypesSkipped(GameTestHelper h) {
        var pet=setup(h,6);var site=location(6);var level=h.getLevel();
        for(var path:ORES) for(var direction:Direction.values()) {
            var target=site.relative(direction,5);var wall=site.relative(direction,2);
            level.setBlock(target,ore(path).defaultBlockState(),3);level.setBlock(wall,Blocks.STONE.defaultBlockState(),3);
            var route=MinerWork.sensedOreRoute(pet,level);
            h.assertTrue(route!=null && route.contains(target),"11 cube detects "+path+" "+direction);
            pet.discover(key(path));PetPackets.apply(pet,"toggle",key(path));
            h.assertTrue(MinerWork.sensedOreRoute(pet,level)==null,"disabled "+path+" is skipped");PetPackets.apply(pet,"toggle",key(path));
            level.setBlock(target,Blocks.AIR.defaultBlockState(),3);level.setBlock(wall,Blocks.AIR.defaultBlockState(),3);
        }
        level.setBlock(site.east(6),ore(ORES[2]).defaultBlockState(),3);
        h.assertTrue(MinerWork.sensedOreRoute(pet,level)==null,"local cube remains +/-5");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void allSixForwardOresRespect24BlockSightOcclusionAndDisabledSetting(GameTestHelper h) {
        var pet=setup(h,7);var site=location(7);var level=h.getLevel();var target=site.east(24);
        for(var path:ORES) {
            level.setBlock(target,ore(path).defaultBlockState(),3);
            h.assertTrue(MinerSight.visibleOres(pet,level).contains(target),"24 block forward sight detects "+path);
            pet.setYRot(90);h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"behind ignored");pet.setYRot(-90);
            pet.disabled().add(key(path));h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"disabled ore ignored");pet.disabled().clear();
            for(var p:BlockPos.betweenClosed(site.offset(10,-2,-2),site.offset(10,3,2))) level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
            h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"wall hides ore");
            for(var p:BlockPos.betweenClosed(site.offset(10,-2,-2),site.offset(10,3,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
        }
        level.setBlock(target,Blocks.AIR.defaultBlockState(),3);level.setBlock(site.east(25),ore(ORES[2]).defaultBlockState(),3);
        h.assertTrue(!MinerSight.visibleOres(pet,level).contains(site.east(25)),"outside 24 ignored");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void denseOrePriorityPersistsAndCanBeTurnedOff(GameTestHelper h) {
        var pet=setup(h,8);var site=location(8);var level=h.getLevel();var target=site.east(5);
        level.setBlock(site.west(3),Blocks.IRON_ORE.defaultBlockState(),3);level.setBlock(target,ore(ORES[2]).defaultBlockState(),3);
        pet.discover(key(ORES[2]));PetPackets.apply(pet,"priority",key(ORES[2]));
        h.assertTrue(MinerWork.sensedOreRoute(pet,level).contains(target),"dense uraninite preferred over iron");
        var saved=new net.minecraft.nbt.CompoundTag();pet.addAdditionalSaveData(saved);pet.readAdditionalSaveData(saved);
        h.assertTrue(key(ORES[2]).equals(pet.priority()),"priority saved");PetPackets.apply(pet,"toggle",key(ORES[2]));
        h.assertTrue(pet.priority().isEmpty() && !MinerWork.sensedOreRoute(pet,level).contains(target),"disabled dense ore stays unmined");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void poorOreMinedAndDelivered(GameTestHelper h) {mine(h,0,5,1);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void distantNormalOreMinedAndDelivered(GameTestHelper h) {mine(h,1,20,2);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void denseOreMinedAndDelivered(GameTestHelper h) {mine(h,2,5,4);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void deepslatePoorOreMinedAndDelivered(GameTestHelper h) {mine(h,3,5,1);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void deepslateNormalOreMinedAndDelivered(GameTestHelper h) {mine(h,4,5,2);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void deepslateDenseOreMinedAndDelivered(GameTestHelper h) {mine(h,5,5,4);}
    private static void mine(GameTestHelper h,int zone,int distance,int expected) {
        var site=location(zone);var level=h.getLevel();var chunk=new ChunkPos(site);var target=site.east(distance);
        for(int x=-1;x<=2;x++) for(int z=-1;z<=1;z++) {level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        var live=new PetEntity[1];boolean[] returning={false};var raw=raw();
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(target)) return;
                var pet=setup(h,zone);level.setBlock(target,ore(ORES[zone]).defaultBlockState(),3);
                if(distance==5) level.setBlock(site.east(2),Blocks.STONE.defaultBlockState(),3);
                pet.setNoAi(false);level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];h.assertTrue(pet.isAlive(),"miner survives Powah job");
            if(!returning[0] && level.getBlockState(target).isAir() && pet.inventory().countItem(raw)>0) {
                h.assertTrue(pet.inventory().countItem(raw)==expected,"real loot yield "+ORES[zone]);
                h.assertTrue(pet.discoveries().containsKey(key(ORES[zone])),"ore discovered in settings");
                pet.miningTripMode(1);returning[0]=true;
            }
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && returning[0] && pet.chest().countItem(raw)==expected,
                "real ore delivered: "+(pet==null?"loading":pet.position()+" "+pet.status()));
            pet.setWorkEnabled(false);pet.discard();
            for(int x=-1;x<=2;x++) for(int z=-1;z<=1;z++) level.setChunkForced(chunk.x+x,chunk.z+z,false);h.succeed();
        });
    }
}

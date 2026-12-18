package com.mayk.sinek;

import java.util.HashSet;
import net.minecraftforge.gametest.GameTestHolder;

import static com.mayk.sinek.PortTestPlayer.owner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("pet")
public class BuilderRefinementGameTests {
    @GameTest(template="pet:empty",timeoutTicks=650) public void snowFlowersAndGrassAreReplacedInPlaceButSolidBlocksRemain(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var a=f.chest().east(4);var level=h.getLevel();
        for(int i=0;i<9;i++)level.setBlock(a.east(i).below(),Blocks.GRASS_BLOCK.defaultBlockState(),3);
        level.setBlock(a,Blocks.SNOW.defaultBlockState(),3);
        level.setBlock(a.east(),Blocks.SNOW.defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,7),3);
        level.setBlock(a.east(2),Blocks.DANDELION.defaultBlockState(),3);
        level.setBlock(a.east(3),Blocks.SHORT_GRASS.defaultBlockState(),3);
        level.setBlock(a.east(4),Blocks.FERN.defaultBlockState(),3);
        level.setBlock(a.east(5),Blocks.SNOW_BLOCK.defaultBlockState(),3);
        level.setBlock(a.east(6),Blocks.DIAMOND_BLOCK.defaultBlockState(),3);
        level.setBlock(a.east(7),Blocks.CHEST.defaultBlockState(),3);
        ((net.minecraft.world.Container)level.getBlockEntity(a.east(7))).setItem(0,new ItemStack(Items.DIAMOND,3));
        level.setBlock(a.east(8),Blocks.WATER.defaultBlockState(),2);
        BuilderGameTests.choose(f,a,a.east(7),Items.BRICKS);f.pet().chest().setItem(0,new ItemStack(Items.BRICKS,8));BuilderWork.start(f.pet());
        h.assertTrue(f.pet().builder().remaining==5 && !BuilderWork.replaceable(level,a.east(8)),"five natural decorations are work cells; water is not: remaining="+f.pet().builder().remaining+" "+java.util.stream.IntStream.range(0,9).mapToObj(i->level.getBlockState(a.east(i))+"="+BuilderWork.replaceable(level,a.east(i))).toList());
        h.succeedWhen(()-> {
            h.assertTrue(f.pet().builder().done,"decoration-covered cells finish: "+f.pet().status());
            for(int i=0;i<5;i++)h.assertTrue(level.getBlockState(a.east(i)).is(Blocks.BRICKS),"snow/flower/grass replaced at its own coordinate "+i);
            h.assertTrue(level.getBlockState(a.east(5)).is(Blocks.SNOW_BLOCK) && level.getBlockState(a.east(6)).is(Blocks.DIAMOND_BLOCK) && ((net.minecraft.world.Container)level.getBlockEntity(a.east(7))).countItem(Items.DIAMOND)==3,"solid snow block, structure and chest contents remain");
            h.assertTrue(f.pet().builder().placed==5 && f.pet().workExperience()==5 && BuilderGameTests.count(f.pet().inventory(),Items.BRICKS)+BuilderGameTests.count(f.pet().chest(),Items.BRICKS)==3,"exactly five items and XP for five real placements");
        });
    }
    @GameTest(template="pet:empty",timeoutTicks=150) public void rosterSummonAndFollowPreserveJobCargoAndUseSafeSpaceBesideOwner(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);h.runAfterDelay(45,()-> {BuilderGameTests.choose(f,f.chest().east(4),f.chest().east(6),Items.BRICKS);BuilderWork.start(f.pet());f.pet().builder().placed=2;f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS,13));
        f.pet().moveTo(f.pet().getX()+120,f.pet().getY(),f.pet().getZ(),0,0);PetRosterData.get(h.getLevel().getServer()).track(f.pet());
        var result=PetRosterData.get(h.getLevel().getServer()).summonBuilder(f.owner(),f.pet().getUUID());
        h.assertTrue(result.success() && f.pet().distanceToSqr(f.owner())<16 && h.getLevel().noCollision(f.pet(),f.pet().getBoundingBox()),"P action summons far builder into a real safe space beside its owner");
        h.assertTrue(!f.pet().workEnabled() && f.pet().follows() && f.pet().builder().started && f.pet().builder().placed==2 && f.pet().inventory().countItem(Items.BRICKS)==13 && f.pet().areaVolume()==3 && f.pet().chestPos().equals(f.chest()),"summon pauses work while preserving progress, area, chest and cargo");
        BuilderWork.toggleFollow(f.pet());h.assertTrue(!f.pet().follows() && !f.pet().shouldFollowOwner(),"follow can be disabled");BuilderWork.toggleFollow(f.pet());h.assertTrue(f.pet().follows() && f.pet().shouldFollowOwner() && !f.pet().workEnabled(),"follow can be enabled without restarting construction");h.succeed();});
    }
    @GameTest(template="pet:empty",timeoutTicks=450) public void occupiedCellsIncludingLatePlayerPlacementAreSkippedWithoutMaterialCost(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var a=f.chest().east(5);BuilderGameTests.choose(f,a,a.east(2),Items.BRICKS);h.getLevel().setBlock(a,Blocks.DIAMOND_BLOCK.defaultBlockState(),3);f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS,3));BuilderWork.start(f.pet());
        f.pet().workTarget(a.east());h.getLevel().setBlock(a.east(),Blocks.GOLD_BLOCK.defaultBlockState(),3);
        h.succeedWhen(()-> {h.assertTrue(f.pet().builder().done,"occupied cells do not hold the job open: "+f.pet().status());h.assertTrue(h.getLevel().getBlockState(a).is(Blocks.DIAMOND_BLOCK) && h.getLevel().getBlockState(a.east()).is(Blocks.GOLD_BLOCK) && h.getLevel().getBlockState(a.east(2)).is(Blocks.BRICKS),"existing blocks and late player edits remain intact");h.assertTrue(f.pet().workExperience()==1 && BuilderGameTests.count(f.pet().inventory(),Items.BRICKS)+BuilderGameTests.count(f.pet().chest(),Items.BRICKS)==2,"only the empty cell consumes one item and awards XP");});
    }
    private static void click(BuilderGameTests.Fixture f,BlockPos pos) {
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        if(f.owner().getMainHandItem().is(Sinek.BUILDER_WAND)) BuilderWandItem.interact(f.owner(),f.pet().level(),InteractionHand.MAIN_HAND,hit);
        else PetWandItem.interact(f.owner(),f.pet().level(),InteractionHand.MAIN_HAND,hit);
    }
    @GameTest(template="pet:empty",timeoutTicks=200) public void twoToolsKeepSneakingCornersSeparateFromChestAssignment(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var chest=f.chest().south(5);h.getLevel().setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
        h.runAfterDelay(45,()-> {
            var area=new ItemStack(Sinek.PET_WAND);f.owner().setItemInHand(InteractionHand.MAIN_HAND,area);PetWandItem.bind(f.pet(),f.owner(),area);
            f.owner().setShiftKeyDown(true);click(f,chest);
            h.assertTrue(chest.equals(f.pet().chestPos()) && f.pet().chest().getContainerSize()==27,"area wand assigns builder supply chest while sneaking");
            var wand=new ItemStack(Sinek.BUILDER_WAND);f.owner().setItemInHand(InteractionHand.MAIN_HAND,wand);BuilderWandItem.bind(f.pet(),f.owner(),wand);
            click(f,chest);click(f,chest.east(3));
            h.assertTrue(f.pet().areaVolume()==4 && chest.equals(f.pet().cornerOne()) && chest.equals(f.pet().chestPos()),"sneaking builder wand selects corners even on a chest; it never reassigns storage");
            var first=f.pet().cornerOne();var second=f.pet().cornerTwo();f.owner().setShiftKeyDown(false);f.owner().setItemInHand(InteractionHand.MAIN_HAND,area);click(f,chest.north(3));
            h.assertTrue(first.equals(f.pet().cornerOne()) && second.equals(f.pet().cornerTwo()),"ordinary area wand cannot change builder work corners");h.succeed();
        });
    }
    @GameTest(template="pet:empty") public void allMasteryChestSizesAndSerpentineCellsAreRealAndLossless(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);f.pet().setArea(f.chest().east(4),f.chest().offset(8,2,3));
        var seen=new HashSet<BlockPos>();BlockPos previous=null;
        for(int i=0;i<f.pet().areaVolume();i++) {var cell=BuilderWork.cell(f.pet(),i);h.assertTrue(f.pet().inArea(cell) && seen.add(cell),"no cell skipped or repeated");if(previous!=null)h.assertTrue(previous.distManhattan(cell)==1,"next cell is adjacent across rows and layers");previous=cell;}
        f.pet().chest().setItem(26,new ItemStack(Items.DIAMOND,7));
        for(int tier=0;tier<4;tier++) {
            var tag=new net.minecraft.nbt.CompoundTag();f.pet().addAdditionalSaveData(tag);tag.getCompound("Experience").putInt("WorkExperience",new int[]{0,80,250,600}[tier]);f.pet().readAdditionalSaveData(tag);ChestMastery.sync(f.pet());
            h.assertTrue(f.pet().chest().getContainerSize()==new int[]{27,36,45,54}[tier] && f.pet().chest().countItem(Items.DIAMOND)==7,"real builder chest grows without losing contents at tier "+tier);
            h.assertTrue(f.pet().builder().interval(f.pet())==new int[]{6,4,2,1}[tier],"new tier placement interval "+tier);
        }
        h.succeed();
    }
    @GameTest(template="pet:empty") public void higherCruiseAnchorStillFitsOneBlockPassages(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var cell=f.chest().east(5);var level=h.getLevel();
        var high=PetFlightPath.anchor(f.pet(),level,cell);h.assertTrue(high!=null && high.y>cell.getY()+.5,"builder cruises 0.4 blocks above ordinary worker height in open space");
        level.setBlock(cell.above(),Blocks.STONE.defaultBlockState(),3);var low=PetFlightPath.anchor(f.pet(),level,cell);
        h.assertTrue(low!=null && low.y<cell.getY()+.3 && PetFlightPath.safeFeet(f.pet(),level,low),"low ceiling selects a safe lower anchor instead of clipping");h.succeed();
    }
    @GameTest(template="pet:empty",timeoutTicks=650) public void oldRowOrderSaveRevisitsHolesWithoutLosingCargoOrChargingExistingBlocks(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var a=f.chest().east(4);BuilderGameTests.choose(f,a,a.offset(3,0,1),Items.BRICKS);
        h.getLevel().setBlock(a,Blocks.BRICKS.defaultBlockState(),3);h.getLevel().setBlock(a.east(2),Blocks.BRICKS.defaultBlockState(),3);
        f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS,10));BuilderWork.start(f.pet());f.pet().builder().cursor=8;f.pet().builder().done=true;f.pet().builder().placed=2;
        var tag=new net.minecraft.nbt.CompoundTag();f.pet().addAdditionalSaveData(tag);tag.getCompound("Builder").remove("ScanVersion");f.pet().readAdditionalSaveData(tag);
        h.assertTrue(f.pet().builder().cursor==0 && !f.pet().builder().done && f.pet().inventory().countItem(Items.BRICKS)==10,"old cursor migrates to rescan with cargo intact");
        h.succeedWhen(()-> {h.assertTrue(f.pet().builder().done,"migrated area completes: "+f.pet().status());for(var cell:BlockPos.betweenClosed(a,a.offset(3,0,1)))h.assertTrue(h.getLevel().getBlockState(cell).is(Blocks.BRICKS),"old holes filled");h.assertTrue(f.pet().workExperience()==6 && BuilderGameTests.count(f.pet().inventory(),Items.BRICKS)+BuilderGameTests.count(f.pet().chest(),Items.BRICKS)==4,"six new placements consume six items and reward six XP; existing blocks cost nothing");});
    }
    @GameTest(template="pet:empty",timeoutTicks=1600) public void elevatedLongWallHasNoAlternatingHolesAndPlacesFromSafeDistance(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var level=h.getLevel();var a=f.chest().offset(3,5,1);var b=a.offset(31,2,0);
        for(int x=0;x<3;x++) {var chunk=new net.minecraft.world.level.ChunkPos(a.east(x*16));level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
        for(var cell:BlockPos.betweenClosed(a.offset(-3,-3,-3),b.offset(3,3,3)))level.setBlock(cell,Blocks.AIR.defaultBlockState(),2);
        BuilderGameTests.choose(f,a,b,Items.STONE_BRICKS);f.pet().chest().setItem(0,new ItemStack(Items.STONE_BRICKS,64));f.pet().chest().setItem(1,new ItemStack(Items.STONE_BRICKS,40));BuilderWork.start(f.pet());
        int[] placed={0};h.onEachTick(()-> {
            if(f.pet().builder().placed>placed[0]) {
                var last=BuilderWork.cell(f.pet(),f.pet().builder().placed-1);
                h.assertTrue(!new net.minecraft.world.phys.AABB(last).inflate(.3).intersects(f.pet().getBoundingBox()),"new block stays well outside the worker body");
                h.assertTrue(f.pet().position().distanceToSqr(Vec3.atCenterOf(last))>=2.1,"placement happens at a distance rather than inside its next cell");
                h.assertTrue(f.pet().swinging,"successful placement sends the visible arm-swing animation");
                for(int i=0;i<f.pet().builder().placed;i++)h.assertTrue(level.getBlockState(BuilderWork.cell(f.pet(),i)).is(Blocks.STONE_BRICKS),"completed prefix has no alternating holes at "+i);
                placed[0]=f.pet().builder().placed;
            }
        });
        h.succeedWhen(()-> {
            h.assertTrue(f.pet().builder().done,"96-cell elevated wall finishes faster than the old 40-tick cadence: "+f.pet().builder().placed+" "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));
            h.assertTrue(f.pet().builder().placed==96 && f.pet().builder().pending==0 && f.pet().isAlive(),"all wall cells complete without first-pass deferrals or suffocation");
            h.assertTrue(BuilderGameTests.count(f.pet().chest(),Items.STONE_BRICKS)+BuilderGameTests.count(f.pet().inventory(),Items.STONE_BRICKS)==8,"exactly one item consumed per block");
        });
    }
    @GameTest(template="pet:empty",timeoutTicks=1000) public void newlyPlacedBlockClosesDirectExitButBuilderReturnsAroundAlternatePassage(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var level=h.getLevel();var base=f.chest().east(6);
        for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-3),base.offset(7,2,1)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(int x=0;x<=6;x++) {level.setBlock(base.east(x),Blocks.AIR.defaultBlockState(),2);level.setBlock(base.offset(x,0,-2),Blocks.AIR.defaultBlockState(),2);}
        level.setBlock(base.north(),Blocks.AIR.defaultBlockState(),2);level.setBlock(base.offset(6,0,-1),Blocks.AIR.defaultBlockState(),2);
        var chest=base.east(6);level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,f.owner().getUUID(),ChestRole.BUILDER);f.pet().setChest(chest);
        level.setBlock(chest.above(),Blocks.AIR.defaultBlockState(),2);level.setBlock(chest.above(2),Blocks.AIR.defaultBlockState(),2);
        level.setBlock(chest.west().above(),Blocks.AIR.defaultBlockState(),2);
        level.setBlock(chest.west().above(2),Blocks.AIR.defaultBlockState(),2);
        level.setBlock(chest.north().above(),Blocks.AIR.defaultBlockState(),2);level.setBlock(chest.north().above(2),Blocks.AIR.defaultBlockState(),2);
        var target=base.east(3);f.pet().moveTo(base.getX()+.5,base.getY()+.18,base.getZ()+.5,0,0);BuilderGameTests.choose(f,target,target,Items.BRICKS);f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS));BuilderWork.start(f.pet());
        boolean[] detour={false};h.onEachTick(()-> {if(f.pet().builder().done && f.pet().getZ()<base.getZ()-.7)detour[0]=true;});
        h.succeedWhen(()-> {h.assertTrue(f.pet().builder().done && detour[0] && f.pet().position().distanceToSqr(PetFlightPath.anchor(f.pet(),level,chest.above()))<.1,"real return route uses side passage after block closes direct exit: "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));h.assertTrue(level.getBlockState(target).is(Blocks.BRICKS) && f.pet().isAlive(),"successful construction does not strand the builder");});
    }
}

package com.mayk.sinek;

import java.util.*;
import net.minecraftforge.gametest.GameTestHolder;

import static com.mayk.sinek.PortTestPlayer.owner;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;

@GameTestHolder("pet")
public class CopierDetailGameTests {
    private static BlueprintData stones(int n){var cells=new ArrayList<BlueprintData.Cell>();for(int i=0;i<n;i++)cells.add(new BlueprintData.Cell(new BlockPos(i%16,i/256,(i/16)%16),Blocks.STONE.defaultBlockState()));return new BlueprintData(16,(n+255)/256,16,cells);}
    @GameTest(template="pet:empty") public void exactBulkLoadsUseAllEighteenSlotsEvenWithoutMastery(GameTestHelper h){
        var f=CopierGameTests.fixture(h);h.assertTrue(f.pet().workLevel()==0 && f.pet().inventory().getContainerSize()==18,"fresh copier has eighteen slots");
        for(int amount:new int[]{34,78,1280}){f.pet().inventory().clearContent();f.pet().chest().clearContent();var bp=stones(amount);CopierGameTests.install(f,bp,f.chest().east(6));f.pet().copier().blueprint=bp;f.pet().copier().completed.clear();for(int i=0;i<21;i++)f.pet().chest().setItem(i,new ItemStack(Items.STONE,64));CopierWork.fetch(f.pet(),f.pet().chest(),bp.units.get(0));int expected=Math.min(amount,18*64);h.assertTrue(f.pet().inventory().countItem(Items.STONE)==expected && f.pet().chest().countItem(Items.STONE)==21*64-expected,"one fetch carries the exact requirement up to all eighteen stacks: "+amount);if(amount==78)h.assertTrue(f.pet().inventory().getItem(0).getCount()==64 && f.pet().inventory().getItem(1).getCount()==14,"78 stones travel as 64+14 in one visit");}
        h.succeed();
    }
    @GameTest(template="pet:empty") public void refillReturnsSurplusAndForeignCargoAndPreservesItWhenChestIsFull(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var bp=stones(34);CopierGameTests.install(f,bp,f.chest().east(6));f.pet().inventory().setItem(0,new ItemStack(Items.STONE,64));f.pet().inventory().setItem(1,new ItemStack(Items.DIRT,7));var named=new ItemStack(Items.DIAMOND);named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Keep me"));f.pet().inventory().setItem(2,named);
        CopierWork.fetch(f.pet(),f.pet().chest(),bp.units.get(0));h.assertTrue(f.pet().inventory().countItem(Items.STONE)==34 && f.pet().inventory().countItem(Items.DIRT)==0 && f.pet().chest().countItem(Items.STONE)==30 && f.pet().chest().countItem(Items.DIRT)==7,"only the 34 needed stones remain; extra stone and foreign dirt returned");h.assertTrue(f.pet().chest().getItem(2).getHoverName().getString().equals("Keep me"),"returned special item retains its data");
        for(int i=0;i<f.pet().chest().getContainerSize();i++)f.pet().chest().setItem(i,new ItemStack(Items.COBBLESTONE,64));f.pet().inventory().setItem(1,new ItemStack(Items.DIRT,7));CopierWork.fetch(f.pet(),f.pet().chest(),bp.units.get(0));h.assertTrue(f.pet().inventory().countItem(Items.DIRT)==7,"full chest never destroys cargo that cannot be returned");h.succeed();
    }
    @GameTest(template="pet:empty",timeoutTicks=2600) public void twoCopiersFetchFoodThroughOnlyBentLowPassageAndReturnToOwnChests(GameTestHelper h){BuilderRouteGameTests.bentPassage(h,PetKind.COPIER);}
    private void partialBlocks(GameTestHelper h,int turns){
        var f=CopierGameTests.fixture(h);elite(f);var level=h.getLevel();var source=f.chest().north(8);var target=f.chest().east(8);
        for(var p:BlockPos.betweenClosed(source,source.offset(4,0,4)))level.setBlock(p,Blocks.STONE_BRICKS.defaultBlockState(),2);
        for(int x=0;x<3;x++)level.setBlock(source.offset(x,1,0),Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,new SlabType[]{SlabType.BOTTOM,SlabType.TOP,SlabType.DOUBLE}[x]),2);
        level.setBlock(source.offset(3,1,0),Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF,Half.TOP).setValue(StairBlock.FACING,Direction.WEST),2);
        level.setBlock(source.offset(0,1,2),Blocks.OAK_FENCE.defaultBlockState(),3);
        level.setBlock(source.offset(1,1,2),Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING,Direction.SOUTH).setValue(FenceGateBlock.OPEN,true),3);
        level.setBlock(source.offset(2,1,2),Blocks.WHITE_CARPET.defaultBlockState(),3);
        level.setBlock(source.offset(4,1,2),Blocks.CHERRY_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN,true).setValue(TrapDoorBlock.HALF,Half.TOP).setValue(TrapDoorBlock.FACING,Direction.EAST),3);
        level.setBlock(source.offset(3,3,3),Blocks.STONE_BRICKS.defaultBlockState(),3);level.setBlock(source.offset(3,2,3),Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true),3);
        var bp=BlueprintData.capture(level,source,source.offset(4,3,4));h.assertTrue(bp.materials.get(Items.OAK_SLAB)==4,"upper/lower cost one slab each, double costs two");
        CopierGameTests.install(f,bp,target);f.pet().copier().turns=turns;stock(f,bp);f.pet().copier().confirm(f.pet(),f.owner());
        h.succeedWhen(()->{h.assertTrue(f.pet().builder().done,"mixed partial structure completes: "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));for(var cell:bp.cells){var dest=bp.transform(cell,target,turns);h.assertTrue(level.getBlockState(dest.offset()).equals(dest.state()),"slab half, stair, fence connections, gate/open state, trapdoor, carpet and hanging lantern must exactly match after rotation: "+dest);}h.assertTrue(f.pet().inventory().isEmpty() && f.pet().chest().isEmpty() && level.noCollision(f.pet(),f.pet().getBoundingBox()),"exact material use and no self-entombment");});
    }
    @GameTest(template="pet:empty",timeoutTicks=1600) public void partialBlocksAndOpenGateKeepExactStateAfterHalfTurn(GameTestHelper h){partialBlocks(h,2);}
    @GameTest(template="pet:empty",timeoutTicks=1600) public void partialBlocksAndHangingLanternKeepExactStateAfterThreeQuarterTurn(GameTestHelper h){partialBlocks(h,3);}
    static void elite(CopierGameTests.Fixture f){var tag=new CompoundTag();f.pet().addAdditionalSaveData(tag);tag.getCompound("Experience").putInt("WorkExperience",600);f.pet().readAdditionalSaveData(tag);ChestMastery.sync(f.pet());}
    static void stock(CopierGameTests.Fixture f,BlueprintData bp){int slot=0;for(var e:bp.materials.entrySet()){int n=e.getValue();while(n>0){int take=Math.min(n,new ItemStack(e.getKey()).getMaxStackSize());if(slot>=f.pet().chest().getContainerSize())throw new IllegalStateException("fixture chest too small");f.pet().chest().setItem(slot++,new ItemStack(e.getKey(),take));n-=take;}}}
    @GameTest(template="pet:empty",timeoutTicks=700) public void obstructionInFutureEmptyRoomStopsEntireJobAndWaitsOnItsChest(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var origin=f.chest().east(6);var bp=new BlueprintData(3,1,1,List.of(new BlueprintData.Cell(BlockPos.ZERO,Blocks.BRICKS.defaultBlockState()),new BlueprintData.Cell(new BlockPos(2,0,0),Blocks.BRICKS.defaultBlockState())));
        CopierGameTests.install(f,bp,origin);f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS,3));h.getLevel().setBlock(origin.east(),Blocks.DIAMOND_BLOCK.defaultBlockState(),3);f.pet().copier().confirm(f.pet(),f.owner());
        h.runAtTickTime(140,()->{h.assertTrue(f.pet().copier().placed==0 && h.getLevel().getBlockState(origin).isAir() && f.pet().inventory().countItem(Items.BRICKS)==3,"an obstacle even in a future empty interior prevents every placement and all consumption");h.assertTrue(f.pet().position().distanceToSqr(new Vec3(f.chest().getX()+.5,f.chest().getY()+1.58,f.chest().getZ()+.5))<1,"blocked copier physically waits on its own supply chest: "+f.pet().position());h.getLevel().setBlock(origin.east(),Blocks.AIR.defaultBlockState(),3);});
        h.succeedWhen(()->h.assertTrue(f.pet().builder().done && h.getLevel().getBlockState(origin).is(Blocks.BRICKS) && h.getLevel().getBlockState(origin.east(2)).is(Blocks.BRICKS) && h.getLevel().getBlockState(origin.east()).isAir(),"job starts automatically only after the whole area is cleared"));
    }
    @GameTest(template="pet:empty") public void copierHasNoNaturalSpawnsAndHasExactlyKeeperWeightsInEveryChestPool(GameTestHelper h){
        h.assertTrue(!PetSpawning.natural(PetKind.COPIER) && !PetSpawning.natural(PetKind.LOADER) && PetSpawning.natural(PetKind.BUILDER),"copier and keeper are loot-only; ordinary builder still spawns");
        for(var e:PetEggLoot.CHESTS.entrySet()){var kinds=PetEggLoot.withCopier(e.getValue());h.assertTrue(kinds.contains(PetKind.COPIER)==kinds.contains(PetKind.LOADER) && Collections.frequency(kinds,PetKind.COPIER)<=1,"copier participates exactly where keeper participates, without duplicate entries: "+e.getKey());}
        for(int weight:new int[]{2,6,9,18,27})h.assertTrue(PetEggLoot.eggWeight(PetKind.LOADER,weight)==PetEggLoot.eggWeight(PetKind.COPIER,weight),"overworld/nether/end and modded dimension pools give the same weight to keeper and copier");h.succeed();
    }
    @GameTest(template="pet:empty",timeoutTicks=1000) public void copierLeavesThroughOnlyOpeningBeforePlacingTheBlockThatClosesIt(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var level=h.getLevel();var base=f.chest().east(4);
        for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(8,1,1)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(int x=0;x<8;x++)level.setBlock(base.east(x),Blocks.AIR.defaultBlockState(),2);
        var chest=base.east(7);level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,f.owner().getUUID(),ChestRole.COPIER);f.pet().setChest(chest);
        for(var p:BlockPos.betweenClosed(chest.offset(-1,1,0),chest.offset(1,3,0)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        var target=base.east(3);CopierGameTests.install(f,CopierGameTests.single(Blocks.BRICKS.defaultBlockState()),target);f.pet().moveTo(base.getX()+.5,base.getY()+.18,base.getZ()+.5,0,0);f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS));f.pet().copier().confirm(f.pet(),f.owner());boolean[] leftBeforeClose={false};
        h.onEachTick(()->{if(level.getBlockState(target).isAir() && f.pet().getX()>target.getX()+1)leftBeforeClose[0]=true;});
        h.succeedWhen(()->{h.assertTrue(f.pet().builder().done,"one-exit job finishes: "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));h.assertTrue(leftBeforeClose[0] && level.getBlockState(target).is(Blocks.BRICKS) && f.pet().getX()>target.getX()+1 && f.pet().isAlive(),"pet exits the one-block corridor before closing its only passage");});
    }
    @GameTest(template="pet:empty",timeoutTicks=1200) public void pottedFlowersPaintingsAndItemFramesConsumeEveryComponentAndRotateFaithfully(GameTestHelper h){
        var f=CopierGameTests.fixture(h);elite(f);var level=h.getLevel();var p=f.chest().east(3);
        for(var cell:BlockPos.betweenClosed(p.south(),p.offset(4,2,1)))level.setBlock(cell,Blocks.OAK_PLANKS.defaultBlockState(),3);level.setBlock(p,Blocks.POTTED_POPPY.defaultBlockState(),3);
        var painting=new net.minecraft.world.entity.decoration.Painting(level,p.above(),Direction.NORTH,level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT).getHolderOrThrow(net.minecraft.resources.ResourceKey.create(Registries.PAINTING_VARIANT,net.minecraft.resources.ResourceLocation.parse("minecraft:wasteland"))));level.addFreshEntity(painting);
        var frame=new net.minecraft.world.entity.decoration.ItemFrame(level,p.offset(2,1,0),Direction.NORTH);frame.setItem(new ItemStack(Items.STONE_AXE),false);frame.setRotation(3);level.addFreshEntity(frame);
        var glow=new net.minecraft.world.entity.decoration.GlowItemFrame(level,p.offset(4,1,0),Direction.NORTH);level.addFreshEntity(glow);
        BlueprintData[] bp={null};var target=f.chest().east(9);
        h.runAfterDelay(45,()->{bp[0]=BlueprintData.capture(level,p,p.offset(4,2,1));h.assertTrue(bp[0].decorations.size()==3 && bp[0].materials.get(Items.FLOWER_POT)==1 && bp[0].materials.get(Items.POPPY)==1 && bp[0].materials.get(Items.ITEM_FRAME)==1 && bp[0].materials.get(Items.STONE_AXE)==1 && bp[0].materials.get(Items.PAINTING)==1,"bill includes pot/flower, painting, normal/glowing frames and the displayed axe: "+bp[0].decorations+" "+bp[0].materials);CopierGameTests.install(f,bp[0],target);f.pet().copier().turns=2;stock(f,bp[0]);f.pet().copier().confirm(f.pet(),f.owner());});
        h.succeedWhen(()->{h.assertTrue(bp[0]!=null && f.pet().builder().done,"furnished copy completes: "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));for(var c:bp[0].cells){var dest=bp[0].transform(c,target,2);h.assertTrue(level.getBlockState(dest.offset()).equals(dest.state()),"potted block and supports match the rotated original");}for(var d:bp[0].decorations)h.assertTrue(d.transform(bp[0],target,2).exists(level),"painting variant, frame facing, displayed item and item rotation match");h.assertTrue(f.pet().inventory().isEmpty() && f.pet().chest().isEmpty(),"all exact materials were consumed, with no free decorations or duplicated supplies");});
    }
}

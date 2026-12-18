package com.mayk.sinek;

import java.util.*;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;

@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class CopierGameTests {
    record Fixture(PetEntity pet,net.minecraft.server.level.ServerPlayer owner,BlockPos chest) { }
    static Fixture fixture(GameTestHelper h) {
        var b=BuilderGameTests.fixture(h);var position=b.pet().position();b.pet().discard();var chest=b.chest().south(6);var level=h.getLevel();
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,b.owner().getUUID(),ChestRole.COPIER);
        var pet=Sinek.PET_TYPES.get(PetKind.COPIER).create(level);pet.tame(b.owner());pet.setPos(position);pet.satiety(100);pet.setFollowing(false);level.addFreshEntity(pet);pet.setChest(chest);return new Fixture(pet,b.owner(),chest);
    }
    static void install(Fixture f,BlueprintData bp,BlockPos origin) {
        var sheet=new ItemStack(Sinek.BLUEPRINT);sheet.getOrCreateTag().put("Blueprint",bp.save());sheet.setHoverName(net.minecraft.network.chat.Component.literal("Ev şeması"));f.pet().copier().attach(f.pet(),f.owner(),sheet);f.pet().copier().origin=origin;
    }
    static BlueprintData single(net.minecraft.world.level.block.state.BlockState state) {return new BlueprintData(1,1,1,List.of(new BlueprintData.Cell(BlockPos.ZERO,state)));}
    @GameTest(template="empty") public void storedResourcesAndItemContentsNeverTurnIntoFreeSupplies(GameTestHelper h) {
        h.assertTrue(single(Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,7)).materials.get(Items.SNOW)==7
            && single(Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES,3)).materials.get(Items.CANDLE)==3,"stacked snow and candles require their real material quantity");
        h.assertTrue(BlueprintData.snapshot(Blocks.BEEHIVE.defaultBlockState().setValue(BeehiveBlock.HONEY_LEVEL,5)).getValue(BeehiveBlock.HONEY_LEVEL)==0
            && BlueprintData.snapshot(Blocks.RESPAWN_ANCHOR.defaultBlockState().setValue(RespawnAnchorBlock.CHARGE,4)).getValue(RespawnAnchorBlock.CHARGE)==0
            && BlueprintData.snapshot(Blocks.WATER_CAULDRON.defaultBlockState()).is(Blocks.CAULDRON),"stored honey, glowstone charge and cauldron contents are not free blueprint materials");
        var f=fixture(h);var bp=single(Blocks.SHULKER_BOX.defaultBlockState());var pos=f.chest().east(5);var full=new ItemStack(Items.SHULKER_BOX);var content=new CompoundTag();content.putString("CustomName","valuable contents");full.getOrCreateTag().put("BlockEntityTag",content);f.pet().inventory().setItem(0,full);
        h.assertTrue(!CopierWork.place(f.pet(),h.getLevel(),bp.units.get(0),List.of(bp.transform(bp.cells.get(0),pos,0))) && full.getCount()==1 && full.hasTag(),"a filled/NBT-bearing material item is never consumed and stripped of its contents");h.succeed();
    }
    @GameTest(template="empty") public void physicalSheetInstallsNamedAndDetachReturnsItExactlyOnce(GameTestHelper h) {
        var f=fixture(h);var paper=new ItemStack(Sinek.BLUEPRINT);paper.getOrCreateTag().put("Blueprint",single(Blocks.BRICKS.defaultBlockState()).save());paper.setHoverName(net.minecraft.network.chat.Component.literal("Ev şeması"));f.owner().setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,paper);f.pet().mobInteract(f.owner(),net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(paper.isEmpty() && f.pet().copier().sheet.getHoverName().getString().equals("Ev şeması") && !f.pet().workEnabled(),"installing transfers one named sheet but preview requires confirmation");
        f.pet().copier().detach(f.pet(),f.owner());f.pet().copier().detach(f.pet(),f.owner());h.assertTrue(f.owner().getInventory().countItem(Sinek.BLUEPRINT)==1 && f.pet().copier().sheet.isEmpty(),"sheet returned exactly once");h.succeed();
    }
    @GameTest(template="empty") public void unauthorizedPlayerCannotMoveConfirmDetachOrRecallAnotherCopier(GameTestHelper h) {
        var f=fixture(h);install(f,single(Blocks.BRICKS.defaultBlockState()),f.chest().east(5));var other=PortTestPlayer.owner(h);other.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),other);
        var origin=f.pet().copier().origin;for(String action:new String[]{"move","confirm","detach","rotate_right","call"})CopierPackets.apply(other,f.pet().getUUID(),action,"x,10");
        h.assertTrue(f.pet().copier().origin.equals(origin) && !f.pet().copier().confirmed && f.pet().copier().turns==0 && !f.pet().copier().sheet.isEmpty(),"all authoritative actions require the pet's actual owner");h.succeed();
    }
    @GameTest(template="empty") public void paletteRoundTripCountsAndAllFourRotationsPreserveStatesWithoutInventories(GameTestHelper h) {
        var f=fixture(h);var p=f.chest().east(4);var level=h.getLevel();level.setBlock(p,Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.WEST).setValue(StairBlock.HALF,Half.TOP),3);
        level.setBlock(p.east(),Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.DOUBLE),3);level.setBlock(p.south(),Blocks.CHEST.defaultBlockState(),3);((net.minecraft.world.Container)level.getBlockEntity(p.south())).setItem(0,new ItemStack(Items.DIAMOND,9));
        var bp=BlueprintData.capture(level,p,p.offset(1,0,1));var tag=bp.save();var restored=BlueprintData.load(tag);
        h.assertTrue(restored.cells.size()==3 && restored.materials.get(Items.OAK_SLAB)==2 && restored.materials.get(Items.OAK_STAIRS)==1 && restored.materials.get(Items.CHEST)==1,"exact bill of materials includes double slab cost");
        h.assertTrue(!tag.toString().contains("diamond") && !tag.toString().contains("Items"),"source chest inventory and block entity payload never enter blueprint");
        for(int turns=0;turns<4;turns++){var seen=new HashSet<BlockPos>();for(var c:bp.cells){var t=bp.transform(c,p.east(6),turns);h.assertTrue(seen.add(t.offset()),"rotation never folds two cells together");h.assertTrue(t.state().rotate(Rotation.values()[Math.floorMod(4-turns,4)]).equals(c.state()),"all block-state properties survive inverse rotation");}}
        h.succeed();
    }
    @GameTest(template="empty") public void doorBedAndDoubleSlabHaveCorrectAtomicMaterialCostsAndNativeWorldStates(GameTestHelper h) {
        var f=fixture(h);var level=h.getLevel();var base=f.chest().east(5);
        var lower=Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF,DoubleBlockHalf.LOWER).setValue(DoorBlock.FACING,Direction.EAST);
        var upper=lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER);var foot=Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH).setValue(BedBlock.PART,BedPart.FOOT);
        var bp=new BlueprintData(3,2,2,List.of(new BlueprintData.Cell(BlockPos.ZERO,lower),new BlueprintData.Cell(BlockPos.ZERO.above(),upper),new BlueprintData.Cell(new BlockPos(2,0,0),foot),new BlueprintData.Cell(new BlockPos(2,0,1),foot.setValue(BedBlock.PART,BedPart.HEAD))));
        h.assertTrue(bp.units.size()==2 && bp.materials.get(Items.OAK_DOOR)==1 && bp.materials.get(Items.RED_BED)==1,"doors and beds cost one item rather than one per half");
        f.pet().inventory().setItem(0,new ItemStack(Items.OAK_DOOR));f.pet().inventory().setItem(1,new ItemStack(Items.RED_BED));
        for(var u:bp.units){var cells=u.cells().stream().map(c->bp.transform(c,base,1)).toList();h.assertTrue(CopierWork.place(f.pet(),level,u,cells),"real grouped placement succeeds");for(var c:cells)h.assertTrue(level.getBlockState(c.offset()).equals(c.state()),"all rotated halves match the saved state");}
        h.assertTrue(f.pet().inventory().isEmpty(),"exactly one of each item is consumed");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=800) public void autonomousCopierApproachesAndBuildsBothRotatedDoorAndBedHalves(GameTestHelper h) {
        var f=fixture(h);var lower=Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING,Direction.EAST);var bed=Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING,Direction.SOUTH).setValue(BedBlock.PART,BedPart.FOOT);
        var bp=new BlueprintData(3,2,2,List.of(new BlueprintData.Cell(BlockPos.ZERO,lower),new BlueprintData.Cell(BlockPos.ZERO.above(),lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER)),new BlueprintData.Cell(new BlockPos(2,0,0),bed),new BlueprintData.Cell(new BlockPos(2,0,1),bed.setValue(BedBlock.PART,BedPart.HEAD))));
        var origin=f.chest().east(7);install(f,bp,origin);f.pet().copier().turns=1;f.pet().chest().setItem(0,new ItemStack(Items.OAK_DOOR));f.pet().chest().setItem(1,new ItemStack(Items.RED_BED));f.pet().copier().confirm(f.pet(),f.owner());
        h.succeedWhen(()-> {h.assertTrue(f.pet().builder().done,"autonomous multi-cell placement and return finish: "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));for(var cell:bp.cells){var c=bp.transform(cell,origin,1);h.assertTrue(h.getLevel().getBlockState(c.offset()).equals(c.state()),"every door / bed half has the rotated source state");}h.assertTrue(f.pet().copier().placed==4 && f.pet().isAlive() && h.getLevel().noCollision(f.pet(),f.pet().getBoundingBox()),"pet stays outside the whole two-cell placement footprint");});
    }
    @GameTest(template="empty",timeoutTicks=900) public void noConstructionBeforeConfirmThenPartialSupplyAndRefillBuildExactRotatedCopy(GameTestHelper h) {
        var f=fixture(h);var level=h.getLevel();var source=f.chest().east(3);var target=f.chest().east(8);
        level.setBlock(source,Blocks.STONE_BRICKS.defaultBlockState(),3);level.setBlock(source.east(),Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.DOUBLE),3);level.setBlock(source.south(),Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,Direction.EAST),3);
        ((net.minecraft.world.Container)level.getBlockEntity(source.south())).setItem(0,new ItemStack(Items.DIAMOND,9));
        var bp=BlueprintData.capture(level,source,source.offset(1,0,1));install(f,bp,target);f.pet().copier().turns=1;f.pet().chest().setItem(0,new ItemStack(Items.STONE_BRICKS,3));
        CopierWork.tick(f.pet(),level);h.assertTrue(level.getBlockState(target).isAir(),"installing and previewing do not build before confirmation");
        f.pet().copier().confirm(f.pet(),f.owner());
        h.runAtTickTime(100,()->{h.assertTrue(f.pet().copier().completed.cardinality()<3,"missing supplies keep job open");f.pet().chest().setItem(1,new ItemStack(Items.OAK_SLAB,5));f.pet().chest().setItem(2,new ItemStack(Items.CHEST,2));});
        h.succeedWhen(()->{h.assertTrue(f.pet().builder().done,"copy eventually completes with late supplied materials: "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));
            for(var c:bp.cells){var dest=bp.transform(c,target,1);h.assertTrue(level.getBlockState(dest.offset()).equals(dest.state()),"real structure matches rotated source state");if(dest.state().is(Blocks.CHEST))h.assertTrue(((net.minecraft.world.Container)level.getBlockEntity(dest.offset())).isEmpty(),"copied chest is empty rather than duplicating diamonds");}
            h.assertTrue(f.pet().copier().placed==3 && f.pet().workExperience()==3,"only actual new blocks award XP");
            h.assertTrue(BuilderGameTests.count(f.pet().inventory(),Items.STONE_BRICKS)+BuilderGameTests.count(f.pet().chest(),Items.STONE_BRICKS)==2 && BuilderGameTests.count(f.pet().inventory(),Items.OAK_SLAB)+BuilderGameTests.count(f.pet().chest(),Items.OAK_SLAB)==3,"normal and double-slab material costs remain exact");});
    }
    @GameTest(template="empty",timeoutTicks=500) public void occupiedSolidWaitsButSnowCanBeReplacedAfterConflictClears(GameTestHelper h) {
        var f=fixture(h);var p=f.chest().east(6);install(f,single(Blocks.BRICKS.defaultBlockState()),p);f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS,2));h.getLevel().setBlock(p,Blocks.DIAMOND_BLOCK.defaultBlockState(),3);f.pet().copier().confirm(f.pet(),f.owner());
        h.runAtTickTime(100,()->{h.assertTrue(h.getLevel().getBlockState(p).is(Blocks.DIAMOND_BLOCK) && f.pet().inventory().countItem(Items.BRICKS)==2 && !f.pet().builder().done,"conflicting structure never gets overwritten or consumes materials");h.getLevel().setBlock(p,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,7),3);});
        h.succeedWhen(()->h.assertTrue(f.pet().builder().done && h.getLevel().getBlockState(p).is(Blocks.BRICKS) && f.pet().copier().placed==1,"natural replaceable cover is replaced after obstruction is removed"));
    }
    @GameTest(template="empty",timeoutTicks=150) public void installedSheetJobAndRecallPersistWithoutDeletingCargoOrProgress(GameTestHelper h) {
        var f=fixture(h);
        var farChunk=new net.minecraft.world.level.ChunkPos(BlockPos.containing(f.pet().getX()+100,f.pet().getY(),f.pet().getZ()));
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {h.getLevel().getChunk(farChunk.x+dx,farChunk.z+dz);h.getLevel().setChunkForced(farChunk.x+dx,farChunk.z+dz,true);}
        h.runAfterDelay(45,()-> {install(f,single(Blocks.BRICKS.defaultBlockState()),f.chest().east(6));f.pet().copier().confirm(f.pet(),f.owner());f.pet().inventory().setItem(0,new ItemStack(Items.BRICKS,12));
        var tag=new CompoundTag();f.pet().addAdditionalSaveData(tag);var restored=Sinek.PET_TYPES.get(PetKind.COPIER).create(h.getLevel());restored.readAdditionalSaveData(tag);
        h.assertTrue(restored.copier().confirmed && restored.copier().blueprint.cells.size()==1 && restored.copier().sheet.getHoverName().getString().equals("Ev şeması") && restored.inventory().countItem(Items.BRICKS)==12,"save retains actual sheet, exact schema, confirmed job and inventory");
        f.pet().moveTo(f.pet().getX()+100,f.pet().getY(),f.pet().getZ(),0,0);PetRosterData.get(h.getLevel().getServer()).track(f.pet());var result=PetRosterData.get(h.getLevel().getServer()).summonBuilder(f.owner(),f.pet().getUUID());
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) h.getLevel().setChunkForced(farChunk.x+dx,farChunk.z+dz,false);
        h.assertTrue(result.success() && f.pet().distanceToSqr(f.owner())<16 && !f.pet().workEnabled() && f.pet().follows() && f.pet().copier().confirmed && f.pet().inventory().countItem(Items.BRICKS)==12,"P recall pauses and preserves copier state and all cargo: "+result+" distance="+f.pet().distanceToSqr(f.owner())+" confirmed="+f.pet().copier().confirmed+" cargo="+f.pet().inventory().countItem(Items.BRICKS));h.succeed();});
    }
    @GameTest(template="empty") public void malformedUnsupportedAndOversizedSchematicsCannotProduceFreeMaterials(GameTestHelper h) {
        boolean size=false,fluid=false,half=false,palette=false;
        try{new BlueprintData(33,1,1,List.of());}catch(IllegalArgumentException e){size=true;}
        try{single(Blocks.WATER.defaultBlockState());}catch(IllegalArgumentException e){fluid=true;}
        try{single(Blocks.OAK_DOOR.defaultBlockState());}catch(IllegalArgumentException e){half=true;}
        var bad=single(Blocks.STONE.defaultBlockState()).save();bad.putIntArray("Blocks",new int[]{0,0,0,900});
        try{BlueprintData.load(bad);}catch(IllegalArgumentException e){palette=true;}
        h.assertTrue(size && fluid && half && palette,"bounds, unsupported fluid, incomplete multi-block and bad palette are rejected server-side");h.succeed();
    }
}

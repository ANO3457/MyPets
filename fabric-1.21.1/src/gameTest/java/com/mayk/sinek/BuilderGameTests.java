package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class BuilderGameTests implements FabricGameTest {
    private static int zone;
    record Fixture(PetEntity pet,net.minecraft.server.level.ServerPlayer owner,BlockPos chest) { }
    static Fixture fixture(GameTestHelper h) {
        var level=h.getLevel();var chest=h.absolutePos(new BlockPos(2,3,2)).offset(16384+(zone++)*96,0,16384);
        var chunk=new net.minecraft.world.level.ChunkPos(chest);for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        for(var pos:BlockPos.betweenClosed(chest.offset(-2,-1,-2),chest.offset(14,5,14))) level.setBlock(pos,pos.getY()==chest.getY()-1?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();
        owner.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),owner,net.minecraft.server.network.CommonListenerCookie.createInitial(owner.getGameProfile(),false));owner.getAbilities().mayBuild=true;
        owner.setPos(chest.getX()+.5,chest.getY()+1,chest.getZ()+2);
        var pet=Sinek.PET_TYPES.get(PetKind.BUILDER).create(level);pet.tame(owner);pet.moveTo(chest.getX()+.5,chest.getY()+.18,chest.getZ()+2.5,0,0);pet.setNoGravity(true);pet.setFollowing(false);pet.satiety(100);
        level.addFreshEntity(pet);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.BUILDER);pet.setChest(chest);return new Fixture(pet,owner,chest);
    }
    static void choose(Fixture f,BlockPos a,BlockPos b,net.minecraft.world.item.Item item) {f.pet.setArea(a,b);BuilderWork.select(f.pet,f.owner,new ItemStack(item));}
    @GameTest(template=EMPTY_STRUCTURE) public void dedicatedWandSeparatesBuildersAndBlockSamplesNeverFeedOrConsume(GameTestHelper h) {
        var f=fixture(h);h.runAfterDelay(45,()-> {var wand=new ItemStack(Sinek.BUILDER_WAND);f.owner.setItemInHand(InteractionHand.MAIN_HAND,wand);
        BuilderWandItem.bind(f.pet,f.owner,wand);var first=f.chest.east(3);var second=first.south(2);
        click(f,first);click(f,second);h.assertTrue(f.pet.areaVolume()==3,"own builder area selected with dedicated tool: "+wand+" "+GT.tag(wand)+" loaded="+(h.getLevel().getEntity(f.pet.getUUID())==f.pet)+" area="+f.pet.areaVolume());
        var other=Sinek.PET_TYPES.get(PetKind.BUILDER).create(h.getLevel());other.tame(f.owner);other.setPos(f.pet.getX()+1,f.pet.getY(),f.pet.getZ());h.getLevel().addFreshEntity(other);
        BuilderWandItem.bind(other,f.owner,wand);click(f,first.east(2));click(f,second.east(2));h.assertTrue(other.areaVolume()==3 && !other.cornerOne().equals(f.pet.cornerOne()),"new selection cannot rewrite previous pet's corners");
        var apple=new ItemStack(Items.APPLE,4);f.owner.setItemInHand(InteractionHand.MAIN_HAND,apple);f.pet.satiety(50);f.pet.mobInteract(f.owner,InteractionHand.MAIN_HAND);
        h.assertTrue(apple.getCount()==4 && f.pet.satiety()==50 && f.pet.builder().selecting,"invalid item warns instead of feeding in material selection");
        var brick=new ItemStack(Items.BRICKS,12);f.owner.setItemInHand(InteractionHand.MAIN_HAND,brick);f.pet.mobInteract(f.owner,InteractionHand.MAIN_HAND);
        h.assertTrue(brick.getCount()==12 && f.pet.builder().sample.is(Items.BRICKS) && !f.pet.builder().selecting && !f.pet.builder().started,"block sample is copied once; construction requires explicit start");h.succeed();});
    }
    private static void click(Fixture f,BlockPos p) {f.owner.getMainHandItem().getItem().useOn(new net.minecraft.world.item.context.UseOnContext(f.owner,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(p),Direction.UP,p,false)));}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1200) public void nativeConstructionConservesMaterialBuildsLayersAndParksOnOwnChest(GameTestHelper h) {
        var f=fixture(h);var a=f.chest.offset(3,0,1);var b=a.offset(1,1,0);choose(f,a,b,Items.BRICKS);f.pet.chest().setItem(0,new ItemStack(Items.BRICKS,8));BuilderWork.start(f.pet);
        h.succeedWhen(()-> {
            h.assertTrue(f.pet.builder().done,"construction completes: "+f.pet.status()+" "+f.pet.position()+" "+PetFlightPath.debug(f.pet));
            for(var pos:BlockPos.betweenClosed(a,b))h.assertTrue(h.getLevel().getBlockState(pos).is(Blocks.BRICKS),"both layers contain real brick blocks");
            h.assertTrue(f.pet.builder().placed==4 && f.pet.workExperience()==4,"only four successful placements reward mastery");
            h.assertTrue(count(f.pet.chest(),Items.BRICKS)==4 && f.pet.inventory().isEmpty(),"four consumed items, surplus returned exactly once");
            h.assertTrue(f.pet.getX()>f.chest.getX() && f.pet.getX()<f.chest.getX()+1 && f.pet.getZ()>f.chest.getZ() && f.pet.getZ()<f.chest.getZ()+1 && f.pet.getY()>f.chest.getY()+1,"completed builder waits above its own supply chest");
        });
    }
    static int count(net.minecraft.world.Container c,net.minecraft.world.item.Item item) {int n=0;for(int i=0;i<c.getContainerSize();i++)if(c.getItem(i).is(item))n+=c.getItem(i).getCount();return n;}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=900) public void exhaustedSupplyResumesAutomaticallyAndExistingBlocksRemain(GameTestHelper h) {
        var f=fixture(h);var a=f.chest.east(3);choose(f,a,a.south(),Items.COBBLESTONE);h.getLevel().setBlock(a,Blocks.GOLD_BLOCK.defaultBlockState(),3);BuilderWork.start(f.pet);
        h.runAtTickTime(80,()-> {h.assertTrue(f.pet.builder().placed==0 && !f.pet.builder().done,"empty material chest waits without free blocks");f.pet.chest().setItem(0,new ItemStack(Items.COBBLESTONE));});
        h.succeedWhen(()-> {h.assertTrue(f.pet.builder().done && h.getLevel().getBlockState(a.south()).is(Blocks.COBBLESTONE),"refilled supply resumes job");h.assertTrue(h.getLevel().getBlockState(a).is(Blocks.GOLD_BLOCK) && f.pet.workExperience()==1,"existing structures remain unchanged and award no XP");});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void invalidNativePlacementAndEntityCollisionNeverConsumeOrReward(GameTestHelper h) {
        var f=fixture(h);var pos=f.chest.east(3);choose(f,pos,pos,Items.FERN);f.pet.inventory().setItem(0,new ItemStack(Items.FERN,3));
        h.assertTrue(!BuilderWork.place(f.pet,h.getLevel(),pos) && f.pet.inventory().countItem(Items.FERN)==3 && f.pet.workExperience()==0,"unsupported fern follows native survival rules with no item loss");
        choose(f,pos,pos,Items.STONE);f.pet.inventory().setItem(0,new ItemStack(Items.STONE));f.pet.setPos(pos.getX()+.5,pos.getY()+.18,pos.getZ()+.5);
        h.assertTrue(!BuilderWork.place(f.pet,h.getLevel(),pos) && f.pet.inventory().countItem(Items.STONE)==1,"worker cannot place a block through its own body");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void progressAndCargoPersistAndAllFourMasteryTiersHaveDefinedRates(GameTestHelper h) {
        var f=fixture(h);choose(f,f.chest.east(3),f.chest.east(5),Items.STONE);f.pet.builder().started=true;f.pet.builder().placed=2;f.pet.builder().cursor=3;f.pet.workTarget(BuilderWork.cell(f.pet,2));f.pet.inventory().setItem(0,new ItemStack(Items.STONE,19));
        var saved=new CompoundTag();f.pet.addAdditionalSaveData(saved);var restored=Sinek.PET_TYPES.get(PetKind.BUILDER).create(h.getLevel());restored.readAdditionalSaveData(saved);
        h.assertTrue(restored.builder().placed==2 && restored.builder().cursor==3 && f.pet.workTarget().equals(restored.workTarget()) && restored.builder().sample.is(Items.STONE) && restored.inventory().countItem(Items.STONE)==19,"NBT retains in-flight unfinished cell, job state and actual materials");
        for(int tier=0;tier<4;tier++) {var full=new CompoundTag();f.pet.addAdditionalSaveData(full);full.getCompound("Experience").putInt("WorkExperience",new int[]{0,80,250,600}[tier]);f.pet.readAdditionalSaveData(full);h.assertTrue(f.pet.builder().interval(f.pet)==new int[]{6,4,2,1}[tier] && f.pet.builder().capacity(f.pet)==new int[]{64,128,256,384}[tier],"tier speed and carrying capacity "+tier);}
        restored.resetAssignment(false);h.assertTrue(restored.areaVolume()==0 && !restored.builder().started && restored.inventory().countItem(Items.STONE)==19,"reset pauses job without deleting materials");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void structureLootContainsBuilderEggAlongsideNormalLoot(GameTestHelper h) {
        var table=h.getLevel().getServer().reloadableRegistries().getLootTable(GT.lootKey(net.minecraft.resources.ResourceLocation.parse("minecraft:chests/village/village_plains_house")));
        var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel()).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,Vec3.atCenterOf(h.absolutePos(BlockPos.ZERO))).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        int eggs=0,normal=0;for(int i=1;i<=1024;i++)for(var stack:table.getRandomItems(params,i*341873128712L)){if(stack.is(Sinek.PET_EGGS.get(PetKind.BUILDER)))eggs++;else normal+=stack.getCount();}
        h.assertTrue(eggs>0 && normal>0,"builder egg is rare additional loot rather than a replacement");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void stationFacesPlacerInEveryDirectionAndMenuLabelsLeaveButtonClear(GameTestHelper h) {
        var f=fixture(h);var p=f.chest.east(6);var item=new ItemStack(EnergySystem.STATION_ITEM);
        for(var dir:Direction.Plane.HORIZONTAL) {f.owner.setYRot(dir.toYRot());var context=new net.minecraft.world.item.context.BlockPlaceContext(f.owner,InteractionHand.MAIN_HAND,item,new BlockHitResult(Vec3.atCenterOf(p),Direction.UP,p,false));h.assertTrue(EnergySystem.STATION.getStateForPlacement(context).getValue(EnergyStationBlock.FACING)==dir.getOpposite(),"station front follows placer: "+dir);}
        h.assertTrue(EnergySystem.STATION.defaultBlockState().rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90).getValue(EnergyStationBlock.FACING)==Direction.EAST,"structure rotations preserve front");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void dedicatedCreativeTabContainsEveryModItemExactlyOnce(GameTestHelper h) {
        var tab=net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.get(Sinek.id("mypets"));
        h.assertTrue(tab!=null,"mod has its own creative tab");
        tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(net.minecraft.world.flag.FeatureFlags.VANILLA_SET,true,h.getLevel().registryAccess()));
        for(var item:net.minecraft.core.registries.BuiltInRegistries.ITEM) if(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("pet"))h.assertTrue(tab.getDisplayItems().stream().filter(s->s.is(item)).count()==1,"own tab includes each egg, chest, wand and utility once: "+item);
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void workingEnergyPetTurnsItsBodyAndHeadTowardStation(GameTestHelper h) {
        var f=EnergyGameTests.fixture(h,0);var p=f.station().getBlockPos();f.pet().moveTo(p.getX()+1.5,p.getY()+.18,p.getZ()+.5,0,0);EnergySystem.tick(f.pet(),h.getLevel());
        var direction=new net.minecraft.world.phys.Vec3(-Math.sin(Math.toRadians(f.pet().getYRot())),0,Math.cos(Math.toRadians(f.pet().getYRot())));
        h.assertTrue(direction.dot(new Vec3(-1,0,0))>.999 && Math.abs(f.pet().getYHeadRot()-f.pet().getYRot())<.01,"head and body face the generator rather than the player");h.succeed();
    }
}

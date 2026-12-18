package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class StoneGeneratorGameTests {
    private static int zone;
    record Fixture(PetEntity pet,net.minecraft.server.level.ServerPlayer owner,BlockPos chest,BlockPos target) { }
    static Fixture fixture(GameTestHelper h) {
        var level=h.getLevel();var chest=h.absolutePos(new BlockPos(2,3,2)).offset(65536+(zone++)*128,0,65536);
        var c=PetCompat.chunk(chest);for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){level.getChunk(c.x()+x,c.z()+z);level.setChunkForced(c.x()+x,c.z()+z,true);}
        for(var p:BlockPos.betweenClosed(chest.offset(-3,-2,-4),chest.offset(18,5,10)))level.setBlock(p,p.getY()<=chest.getY()-1?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        var owner=h.makeMockServerPlayerInLevel();owner.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),owner,net.minecraft.server.network.CommonListenerCookie.createInitial(owner.getGameProfile(),false));owner.getAbilities().instabuild=false;owner.getAbilities().mayBuild=true;owner.snapTo(chest.getX()+.5,chest.getY()+.18,chest.getZ()+3.5,0,0);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.MINER);
        var pet=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);pet.satiety(100);pet.snapTo(chest.getX()+8.5,chest.getY()+1.18,chest.getZ()+3.5,0,0);level.addFreshEntity(pet);pet.setChest(chest);
        return new Fixture(pet,owner,chest,chest.east(8));
    }
    static void enable(Fixture f) {
        var apples=new ItemStack(Items.GOLDEN_APPLE,5);f.owner().setItemInHand(InteractionHand.MAIN_HAND,apples);for(int i=0;i<5;i++)f.pet().mobInteract(f.owner(),InteractionHand.MAIN_HAND);
        f.pet().generator().toggle(f.pet());f.pet().setArea(f.target(),f.target());f.pet().setFollowing(false);f.pet().setWorkEnabled(true);
    }
    static void machine(Fixture f,net.minecraft.server.level.ServerLevel level) {
        var p=f.target();
        for(int x=-3;x<=2;x++)for(int z:new int[]{-1,1})for(int y=0;y<2;y++)level.setBlock(p.offset(x,y,z),Blocks.STONE_BRICKS.defaultBlockState(),3);
        for(int y=0;y<2;y++){level.setBlock(p.offset(-3,y,0),Blocks.STONE_BRICKS.defaultBlockState(),3);level.setBlock(p.offset(2,y,0),Blocks.STONE_BRICKS.defaultBlockState(),3);}
        level.setBlock(p.west().below(),Blocks.AIR.defaultBlockState(),3);
        level.setBlock(p.west(2),Blocks.WATER.defaultBlockState(),3);level.setBlock(p.east(),Blocks.LAVA.defaultBlockState(),3);
    }
    @GameTest(skyAccess=true,maxTicks=100) public void fiveNormalApplesUnlockExactlyOnceAndPersistWithoutAutoSwitching(GameTestHelper h) {
        var f=fixture(h);var pet=f.pet();h.assertTrue(!pet.generator().toggle(pet),"locked mode cannot be enabled through its server action");
        var enchanted=new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);f.owner().setItemInHand(InteractionHand.MAIN_HAND,enchanted);pet.mobInteract(f.owner(),InteractionHand.MAIN_HAND);h.assertTrue(pet.generator().apples==0,"enchanted apples are not the five normal apple requirement");
        var apples=new ItemStack(Items.GOLDEN_APPLE,6);f.owner().setItemInHand(InteractionHand.MAIN_HAND,apples);
        for(int i=1;i<=5;i++){pet.mobInteract(f.owner(),InteractionHand.MAIN_HAND);h.assertTrue(pet.generator().apples==i && apples.getCount()==6-i,"one direct feeding consumes one apple and advances one step");}
        h.assertTrue(pet.generator().unlocked() && !pet.stoneGenerator(),"unlock is permanent but switching mode is explicit");
        pet.generator().toggle(pet);var tag=new CompoundTag();GT.saveAdditional(pet,tag);var restored=Sinek.PET_TYPES.get(PetKind.MINER).create(h.getLevel(),net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);GT.readAdditional(restored,tag);
        h.assertTrue(restored.generator().unlocked() && restored.generator().apples==5 && restored.stoneGenerator(),"saved miner retains unlock and visual mode");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=150) public void modeKeepsChestInventoryAndFoodAndUsesOnlySelectedGeneratorHeight(GameTestHelper h) {
        var f=fixture(h);var pet=f.pet();pet.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));pet.chest().setItem(0,new ItemStack(Items.COBBLESTONE,23));pet.setFoodBasket(f.chest().south(4));
        enable(f);h.assertTrue(pet.areaVolume()==1 && pet.cornerOne().getY()==f.target().getY(),"stone mode does not expand selection down to world bottom");
        h.assertTrue(pet.inventory().countItem(Items.DIAMOND)==7 && pet.chest().countItem(Items.COBBLESTONE)==23 && pet.foodBasketPos().equals(f.chest().south(4)),"switching mode keeps all goods and chest / food assignments");
        h.assertTrue(((WorkChestBlockEntity)h.getLevel().getBlockEntity(f.chest())).stoneGenerator(),"assigned chest receives generator appearance");
        var tag=((WorkChestBlockEntity)h.getLevel().getBlockEntity(f.chest())).getUpdateTag(GT.access());h.assertTrue(tag.getBooleanOr("StoneGenerator", false),"chest appearance is synchronized and persisted");
        pet.generator().toggle(pet);h.assertTrue(!pet.stoneGenerator() && !((WorkChestBlockEntity)h.getLevel().getBlockEntity(f.chest())).stoneGenerator() && pet.areaVolume()==0 && pet.chest().countItem(Items.COBBLESTONE)==23,"normal mining and original chest appearance return without deleting items");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=1100) public void realWaterLavaMachineRegeneratesRepeatedlyAndMinerCollectsWithoutEnteringLava(GameTestHelper h) {
        var f=fixture(h);enable(f);machine(f,h.getLevel());long[] collected={0};
        h.onEachTick(()-> {
            h.assertTrue(f.pet().isAlive() && !f.pet().isInLava(),"miner remains outside lava while taking regenerated stone");
            if(f.pet().generator().collected>collected[0]) {
                h.assertTrue(f.pet().position().distanceToSqr(Vec3.atCenterOf(f.target()))<=StoneGeneratorWork.MAX_REACH*StoneGeneratorWork.MAX_REACH,"every real harvest happens within the shorter reach");
                h.assertTrue(f.pet().isSwinging(),"every real harvest sends the native pickaxe swing to clients");
                collected[0]=f.pet().generator().collected;
            }
        });
        h.succeedWhen(()-> {
            h.assertTrue(f.pet().generator().collected>=8 && f.pet().chest().countItem(Items.COBBLESTONE)>=4,"real flowing fluids regenerate stone repeatedly, then it is delivered: "+f.pet().generator().collected+" "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));
            h.assertTrue(h.getLevel().getFluidState(f.target().east()).is(net.minecraft.tags.FluidTags.LAVA) && h.getLevel().getFluidState(f.target().east()).isSource() && h.getLevel().getFluidState(f.target().west(2)).isSource(),"lava and water source blocks are never mined");
            h.assertTrue(h.getLevel().getBlockState(f.target().north()).is(Blocks.STONE_BRICKS),"machine housing is never dug for a route");
        });
    }
    @GameTest(skyAccess=true,maxTicks=700) public void fullGeneratorChestWaitsAndUnloadsAfterRoomOpensWithoutLoss(GameTestHelper h) {
        var f=fixture(h);enable(f);f.pet().inventory().setItem(0,new ItemStack(Items.COBBLESTONE,64));
        for(int i=0;i<f.pet().chest().getContainerSize();i++)f.pet().chest().setItem(i,new ItemStack(Items.DIRT,64));
        h.runAtTickTime(100,()-> {h.assertTrue(f.pet().inventory().countItem(Items.COBBLESTONE)==64 && f.pet().chest().countItem(Items.COBBLESTONE)==0,"full storage does not destroy or duplicate cargo");f.pet().chest().setItem(0,ItemStack.EMPTY);});
        h.succeedWhen(()->h.assertTrue(f.pet().inventory().countItem(Items.COBBLESTONE)==0 && f.pet().chest().countItem(Items.COBBLESTONE)==64,"unloads once after room is available: "+f.pet().status()));
    }
    @GameTest(skyAccess=true,maxTicks=100) public void lavaAdjacencyDoesNotVetoReachableStoneButLavaAndMachineBlocksAreExcluded(GameTestHelper h) {
        var f=fixture(h);enable(f);var p=f.target();h.getLevel().setBlock(p,Blocks.COBBLESTONE.defaultBlockState(),3);h.getLevel().setBlock(p.east(),Blocks.LAVA.defaultBlockState(),3);h.getLevel().setBlock(p.west(),Blocks.WATER.defaultBlockState(),3);
        h.assertTrue(StoneGeneratorWork.candidate(h.getLevel(),p) && StoneGeneratorWork.inReach(f.pet(),h.getLevel(),new Vec3(p.getX()+.5,p.getY()+1.18,p.getZ()+2.2),p),"solid cobblestone next to lava remains a legal nearby target");
        h.assertTrue(!StoneGeneratorWork.candidate(h.getLevel(),p.east()) && !StoneGeneratorWork.candidate(h.getLevel(),p.east().below()),"lava and the tagged stone floor under its source are never harvest targets");h.getLevel().setBlock(p,Blocks.OBSIDIAN.defaultBlockState(),3);h.assertTrue(!StoneGeneratorWork.candidate(h.getLevel(),p),"mode does not dismantle obsidian or other machine structure");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=700) public void oldRemoteReachMustApproachBeforeBreakingAndSwinging(GameTestHelper h) {
        var f=fixture(h);enable(f);var p=f.target();var level=h.getLevel();
        level.setBlock(p,Blocks.COBBLESTONE.defaultBlockState(),3);level.setBlock(p.east(),Blocks.LAVA.defaultBlockState(),3);level.setBlock(p.west(),Blocks.WATER.defaultBlockState(),3);
        var near=new Vec3(p.getX()+.5,p.getY()+.5,p.getZ()+2.74);
        var far=new Vec3(p.getX()+.5,p.getY()+.5,p.getZ()+2.76);
        h.assertTrue(StoneGeneratorWork.inReach(f.pet(),level,near,p) && !StoneGeneratorWork.inReach(f.pet(),level,far,p),"2.25-block reach boundary is enforced with real body and ray clearance");
        f.pet().snapTo(p.getX()+.5,p.getY()+1.18,p.getZ()+3.5,0,0);
        h.assertTrue(!StoneGeneratorWork.inReach(f.pet(),level,f.pet().position(),p),"former 3.75-block working position is now too far away");
        StoneGeneratorWork.tick(f.pet(),level);
        h.assertTrue(f.pet().generator().collected==0 && !f.pet().isSwinging(),"approaching the machine cannot remotely mine or swing");
        h.succeedWhen(()-> {
            h.assertTrue(f.pet().generator().collected>0,"pet approaches and mines from a dry nearby point: "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));
            h.assertTrue(!f.pet().isInLava(),"close approach remains outside lava");
            f.pet().setWorkEnabled(false);
        });
    }
    @GameTest(skyAccess=true,maxTicks=170) public void generatorDoubleChestKeepsBothInventoriesAndSharesAppearanceWithNormalMiner(GameTestHelper h) {
        var f=fixture(h);enable(f);f.pet().setWorkEnabled(false);f.pet().chest().setItem(0,new ItemStack(Items.DIAMOND,7));
        var facing=h.getLevel().getBlockState(f.chest()).getValue(WorkChestBlock.FACING);var partner=f.chest().relative(facing.getClockWise());h.getLevel().setBlock(partner,Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING,facing),3);((net.minecraft.world.Container)h.getLevel().getBlockEntity(partner)).setItem(0,new ItemStack(Items.IRON_INGOT,11));
        h.runAfterDelay(60,()-> {h.assertTrue(f.pet().chest().getContainerSize()==54 && f.pet().chest().countItem(Items.DIAMOND)==7 && f.pet().chest().countItem(Items.IRON_INGOT)==11,"normal neighboring chest joins generator chest with both inventories intact");h.assertTrue(((WorkChestBlockEntity)h.getLevel().getBlockEntity(partner)).stoneGenerator(),"second half receives special appearance");
            var normal=Sinek.PET_TYPES.get(PetKind.MINER).create(h.getLevel(),net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);normal.tame(f.owner());normal.setChest(f.chest());h.getLevel().addFreshEntity(normal);ChestMastery.sync(normal);
            h.assertTrue(((WorkChestBlockEntity)h.getLevel().getBlockEntity(f.chest())).stoneGenerator() && ((WorkChestBlockEntity)h.getLevel().getBlockEntity(partner)).stoneGenerator(),"a normal miner sharing the chest does not flicker its generator skin off");h.succeed();});
    }
}

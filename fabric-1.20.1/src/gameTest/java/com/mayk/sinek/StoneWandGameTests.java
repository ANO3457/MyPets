package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
/** Stone-generator miner: one Area Staff click on the machine selects every real output nearby. */
public class StoneWandGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE) public void oneWandClickSelectsGeneratorOutputsAndFallsBackToTwoCorners(GameTestHelper h) {
        var level=h.getLevel();var p=h.absolutePos(new BlockPos(2,2,2));
        for(int x=-2;x<=2;x++)for(int z=-1;z<=2;z++){level.setBlock(p.offset(x,-1,z),Blocks.STONE.defaultBlockState(),3);level.setBlock(p.offset(x,0,z),Blocks.STONE_BRICKS.defaultBlockState(),3);}
        for(int z=0;z<=1;z++){level.setBlock(p.offset(-1,0,z),Blocks.LAVA.defaultBlockState(),3);level.setBlock(p.offset(1,0,z),Blocks.WATER.defaultBlockState(),3);level.setBlock(p.offset(0,0,z),Blocks.COBBLESTONE.defaultBlockState(),3);}
        var owner=h.makeMockServerPlayerInLevel();owner.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),owner);owner.getAbilities().instabuild=false;
        var pet=Sinek.PET_TYPES.get(PetKind.MINER).create(level);pet.tame(owner);pet.setFollowing(false);pet.moveTo(p.getX()+4.5,p.getY()+1,p.getZ()-2.5,0,0);level.addFreshEntity(pet);
        var apples=new ItemStack(Items.GOLDEN_APPLE,5);for(int i=0;i<5;i++)pet.generator().feed(pet,owner,apples);
        h.assertTrue(pet.generator().toggle(pet) && pet.stoneGenerator(),"five golden apples unlock stone mode");
        var wand=new ItemStack(Sinek.PET_WAND);owner.setItemInHand(InteractionHand.MAIN_HAND,wand);PetWandItem.bind(pet,owner,wand);
        click(owner,p);
        h.assertTrue(pet.areaVolume()==2 && pet.inArea(p) && pet.inArea(p.south()),"one click on the machine selects both outputs: "+pet.cornerOne()+" "+pet.cornerTwo());
        h.assertTrue(StoneGeneratorWork.outputCount(pet)==2,"generator screen counts two outputs");
        var screen=new CompoundTag();pet.generator().screen(pet,screen);h.assertTrue(screen.getInt("GeneratorOutputs")==2,"screen data carries the output count");
        var far=p.offset(6,0,6);click(owner,far);
        h.assertTrue(pet.areaVolume()==2 && pet.inArea(p),"a click away from any output starts the old two-corner choice and keeps the area");
        click(owner,far.offset(1,0,1));
        h.assertTrue(pet.areaVolume()==4 && pet.inArea(far) && pet.inArea(far.offset(1,0,1)),"the second corner still finishes a normal two-corner area");
        h.succeed();
    }
    private static void click(net.minecraft.world.entity.player.Player owner,BlockPos p) {
        owner.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(owner,InteractionHand.MAIN_HAND,new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(p),net.minecraft.core.Direction.UP,p,false)));
    }
}
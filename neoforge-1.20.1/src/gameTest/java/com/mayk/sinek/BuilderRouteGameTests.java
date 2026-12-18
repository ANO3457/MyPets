package com.mayk.sinek;

import java.util.ArrayList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class BuilderRouteGameTests {
    @GameTest(template="empty",timeoutTicks=2600) public void twoBuildersFindSoleBentLowPassageFetchFoodAndReturnToSeparateChests(GameTestHelper h) {
        bentPassage(h,PetKind.BUILDER);
    }
    static void bentPassage(GameTestHelper h,PetKind kind) {
        var level=h.getLevel();var base=new BlockPos(kind==PetKind.COPIER?464896:463872,-40,463872);var c=new net.minecraft.world.level.ChunkPos(base);
        for(int x=-1;x<=2;x++)for(int z=-1;z<=2;z++){level.getChunk(c.x+x,c.z+z);level.setChunkForced(c.x+x,c.z+z,true);}
        for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(24,2,21))) {
            boolean shell=p.getY()==base.getY()-1 || p.getY()==base.getY()+2 || p.getX()==base.getX()-1 || p.getX()==base.getX()+24 || p.getZ()==base.getZ()-1 || p.getZ()==base.getZ()+21;
            boolean partition=p.getX()>=base.getX()+10 && p.getX()<=base.getX()+12 && p.getZ()!=base.getZ()+18;
            level.setBlock(p,shell || partition?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        }
        var gate=base.offset(11,0,18);level.setBlock(gate,Blocks.CHERRY_TRAPDOOR.defaultBlockState(),3);level.setBlock(gate.east(),Blocks.WHITE_CARPET.defaultBlockState(),3);
        level.setBlock(gate.above(),Blocks.STONE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SLAB_TYPE,net.minecraft.world.level.block.state.properties.SlabType.TOP),3);
        level.setBlock(gate.west().north(),Blocks.STONE_BRICK_WALL.defaultBlockState(),3);level.setBlock(gate.east().south(),Blocks.OAK_FENCE.defaultBlockState(),3);
        level.setBlock(gate.west(2).north().above(),Blocks.LANTERN.defaultBlockState(),3);
        var owner=PortTestPlayer.owner(h);owner.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),owner);owner.setPos(base.getX()+5,base.getY(),base.getZ()+6);
        var pets=new ArrayList<PetEntity>();var chests=new ArrayList<BlockPos>();var targets=new ArrayList<BlockPos>();boolean[] crossed={false,false},fed={false,false};
        var basket=base.offset(3,0,10);level.setBlock(basket,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,basket,owner.getUUID(),ChestRole.FOOD);
        WorkChestAccess.at(level,basket).setItem(0,new ItemStack(Items.APPLE,64));
        for(int i=0;i<2;i++) {
            var chest=base.offset(3,0,3+i*3);level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),kind==PetKind.COPIER?ChestRole.COPIER:ChestRole.BUILDER);
            var target=base.offset(20,0,3+i*3);targets.add(target);chests.add(chest);
            var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setNoAi(false);pet.moveTo(base.getX()+20.5,base.getY()+.18,base.getZ()+3.5+i*3,0,0);pet.setNoGravity(true);level.addFreshEntity(pet);pet.setChest(chest);pet.setFoodBasket(basket);
            if(kind==PetKind.COPIER){var f=new CopierGameTests.Fixture(pet,owner,chest);CopierGameTests.install(f,new BlueprintData(2,1,1,java.util.List.of(new BlueprintData.Cell(BlockPos.ZERO,Blocks.BRICKS.defaultBlockState()),new BlueprintData.Cell(new BlockPos(1,0,0),Blocks.BRICKS.defaultBlockState()))),target);pet.copier().confirm(pet,owner);}
            else {pet.setArea(target,target.east());BuilderWork.select(pet,owner,new ItemStack(Items.BRICKS));BuilderWork.start(pet);}
            pet.chest().setItem(0,new ItemStack(Items.BRICKS,4));pet.satiety(0);PetWorkChunks.track(pet);pets.add(pet);
        }
        int[] elapsed={0},searchWait={0};h.onEachTick(()->{elapsed[0]++;for(var pet:pets)if(PetFlightPath.debug(pet).contains("search=start="))searchWait[0]++;});
        h.succeedWhen(()-> {
            boolean done=true;
            for(int i=0;i<2;i++) {var pet=pets.get(i);h.assertTrue(pet.isAlive(),"builder survives partial obstacles and opposing traffic");crossed[i]|=pet.getZ()>base.getZ()+16;fed[i]|=pet.satiety()>50;
                var chest=chests.get(i);done&=pet.builder().done && pet.inventory().isEmpty() && pet.position().distanceToSqr(PetFlightPath.anchor(pet,level,chest.above()))<.1;
            }
            h.assertTrue(done,"both live builders must finish and return: "+pets.stream().map(p->p.status()+" "+p.position()+" "+PetFlightPath.debug(p)).toList());
            System.out.println("BENT PASSAGE "+kind+" elapsed="+elapsed[0]+" search-wait-pet-ticks="+searchWait[0]);
            for(int i=0;i<2;i++){var pet=pets.get(i);h.assertTrue(crossed[i] && fed[i] && level.getBlockState(targets.get(i)).is(Blocks.BRICKS) && level.getBlockState(targets.get(i).east()).is(Blocks.BRICKS) && pet.chest().countItem(Items.BRICKS)==2,"unique route, food, placement and own chest are all real and material conserving");pet.setWorkEnabled(false);pet.discard();}h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=600) public void builderRefusesToSealItsOnlyExit(GameTestHelper h) {
        var f=BuilderGameTests.fixture(h);var level=h.getLevel();var base=f.chest().east(6);
        for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(4,2,1)))level.setBlock(p,p.getX()==base.getX()-1 || p.getY()!=base.getY() || p.getZ()!=base.getZ()?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        // The only open end of this one-cell high tube faces the material chest.
        var exit=base.east(4);level.setBlock(exit,Blocks.AIR.defaultBlockState(),3);
        var chest=exit.east();level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,f.owner().getUUID(),ChestRole.BUILDER);f.pet().setChest(chest);
        var pet=f.pet();pet.moveTo(base.getX()+2.5,base.getY()+.18,base.getZ()+.5,0,0);pet.setArea(exit,exit);BuilderWork.select(pet,f.owner(),new ItemStack(Items.STONE));pet.inventory().setItem(0,new ItemStack(Items.STONE));BuilderWork.start(pet);
        h.runAtTickTime(200,()-> {h.assertTrue(level.getBlockState(exit).isAir() && pet.inventory().countItem(Items.STONE)==1 && !pet.builder().done,"pet defers a cell that would close its only path to the chest");h.succeed();});
    }
}


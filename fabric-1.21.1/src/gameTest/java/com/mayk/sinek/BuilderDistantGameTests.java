package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** A real distant round trip beyond the previous 192-block path bound, with no players. */
public class BuilderDistantGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=6500) public void playerlessBuilderSupplies208BlocksAwayThroughTwoOppositeLowEntrancesAndReturns(GameTestHelper h) {
        var level=h.getLevel();var base=new BlockPos(1015808,-40,1015808);var initial=new net.minecraft.world.level.ChunkPos(base);
        PetEntity[] live={null};long[] start={0};boolean[] released={false},east={false},west={false},fed={false};
        h.onEachTick(()-> {
            if(!released[0])level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,initial,3,1182);
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-2,-1,-3),base.offset(214,1,3))) {
                    int x=p.getX()-base.getX(),z=p.getZ()-base.getZ(),y=p.getY()-base.getY();
                    boolean shell=y==-1 || y==1 || z==-3 || z==3 || x==-2 || x==214;
                    boolean barrier=(x==80 && z!=2) || (x==150 && z!=-2);
                    level.setBlock(p,shell || barrier?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
                }
                var owner=h.makeMockServerPlayerInLevel();owner.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),owner,net.minecraft.server.network.CommonListenerCookie.createInitial(owner.getGameProfile(),false));
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.BUILDER);
                // Safe headroom above the depot; the long route itself stays one block high.
                for(var p:BlockPos.betweenClosed(base.offset(-1,1,-2),base.offset(3,3,2)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var food=base.offset(5,0,1);level.setBlock(food,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,food,owner.getUUID(),ChestRole.FOOD);WorkChestAccess.at(level,food).setItem(0,new ItemStack(Items.APPLE,64));
                var pet=Sinek.PET_TYPES.get(PetKind.BUILDER).create(level);pet.tame(owner);pet.setFollowing(false);pet.moveTo(base.getX()+2.5,base.getY()+.18,base.getZ()+.5,0,0);level.addFreshEntity(pet);pet.setChest(base);pet.setFoodBasket(food);
                var target=base.east(208);pet.setArea(target,target);BuilderWork.select(pet,owner,new ItemStack(Items.BRICKS));pet.chest().setItem(0,new ItemStack(Items.BRICKS,2));pet.satiety(0);BuilderWork.start(pet);PetWorkChunks.track(pet);live[0]=pet;start[0]=level.getGameTime();
                level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);return;
            }
            var pet=live[0];long age=level.getGameTime()-start[0];h.assertTrue(TestPlayers.none(h,level),"actual zero players for the entire long trip");
            if(age>=60 && !released[0]) {released[0]=true;level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,initial,3,1182);}
            fed[0]|=pet.satiety()>20;east[0]|=pet.getX()>base.getX()+80 && pet.getZ()>base.getZ()+1;west[0]|=pet.getX()>base.getX()+150 && pet.getZ()<base.getZ();
            if(pet.builder().done && pet.position().distanceToSqr(PetFlightPath.anchor(pet,level,base.above()))<.1) {
                h.assertTrue(age>300 && released[0] && fed[0] && east[0] && west[0],"worker tickets, food and both opposite sole entrances used beyond the empty-server sleep cutoff");
                h.assertTrue(level.getBlockState(base.east(208)).is(Blocks.BRICKS) && pet.chest().countItem(Items.BRICKS)==1 && pet.inventory().isEmpty() && pet.isAlive(),"208-block supply, placement and return preserve every remaining item");pet.setWorkEnabled(false);pet.discard();h.succeed();
            }
            if(age==6200)h.assertTrue(false,"distant builder stalled: "+pet.status()+" "+pet.position()+" "+PetFlightPath.debug(pet));
        });
    }
}

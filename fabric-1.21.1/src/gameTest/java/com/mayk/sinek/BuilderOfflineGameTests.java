package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Run separately so zero players and ticket expiry are genuine server conditions. */
public class BuilderOfflineGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1700) public void emptyServerBuilderWakesAfterLateFoodAndMaterialRefillWithoutForceLoad(GameTestHelper h) {
        var level=h.getLevel();var base=new BlockPos(845824,-40,845824);var chunk=new net.minecraft.world.level.ChunkPos(base);
        PetEntity[] live={null};long[] start={0};boolean[] released={false},filled={false};
        h.onEachTick(()-> {
            if(!released[0])level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,chunk,3,1180);
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-2,-1,-2),base.offset(22,3,6)))level.setBlock(p,p.getY()==base.getY()-1?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
                var owner=h.makeMockServerPlayerInLevel();owner.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),owner,net.minecraft.server.network.CommonListenerCookie.createInitial(owner.getGameProfile(),false));
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.BUILDER);
                var basket=base.east(18);level.setBlock(basket,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,basket,owner.getUUID(),ChestRole.FOOD);
                var pet=Sinek.PET_TYPES.get(PetKind.BUILDER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setNoAi(false);pet.moveTo(base.getX()+.5,base.getY()+1.18,base.getZ()+.5,0,0);level.addFreshEntity(pet);pet.setChest(base);pet.setFoodBasket(basket);pet.setArea(base.offset(6,0,2),base.offset(9,0,2));BuilderWork.select(pet,owner,new ItemStack(Items.BRICKS));pet.satiety(0);BuilderWork.start(pet);PetWorkChunks.track(pet);live[0]=pet;start[0]=level.getGameTime();
                level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);return;
            }
            long age=level.getGameTime()-start[0];var pet=live[0];h.assertTrue(TestPlayers.none(h,level),"no player keeps the dimension active");
            if(age>=60 && !released[0]) {released[0]=true;level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,chunk,3,1180);}
            if(age>=650 && !filled[0]) {filled[0]=true;h.assertTrue(level.isPositionEntityTicking(base) && pet.builder().placed==0,"worker and empty food wait remain active past 300 playerless ticks");pet.chest().setItem(0,new ItemStack(Items.BRICKS,4));WorkChestAccess.at(level,pet.foodBasketPos()).setItem(0,new ItemStack(Items.APPLE,64));}
            if(filled[0] && pet.builder().done && pet.position().distanceToSqr(PetFlightPath.anchor(pet,level,base.above()))<.1) {
                h.assertTrue(pet.builder().placed==4 && pet.satiety()>20 && pet.chest().isEmpty() && pet.inventory().isEmpty(),"offline food pickup, late refill, construction and return complete with exact materials");pet.setWorkEnabled(false);pet.discard();h.succeed();
            }
            if(age==1550)h.assertTrue(false,"offline builder stalled: "+pet.status()+" "+pet.position()+" "+PetFlightPath.debug(pet));
        });
    }
}

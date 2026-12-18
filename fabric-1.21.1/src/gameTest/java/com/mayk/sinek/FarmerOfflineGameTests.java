package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;

/** Run alone: no owner, player, keeper or permanent force-load keeps these workers awake. */
public class FarmerOfflineGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800) public void offlineFarmerHarvestsLateCropAndReleasesJob(GameTestHelper h) {run(h,0,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2200) public void offlineEmptyFoodBasketRefillsAndFarmerResumes(GameTestHelper h) {run(h,1,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2200) public void offlineFarmerHarvestsBesideRealAE2Blocks(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("ae2")){h.succeed();return;}run(h,2,false);}
    private static void run(GameTestHelper h,int zone,boolean hungry) {
        var level=h.getLevel();var base=new BlockPos(753664+zone*512,-40,753664);var chunk=new ChunkPos(base);
        PetEntity[] live={null};long[] start={0};boolean[] released={false},planted={false},filled={false};
        h.onEachTick(()-> {
            if(!released[0])level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,chunk,3,4020+zone);
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-2,-1,-2),base.offset(24,4,5)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var owner=h.makeMockServerPlayerInLevel();level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);
                WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.FARMER);
                var meal=base.east(22);level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,owner.getUUID(),ChestRole.FOOD);
                var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                pet.setChest(base);pet.setFoodBasket(meal);pet.setArea(base.offset(5,0,1),base.offset(12,2,3));
                pet.setPos(base.getX()+8.5,base.getY()+1.1,base.getZ()+2.5);pet.satiety(hungry?0:100);
                if(zone==2) {
                    var id=net.minecraft.resources.ResourceLocation.parse("ae2:growth_accelerator");
                    h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id),"real AE2 present for offline farm");
                    for(int x:new int[]{6,9})level.setBlock(base.offset(x,1,2),net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id).defaultBlockState(),3);
                }
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;start[0]=level.getGameTime();
                level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);return;
            }
            var pet=live[0];long age=level.getGameTime()-start[0];
            h.assertTrue(TestPlayers.none(h,level),"dimension has zero players");
            if(age>=60 && !released[0]) {
                level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,chunk,3,4020+zone);released[0]=true;
            }
            if(age>=120)h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())>0 && level.isPositionEntityTicking(pet.blockPosition()),"offline worker retains its own bounded entity-ticking leases");
            if(age>=440 && !planted[0]) {
                for(int x=5;x<=12;x++) {
                    var ground=base.offset(x,0,2);level.setBlock(ground,Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7),2);
                    if(level.getBlockState(ground.above()).isAir())level.setBlock(ground.above(),Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),2);
                }
                planted[0]=true;
            }
            if(hungry && age>=440 && age<520)h.assertTrue(pet.satiety()==0 && pet.workEvents()==0,"empty basket pauses work without fabricating food");
            if(hungry && age>=520 && !filled[0]) {
                WorkChestAccess.at(level,base.east(22)).setItem(0,new ItemStack(Items.APPLE,64));filled[0]=true;
            }
            if(pet.chest()!=null && planted[0] && pet.chest().countItem(Items.WHEAT)>=(zone==2?6:8) && (!hungry || pet.satiety()>90)) {
                h.assertTrue(released[0] && age>440 && pet.tickCount>300,"actual harvest after vanilla empty-dimension sleep threshold");
                h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())<=10 && !level.getForcedChunks().contains(chunk.toLong()),"bounded job tickets only");
                pet.setWorkEnabled(false);h.assertTrue(PetWorkChunks.get(level).centerCount(pet.getUUID())==0,"stopping releases worker tickets");pet.discard();h.succeed();
            }
        });
    }
}

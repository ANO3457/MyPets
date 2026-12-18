package com.mayk.sinek;

import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;

@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class WorkerObstacleGameTests {
    @GameTest(template="empty")
    public void rosterStopResumePreservesEveryProfessionAndStopsMovement(GameTestHelper h) {
        var level=h.getLevel();var owner=PortTestPlayer.owner(h);var roster=PetRosterData.get(level.getServer());
        int i=0;
        for(var kind:PetKind.values()) {
            var home=h.absolutePos(new BlockPos(2+3*i++,2,2));
            level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
            if(kind==PetKind.ALCHEMIST) WorkChestAccess.reserveOutput(level,home,owner.getUUID());
            else if(ChestRole.forPet(kind)!=null) WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.forPet(kind));
            var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);pet.setChest(home);
            pet.setArea(home,home.offset(4,4,4));pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);
            pet.inventory().setItem(0,new ItemStack(Items.DIAMOND,3));level.addFreshEntity(pet);roster.track(pet);
            var corner=pet.cornerOne();var assigned=pet.chestPos();pet.setDeltaMovement(new net.minecraft.world.phys.Vec3(.2,.1,.2));
            h.assertTrue(roster.setWorkState(owner,pet.getUUID(),false).success(),"P stops owned loaded "+kind);
            h.assertTrue(!pet.workEnabled() && !roster.workEnabled(pet.getUUID()) && pet.getDeltaMovement().lengthSqr()==0 && !PetFlightPath.active(pet),"stop clears motion and flight "+kind);
            h.assertTrue(java.util.Objects.equals(assigned,pet.chestPos()) && corner.equals(pet.cornerOne()) && pet.inventory().countItem(Items.DIAMOND)==3,"stop preserves assignments and cargo "+kind);
            h.assertTrue(roster.setWorkState(owner,pet.getUUID(),true).success() && pet.workEnabled(),"P resumes owned loaded "+kind);
            pet.discard();
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public void rosterWorkQueueSurvivesSaveAndAppliesDesiredState(GameTestHelper h) {
        var level=h.getLevel();var owner=PortTestPlayer.owner(h);var roster=PetRosterData.get(level.getServer());
        var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);pet.tame(owner);pet.setChest(h.absolutePos(new BlockPos(2,2,2)));pet.setArea(pet.chestPos(),pet.chestPos().offset(3,3,3));roster.track(pet);
        var stopped=roster.setWorkState(owner,pet.getUUID(),false);h.assertTrue(stopped.queued() && !roster.workEnabled(pet.getUUID()),"unloaded stop records desired state");
        var restored=PetRosterData.load(roster.save(new net.minecraft.nbt.CompoundTag()));
        h.assertTrue(restored.applyPending(pet) && !pet.workEnabled(),"stop persists and applies when pet loads");
        h.assertTrue(restored.setWorkState(owner,pet.getUUID(),true).queued() && restored.workEnabled(pet.getUUID()),"unloaded resume is queued");
        h.assertTrue(restored.applyPending(pet) && pet.workEnabled(),"resume applies once without losing assignments");
        h.assertTrue(!restored.applyPending(pet),"queued state is applied once");h.succeed();
    }

    @GameTest(template="empty")
    public void rosterWorkRejectsOtherOwnersStoredAndDeadPets(GameTestHelper h) {
        var level=h.getLevel();var owner=PortTestPlayer.owner(h);var other=PortTestPlayer.owner(h);var roster=PetRosterData.get(level.getServer());
        var pet=Sinek.PET_TYPES.get(PetKind.COURIER).create(level);pet.tame(owner);roster.track(pet);
        h.assertTrue(!roster.setWorkState(other,pet.getUUID(),false).success() && pet.workEnabled(),"another player cannot stop this pet");
        var bag=java.util.UUID.randomUUID();var entry=new net.minecraft.nbt.CompoundTag();var entity=new net.minecraft.nbt.CompoundTag();entity.putUUID("UUID",pet.getUUID());entry.put("Entity",entity);
        var pouches=PetPouchData.get(level.getServer());h.assertTrue(pouches.add(bag,entry),"fixture puts pet in pouch");
        var stored=roster.setWorkState(owner,pet.getUUID(),true);h.assertTrue(!stored.success() && !stored.queued(),"stored pet cannot work from pouch");pouches.remove(bag,pet.getUUID());
        roster.died(pet);var result=roster.setWorkState(owner,pet.getUUID(),true);
        h.assertTrue(!result.success() && !result.queued(),"dead pet cannot be resumed");h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=5000)
    public void farmerCrossesClosedFenceGateCarpetAndLanternForMultipleCropsAndReturns(GameTestHelper h) {
        var level=h.getLevel();var site=new BlockPos(176128,60,176128);var owner=PortTestPlayer.owner(h);
        for(var p:BlockPos.betweenClosed(site.offset(-2,0,-2),site.offset(14,7,14))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(-2,-1,-2),site.offset(14,-1,14))) level.setBlock(p,Blocks.DIRT.defaultBlockState(),2);
        for(int z=0;z<=12;z++) for(int x:new int[]{4,12}) level.setBlock(site.offset(x,0,z),Blocks.CHERRY_FENCE.defaultBlockState(),3);
        for(int x=4;x<=12;x++) for(int z:new int[]{0,12}) level.setBlock(site.offset(x,0,z),Blocks.CHERRY_FENCE.defaultBlockState(),3);
        level.setBlock(site.offset(4,0,6),Blocks.CHERRY_FENCE_GATE.defaultBlockState(),3);
        for(int z:new int[]{5,7}) level.setBlock(site.offset(4,1,z),Blocks.WHITE_CARPET.defaultBlockState(),3);
        level.setBlock(site.offset(4,1,4),Blocks.LANTERN.defaultBlockState(),3);
        var home=site.offset(1,0,6);level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.FARMER);
        for(int x=6;x<=8;x++) for(int z=4;z<=6;z++) {
            var crop=site.offset(x,0,z);level.setBlock(crop.below(),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7),3);
            level.setBlock(crop,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),3);
        }
        level.setBlock(site.offset(9,-1,5),Blocks.WATER.defaultBlockState(),3);
        PetEntity[] live={null};boolean[] crossedAbove={false};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(home)) {level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(home),3,1900);return;}
                var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setChest(home);pet.setArea(site.offset(5,-1,3),site.offset(10,3,8));pet.setCrop("auto");
                pet.inventory().setItem(0,new ItemStack(Items.WHEAT_SEEDS,9));pet.setPos(site.getX()+3.5,site.getY()+.18,site.getZ()+6.5);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
                level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(home),3,1900);
            }
            var pet=(PetEntity)level.getEntity(live[0].getUUID());if(pet==null) return;live[0]=pet;age[0]++;
            for(int x=6;x<=8;x++)for(int z=4;z<=6;z++) h.assertTrue(level.getBlockState(site.offset(x,-1,z)).is(Blocks.FARMLAND),"real fenced farmer preserves all nine hydrated farmland blocks on every tick");
            crossedAbove[0]|=pet.getX()>site.getX()+3.5 && pet.getX()<site.getX()+5 && pet.getY()>site.getY()+1.5;
            int delivered=pet.chest().countItem(Items.WHEAT);
            if(age[0]==4900) h.assertTrue(delivered>=9,"fenced farmer stalled: "+pet.position()+" delivered="+delivered+" "+pet.status()+" "+PetFlightPath.debug(pet));
            if(delivered<9) return;
            h.assertTrue(crossedAbove[0] && pet.isAlive() && pet.inventory().countItem(Items.WHEAT)==0,"nine real crops harvested and delivered over closed cherry fence");
            h.assertTrue(level.getBlockState(site.offset(4,0,6)).is(Blocks.CHERRY_FENCE_GATE)
                && !level.getBlockState(site.offset(4,0,6)).getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN),"closed gate preserved");
            h.assertTrue(level.getBlockState(site.offset(4,1,4)).is(Blocks.LANTERN),"fence lantern preserved");pet.setWorkEnabled(false);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=4000)
    public void farmerHarvestsReplantsAndDepositsThroughOneBlockWideBentTunnel(GameTestHelper h) { farmer(h,0); }
    @GameTest(template="empty",timeoutTicks=4000)
    public void farmerGetsBoneMealAcrossWallGrowsCropAndBringsHarvestHome(GameTestHelper h) { farmer(h,1); }
    private static void farmer(GameTestHelper h,int zone) {
        var level=h.getLevel();var site=new BlockPos(167936+zone*1024,40,167936);var owner=PortTestPlayer.owner(h);
        for(var p:BlockPos.betweenClosed(site.offset(-2,-1,-2),site.offset(25,3,27))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(0,0,1),site.offset(10,1,1))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(10,0,1),site.offset(10,1,24))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(10,0,24),site.offset(15,1,24))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(15,0,1),site.offset(15,1,24))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(15,0,1),site.offset(23,1,1))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        var home=site.offset(1,0,1);var crop=site.offset(21,0,1);
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.FARMER);
        level.setBlock(crop.below(),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7),3);
        level.setBlock(crop.below().south(),Blocks.WATER.defaultBlockState(),3);
        level.setBlock(crop.above(2),Blocks.GLOWSTONE.defaultBlockState(),3);
        level.setBlock(crop,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,zone==0?7:0),3);
        if(zone==1) WorkChestAccess.at(level,home).setItem(0,new ItemStack(Items.BONE_MEAL,64));
        PetEntity[] live={null};boolean[] passage={false};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(home)) {level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(home),3,1300+zone);return;}
                var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setChest(home);pet.setArea(site.offset(0,-1,0),site.offset(23,2,25));pet.setCrop("auto");
                pet.inventory().setItem(0,new ItemStack(Items.WHEAT_SEEDS,1));pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
                level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(home),3,1300+zone);
            }
            var pet=(PetEntity)level.getEntity(live[0].getUUID());if(pet==null) return;live[0]=pet;age[0]++;passage[0]|=pet.getZ()>site.getZ()+22;
            h.assertTrue(level.getBlockState(crop.below()).is(Blocks.FARMLAND),"real tunnel/bone-meal farmer preserves hydrated soil on every tick");
            int delivered=pet.chest().countItem(Items.WHEAT);
            if(age[0]==3900) h.assertTrue(delivered>0,"farmer stalled: "+pet.position()+" "+pet.status()+" "+PetFlightPath.debug(pet));
            if(delivered==0) return;
            h.assertTrue(passage[0] && pet.isAlive() && pet.inventory().countItem(Items.WHEAT)==0,"real narrow passage flight, harvest and full delivery");
            h.assertTrue(level.getBlockState(crop).is(Blocks.WHEAT),"same crop replanted, now="+level.getBlockState(crop)+" soil="+level.getBlockState(crop.below())+" seeds="+pet.inventory().countItem(Items.WHEAT_SEEDS));
            if(zone==1) h.assertTrue(pet.chest().countItem(Items.BONE_MEAL)<64,"real bone meal used after travelling to source");
            pet.setWorkEnabled(false);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=3000)
    public void keeperPatrolFindsDistantDoorThroughClosedWall(GameTestHelper h) { keeper(h,0); }
    @GameTest(template="empty",timeoutTicks=3000)
    public void keeperClearsFenceCarpetAndReplansAfterDoorCloses(GameTestHelper h) { keeper(h,1); }
    private static void keeper(GameTestHelper h,int zone) {
        var level=h.getLevel();var site=new BlockPos(172032+zone*1024,-50,172032);var owner=PortTestPlayer.owner(h);
        for(var p:BlockPos.betweenClosed(site.offset(-1,-1,-1),site.offset(16,10,16))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(0,0,0),site.offset(15,3,15))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(7,0,0),site.offset(8,3,15))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(7,0,12),site.offset(8,3,13))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        if(zone==1) for(int z=12;z<=13;z++) {level.setBlock(site.offset(7,0,z),Blocks.OAK_FENCE.defaultBlockState(),3);level.setBlock(site.offset(7,1,z),Blocks.WHITE_CARPET.defaultBlockState(),3);}
        PetEntity[] live={null};boolean[] passage={false},changed={false},newDoor={false},fence={false};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site)) {level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(site),3,1500+zone);return;}
                var pet=Sinek.PET_TYPES.get(PetKind.LOADER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setPos(site.getX()+4.5,site.getY()+.18,site.getZ()+4.5);level.addFreshEntity(pet);
                h.assertTrue(pet.keeper().select(pet,site)==null,"one free keeper chunk selected");pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
                level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(site),3,1500+zone);
            }
            var pet=(PetEntity)level.getEntity(live[0].getUUID());if(pet==null) return;live[0]=pet;age[0]++;passage[0]|=pet.getX()>site.getX()+6 && pet.getX()<site.getX()+10 && pet.getZ()>site.getZ()+11;
            fence[0]|=pet.getX()>site.getX()+6 && pet.getX()<site.getX()+9 && pet.getZ()>site.getZ()+11 && pet.getY()>site.getY()+1.5;
            if(zone==1 && !changed[0] && pet.getX()>site.getX()+10) {
                for(var p:BlockPos.betweenClosed(site.offset(7,0,12),site.offset(8,3,13))) level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
                for(var p:BlockPos.betweenClosed(site.offset(7,0,0),site.offset(8,3,1))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);changed[0]=true;
            }
            newDoor[0]|=changed[0] && pet.getX()>site.getX()+6 && pet.getX()<site.getX()+10 && pet.getZ()<site.getZ()+2;
            boolean done=zone==0?passage[0] && pet.getX()>site.getX()+10:newDoor[0] && pet.getX()<site.getX()+6;
            if(age[0]==2900) h.assertTrue(done,"keeper stalled: "+pet.position()+" work="+pet.workEnabled()+" chunks="+pet.keeper().chunks+" status="+pet.status()+" ticking="+level.isPositionEntityTicking(pet.blockPosition())+" "+PetFlightPath.debug(pet));
            if(!done) return;
            h.assertTrue(pet.isAlive() && pet.keeper().chunks.size()==1 && (zone==0 || fence[0]),"native patrol clears door/fence and preserves selected chunk");
            pet.setWorkEnabled(false);pet.discard();h.succeed();
        });
    }
}

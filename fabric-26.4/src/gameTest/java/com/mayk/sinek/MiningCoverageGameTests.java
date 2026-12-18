package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public class MiningCoverageGameTests {
    @GameTest(skyAccess=true,maxTicks=600)
    public void bedrockRaisesFloorAndRestartsSurveyInsteadOfEndingOldIndex(GameTestHelper h) {
        var level=h.getLevel();var site=new BlockPos(132096,-59,131072);var chunk=PetCompat.chunk(site);
        level.getChunk(site);level.setChunkForced(chunk.x(),chunk.z(),true);PetEntity[] live={null};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) level.getChunkSource().addTicketWithRadius(PetTickets.POST_TELEPORT,chunk,3);
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site)) return;
                for(var p:BlockPos.betweenClosed(site.offset(0,0,0),site.offset(10,20,7))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(0,-1,0),site.offset(10,-1,7))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
                var home=site.offset(7,5,4);level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();
                WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.MINER);var pet=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);
                pet.setChest(home);pet.setArea(site,site.offset(10,20,7));pet.miningSurveyIndex(60);pet.setPos(site.getX()+.5,site.getY()+.18,site.getZ()+.5);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;if(age[0]==250) h.assertTrue(pet.getY()>=-55,"bedrock ascent stalled at "+pet.position()+" floor="+pet.miningFloor()+" index="+pet.miningSurveyIndex()+" "+pet.status());if(pet.getY()<-55) return;
            h.assertTrue(pet.isAlive() && pet.miningFloor()==-55 && pet.miningSurveyIndex()<60,"bedrock detection raises the working floor and rebases the survey index");
            h.assertTrue(level.getBlockState(site.below()).is(Blocks.BEDROCK),"bedrock left intact");
            pet.setWorkEnabled(false);pet.discard();level.setChunkForced(chunk.x(),chunk.z(),false);h.succeed();
        });
        h.runAfterDelay(280,()->System.out.println("BEDROCK_FIXTURE age="+age[0]+" loaded="+level.areEntitiesLoaded(chunk.pack())+" ticking="+level.isPositionEntityTicking(site)
            +" pet="+(live[0]==null?"not spawned":live[0].position()+" alive="+live[0].isAlive()+" removed="+live[0].isRemoved()+" floor="+live[0].miningFloor()+" index="+live[0].miningSurveyIndex()+" status="+live[0].status())));
    }
    @GameTest(skyAccess=true,maxTicks=4000)
    public void depletedBottomSearchMovesToAnotherColumnAndMinesBetweenOldLayers(GameTestHelper h) {
        var level=h.getLevel();var site=new BlockPos(131072,-59,131072);var chunk=PetCompat.chunk(site);
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {level.getChunk(chunk.x()+x,chunk.z()+z);level.setChunkForced(chunk.x()+x,chunk.z()+z,true);}
        PetEntity[] live={null};int[] age={0};boolean[] moved={false};
        var ore=site.offset(12,13,1); // Y=-46: outside both old -54/-39 local sensing bands.
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site)) return;
                for(var p:BlockPos.betweenClosed(site.offset(-2,-5,-2),site.offset(15,21,7))) level.setBlock(p,Blocks.DEEPSLATE.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(-2,-5,-2),site.offset(15,-1,7))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(-2,4,-1),site.offset(2,6,3))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var home=site.offset(-1,4,2);level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
                var owner=h.makeMockServerPlayerInLevel();WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.MINER);
                var pet=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);
                pet.setChest(home);pet.setArea(site,site.offset(14,20,5));pet.miningFloor(-55);pet.setMiningTripMinutes(60);pet.satiety(100);
                int index=0;while(index<1000 && MinerWork.surveyTarget(pet).getY()!=-45) pet.miningSurveyIndex(++index);
                h.assertTrue(index<1000,"intermediate search layer exists after preferred ore layers");
                pet.setPos(site.getX()+.5,-53.82,site.getZ()+.5);level.setBlock(ore,Blocks.IRON_ORE.defaultBlockState(),2);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;moved[0]|=pet.getX()>site.getX()+6;
            h.assertTrue(pet.isAlive() && pet.getY()>-60,"miner stays above bedrock and remains alive");
            if(age[0]==3990) h.assertTrue(level.getBlockState(ore).isAir(),"deep search stalled at "+pet.position()+" "+pet.status());
            if(!level.getBlockState(ore).isAir()) return;
            h.assertTrue(moved[0] && pet.inventory().countItem(Items.RAW_IRON)+pet.chest().countItem(Items.RAW_IRON)==1,"native movement changes column and mines hidden intermediate-height iron exactly once");
            pet.setWorkEnabled(false);pet.discard();for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) level.setChunkForced(chunk.x()+x,chunk.z()+z,false);h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void areaBoundsPersistForUnloadedWorkersAndUseAssignedCourierCenter(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var roster=PetRosterData.get(level.getServer());
        for(var kind:new PetKind[]{PetKind.FARMER,PetKind.WOODCUTTER,PetKind.CARETAKER,PetKind.MINER}) {
            var pet=Sinek.PET_TYPES.get(kind).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setArea(new BlockPos(10,-59,20),new BlockPos(4,80,8));roster.track(pet);
            var area=roster.workArea(pet.getUUID());h.assertTrue(area.getIntOr("MinX", 0)==4 && area.getIntOr("MaxX", 0)==11 && area.getIntOr("MinZ", 0)==8 && area.getIntOr("MaxZ", 0)==21,"inclusive reversed selection bounds");
            var reloaded=PetRosterData.load(roster.save(new net.minecraft.nbt.CompoundTag(),GT.access()));h.assertTrue(reloaded.workArea(pet.getUUID()).equals(area),"last known work bounds survive save/load without loading a worker");roster.remove(pet);
        }
        var home=h.absolutePos(new BlockPos(2,2,2));level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.COURIER);
        var courier=Sinek.PET_TYPES.get(PetKind.COURIER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);courier.tame(owner);courier.setChest(home);var area=WorkAreaBounds.snapshot(courier);
        h.assertTrue(area.getIntOr("MinX", 0)==home.getX()-CourierRange.REACH && area.getIntOr("MaxX", 0)==home.getX()+CourierRange.REACH+1,"courier visible boundary uses actual depot range");
        var alchemist=Sinek.PET_TYPES.get(PetKind.ALCHEMIST).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);alchemist.setArea(home,home.east(4));h.assertTrue(WorkAreaBounds.snapshot(alchemist).isEmpty(),"alchemist has no work-area border");h.succeed();
    }
}

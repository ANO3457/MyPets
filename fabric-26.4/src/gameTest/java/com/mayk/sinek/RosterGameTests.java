package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;

public class RosterGameTests {
    private static void experience(PetEntity pet,int value) {
        CompoundTag data=new CompoundTag();GT.saveAdditional(pet, data);data.getCompoundOrEmpty("Experience").putInt("WorkExperience",value);GT.readAdditional(pet, data);
    }
    private static PetEntity pet(GameTestHelper h,net.minecraft.server.level.ServerPlayer owner,PetKind kind) {
        var pet=Sinek.PET_TYPES.get(kind).create(h.getLevel(),net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);pet.setWorkEnabled(false);
        var pos=h.absolutePos(new BlockPos(2,2,2));pet.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);h.getLevel().addFreshEntity(pet);return pet;
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void caretakerRosterSharesDirectSettingsAndEnforcesEachUnlock(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();var other=h.makeMockServerPlayerInLevel();var care=pet(h,owner,PetKind.CARETAKER);
        var roster=PetRosterData.get(owner.level().getServer());roster.track(care);var id=care.getUUID();
        for(var option:CaretakerSettings.OPTIONS) h.assertTrue(!roster.setCaretakerSetting(owner,id,option.action()),"novice cannot bypass mastery from P: "+option.action());
        experience(care,80);h.assertTrue(roster.setCaretakerSetting(owner,id,"slaughter") && care.slaughter(),"tier one P enables real slaughter flag");
        h.assertTrue(!roster.setCaretakerSetting(owner,id,"looting") && !roster.setCaretakerSetting(owner,id,"eggs") && !roster.setCaretakerSetting(owner,id,"cook_meat"),"tier one keeps later perks locked");
        experience(care,250);h.assertTrue(roster.setCaretakerSetting(owner,id,"looting") && !care.useLooting(),"tier two P disables existing looting flag");
        h.assertTrue(roster.setCaretakerSetting(owner,id,"eggs") && care.collectEggs(),"tier two P enables eggs");h.assertTrue(!roster.setCaretakerSetting(owner,id,"cook_meat"),"tier two cannot enable cooking");
        experience(care,600);h.assertTrue(roster.setCaretakerSetting(owner,id,"cook_meat") && care.cookMeat(),"tier three P enables cooking");
        PetPackets.apply(care,"slaughter","");PetPackets.apply(care,"looting","");roster.track(care);
        var state=roster.caretakerSettings(id);h.assertTrue(!state.getBooleanOr("Slaughter", false) && state.getBooleanOr("UseLooting", false) && state.getBooleanOr("CookMeat", false) && state.getBooleanOr("CollectEggs", false),"right-click changes are reflected in P while independent flags remain");
        state.putBoolean("CookMeat",false);h.assertTrue(roster.caretakerSettings(id).getBooleanOr("CookMeat", false),"snapshot returned to client is a copy");
        h.assertTrue(!roster.setCaretakerSetting(other,id,"slaughter") && !roster.setCaretakerSetting(owner,id,"unknown"),"foreign owner and unknown action rejected");
        var wrong=pet(h,owner,PetKind.FARMER);roster.track(wrong);h.assertTrue(!roster.setCaretakerSetting(owner,wrong.getUUID(),"slaughter"),"other profession cannot use caretaker action");
        var saved=new CompoundTag();GT.saveAdditional(care, saved);care.cookMeat(false);care.collectEggs(false);GT.readAdditional(care, saved);
        h.assertTrue(care.cookMeat() && care.collectEggs() && !care.slaughter() && care.useLooting(),"changes still use existing pet save state");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void unloadedCaretakerQueuesDesiredFlagsAcrossSaveAndDropsPreviousOwnerChanges(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();var other=h.makeMockServerPlayerInLevel();var care=pet(h,owner,PetKind.CARETAKER);experience(care,600);
        var roster=PetRosterData.get(owner.level().getServer());roster.track(care);var id=care.getUUID();CompoundTag entity=new CompoundTag();GT.saveEntity(care,entity);care.discard();
        h.runAfterDelay(3,()->{
            h.assertTrue(PetRosterData.findLoaded(owner.level().getServer(),id)==null,"queued caretaker actually unloaded");
            for(var option:CaretakerSettings.OPTIONS) h.assertTrue(roster.setCaretakerSetting(owner,id,option.action()),"known unloaded caretaker queues choice: "+option.action());
            h.assertTrue(!roster.setCaretakerSetting(other,id,"slaughter"),"unloaded settings stay private to owner");
            CompoundTag persisted=roster.save(new net.minecraft.nbt.CompoundTag(),GT.access());var resumed=PetRosterData.load(persisted);
            var loaded=(PetEntity)GT.loadRecursive(entity,h.getLevel());resumed.track(loaded);resumed.track(loaded);
            h.assertTrue(loaded.slaughter() && !loaded.useLooting() && loaded.cookMeat() && loaded.collectEggs(),"queued desired states apply exactly once after save/reload");
            h.assertTrue(!resumed.caretakerSettings(id).contains("Pending"),"pending fields clear after application");
            var transferred=(PetEntity)GT.loadRecursive(entity,h.getLevel());transferred.setOwnerUUID(other.getUUID());var oldQueue=PetRosterData.load(persisted);oldQueue.track(transferred);
            h.assertTrue(!transferred.slaughter() && transferred.useLooting() && !transferred.cookMeat() && !transferred.collectEggs(),"old owner's queued settings cannot reach a newly owned pet");
            resumed.died(loaded);h.assertTrue(resumed.caretakerSettings(id).isEmpty() && !resumed.setCaretakerSetting(owner,id,"slaughter"),"death clears setting snapshot and prevents new actions");h.succeed();
        });
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void actualDeathKeepsCoordinatesAcrossReloadUntilOwnerRemovesRecord(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();var other=h.makeMockServerPlayerInLevel();var pet=pet(h,owner,PetKind.MINER);
        var roster=PetRosterData.get(h.getLevel().getServer());var spot=pet.blockPosition();var id=pet.getUUID();roster.track(pet);
        h.assertTrue(!roster.act(owner,id,"forget_dead"),"removal action cannot hide a living pet");
        roster.toggleHighlight(owner,id);pet.inventory().setItem(0,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND,5));
        pet.killFromRoster();var entry=roster.ownedBy(owner.getUUID()).stream().filter(e->e.id().equals(id)).findFirst().orElseThrow();
        h.assertTrue(entry.dead() && entry.position().equals(spot) && entry.dimension().equals(h.getLevel().dimension().identifier().toString()),"real death retains the actual dimension and coordinates");
        pet.setPos(pet.getX()+16,pet.getY(),pet.getZ());roster.track(pet);
        h.assertTrue(roster.ownedBy(owner.getUUID()).stream().filter(e->e.id().equals(id)).findFirst().orElseThrow().position().equals(spot),"corpse tracking cannot overwrite the death position");
        h.assertTrue(!roster.isHighlighted(id) && !PetWorkChunks.get(h.getLevel()).remembers(id),"dead pet has no highlight or work tickets");
        var restored=PetRosterData.load(roster.save(new net.minecraft.nbt.CompoundTag(),GT.access()));
        h.assertTrue(restored.ownedBy(owner.getUUID()).stream().anyMatch(e->e.id().equals(id) && e.dead() && e.position().equals(spot)),"death record survives world data reload");
        h.assertTrue(!restored.act(other,id,"forget_dead") && !restored.act(owner,id,"kill") && !restored.recall(owner,id).success(),"dead entries reject other owners and living-pet operations");
        h.assertTrue(restored.act(owner,id,"forget_dead") && restored.ownedBy(owner.getUUID()).stream().noneMatch(e->e.id().equals(id)),"only the owner can remove the dead entry");
        roster.act(owner,id,"forget_dead");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void minerPrioritySharesLoadedAndQueuedStateAcrossSaveReload(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();var other=h.makeMockServerPlayerInLevel();var miner=pet(h,owner,PetKind.MINER);
        var roster=PetRosterData.get(h.getLevel().getServer());miner.discoveries().put("diamond",3);miner.discoveries().put("iron",5);miner.disabled().add("diamond");roster.track(miner);
        var id=miner.getUUID();
        h.assertTrue(!roster.setMiningPriority(other,id,"diamond") && !roster.setMiningPriority(owner,id,"unseen"),"only the owner may prioritize a known material");
        h.assertTrue(roster.setMiningPriority(owner,id,"diamond") && miner.priority().equals("diamond") && !miner.disabled().contains("diamond"),"P priority enables the selected material and reaches live work state");
        h.assertTrue(roster.setMiningPriority(owner,id,"diamond") && miner.priority().isEmpty(),"clicking the current priority removes it");
        roster.setMiningPriority(owner,id,"iron");roster.toggleMiningMaterial(owner,id,"iron");
        h.assertTrue(miner.priority().isEmpty() && miner.disabled().contains("iron"),"disabling a material also clears its priority");
        CompoundTag entity=new CompoundTag();GT.saveEntity(miner,entity);miner.discard();
        h.runAfterDelay(3,()-> {
            h.assertTrue(PetRosterData.findLoaded(owner.level().getServer(),id)==null,"queued fixture is genuinely unloaded");
            h.assertTrue(roster.setMiningPriority(owner,id,"iron") && roster.miningPriority(id).equals("iron"),"unloaded pet accepts the remembered priority without forcing its chunk");
            var savedRoster=PetRosterData.load(roster.save(new net.minecraft.nbt.CompoundTag(),GT.access()));
            var loaded=(PetEntity)GT.loadRecursive(entity,h.getLevel());savedRoster.track(loaded);
            h.assertTrue(loaded.priority().equals("iron") && !loaded.disabled().contains("iron") && savedRoster.miningPriority(id).equals("iron"),"queued priority survives data reload and applies when pet returns");h.succeed();
        });
    }
}

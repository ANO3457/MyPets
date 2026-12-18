package com.mayk.sinek;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

public class EnergyGameTests {
    @GameTest(skyAccess=true,maxTicks=100) public void fuelTimerAndInventoryHaveSeparateRowsAndCustomLightningIsRegistered(GameTestHelper h) {
        var f=fixture(h,0);var menu=new EnergyStationMenu(1181,f.owner().getInventory(),f.station());
        int fuelBottom=menu.slots.subList(0,6).stream().mapToInt(s->s.y+16).max().orElseThrow();
        h.assertTrue(EnergyStationLayout.TIMER_Y+9<EnergyStationLayout.FUEL_LABEL_Y && EnergyStationLayout.TIMER_X+EnergyStationLayout.TIMER_WIDTH<EnergyStationLayout.UNBIND_X,"timer has its own readable band beside the button");
        h.assertTrue(EnergyStationLayout.INVENTORY_LABEL_Y>=fuelBottom+8 && menu.slots.get(6).y>EnergyStationLayout.INVENTORY_LABEL_Y+9,"fuel slots, inventory heading and actual player slots cannot overlap");
        h.assertTrue(menu.slots.stream().allMatch(s->s.y+16<EnergyStationLayout.HEIGHT),"all actual slots fit within the short GUI");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getValue(Sinek.id("sicak_elektrik"))==EnergyParticles.ARC,"warm animated lightning has its own registered particle type");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void fourReservesAutomaticallyFeedActiveSlotAndPersistWithLiveDetails(GameTestHelper h) {
        var f=fixture(h,0);for(int i=0;i<5;i++)f.station.setItem(i,new ItemStack(Items.STICK));
        var saved=GT.save(f.station);f.station.clearContent();GT.load(f.station,saved);
        h.assertTrue(f.station.getContainerSize()==6,"four reserves, one active fuel, one remainder");
        for(int i=0;i<500;i++)tick(f);
        h.assertTrue(f.station.energy==20000 && f.station.burnRemaining==0 && f.station.isEmpty(),"all five queued sticks burn for exactly 500 ticks with automatic handoff");
        tick(f);h.assertTrue(f.station.status==5,"exhausted reserves wait for new fuel");
        f.station.setItem(3,new ItemStack(Items.COAL,64));tick(f);
        h.assertTrue(f.station.getItem(3).isEmpty() && f.station.getItem(4).getCount()==63 && f.station.burnRemaining==1599,"late refill of fourth reserve feeds active slot");
        var data=new CompoundTag();f.pet.energy().screen(f.pet,data);
        h.assertTrue(data.getLongOr("EnergyStored", 0L)==20040 && data.getIntOr("EnergyActualProduction", 0)==40 && data.getLongOr("EnergyTotalGenerated", 0L)==20040 && data.getIntOr("EnergyBurnRemaining", 0)==1599,"P and right-click snapshot carries actual live values and lifetime total");h.succeed();
    }
    record Fixture(PetEntity pet,EnergyStationBlockEntity station,net.minecraft.server.level.ServerPlayer owner) { }
    static Fixture fixture(GameTestHelper h,int tier) {
        return fixtureAt(h,tier,h.absolutePos(new BlockPos(2,3,2)));
    }
    static Fixture fixtureAt(GameTestHelper h,int tier,BlockPos pos) {
        var level=h.getLevel();
        level.setBlock(pos,EnergySystem.STATION.defaultBlockState(),3);var station=(EnergyStationBlockEntity)level.getBlockEntity(pos);
        var owner=h.makeMockServerPlayerInLevel();owner.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+3.5);var pet=Sinek.PET_TYPES.get(PetKind.ENERGY).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        pet.tame(owner);pet.setFollowing(false);pet.setNoAi(true);pet.setPos(pos.getX()+.5,pos.getY()+.1,pos.getZ()+2);
        level.addFreshEntity(pet);stage(pet,tier);h.assertTrue(EnergySystem.bind(pet,station,owner),"native station binding");
        station.setItem(4,new ItemStack(Items.COAL,64));return new Fixture(pet,station,owner);
    }
    static void stage(PetEntity pet,int stage) {
        var tag=new CompoundTag();GT.saveAdditional(pet, tag);tag.getCompoundOrEmpty("Experience").putInt("WorkExperience",new int[]{0,80,250,600}[Math.min(3,stage)]);GT.readAdditional(pet, tag);pet.energy().upgrade=Math.max(0,stage-3);
    }
    static void tick(Fixture f) {EnergyStationBlockEntity.tick(f.station.getLevel(),f.station.getBlockPos(),f.station.getBlockState(),f.station);}
    @GameTest(skyAccess=true,maxTicks=100) public void everyTierProducesAgreedPowerWithIdenticalCoalDuration(GameTestHelper h) {
        var f=fixture(h,0);
        int[] expectedProduction={40,80,160,300,600,1000,1300};
        for(int tier=0;tier<7;tier++) {
            stage(f.pet,tier);f.station.energy=0;f.station.burnRemaining=0;f.station.setItem(4,new ItemStack(Items.COAL,2));
            for(int i=0;i<20;i++) tick(f);
            h.assertTrue(f.station.energy==20L*expectedProduction[tier],"exact generation at tier "+tier);
            h.assertTrue(f.station.capacity()==EnergyPetState.CAPACITY[tier],"exact capacity at tier "+tier);
            h.assertTrue(f.station.output()==4*expectedProduction[tier],"exact extraction at tier "+tier);
            h.assertTrue(f.station.burnRemaining==1580 && f.station.getItem(4).getCount()==1,"all stages consume 20 of the same 1600 coal ticks");
        }h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void fullPausedHungryAndDistantPetPreserveRemainingFuel(GameTestHelper h) {
        var f=fixture(h,6);tick(f);int remaining=f.station.burnRemaining;
        f.station.energy=f.station.capacity();tick(f);h.assertTrue(f.station.burnRemaining==remaining && f.station.status==4,"full buffer pauses fuel");
        f.station.energy=0;f.pet.setWorkEnabled(false);tick(f);h.assertTrue(f.station.burnRemaining==remaining && f.station.energy==0,"paused pet produces and burns nothing");
        f.pet.setWorkEnabled(true);f.pet.satiety(0);tick(f);h.assertTrue(f.station.burnRemaining==remaining && f.station.status==2,"hungry pet pauses");
        f.pet.satiety(100);f.pet.setPos(f.pet.getX()+20,f.pet.getY(),f.pet.getZ());tick(f);h.assertTrue(f.station.burnRemaining==remaining && f.station.status==3,"distant pet pauses");
        f.pet.setPos(f.station.getBlockPos().getX()+.5,f.station.getBlockPos().getY()+.1,f.station.getBlockPos().getZ()+2);tick(f);
        h.assertTrue(f.station.energy==1300 && f.station.burnRemaining==remaining-1,"returning automatically resumes exact rate");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void lavaBucketRemainderAndBlockedOutputNeverDeleteContainers(GameTestHelper h) {
        var f=fixture(h,0);f.station.setItem(4,new ItemStack(Items.LAVA_BUCKET));f.station.setItem(5,new ItemStack(Items.BUCKET,64));
        tick(f);h.assertTrue(f.station.energy==0 && f.station.getItem(4).is(Items.LAVA_BUCKET),"full remainder output prevents consuming bucket");
        f.station.setItem(5,ItemStack.EMPTY);tick(f);
        h.assertTrue(f.station.burnRemaining==19999 && f.station.getItem(5).is(Items.BUCKET) && f.station.getItem(4).isEmpty(),"lava generates and returns exactly one bucket");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void modRegisteredFurnaceFuelWorksWithoutAnItemList(GameTestHelper h) {
        // 26.x has no fuel registry: an item is fuel when it carries the cooking_fuel component (what mods now set).
        var f=fixture(h,0);var fuel=new ItemStack(Items.AMETHYST_SHARD);fuel.set(net.minecraft.core.component.DataComponents.COOKING_FUEL,new ItemStack(Items.STICK).get(net.minecraft.core.component.DataComponents.COOKING_FUEL));
        int duration=f.station.burnTicks(fuel);f.station.setItem(4,fuel);tick(f);h.assertTrue(duration>0 && f.station.burnRemaining==duration-1 && f.station.energy==40,"component fuel consumed using its own duration");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void abortAndMultipleSidesShareOneOutputBudget(GameTestHelper h) {
        var f=fixture(h,6);tick(f);f.station.energy=4000000;
        try(var tx=Transaction.openOuter()) {h.assertTrue(f.station.source.extract(16000,tx)==5200,"simulate full output");}
        h.assertTrue(f.station.energy==4000000,"aborted energy and tick budget restore");
        for(int side=0;side<4;side++) try(var tx=Transaction.openOuter()) {long actual=f.station.source.extract(2000,tx);h.assertTrue(actual==new int[]{2000,2000,1200,0}[side],"global per tick output limit across faces");tx.commit();}
        h.assertTrue(f.station.energy==3994800,"no duplication across four committed extracts");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void cableLoopsAndSplitDoNotDuplicateOrTeleportEnergy(GameTestHelper h) {
        var f=fixture(h,6);tick(f);f.station.energy=100000;
        BlockPos a=f.station.getBlockPos().east(),b=a.east(),c=b.south(),d=a.south();
        for(var pos:new BlockPos[]{a,b,c,d})h.getLevel().setBlock(pos,EnergySystem.CABLE.defaultBlockState(),3);
        var wire=EnergyStorage.SIDED.find(h.getLevel(),c,Direction.UP);
        h.assertTrue(wire.getAmount()==100000 && wire.getCapacity()==4000000,"loop sees station once");
        try(var tx=Transaction.openOuter()) {h.assertTrue(wire.extract(16000,tx)==5200,"wire delivers stored energy");tx.commit();}
        h.assertTrue(f.station.energy==94800,"only actual source holds energy");
        h.getLevel().setBlock(a,Blocks.AIR.defaultBlockState(),3);h.getLevel().setBlock(d,Blocks.AIR.defaultBlockState(),3);
        try(var tx=Transaction.openOuter()) {h.assertTrue(wire.extract(16000,tx)==0,"split disconnected wire cannot access source");tx.commit();}
        h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void stagedUpgradesConsumeExactItemsAndSurviveSaveAndReassignment(GameTestHelper h) {
        var f=fixture(h,2);
        for(int upgrade=0;upgrade<3;upgrade++) {
            for(int i=0;i<3;i++)f.pet.energy().materials.setItem(i,EnergyPetState.requirements(upgrade)[i]);
            if(upgrade==0) {h.assertTrue(!f.pet.energy().upgrade(f.pet),"mastery 3 mandatory");stage(f.pet,3);}
            h.assertTrue(f.pet.energy().upgrade(f.pet) && f.pet.energy().materials.isEmpty(),"exact sequential materials consumed");
            h.assertTrue(!f.pet.energy().upgrade(f.pet),"cannot repeat upgrade without materials");
        }
        f.pet.energy().materials.setItem(0,new ItemStack(Items.DIAMOND,2));var saved=new CompoundTag();GT.saveAdditional(f.pet, saved);GT.readAdditional(f.pet, saved);
        h.assertTrue(f.pet.energy().upgrade==3 && f.pet.workLevel()==3 && f.pet.energy().materials.countItem(Items.DIAMOND)==2,"NBT preserves progression and escrow contents");
        EnergySystem.unbind(f.pet);h.assertTrue(f.pet.energy().upgrade==3 && f.station.petId==null,"unbinding retains upgrades");
        h.assertTrue(EnergySystem.bind(f.pet,f.station,f.owner) && f.pet.energy().stage(f.pet)==6,"rebinding recovers final tier");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void stationNbtAndMenuCarryFourMillionAndRemainingFuel(GameTestHelper h) {
        var f=fixture(h,6);tick(f);f.station.energy=3999999;var saved=GT.save(f.station);f.station.energy=0;GT.load(f.station,saved);
        h.assertTrue(f.station.energy==3999999 && f.station.burnRemaining==1599 && f.pet.getUUID().equals(f.station.petId),"station energy binding and burn survive save");
        var menu=new EnergyStationMenu(1,f.owner.getInventory(),f.station);menu.broadcastFullState();
        h.assertTrue(menu.value(0)==3999999 && menu.value(1)==4000000 && menu.value(5)==5200,"menu high words preserve full capacity, no 16-bit overflow");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100) public void bindingRejectsOtherPlayersAndSecondPets(GameTestHelper h) {
        var f=fixture(h,0);var other=h.makeMockServerPlayerInLevel();var pet=Sinek.PET_TYPES.get(PetKind.ENERGY).create(h.getLevel(),net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(other);
        h.assertTrue(!EnergySystem.bind(pet,f.station,other),"other owner rejected");pet.tame(f.owner);
        h.assertTrue(!EnergySystem.bind(pet,f.station,f.owner),"one station cannot run two pets");
        h.getLevel().destroyBlock(f.station.getBlockPos(),true);
        h.assertTrue(f.pet.energy().station==null && f.pet.workLevel()==0,"breaking station clears only assignment");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=180) public void emptyFuelRefillAndPowerDrainResumeInRealTicks(GameTestHelper h) {
        var f=fixture(h,6);f.station.setItem(4,ItemStack.EMPTY);
        h.runAtTickTime(20,()-> {h.assertTrue(f.station.energy==0 && f.station.burnRemaining==0,"empty station waits without work");f.station.setItem(0,new ItemStack(Items.COAL));});
        h.runAtTickTime(40,()-> {h.assertTrue(f.station.energy>0 && f.station.burnRemaining>0,"fuel refill restarts native tick production");f.station.energy=f.station.capacity();});
        int[] remaining={0};h.runAtTickTime(42,()->remaining[0]=f.station.burnRemaining);
        h.runAtTickTime(60,()-> {h.assertTrue(f.station.burnRemaining==remaining[0],"full buffer preserves flame time across native ticks");f.station.energy-=1300;});
        h.runAtTickTime(65,()-> {h.assertTrue(f.station.energy==4000000 && f.station.burnRemaining==remaining[0]-1,"drained buffer fills once using one fuel tick");h.succeed();});
    }
    @GameTest(skyAccess=true,maxTicks=100) public void actualRecipesAndUpgradeMenuShiftClickUseRealSlots(GameTestHelper h) {
        var f=fixture(h,3);var menu=new EnergyUpgradeMenu(1,f.owner.getInventory(),f.pet);
        var recipe=EnergyPetState.requirements(0);
        for(int i=0;i<3;i++) {f.owner.getInventory().setItem(9+i,recipe[i].copy());menu.quickMoveStack(f.owner,3+i);}
        h.assertTrue(menu.ready() && menu.clickMenuButton(f.owner,0) && f.pet.energy().upgrade==1,"real shift-click and menu button consume exact inputs");
        var required=h.getLevel().getServer().getRecipeManager().byKey(GT.recipe(Sinek.id("jenerator_istasyonu")));h.assertTrue(required.isPresent(),"station crafting recipe loaded");
        h.assertTrue(h.getLevel().getServer().getRecipeManager().byKey(GT.recipe(Sinek.id("pet_enerji_kablosu"))).isPresent(),"cable crafting recipe loaded");h.succeed();
    }
}

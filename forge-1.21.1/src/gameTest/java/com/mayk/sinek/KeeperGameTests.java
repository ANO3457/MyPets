package com.mayk.sinek;

import java.util.UUID;
import net.minecraftforge.gametest.GameTestHolder;

import static com.mayk.sinek.PortTestPlayer.owner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

@GameTestHolder("pet")
public class KeeperGameTests {
    private static PetEntity keeper(GameTestHelper h,net.minecraft.server.level.ServerPlayer owner,BlockPos pos) {
        var pet=Sinek.PET_TYPES.get(PetKind.LOADER).create(h.getLevel());pet.tame(owner);pet.setFollowing(false);
        pet.setWorkEnabled(false);pet.setNoAi(true);pet.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        h.getLevel().addFreshEntity(pet);return pet;
    }
    @GameTest(template="pet:empty")
    public void fourPaidUpgradesConsumeExactAmountsAndNeverSkipStages(GameTestHelper h) {
        var owner=owner(h);owner.getAbilities().instabuild=false;
        var pet=keeper(h,owner,h.absolutePos(new BlockPos(2,2,2)));var k=pet.keeper();
        h.assertTrue(k.capacity()==1 && !k.upgrade(pet,owner,new ItemStack(Items.NETHERITE_INGOT,3)),"new keeper has one free slot and cannot skip diamond stages");
        var origin=pet.blockPosition();
        h.assertTrue(k.select(pet,origin)==null && k.select(pet,origin.east(16))!=null && k.chunks.size()==1,"tier zero accepts exactly one selected chunk");
        var saved=new CompoundTag();k.save(saved);var restored=new ChunkKeeper();restored.load(saved);
        h.assertTrue(restored.capacity()==1 && restored.chunks.equals(k.chunks),"free tier and its assigned chunk survive reload");
        int[] costs={32,64,3,12},slots={2,4,6,9};
        for(int i=0;i<4;i++) {
            var item=i>=2?Items.NETHERITE_INGOT:Items.DIAMOND;
            var screen=new CompoundTag();k.screenData(screen);
            h.assertTrue(screen.getInt("KeeperNextCost")==costs[i] && screen.getInt("KeeperNextCapacity")==slots[i]
                && screen.getString("KeeperNextItem").equals(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString()),"right-click screen quotes the exact next payment, item and capacity");
            h.assertTrue(!k.upgrade(pet,owner,new ItemStack(item,costs[i]-1)),"incomplete payment rejected without changing tier");
            int spare=costs[i]==64?0:2;
            var payment=new ItemStack(item,costs[i]+spare);
            h.assertTrue(k.upgrade(pet,owner,payment) && payment.getCount()==spare && k.capacity()==slots[i] && k.chunks.size()==1,"exact payment advances one tier and preserves its assigned chunk");
        }
        var finalPayment=new ItemStack(Items.NETHERITE_INGOT,3);
        var complete=new CompoundTag();k.screenData(complete);h.assertTrue(complete.getInt("KeeperNextCost")==0 && complete.getInt("KeeperNextCapacity")==9,"completed screen never asks for another payment");
        h.assertTrue(!k.upgrade(pet,owner,finalPayment) && finalPayment.getCount()==3,"final tier cannot consume another payment");
        var outsider=owner(h);k.tier=0;
        h.assertTrue(!k.upgrade(pet,outsider,new ItemStack(Items.DIAMOND)),"another player cannot upgrade somebody else's pet");h.succeed();
    }
    @GameTest(template="pet:empty")
    public void chunksRequireEdgesCapacityThreeByThreeAndConnectedRemoval(GameTestHelper h) {
        var pet=keeper(h,owner(h),h.absolutePos(new BlockPos(2,2,2)));var k=pet.keeper();k.tier=1;
        BlockPos zero=new BlockPos(0,64,0),east=zero.east(16),far=east.east(16);
        h.assertTrue(k.select(pet,zero)==null,"first chunk chosen");
        h.assertTrue(k.select(pet,zero.south(16).east(16))!=null && k.select(pet,far)!=null,"diagonal and gap selections rejected");
        h.assertTrue(k.select(pet,east)==null && k.select(pet,far)!=null,"two slots exhausted");k.tier=2;
        h.assertTrue(k.select(pet,far)==null && k.select(pet,east)!=null,"cannot remove connecting middle chunk");
        h.assertTrue(k.select(pet,far.east(16))!=null,"connected fourth column still exceeds 3x3 footprint");
        h.assertTrue(k.select(pet,far)==null,"end chunk can be removed");
        k.tier=4;
        for(int z=0;z<3;z++) for(int x=0;x<3;x++) {BlockPos p=zero.offset(x*16,0,z*16);if(!k.chunks.contains(new ChunkPos(p).toLong())) h.assertTrue(k.select(pet,p)==null,"fill nine connected cells");}
        h.assertTrue(k.chunks.size()==9 && ChunkKeeper.connected(k.chunks) && ChunkKeeper.footprint(k.chunks),"last stage is a complete 3x3");h.succeed();
    }
    @GameTest(template="pet:empty")
    public void keeperDataSurvivesReloadAndDistantPouchResetsOnlySelection(GameTestHelper h) {
        var pet=keeper(h,owner(h),h.absolutePos(new BlockPos(2,2,2)));pet.keeper().tier=4;
        var origin=pet.blockPosition();pet.keeper().select(pet,origin);pet.keeper().select(pet,origin.east(16));
        CompoundTag saved=new CompoundTag();pet.addAdditionalSaveData(saved);
        var restored=Sinek.PET_TYPES.get(PetKind.LOADER).create(h.getLevel());restored.readAdditionalSaveData(saved);
        h.assertTrue(restored.keeper().capacity()==9 && restored.keeper().chunks.equals(pet.keeper().chunks),"tier and selected chunks saved with entity");
        String dim=h.getLevel().dimension().location().toString();
        h.assertTrue(!PetTransportRules.distant(saved,dim,dim,origin.east(32)) && PetTransportRules.distant(saved,dim,dim,origin.east(1024)),"keeper uses its selected region for pouch distance");
        restored.clearTransportAssignments();h.assertTrue(restored.keeper().chunks.isEmpty() && restored.keeper().capacity()==9,"distant release requires selecting new chunks without paying upgrades again");
        saved.putLongArray("KeeperChunks",new long[]{ChunkPos.asLong(0,0),ChunkPos.asLong(2,0)});restored.readAdditionalSaveData(saved);
        h.assertTrue(restored.keeper().chunks.isEmpty(),"corrupt disconnected save never activates arbitrary distant chunks");h.succeed();
    }
    @GameTest(template="pet:empty")
    public void lootOnlyKeeperHasNoNaturalSpawnOrChestRequirement(GameTestHelper h) {
        var pet=keeper(h,owner(h),h.absolutePos(new BlockPos(2,2,2)));pet.keeper().tier=1;
        h.assertTrue(!pet.hasWorkLocation() && pet.chestPos()==null && !pet.kind().requiresWorkArea(),"no chest/area prerequisite");
        pet.keeper().select(pet,pet.blockPosition());h.assertTrue(pet.hasWorkLocation() && pet.chestPos()==null,"selected chunk alone enables work");
        var level=h.getLevel();
        h.assertTrue(!PetSpawning.check(Sinek.PET_TYPES.get(PetKind.LOADER),level,net.minecraft.world.entity.MobSpawnType.NATURAL,pet.blockPosition(),level.random),"natural rule always rejects keeper");
        for(var biome:level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME))
            h.assertTrue(biome.getMobSettings().getMobs(net.minecraft.world.entity.MobCategory.CREATURE).unwrap().stream().noneMatch(entry->entry.type==pet.getType()),"no biome spawn entry for loot-only keeper");h.succeed();
    }
    @GameTest(template="pet:empty")
    public void keeperStaffBindsSelectsTogglesAndPreservesClickedBlocks(GameTestHelper h) {
        var owner=owner(h);BlockPos origin=h.absolutePos(new BlockPos(2,2,2));var pet=keeper(h,owner,origin);
        pet.keeper().tier=1;var wand=new ItemStack(Sinek.KEEPER_WAND);owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,wand);
        KeeperWandItem.bind(pet,owner,wand);h.assertTrue(PetItemData.read(wand).getUUID("Pet").equals(pet.getUUID()),"staff binds the owned keeper identity");
        h.getLevel().setBlock(origin,Blocks.DIRT.defaultBlockState(),3);
        var context=new net.minecraft.world.item.context.UseOnContext(owner,net.minecraft.world.InteractionHand.MAIN_HAND,
            new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(origin),Direction.UP,origin,false));
        Sinek.KEEPER_WAND.useOn(context);h.assertTrue(pet.keeper().chunks.contains(new ChunkPos(origin).toLong()) && h.getLevel().getBlockState(origin).is(Blocks.DIRT),"right click selects whole chunk without altering clicked block");
        Sinek.KEEPER_WAND.useOn(context);h.assertTrue(pet.keeper().chunks.isEmpty(),"second click removes the same chunk");
        var stranger=owner(h);var other=new ItemStack(Sinek.KEEPER_WAND);KeeperWandItem.bind(pet,stranger,other);
        h.assertTrue(!PetItemData.has(other),"stranger's staff cannot acquire this pet");h.succeed();
    }
    @GameTest(template="pet:empty",timeoutTicks=600)
    public void offlineOwnersFarmHasRealHopperAndRandomTicksAndReleasesTickets(GameTestHelper h) {
        var level=h.getLevel();BlockPos home=h.absolutePos(new BlockPos(2,2,2)).north(3072);var chunk=new ChunkPos(home);
        var randomTickRule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING);
        int previousRandomTickSpeed = randomTickRule.get();
        randomTickRule.set(3, level.getServer());
        h.addCleanup(success -> randomTickRule.set(previousRandomTickSpeed, level.getServer()));
        // Loading terrain alone does not make a remote chunk entity-ticking.
        // Bootstrap the fixture first; the keeper then maintains it on its own.
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,chunk,3,3919);
        PetEntity[] live={null};long[] started={0};var released=new java.util.concurrent.atomic.AtomicBoolean();h.onEachTick(()-> {
            if(released.get())return;
            level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,chunk,3,3919);
            if(live[0]==null && level.isPositionEntityTicking(home)) {live[0]=offlineFarm(h,home,released);started[0]=level.getGameTime();}
            if(live[0]!=null && level.getGameTime()-started[0]>=60 && PetWorkChunks.get(level).centerCount(live[0].getUUID())>0) {
                level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,chunk,3,3919);released.set(true);
            }
        });
    }
    private static PetEntity offlineFarm(GameTestHelper h,BlockPos home,java.util.concurrent.atomic.AtomicBoolean released) {
        var level=h.getLevel();var owner=owner(h);
        level.getChunk(home);var pet=keeper(h,owner,home);pet.keeper().tier=1;pet.keeper().select(pet,home);
        var chunk=new ChunkPos(home);int y=((home.getY()>>4)+2)*16;
        for(int x=0;x<16;x++)for(int yy=0;yy<16;yy++)for(int z=0;z<16;z++) level.setBlock(new BlockPos(chunk.getMinBlockX()+x,y+yy,chunk.getMinBlockZ()+z),CompatibilityFixtures.GROWING_BLOCK.defaultBlockState(),2);
        CompatibilityFixtures.GROWTH_TICKS.put(chunk.toLong(),0);
        pet.setWorkEnabled(true);PetWorkChunks.track(pet);
        level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        var tickets=PetWorkChunks.get(level);h.assertTrue(PetWorkChunks.load(tickets.save(new CompoundTag(),h.getLevel().registryAccess())).remembers(pet.getUUID()),"offline keeper job persists across index reload");
        var farmPlaced=new java.util.concurrent.atomic.AtomicBoolean();
        var started=new java.util.concurrent.atomic.AtomicLong();
        h.succeedWhen(()->{
            h.assertTrue(released.get(),"temporary bootstrap ticket removed before farm begins");
            var live=(PetEntity)level.getEntity(pet.getUUID());
            h.assertTrue(live!=null && level.isPositionEntityTicking(home),"offline keeper live="+(live==null?"null":live.position()+" selected="+live.keeper().chunks+" hunger="+live.satiety()+" enabled="+live.workEnabled())+" entitytick="+level.isPositionEntityTicking(home)+" jobs="+tickets.remembers(pet.getUUID())+" leases="+tickets.centerCount(pet.getUUID())+" initialRemoved="+pet.isRemoved());
            // Install the fixture after asynchronous tickets have promoted this remote chunk.
            if(farmPlaced.compareAndSet(false,true)) {
                started.set(level.getGameTime());
                level.setBlock(home,Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN),3);
                level.setBlock(home.below(),Blocks.CHEST.defaultBlockState(),3);
                ((HopperBlockEntity)level.getBlockEntity(home)).setItem(0,new ItemStack(Items.DIAMOND,8));
            }
            h.assertTrue(level.getGameTime()-started.get()>360,"keeper alone sustains farm beyond vanilla 300-tick empty-dimension sleep threshold");
            h.assertTrue(((net.minecraft.world.Container)level.getBlockEntity(home.below())).countItem(Items.DIAMOND)==8,"hopper delivered="+((net.minecraft.world.Container)level.getBlockEntity(home.below())).countItem(Items.DIAMOND)+" source="+((net.minecraft.world.Container)level.getBlockEntity(home)).countItem(Items.DIAMOND)+" active="+level.shouldTickBlocksAt(chunk.toLong())+" leases="+tickets.centerCount(pet.getUUID())+" farmTicks="+(level.getGameTime()-started.get())+" cooldown="+level.getBlockEntity(home).saveWithoutMetadata(h.getLevel().registryAccess()).getInt("TransferCooldown"));
            h.assertTrue(CompatibilityFixtures.GROWTH_TICKS.getOrDefault(chunk.toLong(),0)>0,"selected farm receives real block random ticks");
            h.assertTrue(tickets.centerCount(pet.getUUID())>0 && tickets.centerCount(pet.getUUID())<=10 && !level.getForcedChunks().contains(chunk.toLong()),"bounded temporary tickets, no permanent forceload flags");
            live.setWorkEnabled(false);h.assertTrue(tickets.centerCount(pet.getUUID())==0 && !tickets.remembers(pet.getUUID()),"turning task off releases farm immediately");live.discard();h.succeed();
        });
        return pet;
    }
    @GameTest(template="pet:empty",timeoutTicks=160)
    public void hungerAndPouchCaptureReleaseKeeperTickets(GameTestHelper h) {
        var owner=owner(h);var pet=keeper(h,owner,h.absolutePos(new BlockPos(2,2,2)));pet.keeper().tier=1;
        pet.keeper().select(pet,pet.blockPosition());pet.setWorkEnabled(true);PetWorkChunks.track(pet);var tickets=PetWorkChunks.get(h.getLevel());
        h.succeedWhen(()->{
            h.assertTrue(tickets.centerCount(pet.getUUID())>0,"active selected keeper has leases");
            pet.satiety(0);PetWorkChunks.track(pet);h.assertTrue(tickets.remembers(pet.getUUID()) && pet.keeper().chunks.size()==1,"hungry keeper retains its own recovery job and saved selection");
            pet.satiety(50);PetWorkChunks.track(pet);h.assertTrue(tickets.remembers(pet.getUUID()),"fed keeper resumes its saved assignment");
            PetPouchItem.capture(pet,owner,new ItemStack(Sinek.PET_POUCH));h.assertTrue(!tickets.remembers(pet.getUUID()) && tickets.centerCount(pet.getUUID())==0,"capturing pet releases region");h.succeed();
        });
    }
    @GameTest(template="pet:empty")
    public void eatingAndHighSatietyHealButLowHungerAndDisabledRuleDoNot(GameTestHelper h) {
        var pet=keeper(h,owner(h),h.absolutePos(new BlockPos(2,2,2)));pet.setHealth(10);pet.satiety(20);
        pet.foodInventory().setItem(0,new ItemStack(Items.CARROT,2));h.assertTrue(PetHunger.eat(pet) && pet.getHealth()==11 && pet.foodInventory().countItem(Items.CARROT)==1,"eating heals once and consumes one food");
        pet.satiety(100);pet.tickCount=80;PetHunger.tick(pet,h.getLevel());h.assertTrue(pet.getHealth()==12 && pet.satiety()==99,"high satiety regenerates one health for one hunger");
        pet.satiety(50);PetHunger.tick(pet,h.getLevel());h.assertTrue(pet.getHealth()==12,"low satiety does not regenerate");
        var rule=h.getLevel().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_NATURAL_REGENERATION);boolean old=rule.get();rule.set(false,h.getLevel().getServer());
        pet.satiety(100);PetHunger.tick(pet,h.getLevel());rule.set(old,h.getLevel().getServer());h.assertTrue(pet.getHealth()==12,"naturalRegeneration=false disables passive regeneration");h.succeed();
    }
}

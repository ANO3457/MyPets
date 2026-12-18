package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;

/** Native entity ticks with productive targets but intentionally missing job storage. */
public class AreaOnlyGameTests implements FabricGameTest {
    private static BlockPos site(int zone) {return new BlockPos(339968+zone*1024,64,339968);}
    private static void chunks(GameTestHelper h,BlockPos site,boolean forced) {
        var c=new ChunkPos(site);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
            if(forced)h.getLevel().getChunk(c.x+x,c.z+z);
            h.getLevel().setChunkForced(c.x+x,c.z+z,forced);
        }
    }
    private static PetEntity pet(GameTestHelper h,PetKind kind,ServerPlayer owner,BlockPos site) {
        var level=h.getLevel();
        for(var p:BlockPos.betweenClosed(site.offset(-4,-1,-4),site.offset(12,5,8)))level.setBlock(p,(p.getY()==site.getY()-1?Blocks.DIRT:Blocks.AIR).defaultBlockState(),2);
        var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(true);pet.satiety(75);
        pet.setArea(site,site.offset(8,4,4));pet.setPos(site.getX()+.5,site.getY()+.18,site.getZ()+.5);
        pet.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));level.addFreshEntity(pet);return pet;
    }
    private static ListTag cargo(PetEntity pet) {
        var rows=new ListTag();for(int i=0;i<pet.inventory().getContainerSize();i++) {var row=new CompoundTag();row.putInt("Slot",i);row.merge((net.minecraft.nbt.CompoundTag)pet.inventory().getItem(i).saveOptional(pet.registryAccess()));rows.add(row);}return rows;
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void minerAreaWithoutChestNeverDigsOrStartsReturn(GameTestHelper h) {areaOnly(h,PetKind.MINER,0);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void farmerAreaWithoutChestLeavesRipeWheatUntouched(GameTestHelper h) {areaOnly(h,PetKind.FARMER,1);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void woodcutterAreaWithoutChestLeavesTreeUntouched(GameTestHelper h) {areaOnly(h,PetKind.WOODCUTTER,2);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void caretakerAreaWithoutChestDoesNotBreedOrSlaughter(GameTestHelper h) {areaOnly(h,PetKind.CARETAKER,3);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void courierAreaWithoutDepotDoesNotTransport(GameTestHelper h) {areaOnly(h,PetKind.COURIER,4);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void alchemistAreaAndInputWithoutOutputDoNotProcess(GameTestHelper h) {areaOnly(h,PetKind.ALCHEMIST,5);}
    private static void areaOnly(GameTestHelper h,PetKind kind,int zone) {
        var level=h.getLevel();var site=site(zone);chunks(h,site,true);boolean[] started={false};
        h.onEachTick(()-> {
            if(started[0] || !level.isPositionEntityTicking(site))return;started[0]=true;
            var owner=h.makeMockServerPlayerInLevel();var pet=pet(h,kind,owner,site);var target=site.east(2);var animals=new java.util.ArrayList<net.minecraft.world.entity.animal.Cow>();
            if(kind==PetKind.MINER)level.setBlock(target,Blocks.IRON_ORE.defaultBlockState(),2);
            if(kind==PetKind.FARMER) {level.setBlock(target.below(),Blocks.FARMLAND.defaultBlockState(),2);level.setBlock(target,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),2);}
            if(kind==PetKind.WOODCUTTER) {level.setBlock(target,Blocks.OAK_LOG.defaultBlockState(),2);level.setBlock(target.above(),Blocks.OAK_LOG.defaultBlockState(),2);level.setBlock(target.above(2),Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true),2);}
            if(kind==PetKind.CARETAKER)for(int i=0;i<2;i++) {var cow=EntityType.COW.create(level);cow.setNoAi(true);cow.setPos(target.getX()+i+.5,target.getY(),target.getZ()+.5);level.addFreshEntity(cow);animals.add(cow);}
            BlockPos source=site.east(4);net.minecraft.world.Container input=null;
            if(kind==PetKind.COURIER || kind==PetKind.ALCHEMIST) {
                level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,source,owner.getUUID(),kind==PetKind.COURIER?ChestRole.WOODCUTTER:ChestRole.ALCHEMIST);
                input=WorkChestAccess.at(level,source);input.setItem(0,new ItemStack(Items.COAL,11));
                if(kind==PetKind.ALCHEMIST)pet.setIngredientChest(source);
                else {var roster=PetRosterData.get(level.getServer());roster.track(pet);roster.toggleCourierSource(owner,pet.getUUID(),source.asLong());}
            }
            var initial=cargo(pet);int xp=pet.workExperience();var marker=level.getBlockState(target);var stored=input;int ticks=pet.tickCount;
            pet.setFollowing(true);h.assertTrue(pet.shouldFollowOwner(),"missing chest must not suspend the player's follow toggle");pet.setFollowing(false);
            h.runAfterDelay(220,()-> {
                h.assertTrue(pet.tickCount>ticks+180,"pet really received native entity ticks");
                h.assertTrue(pet.isAlive() && pet.chestPos()==null && !pet.hasWorkLocation(),"area alone never creates a job chest");
                h.assertTrue(pet.status().equals(kind==PetKind.COURIER?"Ana depo seçilmedi":"Sandık seçilmedi"),"clear missing storage status: "+pet.status());
                h.assertTrue(cargo(pet).equals(initial) && pet.workExperience()==xp,"cargo and mastery unchanged while waiting");
                h.assertTrue(level.getBlockState(target).equals(marker),"productive target stays intact");
                h.assertTrue(!PetWorkChunks.eligible(pet) && !PetWorkChunks.get(level).remembers(pet.getUUID()) && PetWorkChunks.get(level).centerCount(pet.getUUID())==0,"area-only pet holds no work chunk leases");
                if(kind==PetKind.MINER)h.assertTrue(pet.miningTripMode()==0 && pet.miningTrail().isEmpty() && pet.miningVisited().isEmpty() && pet.miningWorkStarted()==0 && !pet.miningClockActive(),"no mining route, clock, hidden dig or return without a chest");
                if(stored!=null)h.assertTrue(stored.countItem(Items.COAL)==11 && pet.alchemyPoints()==0,"unassigned output/depot prevents processing or transfer");
                for(var cow:animals) {h.assertTrue(cow.isAlive() && !cow.isInLove(),"no animal work without chest");cow.discard();}
                System.out.println("AREA_ONLY "+kind+" ticks="+(pet.tickCount-ticks)+" status="+pet.status()+" cargo=preserved");
                pet.discard();chunks(h,site,false);h.succeed();
            });
        });
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void settingMinerTripMinutesWithoutChestMustNotShowRunningClock(GameTestHelper h) {
        var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(h.getLevel());miner.tame(h.makeMockServerPlayerInLevel());
        miner.setArea(new BlockPos(0,64,0),new BlockPos(8,68,8));miner.setWorkEnabled(true);miner.satiety(75);miner.setMiningTripMinutes(5);
        h.assertTrue(!miner.hasWorkLocation() && !miner.miningClockActive(),"timer is paused immediately when no chest is assigned");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1100)
    public void minerStartsAfterChestAssignmentAndSafelyStopsWhenChestIsBroken(GameTestHelper h) {
        var level=h.getLevel();var site=site(6);chunks(h,site,true);PetEntity[] live={null};int[] age={0};boolean[] assigned={false},removed={false},finished={false};
        var ore=site.east(2);var home=site.west(2);ServerPlayer[] owner={null};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site))return;owner[0]=h.makeMockServerPlayerInLevel();live[0]=pet(h,PetKind.MINER,owner[0],site);level.setBlock(ore,Blocks.IRON_ORE.defaultBlockState(),2);return;
            }
            var miner=live[0];if(finished[0])return;age[0]++;h.assertTrue(miner.isAlive(),"miner survives configuration changes: age="+age[0]+" removal="+miner.getRemovalReason()+" health="+miner.getHealth()+" lastDamage="+(miner.getLastDamageSource()==null?"none":miner.getLastDamageSource().getMsgId())+" pos="+miner.position()+" site="+site+" assigned="+assigned[0]+" removed="+removed[0]);
            if(age[0]==100) {
                h.assertTrue(level.getBlockState(ore).is(Blocks.IRON_ORE) && miner.inventory().countItem(Items.DIAMOND)==7,"no work during first chestless phase");
                level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner[0].getUUID(),ChestRole.MINER);miner.setChest(home);assigned[0]=true;
            }
            if(!assigned[0] || removed[0] || !level.getBlockState(ore).isAir())return;
            h.assertTrue(miner.inventory().countItem(Items.RAW_IRON)+miner.chest().countItem(Items.RAW_IRON)==1,"real assigned miner resumes and mines the nearby iron exactly once");
            h.assertTrue(miner.miningClockActive(),"valid resumed mining still runs its normal trip clock");
            removed[0]=true;var initial=cargo(miner);level.destroyBlock(home,true);
            h.runAfterDelay(100,()-> {
                h.assertTrue(miner.chestPos()==null && !miner.hasWorkLocation() && !miner.miningClockActive(),"broken chest removes active work/return destination");
                h.assertTrue(miner.status().equals("Sandık seçilmedi") && miner.miningTripMode()==0 && miner.miningTrail().isEmpty(),"miner waits rather than searching forever for the removed chest");
                h.assertTrue(cargo(miner).equals(initial) && miner.isAlive(),"removing chest preserves carried items and pet");
                h.assertTrue(!PetWorkChunks.get(level).remembers(miner.getUUID()) && PetWorkChunks.get(level).centerCount(miner.getUUID())==0,"removed chest releases work tickets");
                finished[0]=true;miner.discard();chunks(h,site,false);h.succeed();
            });
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void hungryChestlessMinerWaitsSafelyAndCanEatItsOwnFood(GameTestHelper h) {
        var level=h.getLevel();var site=site(7);chunks(h,site,true);boolean[] started={false};
        h.onEachTick(()-> {
            if(started[0] || !level.isPositionEntityTicking(site))return;started[0]=true;
            var miner=pet(h,PetKind.MINER,h.makeMockServerPlayerInLevel(),site);miner.satiety(0);var initial=cargo(miner);level.setBlock(site.east(2),Blocks.IRON_ORE.defaultBlockState(),2);
            h.runAfterDelay(80,()-> {
                h.assertTrue(miner.isAlive() && miner.satiety()==0 && miner.status().equals("Aç: yiyecek bekliyor"),"zero hunger with no chest/basket waits safely");
                h.assertTrue(cargo(miner).equals(initial) && miner.miningTrail().isEmpty() && miner.miningTripMode()==0,"no null-chest return or cargo loss when hungry");
                miner.foodInventory().setItem(0,new ItemStack(Items.APPLE,7));
                h.runAfterDelay(180,()-> {
                    h.assertTrue(miner.satiety()==100 && miner.status().equals("Sandık seçilmedi"),"stored food fills hunger but does not start mining without job chest");
                    h.assertTrue(miner.foodInventory().countItem(Items.APPLE)==0 && cargo(miner).equals(initial) && level.getBlockState(site.east(2)).is(Blocks.IRON_ORE),"food consumption and carried ore/diamonds remain separate");
                    miner.discard();chunks(h,site,false);h.succeed();
                });
            });
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500)
    public void keeperNeedsChunkSelectionRatherThanChestOrOrdinaryArea(GameTestHelper h) {
        var level=h.getLevel();var site=site(8);chunks(h,site,true);boolean[] started={false};
        h.onEachTick(()-> {
            if(started[0] || !level.isPositionEntityTicking(site))return;started[0]=true;
            var keeper=pet(h,PetKind.LOADER,h.makeMockServerPlayerInLevel(),site);
            h.runAfterDelay(60,()-> {
                h.assertTrue(keeper.chestPos()==null && !keeper.hasWorkLocation() && keeper.status().equals("Bekçi asasıyla chunk seç"),"ordinary area is not a keeper chunk assignment");
                h.assertTrue(keeper.keeper().select(keeper,site)==null,"keeper accepts its own selection without storage");
                h.runAfterDelay(100,()-> {
                    h.assertTrue(keeper.isAlive() && keeper.chestPos()==null && keeper.hasWorkLocation() && keeper.status().startsWith("Bölgeyi koruyor:"),"selected keeper genuinely patrols without a chest");
                    h.assertTrue(PetWorkChunks.eligible(keeper) && PetWorkChunks.get(level).centerCount(keeper.getUUID())>0,"keeper chunk leases active without job chest");
                    keeper.setWorkEnabled(false);keeper.discard();chunks(h,site,false);h.succeed();
                });
            });
        });
    }
}

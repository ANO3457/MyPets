package com.mayk.sinek;

import java.util.UUID;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;

public class ChestGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=600)
    public void farmerTimerLatchesReturnAndDepositsMixedVanillaAndModCargo(GameTestHelper h) {
        var level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel();BlockPos chest=pos(h,1,2,1);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.FARMER);
        var farmer=pet(level,PetKind.FARMER,owner.getUUID(),chest);farmer.setArea(chest,chest.east(12).south(4));
        // Always something productive to plant, so the timer (not idle detection) must send it home.
        farmer.setArea(chest,chest.east(32).south(24));farmer.setCrop("wheat");
        for(int dx=6;dx<=31;dx++)for(int dz=1;dz<=23;dz++)level.setBlock(chest.offset(dx,-1,dz),Blocks.FARMLAND.defaultBlockState(),3);
        inventory(level,chest).setItem(0,new ItemStack(Items.WHEAT_SEEDS,64));
        farmer.setPos(chest.getX()+10.5,chest.getY()+1,chest.getZ()+2.5);
        farmer.inventory().setItem(0,new ItemStack(Items.PUMPKIN,4));farmer.inventory().setItem(1,new ItemStack(Items.MELON_SLICE,5));
        farmer.inventory().setItem(2,new ItemStack(Items.CARROT,15));farmer.inventory().setItem(3,new ItemStack(CompatibilityFixtures.MOD_FRUIT,3));
        farmer.inventory().setItem(4,new ItemStack(Items.BONE_MEAL,2));farmer.setWorkEnabled(true);
        farmer.tickCount=307; // Work interval later varies with mastery and reward.
        farmer.rewardWork("crop:wheat",100);farmer.rewardWork("crop:wheat",100);
        h.succeedWhen(()-> {
            h.assertTrue(inventory(level,chest).countItem(Items.PUMPKIN)==4 && inventory(level,chest).countItem(Items.MELON_SLICE)==5
                && inventory(level,chest).countItem(Items.CARROT)==15 && inventory(level,chest).countItem(CompatibilityFixtures.MOD_FRUIT)==3,
                "return persists across work ticks until all mixed cargo reaches the real chest");
            h.assertTrue(!PetWork.hasCargo(farmer),"no harvest type stays stuck in carried inventory");
            farmer.setWorkEnabled(false);h.succeed();
        });
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=240)
    public void distantWorkerAllowsNormalPlantRandomTicksWithoutNearbyPlayers(GameTestHelper h) {GT.vanillaRandomTicks(h.getLevel());
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        BlockPos chest=pos(h,2,2,2).south(1024);level.getChunk(chest);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.FARMER);
        var farmer=pet(level,PetKind.FARMER,owner.getUUID(),chest);farmer.setArea(chest,chest.east());farmer.setWorkEnabled(true);
        var chunk=new net.minecraft.world.level.ChunkPos(chest);int startY=((chest.getY()>>4)+2)*16;
        for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++)
            level.setBlock(new BlockPos(chunk.getMinBlockX()+x,startY+y,chunk.getMinBlockZ()+z),CompatibilityFixtures.GROWING_BLOCK.defaultBlockState(),2);
        CompatibilityFixtures.GROWTH_TICKS.put(chunk.toLong(),0);PetWorkChunks.track(farmer);
        h.succeedWhen(()-> {
            h.assertTrue(CompatibilityFixtures.GROWTH_TICKS.getOrDefault(chunk.toLong(),0)>0,
                "actual randomTick reaches remote growing blocks while the assigned tame worker is active: job="+PetWorkChunks.get(level).remembers(farmer.getUUID())+" centers="+PetWorkChunks.get(level).centerCount(farmer.getUUID())+" blockTicking="+level.shouldTickBlocksAt(chunk.toLong())+" loaded="+(level.getChunkSource().getChunkNow(chunk.x,chunk.z)!=null)+" growing="+GT.field(PetWorkChunks.get(level),"growing")+" chunk="+chunk.toLong()+" spawnAllowed="+level.isNaturalSpawningAllowed(chunk)+" farmerAlive="+farmer.isAlive()+" area="+farmer.cornerOne()+"/"+farmer.cornerTwo()+" visible="+(level.getEntity(farmer.getUUID())!=null));
            h.assertTrue(level.players().stream().noneMatch(player->!player.isSpectator()
                && player.distanceToSqr(chest.getX(),player.getY(),chest.getZ())<128*128),"no nearby player supplies vanilla random ticking");
            farmer.setWorkEnabled(false);farmer.discard();h.succeed();
        });
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700)
    public void distantTameAlchemistKeepsTickingAndTicketsAreReleased(GameTestHelper h) {
        var level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel();
        BlockPos output=pos(h,2,2,2).east(1024),input=output.east(2);
        level.getChunk(output);
        level.setBlock(output,Blocks.CHEST.defaultBlockState(),3);
        level.setBlock(input,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.reserveOutput(level,output,owner.getUUID());
        WorkChestAccess.mark(level,input,owner.getUUID(),ChestRole.ALCHEMIST);
        var worker=pet(level,PetKind.ALCHEMIST,owner.getUUID(),output);
        worker.setIngredientChest(input);worker.setFollowing(true);worker.setWorkEnabled(true);
        inventory(level,input).setItem(0,new ItemStack(Items.DIAMOND,4));
        PetWorkChunks.track(worker);
        var data=PetWorkChunks.get(level);
        h.assertTrue(PetWorkChunks.load(data.save(new net.minecraft.nbt.CompoundTag(),h.getLevel().registryAccess())).remembers(worker.getUUID()),
            "assigned active worker survives the server save/load index");
        var completed=new java.util.concurrent.atomic.AtomicBoolean();
        h.runAfterDelay(650,()-> {
            var current=(PetEntity)level.getEntity(worker.getUUID());
            h.assertTrue(completed.get(),"remote alchemy incomplete: bottles="+inventory(level,output).countItem(Items.EXPERIENCE_BOTTLE)+" input="+inventory(level,input).countItem(Items.DIAMOND)+" live="+(current==null?"missing":current.position()+" points="+current.alchemyPoints()+" "+current.status()));
        });
        h.onEachTick(()-> {
            if(completed.get()) return;
            if(inventory(level,output).countItem(Items.EXPERIENCE_BOTTLE)!=2) return;
            completed.set(true);
            // The initial fixture may unload before its first asynchronous ticket completes.
            // Resolve the live identity, just as restart recovery must do after loading its saved chunk.
            var live=(PetEntity)level.getEntity(worker.getUUID());
            h.assertTrue(live!=null && live.distanceToSqr(owner)>512*512 && level.isPositionEntityTicking(live.blockPosition()),
                "actual entity ticks process and deliver cargo over 1000 blocks away from owner");
            h.assertTrue(data.centerCount(worker.getUUID())>0 && data.centerCount(worker.getUUID())<=PetWorkChunks.MAX_CENTERS,
                "bounded transient tickets keep remote job active");
            h.assertTrue(!level.getForcedChunks().contains(new net.minecraft.world.level.ChunkPos(output).toLong()),
                "does not add permanent vanilla forceloads");
            live.setWorkEnabled(false);
            h.assertTrue(data.centerCount(worker.getUUID())==0 && !data.remembers(worker.getUUID()),"job off releases tickets immediately");
            live.setWorkEnabled(true);PetWorkChunks.track(live);
            h.succeedWhen(()-> {
                h.assertTrue(data.centerCount(worker.getUUID())>0,"re-enabled job gets tickets again");
                var current=(PetEntity)level.getEntity(worker.getUUID());
                h.assertTrue(current!=null,"worker resolves to its currently loaded entity identity");
                PetPouchItem.capture(current,owner,new ItemStack(Sinek.PET_POUCH));
                h.assertTrue(current.isRemoved(),"pouch capture removes remote worker");
                h.assertTrue(data.centerCount(worker.getUUID())==0,"pouch capture releases runtime tickets: "+data.centerCount(worker.getUUID()));
                h.assertTrue(!data.remembers(worker.getUUID()),"pouch capture removes restart record");
            });
        });
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void wildUnassignedAndOfflinePetsDoNotLoadChunks(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos chest=pos(h,2,2,2);
        var wild=Sinek.PET_TYPES.get(PetKind.COURIER).create(level);
        wild.setChest(chest);wild.setWorkEnabled(true);PetWorkChunks.track(wild);
        var data=PetWorkChunks.get(level);
        h.assertTrue(!data.remembers(wild.getUUID()) && data.centerCount(wild.getUUID())==0,"wild pets never receive work tickets");
        var unassigned=Sinek.PET_TYPES.get(PetKind.MINER).create(level);unassigned.setTame(true,true);unassigned.setOwnerUUID(owner.getUUID());
        unassigned.setWorkEnabled(true);PetWorkChunks.track(unassigned);
        h.assertTrue(!data.remembers(unassigned.getUUID()),"taming alone does not force-load a chunk");
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.COURIER);
        var worker=pet(level,PetKind.COURIER,owner.getUUID(),chest);worker.setWorkEnabled(true);PetWorkChunks.track(worker);
        h.runAfterDelay(25,()-> {
            h.assertTrue(data.centerCount(worker.getUUID())>0,"online owner's assigned worker has tickets");
            level.removePlayerImmediately(owner,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            h.runAfterDelay(25,()-> {
                h.assertTrue(data.centerCount(worker.getUUID())>0 && data.centerCount(worker.getUUID())<=PetWorkChunks.MAX_CENTERS && data.remembers(worker.getUUID()),
                    "assigned worker keeps working for an offline owner with bounded work tickets and its job record");
                worker.discard();h.assertTrue(!data.remembers(worker.getUUID()),"discarded worker cannot reload as a ghost job");
                h.succeed();
            });
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void minerClearsDripstoneAndModdedPartialShapesWithoutBreakingStorage(GameTestHelper h) {
        var level=h.getLevel();BlockPos chest=pos(h,1,2,1),spike=pos(h,3,2,3),target=spike.east();
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);var miner=pet(level,PetKind.MINER,UUID.randomUUID(),chest);
        miner.setArea(pos(h,1,1,1),pos(h,5,4,5));
        miner.setPos(spike.getX()-.5,spike.getY()+.18,spike.getZ()+.5);
        level.setBlock(spike.above(),Blocks.DRIPSTONE_BLOCK.defaultBlockState(),3);
        level.setBlock(spike,Blocks.POINTED_DRIPSTONE.defaultBlockState()
            .setValue(net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION,Direction.DOWN),3);
        h.assertTrue(!MinerTravel.clear(miner,level,target),"swept body rejects the real hanging spike");
        h.assertTrue(MinerWork.diggable(level,spike,true),"pointed dripstone can be excavated");
        for(int i=0;i<3;i++)h.assertTrue(MinerWork.clearBodyObstacle(miner,level,target,false),"work leg actively clears the body obstacle");
        h.assertTrue(level.getBlockState(spike).isAir() && MinerTravel.clear(miner,level,target),"dripstone removed and corridor becomes traversable");
        level.setBlock(spike,CompatibilityFixtures.CAVE_SPIKE.defaultBlockState(),3);
        h.assertTrue(MinerWork.diggable(level,spike,true) && !MinerTravel.clear(miner,level,target),"modded pickaxe-mined partial shape is detected");
        for(int i=0;i<3;i++)h.assertTrue(MinerWork.clearBodyObstacle(miner,level,target,true),"return leg clears the modded obstacle");
        h.assertTrue(level.getBlockState(spike).isAir(),"modded cave formation does not trap the miner");
        level.setBlock(spike,Blocks.CHEST.defaultBlockState(),3);
        h.assertTrue(!MinerWork.clearBodyObstacle(miner,level,target,true) && level.getBlockState(spike).is(Blocks.CHEST),"storage inventories stay protected");
        level.setBlock(spike,Blocks.BEDROCK.defaultBlockState(),3);
        h.assertTrue(!MinerWork.clearBodyObstacle(miner,level,target,true),"unbreakable obstacles require a detour");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void loadedPetSpawnWorksWithAnimalsAndRespectsOwnCap(GameTestHelper h) {
        var level=h.getLevel(); BlockPos origin=pos(h,2,2,2).west(768);
        BlockPos center=new BlockPos((origin.getX()>>4)*16+8,origin.getY(),(origin.getZ()>>4)*16+8);
        level.getChunk(center);level.setChunkForced(center.getX()>>4,center.getZ()>>4,true);
        h.runAfterDelay(40,()-> {
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
                BlockPos spot=center.offset(dx,0,dz);
                level.setBlock(spot.below(),Blocks.STONE.defaultBlockState(),3);
                level.setBlock(spot,Blocks.AIR.defaultBlockState(),3);
                level.setBlock(spot.above(),Blocks.AIR.defaultBlockState(),3);
            }
            for(int i=0;i<12;i++) {
                var cow=net.minecraft.world.entity.EntityType.COW.create(level);
                cow.setNoAi(true);cow.setPersistenceRequired();cow.setPos(center.getX()+4,center.getY(),center.getZ()+4);level.addFreshEntity(cow);
            }
            var spawned=new java.util.concurrent.atomic.AtomicBoolean();
            h.succeedWhen(()-> {
            if(!spawned.get()) {
                h.assertTrue(PetSpawning.trySpawnAt(level,center,net.minecraft.util.RandomSource.create(42)),"real spawn waits for loaded entities and terrain lighting: biome="+level.getBiome(center).unwrapKey()+" light="+level.getRawBrightness(center,0)+" indexed="+level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(center).toLong())+" cooldown="+PetSpawning.cooldownAllows(level,center));
                spawned.set(true);
            }
            var first=level.getEntitiesOfClass(PetEntity.class,new AABB(center).inflate(128),pet->!pet.isTame());
            h.assertTrue(!first.isEmpty(),"spawn indexes on next world tick");
            if(first.size()<PetSpawning.MAX_LOCAL_WILD) {
                var resident=Sinek.PET_TYPES.get(first.size()==1?PetKind.CARETAKER:PetKind.FARMER).create(level);
                resident.setNoAi(true);resident.setPos(center.getX()+4,center.getY(),center.getZ()-4);level.addFreshEntity(resident);
                h.assertTrue(false,"waiting for manually added cap residents to index");
            }
            h.assertTrue(!PetSpawning.populationAllows(level,center),"three wild pets fill the shared local cap");
            h.assertTrue(!PetSpawning.trySpawnAt(level,center.east(),net.minecraft.util.RandomSource.create(44)),"three wild pets prevent a fourth spawn");
            BlockPos unloaded=new BlockPos(1000000,64,1000000);
            h.assertTrue(!PetSpawning.trySpawnAt(level,unloaded,net.minecraft.util.RandomSource.create(45)),"new spawner never forces an unloaded chunk");
            level.setChunkForced(center.getX()>>4,center.getZ()>>4,false);
            h.succeed();
            });
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void selectedLootTablesAddRareEggsAlongsideNormalLoot(GameTestHelper h) {
        var manager=h.getLevel().getServer().reloadableRegistries();
        var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel())
            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,
                net.minecraft.world.phys.Vec3.atCenterOf(pos(h,1,2,1)))
            .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        var seen=java.util.EnumSet.noneOf(PetKind.class);
        for(var entry:PetEggLoot.CHESTS.entrySet()) {
            var table=manager.getLootTable(GT.lootKey(entry.getKey()));
            h.assertTrue(table!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"configured chest table exists: "+entry.getKey());
            int eggs=0,ordinary=0;
            for(int sample=1;sample<=256;sample++) {
                var drops=table.getRandomItems(params,sample*341873128712L);
                int perChest=0;
                for(ItemStack stack:drops) {
                    PetKind kind=Sinek.PET_EGGS.entrySet().stream().filter(egg->stack.is(egg.getValue())).map(java.util.Map.Entry::getKey).findFirst().orElse(null);
                    if(kind==null) {ordinary+=stack.getCount();continue;}
                    h.assertTrue(PetEggLoot.withCopier(entry.getValue()).contains(kind),"only configured profession egg (plus the copier beside a keeper) appears in "+entry.getKey());
                    seen.add(kind);perChest+=stack.getCount();
                }
                h.assertTrue(perChest<=1,"one optional egg maximum: "+entry.getKey()+" drops="+drops);eggs+=perChest;
            }
            h.assertTrue(eggs>0 && eggs<64 && ordinary>0,"real loaded table produces rare eggs while retaining normal loot: "+entry.getKey());
        }
        h.assertTrue(seen.size()==java.util.Arrays.stream(PetKind.values()).filter(kind->kind!=PetKind.ENERGY || EnergySystem.isAe2Loaded()).count(),"every profession is obtainable from real loot (Energy only with AE2): "+seen);
        var bonus=manager.getLootTable(GT.lootKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft","chests/spawn_bonus_chest")));
        for(int sample=1;sample<=32;sample++) for(ItemStack stack:bonus.getRandomItems(params,sample*341873128712L))
            h.assertTrue(Sinek.PET_EGGS.values().stream().noneMatch(stack::is),"unconfigured chest gets no eggs");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void alchemistUsesTwoChestsWithoutAreaAndNeverFollowsWhileWorking(GameTestHelper h) {
        var level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel();
        BlockPos output=pos(h,1,2,1),input=pos(h,3,2,3);
        level.setBlock(output,Blocks.CHEST.defaultBlockState(),3);
        level.setBlock(input,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.reserveOutput(level,output,owner.getUUID());
        WorkChestAccess.mark(level,input,owner.getUUID(),ChestRole.ALCHEMIST);
        var alchemist=pet(level,PetKind.ALCHEMIST,owner.getUUID(),output);
        alchemist.setIngredientChest(input); alchemist.setFollowing(true);
        owner.setPos(input.getX()+48,input.getY()+1,input.getZ());
        h.assertTrue(alchemist.getOwner()==owner,"test has a live distant owner to exercise real following");
        alchemist.setWorkEnabled(true);
        inventory(level,input).setItem(0,new ItemStack(Items.DIAMOND,4));
        h.onEachTick(()-> {
            h.assertTrue(alchemist.areaVolume()==0,"alchemy does not need corner selection");
            h.assertTrue(!alchemist.shouldFollowOwner(),"active alchemist stays on its job even with follow preference enabled");
            h.assertTrue(alchemist.distanceToSqr(owner)>32*32,"real entity tick never teleports to distant owner");
        });
        h.succeedWhen(()-> {
            h.assertTrue(inventory(level,output).countItem(Items.EXPERIENCE_BOTTLE)==2,"real ticks collect input, process and deposit both bottles without area");
            h.assertTrue(inventory(level,input).isEmpty() && alchemist.inventory().isEmpty(),"full batch delivered exactly once");
            alchemist.setWorkEnabled(false);
            h.assertTrue(alchemist.shouldFollowOwner(),"turning job off restores enabled following");
            alchemist.setFollowing(false);
            h.assertTrue(!alchemist.shouldFollowOwner(),"explicit follow off is respected");
            NewPetWork.cancel(alchemist);
        });
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void courierKeepsStockingSelectedBasketBeyondThreeStacks(GameTestHelper h) {
        var level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel();
        BlockPos depot=pos(h,1,2,1),basket=pos(h,5,2,5);
        level.setBlock(depot,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.mark(level,depot,owner.getUUID(),ChestRole.COURIER);
        level.setBlock(basket,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);
        ChestRegistry.get(level.getServer()).put(level,basket,owner.getUUID(),ChestRole.FOOD);
        var courier=pet(level,PetKind.COURIER,owner.getUUID(),depot);
        var roster=PetRosterData.get(level.getServer());roster.track(courier);
        Container main=WorkChestAccess.at(level,depot),food=WorkChestAccess.at(level,basket);
        for(int i=0;i<3;i++)food.setItem(i,new ItemStack(Items.CARROT,64));
        main.setItem(0,new ItemStack(Items.CARROT,64));main.setItem(1,new ItemStack(Items.APPLE,7));main.setItem(2,new ItemStack(Items.COAL,42));
        for(int i=0;i<3;i++)NewPetWork.tick(courier,level);
        h.assertTrue(courier.inventory().isEmpty() && main.countItem(Items.CARROT)==64,"unselected basket receives nothing");
        h.assertTrue(roster.toggleCourierBasket(owner,courier.getUUID(),basket.asLong()),"owner selects destination");
        // A previous empty check is allowed to expire; successful deliveries must not add another delay.
        h.runAfterDelay(101,()-> {
            for(int trip=0;trip<2;trip++) {
                courier.setPos(depot.getX()+.5,depot.getY()+1,depot.getZ()+.5);
                for(int i=0;i<3;i++)NewPetWork.tick(courier,level);
                h.assertTrue(CourierFood.count(courier.inventory())>0,"next food shipment starts even above 192 and without post-delivery delay");
                courier.setPos(basket.getX()+.5,basket.getY()+1,basket.getZ()+.5);
                for(int i=0;i<3;i++)NewPetWork.tick(courier,level);
            }
            h.assertTrue(food.countItem(Items.CARROT)==256 && food.countItem(Items.APPLE)==7,"all available fruit and vegetables delivered into actual free space");
            h.assertTrue(main.countItem(Items.COAL)==42 && CourierFood.count(main)==0 && courier.inventory().isEmpty(),"nonfood stays in depot and food totals are preserved");
            NewPetWork.cancel(courier);h.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void spawningNeverReadsWorldWhileChunksAreGenerating(GameTestHelper h) {
        var generation=(net.minecraft.world.level.ServerLevelAccessor)java.lang.reflect.Proxy.newProxyInstance(
            getClass().getClassLoader(),new Class<?>[]{net.minecraft.world.level.ServerLevelAccessor.class},
            (proxy,method,args)->{throw new AssertionError("generation must not query live world: "+method.getName());});
        for(PetKind kind:PetKind.values()) {
            var type=Sinek.PET_TYPES.get(kind);
            h.assertTrue(!net.minecraft.world.entity.SpawnPlacements.checkSpawnRules(type,generation,
                net.minecraft.world.entity.MobSpawnType.CHUNK_GENERATION,BlockPos.ZERO,net.minecraft.util.RandomSource.create()),"registered generation rule rejects without world access");
            h.assertTrue(!PetSpawning.check(type,generation,net.minecraft.world.entity.MobSpawnType.NATURAL,
                BlockPos.ZERO,net.minecraft.util.RandomSource.create()),"non-live accessor also rejected before any query");
        }
        BlockPos far=new BlockPos(1000000,64,1000000);
        h.assertTrue(!PetSpawning.check(Sinek.PET_TYPES.get(PetKind.COURIER),h.getLevel(),
            net.minecraft.world.entity.MobSpawnType.NATURAL,far,net.minecraft.util.RandomSource.create()),"unloaded spawn never requests a chunk");
        h.assertTrue(!PetSpawning.village(h.getLevel(),far),"village probe ignores unloaded chunks");
        h.assertTrue(h.getLevel().getChunkSource().getChunkNow(far.getX()>>4,far.getZ()>>4)==null,"probe left remote chunk unloaded");
        h.succeed();
    }
    private static BlockPos pos(GameTestHelper helper, int x, int y, int z) { return helper.absolutePos(new BlockPos(x,y,z)); }
    private static Container inventory(ServerLevel level, BlockPos pos) { return (Container) level.getBlockEntity(pos); }
    private static void pair(ServerLevel level, BlockPos west) {
        var state = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
        level.setBlock(west, state.setValue(ChestBlock.TYPE, ChestType.RIGHT), 18);
        level.setBlock(west.east(), state.setValue(ChestBlock.TYPE, ChestType.LEFT), 18);
    }
    private static PetEntity pet(ServerLevel level, PetKind kind, UUID owner, BlockPos chest) {
        PetEntity pet = Sinek.PET_TYPES.get(kind).create(level);
        pet.setTame(true,true); pet.setOwnerUUID(owner); pet.setWorkEnabled(false);
        pet.setPos(chest.getX()+.5, chest.getY()+1, chest.getZ()+.5);
        level.addFreshEntity(pet);
        pet.setChest(chest);
        return pet;
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void oldJobItemPlacesNormalChestInSurvival(GameTestHelper h) {
        var player=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL); ServerLevel level=h.getLevel();
        BlockPos support=pos(h,2,1,2); level.setBlock(support,Blocks.STONE.defaultBlockState(),3);
        player.setPos(support.getX()+.5,support.getY()+1,support.getZ()+.5);
        ItemStack legacy=new ItemStack(Sinek.WORK_CHESTS.get(ChestRole.MINER).asItem(),2);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,legacy);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(support),Direction.UP,support,false);
        var context=new net.minecraft.world.item.context.UseOnContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,hit);
        legacy.getItem().useOn(context);
        h.assertTrue(level.getBlockState(support.above()).is(Blocks.CHEST),"legacy special item only places normal chest in survival");
        h.assertTrue(legacy.getCount()==1,"placement consumes exactly one chest");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void brokenDoubleChestResetsEveryPet(GameTestHelper h) {
        ServerLevel level = h.getLevel(); UUID owner = UUID.randomUUID();
        BlockPos first = pos(h,1,2,1), second = first.east(); pair(level, first);
        inventory(level, first).setItem(0, new ItemStack(Items.OAK_LOG,42));
        inventory(level, second).setItem(26, new ItemStack(Items.DIAMOND,7));
        h.assertTrue(WorkChestAccess.mark(level, first, owner, ChestRole.WOODCUTTER), "double marking succeeds");
        PetEntity a = pet(level, PetKind.WOODCUTTER, owner, first), b = pet(level, PetKind.WOODCUTTER, owner, second);
        UUID unloaded = UUID.randomUUID();
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        registry.bind(unloaded, new ChestRegistry.Binding(owner, level.dimension().location().toString(), second, null));
        level.destroyBlock(first, true);
        h.assertTrue(level.getBlockState(first).isAir(), "broken half stays gone");
        h.assertTrue(level.getBlockState(second).is(Blocks.CHEST), "surviving half becomes normal");
        h.assertTrue(level.getBlockState(second).getValue(ChestBlock.TYPE) == ChestType.SINGLE, "surviving half is single");
        h.assertTrue(inventory(level, second).getItem(26).getCount() == 7, "remaining diamonds preserved");
        h.assertTrue(a.chestPos() == null && b.chestPos() == null && registry.binding(unloaded).chest() == null,
            "loaded and unloaded pets all need assignment again");
        int chestDrops = level.getEntitiesOfClass(ItemEntity.class, new AABB(first).inflate(2)).stream()
            .filter(item -> item.getItem().is(Items.CHEST)).mapToInt(item -> item.getItem().getCount()).sum();
        h.assertTrue(chestDrops == 1, "breaking one half drops exactly one normal chest");
        h.assertTrue(ChestRegistry.load(registry.save(new net.minecraft.nbt.CompoundTag(),h.getLevel().registryAccess())).binding(unloaded).chest() == null,
            "offline invalidation survives save");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void reassignPreservesBothInventories(GameTestHelper h) {
        ServerLevel level=h.getLevel(); UUID owner=UUID.randomUUID();
        BlockPos first=pos(h,1,2,1), target=pos(h,1,2,5); pair(level,first); pair(level,target);
        inventory(level,first).setItem(0,new ItemStack(Items.OAK_LOG,17));
        inventory(level,first.east()).setItem(26,new ItemStack(Items.BIRCH_LOG,31));
        h.assertTrue(WorkChestAccess.mark(level,first,owner,ChestRole.WOODCUTTER),"first marked");
        PetEntity pet=pet(level,PetKind.WOODCUTTER,owner,first);
        pet.setChest(first.east());
        h.assertTrue(level.getBlockState(first).getBlock() instanceof WorkChestBlock,"other half is same assignment");
        h.assertTrue(WorkChestAccess.mark(level,target,owner,ChestRole.WOODCUTTER),"second marked");
        pet.setChest(target);
        h.assertTrue(level.getBlockState(first).is(Blocks.CHEST) && level.getBlockState(first.east()).is(Blocks.CHEST),"old pair restored");
        h.assertTrue(WorkChestAccess.partner(level,first).equals(first.east()),"old chest is still a normal double");
        h.assertTrue(inventory(level,first).getItem(0).getCount()==17 && inventory(level,first.east()).getItem(26).getCount()==31,
            "each old half retains its exact inventory");
        h.assertTrue(pet.chestPos().equals(target),"new assignment retained"); h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void sharingAndExpandedDepotOverflow(GameTestHelper h) {
        ServerLevel level=h.getLevel(); UUID owner=UUID.randomUUID();
        BlockPos first=pos(h,1,2,1), target=pos(h,1,2,5); pair(level,first); pair(level,target);
        WorkChestAccess.mark(level,first,owner,ChestRole.COURIER);
        PetEntity a=pet(level,PetKind.COURIER,owner,first), b=pet(level,PetKind.COURIER,owner,first.east());
        inventory(level,first).setItem(53,new ItemStack(Items.EMERALD,11));
        inventory(level,first.east()).setItem(0,new ItemStack(Items.IRON_INGOT,19));
        WorkChestAccess.mark(level,target,owner,ChestRole.COURIER); a.setChest(target);
        h.assertTrue(level.getBlockState(first).getBlock() instanceof WorkChestBlock,"shared depot preserved for other courier");
        b.setChest(target);
        h.assertTrue(level.getBlockEntity(first) instanceof ChestBlockEntity,"last courier leaving restores depot");
        h.assertTrue(inventory(level,first.east()).getItem(0).getCount()==19,"keeps items that fit");
        int overflow=level.getEntitiesOfClass(ItemEntity.class,new AABB(first).inflate(2)).stream()
            .filter(item->item.getItem().is(Items.EMERALD)).mapToInt(item->item.getItem().getCount()).sum();
        h.assertTrue(overflow==11,"expanded slots drop overflow exactly once"); h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void hoppersUseWholeDoubleAndBasket(GameTestHelper h) {
        ServerLevel level=h.getLevel(); UUID owner=UUID.randomUUID(); BlockPos chest=pos(h,1,2,1); pair(level,chest);
        WorkChestAccess.mark(level,chest,owner,ChestRole.MINER);
        Container storage=WorkChestAccess.at(level,chest);
        for(int i=0;i<53;i++)storage.setItem(i,new ItemStack(Items.STONE,64));
        BlockPos hopperPos=chest.west(); var hopperState=Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.EAST);
        level.setBlock(hopperPos,hopperState,3); HopperBlockEntity hopper=(HopperBlockEntity)level.getBlockEntity(hopperPos);
        hopper.setItem(0,new ItemStack(Items.DIAMOND,3)); HopperBlockEntity.pushItemsTick(level,hopperPos,hopperState,hopper);
        h.assertTrue(storage.getItem(53).is(Items.DIAMOND) && storage.getItem(53).getCount()==1 && hopper.getItem(0).getCount()==2,
            "real hopper reaches empty slot in the other half");
        BlockPos basket=pos(h,5,2,5); level.setBlock(basket,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);
        inventory(level,basket).setItem(0,new ItemStack(Items.CARROT,64));
        BlockPos below=basket.below(); level.setBlock(below,Blocks.HOPPER.defaultBlockState(),3);
        HopperBlockEntity receiver=(HopperBlockEntity)level.getBlockEntity(below);
        h.assertTrue(HopperBlockEntity.suckInItems(level,receiver),"real hopper pulls from basket");
        h.assertTrue(receiver.getItem(0).is(Items.CARROT) && inventory(level,basket).getItem(0).getCount()==63,"pull moves one item");
        BlockPos above=basket.above(); var down=Blocks.HOPPER.defaultBlockState(); level.setBlock(above,down,3);
        HopperBlockEntity supplier=(HopperBlockEntity)level.getBlockEntity(above); supplier.setItem(0,new ItemStack(Items.APPLE,4));
        HopperBlockEntity.pushItemsTick(level,above,down,supplier);
        h.assertTrue(inventory(level,basket).countItem(Items.APPLE)==1 && supplier.getItem(0).getCount()==3,"real hopper pushes into basket");
        h.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void courierDeliversOnlyFoodToSelectedBasket(GameTestHelper h) {
        ServerLevel level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel(); BlockPos depot=pos(h,1,2,1), basket=pos(h,5,2,5);
        level.setBlock(depot,Blocks.CHEST.defaultBlockState(),3); WorkChestAccess.mark(level,depot,owner.getUUID(),ChestRole.COURIER);
        level.setBlock(basket,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);
        ChestRegistry.get(level.getServer()).put(level,basket,owner.getUUID(),ChestRole.FOOD);
        PetEntity pet=pet(level,PetKind.COURIER,owner.getUUID(),depot);
        PetRosterData roster=PetRosterData.get(level.getServer()); roster.track(pet);
        h.assertTrue(roster.toggleCourierBasket(owner,pet.getUUID(),basket.asLong()),"owner selects basket");
        Container main=WorkChestAccess.at(level,depot); main.setItem(0,new ItemStack(Items.CARROT,64)); main.setItem(1,new ItemStack(Items.COAL,42));
        for(int i=0;i<3;i++)NewPetWork.tick(pet,level);
        h.assertTrue(pet.inventory().countItem(Items.CARROT)==64 && main.countItem(Items.COAL)==42,"takes food and leaves nonfood");
        pet.setPos(basket.getX()+.5,basket.getY()+1,basket.getZ()+.5);
        for(int i=0;i<3;i++)NewPetWork.tick(pet,level);
        h.assertTrue(inventory(level,basket).countItem(Items.CARROT)==64 && pet.inventory().isEmpty(),"physically delivers carried food");
        h.assertTrue(main.countItem(Items.CARROT)==0 && main.countItem(Items.COAL)==42,"depot removed food once and kept other stock");
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void courierStaffChoosesNativeDoubleAndForgetsBrokenHalf(GameTestHelper h) {
        var level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel();
        BlockPos depot=pos(h,1,2,1), source=pos(h,4,2,4); pair(level,source);
        level.setBlock(depot,Blocks.CHEST.defaultBlockState(),3); WorkChestAccess.mark(level,depot,owner.getUUID(),ChestRole.COURIER);
        var courier=pet(level,PetKind.COURIER,owner.getUUID(),depot); var roster=PetRosterData.get(level.getServer()); roster.track(courier);
        var wand=new ItemStack(Sinek.COURIER_WAND); CourierWandItem.bind(courier,owner,wand);
        owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,wand);
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(source.east()),Direction.UP,source.east(),false);
        Sinek.COURIER_WAND.useOn(new net.minecraft.world.item.context.UseOnContext(owner,net.minecraft.world.InteractionHand.MAIN_HAND,hit));
        h.assertTrue(roster.inventorySources(courier.getUUID(),level).size()==1,"ordinary double is one explicit source");
        var chosen=roster.inventorySources(courier.getUUID(),level).get(0);
        h.assertTrue(roster.selectedSource(courier.getUUID(),chosen) && level.getBlockState(source).is(Blocks.CHEST),"staff selects source without changing its look");
        // Two different log stacks require the newly learned two-stack carrying tier.
        for(int training=0;training<22;training++) courier.rewardWork("training",32);
        inventory(level,source).setItem(0,new ItemStack(Items.OAK_LOG,17)); inventory(level,source.east()).setItem(0,new ItemStack(Items.BIRCH_LOG,13));
        courier.setPos(source.getX()+.5,source.getY()+1,source.getZ()+.5);
        for(int i=0;i<3;i++)NewPetWork.tick(courier,level);
        h.assertTrue(courier.inventory().countItem(Items.OAK_LOG)==17 && courier.inventory().countItem(Items.BIRCH_LOG)==13,"collects from both halves before chest fills");
        level.destroyBlock(source.east(),false);
        h.assertTrue(roster.inventorySources(courier.getUUID(),level).isEmpty() && !roster.courierSourceSelected(courier.getUUID(),chosen.pos().asLong()),"destruction clears both halves from courier memory immediately");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void unassignedNearbyBasketIsListedAndChosen(GameTestHelper h) {
        var level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel(); BlockPos depot=pos(h,1,2,1), basket=pos(h,3,2,3);
        level.setBlock(depot,Blocks.CHEST.defaultBlockState(),3); WorkChestAccess.mark(level,depot,owner.getUUID(),ChestRole.COURIER);
        level.setBlock(basket,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);
        var courier=pet(level,PetKind.COURIER,owner.getUUID(),depot); var roster=PetRosterData.get(level.getServer()); roster.track(courier);
        var rows=roster.basketRows(courier.getUUID(),level);
        h.assertTrue(java.util.stream.IntStream.range(0,rows.size()).anyMatch(i -> rows.getCompound(i).getLong("Key")==basket.asLong()
            && rows.getCompound(i).getString("Pos").equals(basket.toShortString())),"nearby basket appears with exact coordinates before food wand assignment");
        h.assertTrue(roster.toggleCourierBasket(owner,courier.getUUID(),basket.asLong()),"owner can choose nearby unclaimed basket");
        h.assertTrue(ChestRegistry.get(level.getServer()).at(level,basket).owner().equals(owner.getUUID()),"selection records basket owner");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void fabricTransferUsesWholeDepotAndRollsBack(GameTestHelper h) {
        var level=h.getLevel(); UUID owner=UUID.randomUUID(); BlockPos depot=pos(h,1,2,1); pair(level,depot); WorkChestAccess.mark(level,depot,owner,ChestRole.COURIER);
        for(int i=0;i<54;i++)inventory(level,depot).setItem(i,new ItemStack(Items.COAL,64));
        inventory(level,depot.east()).setItem(53,new ItemStack(Items.DIAMOND,7));
        var storage=net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.find(level,depot,Direction.EAST);
        var variant=net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.DIAMOND);
        try(var tx=net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
            h.assertTrue(storage.extract(variant,3,tx)==3,"automation extracts from the far half through Fabric API");
        }
        h.assertTrue(inventory(level,depot.east()).countItem(Items.DIAMOND)==7,"aborted transaction restores stock");
        try(var tx=net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
            h.assertTrue(storage.extract(variant,3,tx)==3,"committed extraction succeeds"); tx.commit();
        }
        h.assertTrue(inventory(level,depot.east()).countItem(Items.DIAMOND)==4,"committed extraction removes exactly three");
        var apple=net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.APPLE);
        try(var tx=net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
            h.assertTrue(storage.insert(apple,64,tx)==64,"near half full still allows insertion into the far half"); tx.commit();
        }
        h.assertTrue(inventory(level,depot.east()).countItem(Items.APPLE)==64,"inserted cargo is in real far-half storage");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void minerShortcutChecksBodyWaterAndLava(GameTestHelper h) {
        var level=h.getLevel(); BlockPos start=pos(h,1,2,1), end=start.east(4);
        var miner=pet(level,PetKind.MINER,UUID.randomUUID(),start); miner.setPos(start.getX()+.5,start.getY()+.18,start.getZ()+.5);
        h.assertTrue(MinerTravel.clear(miner,level,end),"open passage is a real shortcut");
        level.setBlock(start.east(2),Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(!MinerTravel.clear(miner,level,end),"wall blocks shortcut");
        level.setBlock(start.east(2),Blocks.WATER.defaultBlockState(),3);
        h.assertTrue(MinerTravel.clear(miner,level,end),"water is traversable");
        level.setBlock(start.east(2),Blocks.LAVA.defaultBlockState(),3);
        h.assertTrue(!MinerTravel.clear(miner,level,end),"lava cannot be shortcut through");
        level.setBlock(start.east(2),Blocks.AIR.defaultBlockState(),3);
        miner.setPos(start.getX()+.5,start.getY()+.8,start.getZ()+.5); level.setBlock(start.above(),Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(!MinerTravel.clear(miner,level,end),"body collision with low ceiling blocks shortcut even with a clear center ray");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void farmerHarvestsPumpkinAndMelonButKeepsStems(GameTestHelper h) {
        var level=h.getLevel(); UUID owner=UUID.randomUUID(); BlockPos chest=pos(h,1,2,1), pumpkin=pos(h,3,2,3), melon=pos(h,5,2,3);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3); WorkChestAccess.mark(level,chest,owner,ChestRole.FARMER);
        for(BlockPos fruit:java.util.List.of(pumpkin,melon)) { level.setBlock(fruit.below(),Blocks.FARMLAND.defaultBlockState(),3); level.setBlock(fruit.west().below(),Blocks.FARMLAND.defaultBlockState(),3); }
        level.setBlock(pumpkin,Blocks.PUMPKIN.defaultBlockState(),3); level.setBlock(pumpkin.west(),Blocks.ATTACHED_PUMPKIN_STEM.defaultBlockState().setValue(net.minecraft.world.level.block.AttachedStemBlock.FACING,Direction.EAST),3);
        level.setBlock(melon,Blocks.MELON.defaultBlockState(),3); level.setBlock(melon.west(),Blocks.ATTACHED_MELON_STEM.defaultBlockState().setValue(net.minecraft.world.level.block.AttachedStemBlock.FACING,Direction.EAST),3);
        var farmer=pet(level,PetKind.FARMER,owner,chest); farmer.setArea(chest,melon); farmer.setCrop("auto"); farmer.setPos(pumpkin.getX()+.5,pumpkin.getY()+1,pumpkin.getZ()+.5);
        farmer.workTarget(pumpkin);
        h.onEachTick(()-> {
            // Exercise harvesting independently of navigation through an empty test structure.
            if (farmer.workTarget()!=null) {
                BlockPos target=farmer.workTarget();
                farmer.setPos(target.getX()+.5,target.getY()+1,target.getZ()+.5);
            }
            PetWork.tick(farmer);
        });
        h.succeedWhen(()-> {
            h.assertTrue(farmer.inventory().countItem(Items.PUMPKIN)>0 && farmer.inventory().countItem(Items.MELON_SLICE)>0,"both fruit types harvested into real cargo");
            h.assertTrue(level.getBlockState(pumpkin.west()).getBlock() instanceof net.minecraft.world.level.block.StemBlock,"pumpkin stem kept");
            h.assertTrue(level.getBlockState(melon.west()).getBlock() instanceof net.minecraft.world.level.block.StemBlock,"melon stem kept");
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void netherTreeRecognitionAndMotivation(GameTestHelper h) {
        h.assertTrue(WoodCompatibility.log(Blocks.CRIMSON_STEM.defaultBlockState()) && WoodCompatibility.log(Blocks.WARPED_STEM.defaultBlockState()),"both nether stems recognized");
        h.assertTrue(WoodCompatibility.soil(Blocks.CRIMSON_NYLIUM.defaultBlockState()) && WoodCompatibility.soil(Blocks.WARPED_NYLIUM.defaultBlockState()),"nether forest soil recognized");
        h.assertTrue(WoodCompatibility.canopy(Blocks.WARPED_WART_BLOCK.defaultBlockState()) && WoodCompatibility.canopy(Blocks.NETHER_WART_BLOCK.defaultBlockState()),"fungus canopy counts as tree crown");
        var miner=pet(h.getLevel(),PetKind.MINER,UUID.randomUUID(),pos(h,1,2,1));
        int before=miner.workUrge(); miner.rewardWork("ore:diamond",30);
        h.assertTrue(miner.workUrge()<before && miner.dopamine()==30,"success reduces desire while increasing satisfaction");
        int experience=miner.workExperience(); miner.tickCount=40; miner.tick();
        h.assertTrue(miner.dopamine()==29 && miner.workExperience()==experience,"satisfaction fades but mastery experience persists");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void courierExtractsFromFabricOnlyModStorage(GameTestHelper h) {
        var level=h.getLevel(); var owner=h.makeMockServerPlayerInLevel(); BlockPos depot=pos(h,1,2,1), source=pos(h,3,2,3);
        level.setBlock(depot,Blocks.CHEST.defaultBlockState(),3); WorkChestAccess.mark(level,depot,owner.getUUID(),ChestRole.COURIER);
        level.setBlock(source,CompatibilityFixtures.BLOCK.defaultBlockState(),3);
        var external=(CompatibilityFixtures.StorageEntity)level.getBlockEntity(source);
        external.storage.variant=net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(new ItemStack(Items.DIAMOND)); external.storage.amount=100;
        var courier=pet(level,PetKind.COURIER,owner.getUUID(),depot); var roster=PetRosterData.get(level.getServer()); roster.track(courier);
        h.assertTrue(roster.selectCourierChest(owner,courier.getUUID(),source).success(),"staff can select Fabric-only inventory with no Container");
        courier.setPos(source.getX()+.5,source.getY()+1,source.getZ()+.5);
        for(int i=0;i<3;i++)NewPetWork.tick(courier,level);
        h.assertTrue(courier.inventory().countItem(Items.DIAMOND)==64 && external.storage.amount==36,"one transfer observes the 64-item batch limit without losing excess");
        for(int i=0;i<3;i++)NewPetWork.tick(courier,level);
        h.assertTrue(courier.inventory().countItem(Items.DIAMOND)+inventory(level,depot).countItem(Items.DIAMOND)==100 && external.storage.amount==0,"two trips conserve full stored quantity");
        external.storage.variant=net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.GOLD_INGOT); external.storage.amount=40; external.extractable=false;
        roster.pruneSources(level);
        h.assertTrue(roster.sourceRows(courier.getUUID(),level,courier).size()==1,"temporarily locked source remains remembered");
        level.destroyBlock(source,false);
        h.assertTrue(roster.sourceRows(courier.getUUID(),level,courier).isEmpty(),"breaking external inventory clears selection too");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void alchemistProcessesBatchAtFiveTimesRate(GameTestHelper h) {
        var level=h.getLevel(); UUID owner=UUID.randomUUID(); BlockPos chest=pos(h,1,2,1);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3); WorkChestAccess.reserveOutput(level,chest,owner);
        var alchemist=pet(level,PetKind.ALCHEMIST,owner,chest);
        alchemist.inventory().setItem(0,new ItemStack(Items.DIRT,32)); alchemist.alchemyNextTick(level.getGameTime());
        h.onEachTick(()->NewPetWork.tick(alchemist,level));
        h.runAfterDelay(20,()-> {
            h.assertTrue(alchemist.alchemyPoints()>=5 && alchemist.inventory().countItem(Items.DIRT)<=27,"at least five actual inputs processed in one second");
            h.assertTrue(alchemist.alchemyPoints()+alchemist.inventory().countItem(Items.DIRT)==32,"accelerated batch conserves halved one-point ingredient value");
            h.succeed();
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void pouchCarriesFourWildPetsAndCannotDuplicate(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        var bag=new ItemStack(Sinek.PET_POUCH);owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,bag);
        UUID first=null;
        for(int i=0;i<4;i++) {
            var wild=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);wild.setPos(pos(h,2,2,2).getX()+.5,pos(h,2,2,2).getY(),pos(h,2,2,2).getZ()+.5);
            level.addFreshEntity(wild);wild.inventory().setItem(0,new ItemStack(Items.DIAMOND,i+1));
            if(i==0) first=wild.getUUID();
            PetPouchItem.capture(wild,owner,bag);
            h.assertTrue(wild.isRemoved(),"captured wild pet is removed without being tamed");
        }
        var ledger=PetPouchData.get(level.getServer());var bagId=PetPouchItem.bagId(bag);
        h.assertTrue(ledger.pets(bagId).size()==4,"exactly four slots in pouch");
        var fifth=Sinek.PET_TYPES.get(PetKind.MINER).create(level);level.addFreshEntity(fifth);
        PetPouchItem.capture(fifth,owner,bag);
        h.assertTrue(!fifth.isRemoved() && ledger.pets(bagId).size()==4,"fifth pet stays in world");
        var saved=ledger.save(new net.minecraft.nbt.CompoundTag(),h.getLevel().registryAccess());
        h.assertTrue(PetPouchData.load(saved).pets(bagId).size()==4,"all four records survive save/load");
        BlockPos target=pos(h,3,2,3);owner.setPos(target.getX()+.5,target.getY()+1,target.getZ()+.5);
        var copy=bag.copy();
        h.assertTrue(PetPouchItem.release(owner,copy,first,target),"copied bag references original contents");
        var released=(PetEntity)level.getEntity(first);
        h.assertTrue(released!=null && !released.isTame() && released.inventory().countItem(Items.DIAMOND)==1,"same wild identity and real cargo restored");
        h.assertTrue(!PetPouchItem.release(owner,bag,first,target.east()),"original bag cannot release the same identity again");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void pouchNearReleasePreservesLinksAndPausesClocks(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos chest=pos(h,1,2,1);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.MINER);
        var miner=pet(level,PetKind.MINER,owner.getUUID(),chest);miner.setArea(chest,chest.east(3));
        miner.satiety(63);miner.rewardWork("ore:diamond",30);miner.inventory().setItem(0,new ItemStack(Items.RAW_IRON,17));
        miner.miningWorkStarted(Math.max(1,level.getGameTime()-40));miner.miningLastWorkTick(level.getGameTime());
        var bag=new ItemStack(Sinek.PET_POUCH);UUID id=miner.getUUID();PetPouchItem.capture(miner,owner,bag);
        h.runAfterDelay(40,()-> {
            BlockPos target=chest.east(3);owner.setPos(target.getX()+.5,target.getY()+1,target.getZ()+.5);
            h.assertTrue(PetPouchItem.release(owner,bag,id,target),"near release succeeds");
            var restored=(PetEntity)level.getEntity(id);
            h.assertTrue(restored.chestPos().equals(chest) && restored.cornerOne()!=null,"near release keeps working area and chest");
            h.assertTrue(restored.satiety()==63 && restored.inventory().countItem(Items.RAW_IRON)==17 && restored.workExperience()==30,"food cargo and mastery do not change while packed");
            h.assertTrue(restored.miningLastWorkTick()==level.getGameTime(),"working clock rebased to release time");
            h.succeed();
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void pouchFarReleaseRestoresChestWithoutLosingCargo(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos chest=pos(h,1,2,1),target=pos(h,4,2,4);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.WOODCUTTER);
        inventory(level,chest).setItem(0,new ItemStack(Items.OAK_LOG,23));
        var wood=pet(level,PetKind.WOODCUTTER,owner.getUUID(),chest);wood.setArea(chest,chest.east(3));
        wood.inventory().setItem(0,new ItemStack(Items.BIRCH_LOG,11));wood.rewardWork("wood:birch_log",8);
        var bag=new ItemStack(Sinek.PET_POUCH);UUID id=wood.getUUID();PetPouchItem.capture(wood,owner,bag);
        // Simulate a different dimension without forcing a distant chunk to load.
        var row=PetPouchData.get(level.getServer()).pets(PetPouchItem.bagId(bag)).get(0);row.putString("Dimension","minecraft:the_nether");
        owner.setPos(target.getX()+.5,target.getY()+1,target.getZ()+.5);
        h.assertTrue(PetPouchItem.release(owner,bag,id,target),"different-dimension release succeeds");
        var restored=(PetEntity)level.getEntity(id);
        h.assertTrue(restored.chestPos()==null && restored.cornerOne()==null && restored.foodBasketPos()==null,"all work assignments reset");
        h.assertTrue(level.getBlockState(chest).is(Blocks.CHEST) && inventory(level,chest).getItem(0).getCount()==23,"unused old chest reverts with stock intact");
        h.assertTrue(restored.inventory().countItem(Items.BIRCH_LOG)==11 && restored.workExperience()==8,"carried wood and mastery survive reset");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void pouchRejectsUnsafeReleaseAndForeignOwner(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos target=pos(h,3,2,3);
        var foreign=pet(level,PetKind.FARMER,UUID.randomUUID(),pos(h,1,2,1));
        var bag=new ItemStack(Sinek.PET_POUCH);PetPouchItem.capture(foreign,owner,bag);
        h.assertTrue(!foreign.isRemoved() && PetPouchData.get(level.getServer()).pets(PetPouchItem.bagId(bag)).isEmpty(),"cannot capture another player's tame pet");
        var own=pet(level,PetKind.FARMER,owner.getUUID(),pos(h,1,2,1));UUID id=own.getUUID();PetPouchItem.capture(own,owner,bag);
        owner.setPos(target.getX()+.5,target.getY()+1,target.getZ()+.5);
        level.setBlock(target,Blocks.LAVA.defaultBlockState(),3);
        h.assertTrue(!PetPouchItem.release(owner,bag,id,target) && PetPouchData.get(level.getServer()).stored(id),"lava rejection retains only stored copy");
        level.setBlock(target,Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(!PetPouchItem.release(owner,bag,id,target) && PetPouchData.get(level.getServer()).stored(id),"solid block rejection retains pet");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void hungryPetStopsAndEatsWithoutLosingProgress(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos chest=pos(h,1,2,1),basket=pos(h,2,2,3);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.FARMER);
        var farmer=pet(level,PetKind.FARMER,owner.getUUID(),chest);farmer.setArea(chest,chest.east(3));farmer.setWorkEnabled(true);farmer.satiety(0);
        h.assertTrue(PetHunger.handleNeed(farmer,level) && farmer.isAlive() && farmer.status().startsWith("Aç:"),"empty hunger pauses work without killing pet");
        level.setBlock(basket,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);
        ChestRegistry.get(level.getServer()).put(level,basket,owner.getUUID(),ChestRole.FOOD);farmer.setFoodBasket(basket);
        inventory(level,basket).setItem(0,new ItemStack(Items.CARROT,5));farmer.setPos(basket.getX()+.5,basket.getY()+1,basket.getZ()+.5);
        FoodSupply.tick(farmer,level);FoodSupply.tick(farmer,level);
        for(int i=0;i<4;i++){farmer.nextMealTick(0);PetHunger.eat(farmer);}
        h.assertTrue(farmer.satiety()==48 && farmer.foodInventory().countItem(Items.CARROT)==1 && inventory(level,basket).countItem(Items.CARROT)==0,"real basket food consumed once with correct nutrition");
        h.assertTrue(!PetHunger.handleNeed(farmer,level) && farmer.chestPos().equals(chest) && farmer.cornerOne()!=null,"fed pet resumes without resetting its area");
        farmer.satiety(100);farmer.hungerTicks(239);farmer.status("Hasat ediyor");PetHunger.tick(farmer,level);
        h.assertTrue(farmer.satiety()==99,"active work drains one point in twelve seconds");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void courierRejectsSourcesOutsideDepotRange(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos depot=pos(h,1,2,1),source=pos(h,3,2,3);
        level.setBlock(depot,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,depot,owner.getUUID(),ChestRole.COURIER);
        level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);
        var courier=pet(level,PetKind.COURIER,owner.getUUID(),depot);var roster=PetRosterData.get(level.getServer());roster.track(courier);
        h.assertTrue(roster.selectCourierChest(owner,courier.getUUID(),source).success(),"near source selectable");
        var result=roster.selectCourierChest(owner,courier.getUUID(),depot.east(257));
        h.assertTrue(!result.success() && result.message().contains("merkezinden uzakta"),"distant staff selection reports depot range before inventory lookup");
        // Move the anchor while preserving the old selection to exercise real extraction.
        BlockPos replacement=depot.west(257);level.getChunk(replacement);
        level.setBlock(replacement,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,replacement,owner.getUUID(),ChestRole.COURIER);
        inventory(level,source).setItem(0,new ItemStack(Items.DIAMOND,17));
        courier.setChest(replacement);roster.track(courier);courier.setPos(source.getX()+.5,source.getY()+1,source.getZ()+.5);
        h.assertTrue(!CourierRange.contains(courier,source),"old source becomes outside newly assigned center");
        for(int i=0;i<4;i++)NewPetWork.tick(courier,level);
        h.assertTrue(courier.inventory().isEmpty() && inventory(level,source).countItem(Items.DIAMOND)==17,"runtime never extracts from an old selection outside new depot boundary");
        h.assertTrue(!roster.toggleCourierBasket(owner,courier.getUUID(),source.asLong()),"basket selection also rejects out-of-range location");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void naturalHabitatsAndLocalPopulationLimit(GameTestHelper h) {
        var level=h.getLevel();var registry=level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        h.assertTrue(registry.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.FOREST).is(PetSpawning.biome(PetKind.WOODCUTTER)),"forest tag enables woodcutter habitat");
        h.assertTrue(registry.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.DESERT).is(PetSpawning.biome(PetKind.WOODCUTTER)),"external datapack can extend habitat to another biome");
        h.assertTrue(registry.getHolderOrThrow(net.minecraft.world.level.biome.Biomes.FOREST).value().getMobSettings()
            .getMobs(net.minecraft.world.entity.MobCategory.CREATURE).unwrap().stream().anyMatch(entry->entry.type==Sinek.PET_TYPES.get(PetKind.WOODCUTTER)),"habitat actually registers a natural spawn entry");
        BlockPos center=pos(h,3,2,3).east(512);level.getChunk(center);
        level.setChunkForced(center.getX()>>4,center.getZ()>>4,true);
        h.runAfterDelay(20,()-> {
        h.assertTrue(PetSpawning.populationAllows(level,center),"empty habitat permits new wild pet");
        var wildIds=new java.util.HashSet<UUID>();
        for(PetKind kind:java.util.List.of(PetKind.WOODCUTTER,PetKind.MINER,PetKind.FARMER,PetKind.CARETAKER)) {
            var wild=Sinek.PET_TYPES.get(kind).create(level);wild.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);
            wild.setPersistenceRequired(); wildIds.add(wild.getUUID());level.addFreshEntity(wild);
        }
        // Forced-chunk entity sections become queryable asynchronously; wait for the
        // actual fixture entities instead of assuming a fixed delay is sufficient.
        h.succeedWhen(()-> {
        h.assertTrue(level.getEntitiesOfClass(PetEntity.class,new AABB(center).inflate(2),pet->wildIds.contains(pet.getUUID())).size()==4,"all wild fixtures are accessible before testing the cap");
        h.assertTrue(!PetSpawning.populationAllows(level,center),"four wild pets of different professions prevent further natural spawn");
        level.setBlock(center,Blocks.WATER.defaultBlockState(),3);
        h.assertTrue(!PetSpawning.safeBody(level,new AABB(center)),"natural spawn and release reject flooded positions");
        level.setChunkForced(center.getX()>>4,center.getZ()>>4,false);
        });
        });
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void hungryMinerOutwardLegPreservesMineEndpoint(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos chest=pos(h,1,2,1),middle=chest.east(4),endpoint=chest.east(7);
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.MINER);
        var miner=pet(level,PetKind.MINER,owner.getUUID(),chest);miner.setArea(chest,endpoint);miner.setWorkEnabled(true);
        miner.miningTrail().add(chest.above());miner.miningTrail().add(middle);miner.miningTrail().add(endpoint);
        miner.miningTripMode(2);miner.miningTripCursor(1);miner.satiety(20);
        miner.setPos(middle.getX()+.5,middle.getY()+.18,middle.getZ()+.5);
        h.assertTrue(PetHunger.handleNeed(miner,level),"low food interrupts outward journey");
        h.assertTrue(miner.miningTrail().get(miner.miningTrail().size()-1).equals(endpoint),"food return never truncates original mine endpoint");
        miner.setPos(chest.getX()+.5,chest.getY()+1,chest.getZ()+.5);PetHunger.handleNeed(miner,level);PetHunger.handleNeed(miner,level);
        h.assertTrue(miner.foodDetour() && miner.miningTripMode()==2,"at home miner waits for food with outward route saved");
        miner.foodInventory().setItem(0,new ItemStack(Items.CARROT,3));PetHunger.eat(miner);
        h.assertTrue(!PetHunger.handleNeed(miner,level) && miner.miningTrail().get(miner.miningTrail().size()-1).equals(endpoint),"feeding resumes original route");
        h.succeed();
    }
}

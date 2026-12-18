package com.mayk.sinek;

import java.util.EnumSet;
import net.minecraftforge.gametest.GameTestHolder;

import static com.mayk.sinek.PortTestPlayer.owner;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Exercise the production spawn batches, rather than spawning pets with eggs or test helpers. */
@GameTestHolder("pet")
public class PetSpawnGameTests {
    static void energyController(GameTestHelper h) {
        controller(h,50,Biomes.PLAINS,false,false,EnumSet.of(PetKind.ENERGY),false,false,"");
    }
    static void builderController(GameTestHelper h) {
        controller(h,51,Biomes.PLAINS,false,false,EnumSet.of(PetKind.BUILDER),false,false,"");
    }
    @GameTest(template="pet:empty",timeoutTicks=500,batch="tracking")
    public void distantWildPetsAreTrackedLikeVanillaCowsWithoutWorkTickets(GameTestHelper h) {
        var level=h.getLevel();var origin=h.absolutePos(new BlockPos(2,16,2));
        int previousView=level.getServer().getPlayerList().getViewDistance();
        level.getServer().getPlayerList().setViewDistance(10);
        var observer=PortTestPlayer.online(h, 10);
        observer.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        observer.teleportTo(origin.getX()-96.5,origin.getY(),origin.getZ()+.5);
        level.getChunkSource().move(observer);
        var chunk=new ChunkPos(origin);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        var cow=net.minecraft.world.entity.EntityType.COW.create(level);cow.setNoAi(true);cow.setNoGravity(true);cow.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+.5);level.addFreshEntity(cow);
        var pets=new java.util.ArrayList<PetEntity>();
        for(PetKind kind:PetKind.values()) {
            var pet=Sinek.PET_TYPES.get(kind).create(level);pet.setNoAi(true);pet.setPos(cow.getX(),cow.getY(),cow.getZ());level.addFreshEntity(pet);pets.add(pet);
        }
        h.succeedWhen(()-> {
            h.assertTrue(isTracking(cow, observer),"control cow is sent at 97 blocks: clientView="+observer.requestedViewDistance()+" tracked="+observer.getChunkTrackingView().contains(chunk.x,chunk.z)+" pending="+observer.connection.chunkSender.isPending(chunk.toLong())+" distance="+cow.distanceTo(observer)+" view="+level.getServer().getPlayerList().getViewDistance()+" ticking="+level.isPositionEntityTicking(origin)+" removed="+cow.isRemoved()+" observer="+observer.position()+" cow="+cow.position());
            for(var pet:pets) {
                h.assertTrue(isTracking(pet, observer),"wild "+pet.kind()+" stays in actual client tracking beyond the old 48-block limit");
                PetWorkChunks.track(pet);h.assertTrue(!PetWorkChunks.get(level).remembers(pet.getUUID()),"radar visibility never grants wild pets work tickets");
            }
            pets.forEach(PetEntity::discard);
            cow.discard();level.removePlayerImmediately(observer,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            level.getServer().getPlayerList().setViewDistance(previousView);
            for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setChunkForced(chunk.x+x,chunk.z+z,false);
        });
    }
    private static boolean isTracking(net.minecraft.world.entity.Entity entity, net.minecraft.server.level.ServerPlayer player) {
        var chunkMap = player.serverLevel().getChunkSource().chunkMap;
        try {
            var entityMap = chunkMap.getClass().getDeclaredField("entityMap");
            entityMap.setAccessible(true);
            var tracker = ((java.util.Map<?, ?>) entityMap.get(chunkMap)).get(entity.getId());
            if (tracker == null) return false;
            // Drive the same tracker update used by a connected client's networking tick.
            var update = tracker.getClass().getDeclaredMethod("updatePlayer", net.minecraft.server.level.ServerPlayer.class);
            update.setAccessible(true);
            update.invoke(tracker, player);
            var seenBy = tracker.getClass().getDeclaredField("seenBy");
            seenBy.setAccessible(true);
            return ((java.util.Set<?>) seenBy.get(tracker)).contains(player.connection);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Cannot inspect development tracking", exception);
        }
    }

    @GameTest(template="pet:empty",timeoutTicks=200)
    public void forestControllerFindsRealWoodcutter(GameTestHelper h) {
        controller(h,0,Biomes.FOREST,false,false,EnumSet.of(PetKind.WOODCUTTER));
    }
    @GameTest(template="pet:empty",timeoutTicks=200)
    public void plainsControllerFindsRealPassivePet(GameTestHelper h) {
        controller(h,1,Biomes.PLAINS,false,false,EnumSet.of(PetKind.FARMER,PetKind.CARETAKER));
    }
    @GameTest(template="pet:empty",timeoutTicks=200)
    public void caveControllerFindsRealMiner(GameTestHelper h) {
        controller(h,2,Biomes.DRIPSTONE_CAVES,true,false,EnumSet.of(PetKind.MINER));
    }
    @GameTest(template="pet:empty",timeoutTicks=200)
    public void arrivalBatchFindsVillageCourierBeforePlayerEntersChunk(GameTestHelper h) {
        // A plains village must prioritize its first courier over generic farmer/caretaker candidates.
        controller(h,3,Biomes.PLAINS,false,true,EnumSet.of(PetKind.COURIER));
    }
    private static void controller(GameTestHelper h,int zone,net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> biome,
        boolean cave,boolean arrival,EnumSet<PetKind> allowed) {
        controller(h,zone,biome,cave,arrival,allowed,false,false);
    }
    @GameTest(template="pet:empty",timeoutTicks=200)
    public void spectatorFlyingAboveForestFindsNaturalWoodcutter(GameTestHelper h) {
        controller(h,4,Biomes.FOREST,false,false,EnumSet.of(PetKind.WOODCUTTER),true,false);
    }
    @GameTest(template="pet:empty",timeoutTicks=200)
    public void spectatorArrivalFindsVillageCourier(GameTestHelper h) {
        controller(h,5,Biomes.PLAINS,false,true,EnumSet.of(PetKind.COURIER),true,false);
    }
    @GameTest(template="pet:empty",timeoutTicks=200)
    public void plainsWithCaretakerStillSpawnsMissingFarmer(GameTestHelper h) {
        controller(h,6,Biomes.SUNFLOWER_PLAINS,false,false,EnumSet.of(PetKind.FARMER),false,true);
    }
    private static void controller(GameTestHelper h,int zone,net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> biome,
        boolean cave,boolean arrival,EnumSet<PetKind> allowed,boolean spectator,boolean farmer) {
        controller(h,zone,biome,cave,arrival,allowed,spectator,farmer,null);
    }
    static void compatibilityController(GameTestHelper h,int zone,String biome,PetKind kind,String village) {
        controller(h,zone,net.minecraft.resources.ResourceKey.create(Registries.BIOME,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("biomeswevegone",biome)),
            kind==PetKind.MINER,kind==PetKind.COURIER,EnumSet.of(kind),false,false,village==null?"":village);
    }
    private static void controller(GameTestHelper h,int zone,net.minecraft.resources.ResourceKey<net.minecraft.world.level.biome.Biome> biome,
        boolean cave,boolean arrival,EnumSet<PetKind> allowed,boolean spectator,boolean farmer,String compatibilityVillage) {
        var level=h.getLevel();
        var player=PortTestPlayer.online(h);
        // GameTestServer disables mob spawning; enable it in this isolated test world.
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(true,level.getServer());
        BlockPos origin=h.absolutePos(new BlockPos(2,2,2)).offset(2048+zone*1024,0,2048);
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        long seed=7234;
        var probe=RandomSource.create(seed);double angle=probe.nextDouble()*Math.PI*2,radius=28+probe.nextInt(29);
        BlockPos spot=new BlockPos(net.minecraft.util.Mth.floor(origin.getX()+.5+Math.cos(angle)*radius),origin.getY(),
            net.minecraft.util.Mth.floor(origin.getZ()+.5+Math.sin(angle)*radius));
        ChunkPos chunk=new ChunkPos(spot);
        for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++) {
            level.getChunk(chunk.x+dx,chunk.z+dz);level.setChunkForced(chunk.x+dx,chunk.z+dz,true);
        }
        h.runAfterDelay(45,()-> {
            var holder=level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(biome);
            for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
                level.getChunk(chunk.x+dx,chunk.z+dz).fillBiomesFromNoise((x,y,z,sampler)->holder,level.getChunkSource().randomState().sampler());
            if(arrival) {
                // A registered vanilla village start with a bounded test piece exercises the real structure query.
                var structure=level.registryAccess().registryOrThrow(Registries.STRUCTURE).get(compatibilityVillage==null?
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("minecraft","village_snowy"):net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("biomeswevegone",compatibilityVillage));
                var piece=new net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece(RandomSource.create(1),chunk.getMinBlockX(),chunk.getMinBlockZ());
                piece.move(0,origin.getY()-piece.getBoundingBox().minY()-1,0);
                level.getChunk(chunk.x,chunk.z).setStartForStructure(structure,new net.minecraft.world.level.levelgen.structure.StructureStart(structure,chunk,0,
                    new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(java.util.List.of(piece))));
            }
            // The scheduled batches choose real positions, so every candidate column in this chunk is suitable.
            int lo=arrival?0:Math.max(0,spot.getX()-chunk.getMinBlockX()-1),hi=arrival?15:Math.min(15,spot.getX()-chunk.getMinBlockX()+1);
            int zlo=arrival?0:Math.max(0,spot.getZ()-chunk.getMinBlockZ()-1),zhi=arrival?15:Math.min(15,spot.getZ()-chunk.getMinBlockZ()+1);
            for(int x=lo;x<=hi;x++)for(int z=zlo;z<=zhi;z++) {
                BlockPos floor=new BlockPos(chunk.getMinBlockX()+x,origin.getY()-1,chunk.getMinBlockZ()+z);
                level.setBlock(floor,Blocks.STONE.defaultBlockState(),3);
                level.setBlock(floor.above(),Blocks.AIR.defaultBlockState(),3);level.setBlock(floor.above(2),Blocks.AIR.defaultBlockState(),3);
                if(cave) level.setBlock(floor.above(13),Blocks.STONE.defaultBlockState(),3);
            }
            if(farmer) {
                var resident=Sinek.PET_TYPES.get(PetKind.CARETAKER).create(level);
                resident.setPos(spot.getX()+3.5,spot.getY(),spot.getZ()+.5);resident.setNoAi(true);level.addFreshEntity(resident);
            }
            player.setGameMode(spectator?net.minecraft.world.level.GameType.SPECTATOR:net.minecraft.world.level.GameType.SURVIVAL);
            player.setPos(origin.getX()+.5,origin.getY()+(spectator && !arrival ? 96 : 0),origin.getZ()+.5);
            // Execute the seeded production attempt in the setup tick before background arrivals can claim this site.
            RandomSource spawningRandom=compatibilityVillage==null?RandomSource.create(seed):new net.minecraft.world.level.levelgen.LegacyRandomSource(seed) {
                        @Override public int nextInt(int bound) {return bound==PetKind.values().length?allowed.iterator().next().ordinal():super.nextInt(bound);}
                    };
                    h.assertTrue(arrival?PetSpawning.attemptLoadedChunk(level,chunk,spawningRandom):
                        PetSpawning.attemptNearPlayer(level,player,spawningRandom),"production batch creates a natural pet in "+biome.location()
                        +" player="+player.isAlive()+" spectator="+player.isSpectator()+" y="+player.getY()+" rule="+level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)
                        +" candidate="+spot+" biome="+level.getBiome(spot).unwrapKey()+" light="+level.getRawBrightness(spot,0)
                        +" cooldown="+PetSpawning.cooldownAllows(level,spot)+" directRule="+PetSpawning.check(Sinek.PET_TYPES.get(allowed.iterator().next()),level,net.minecraft.world.entity.MobSpawnType.NATURAL,spot,RandomSource.create(seed)));
            h.succeedWhen(()-> {
                var pets=level.getEntitiesOfClass(PetEntity.class,new AABB(spot).inflate(64),pet->!pet.isTame());
                h.assertTrue(!pets.isEmpty() && pets.stream().anyMatch(pet->allowed.contains(pet.kind())),"actual entity of habitat profession is loaded");
                h.assertTrue(pets.stream().allMatch(pet->{
                    double distance=spectator?Math.pow(pet.getX()-player.getX(),2)+Math.pow(pet.getZ()-player.getZ(),2):pet.distanceToSqr(player);
                    return distance>=24*24 && distance<=80*80;
                }),"spawn stays outside player and within natural distance");
                if(arrival) h.assertTrue(!new ChunkPos(player.blockPosition()).equals(chunk),"courier exists before the player enters its village chunk");
                if(compatibilityVillage!=null) System.out.println("BWG_NATURAL "+biome.location()+" expected="+allowed+" actual="+pets.stream().map(PetEntity::kind).toList());
                for(var pet:pets) pet.discard();
                level.removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)level.setChunkForced(chunk.x+dx,chunk.z+dz,false);
            });
        });
    }
    @GameTest(template="pet:empty")
    public void wildCaretakerSurvivesDistanceSpectatorAndSaveReload(GameTestHelper h) {
        var level=h.getLevel();var player=owner(h);
        var wild=Sinek.PET_TYPES.get(PetKind.CARETAKER).create(level);
        BlockPos far=h.absolutePos(new BlockPos(2,2,2)).offset(8192,0,8192);
        wild.setPos(far.getX()+.5,far.getY(),far.getZ()+.5);
        player.setPos(wild.getX()+256,wild.getY(),wild.getZ());
        h.assertTrue(!wild.isTame() && !wild.isPersistenceRequired(),"ordinary wild fixture has no named/tamed persistence exemption");
        wild.checkDespawn();h.assertTrue(wild.isAlive() && !wild.isRemoved(),"wild caretaker does not hard-despawn beyond 128 blocks");
        player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
        wild.checkDespawn();h.assertTrue(wild.isAlive() && !wild.isRemoved(),"switching spectator cannot remove the wild caretaker");
        var tag=new net.minecraft.nbt.CompoundTag();h.assertTrue(wild.save(tag),"wild pet can save before its chunk unloads");
        var restored=(PetEntity)net.minecraft.world.entity.EntityType.loadEntityRecursive(tag,level,entity->entity);
        h.assertTrue(restored!=null && restored.getUUID().equals(wild.getUUID()) && !restored.isTame(),"normal save/reload keeps the same wild pet identity");
        restored.checkDespawn();h.assertTrue(restored.isAlive(),"restored pet remains alive while players are distant or spectators");
        PetWorkChunks.track(restored);
        h.assertTrue(!PetWorkChunks.get(level).remembers(restored.getUUID()) && PetWorkChunks.get(level).centerCount(restored.getUUID())==0,"wild persistence never forces active chunks");
        level.removePlayerImmediately(player,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);h.succeed();
    }
}

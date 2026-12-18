package com.mayk.sinek;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.phys.AABB;

/** Datapack biome/structure tags allow world generation mods to participate without block-name guesses. */
final class PetSpawning {
    static boolean natural(PetKind kind) {
        return kind != PetKind.LOADER && kind != PetKind.COPIER
            && (kind != PetKind.ENERGY || EnergySystem.isAe2Loaded());
    }
    static final int SPAWN_INTERVAL=400; // One bounded attempt batch per world every 20 seconds.
    static final int MAX_LOCAL_WILD=3;
    static final int MAX_LOCAL_KIND=2;
    static final int LOCAL_SPAWN_COOLDOWN=600;
    private record Arrival(BlockPos position,long tick) { }
    private static final java.util.Map<net.minecraft.server.level.ServerLevel,java.util.ArrayDeque<Arrival>> RECENT=new java.util.WeakHashMap<>();
    // Shared by vanilla spawning, periodic batches and newly loaded chunks. Independent areas can spawn separately.
    static void recordNaturalSpawn(PetEntity pet) {
        if(!(pet.level() instanceof net.minecraft.server.level.ServerLevel level) || pet.kind()==PetKind.LOADER) return;
        var recent=RECENT.computeIfAbsent(level,key->new java.util.ArrayDeque<>());
        prune(recent,level.getGameTime());
        recent.addLast(new Arrival(pet.blockPosition().immutable(),level.getGameTime()));
        while(recent.size()>512) recent.removeFirst();
    }
    private static void prune(java.util.ArrayDeque<Arrival> recent,long now) {
        recent.removeIf(arrival->now-arrival.tick()>=LOCAL_SPAWN_COOLDOWN || now<arrival.tick());
    }
    static boolean cooldownAllows(net.minecraft.server.level.ServerLevel level,BlockPos pos) {
        var recent=RECENT.get(level);
        if(recent==null) return true;
        prune(recent,level.getGameTime());
        return recent.stream().noneMatch(arrival->Math.abs((long)arrival.position().getX()-pos.getX())<=128
            && Math.abs((long)arrival.position().getZ()-pos.getZ())<=128);
    }
    // Loading callbacks only enqueue coordinates. Terrain and entity queries happen on later ticks.
    private static final java.util.Map<net.minecraft.server.level.ServerLevel,java.util.LinkedHashMap<Long,Long>> ARRIVALS=new java.util.WeakHashMap<>();
    static void loadedChunk(net.minecraft.server.level.ServerLevel level,net.minecraft.world.level.ChunkPos pos) {
        var pending=ARRIVALS.computeIfAbsent(level,key->new java.util.LinkedHashMap<>());
        pending.putIfAbsent(pos.pack(),level.getGameTime());
        if(pending.size()>512) pending.remove(pending.keySet().iterator().next());
    }
    static TagKey<Biome> biome(PetKind kind) {return TagKey.create(Registries.BIOME,Sinek.id("spawns/"+kind.id));}
    static final TagKey<Structure> VILLAGES=TagKey.create(Registries.STRUCTURE,Sinek.id("pet_villages"));
    static void register() {
        for(PetKind kind:PetKind.values()) {
            var type=Sinek.PET_TYPES.get(kind);
            if(natural(kind)) BiomeModifications.addSpawn(BiomeSelectors.tag(biome(kind)),MobCategory.CREATURE,type,kind==PetKind.MINER?1:kind==PetKind.WOODCUTTER?3:2,1,1);
            SpawnPlacements.register(type,net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND,Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,PetSpawning::check);
        }
    }
    static boolean check(EntityType<PetEntity> type,ServerLevelAccessor access,EntitySpawnReason reason,BlockPos pos,RandomSource random) {
        // WorldGenRegion is still building these chunks. Reading its parent ServerLevel
        // would wait for the same chunk to become FULL and can deadlock generation.
        // Pets instead spawn during normal ticks in already loaded terrain.
        if(reason==EntitySpawnReason.CHUNK_GENERATION || !(access instanceof net.minecraft.server.level.ServerLevel level)) return false;
        if(!level.getServer().isSameThread() || level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) return false;
        PetKind kind=Sinek.PET_TYPES.entrySet().stream().filter(e->e.getValue()==type).map(java.util.Map.Entry::getKey).findFirst().orElse(null);
        if(kind==null || !natural(kind) || !level.getBiome(pos).is(biome(kind))) return false;
        if(!cooldownAllows(level,pos)) return false;
        if(level.getEntitiesOfClass(PetEntity.class,new AABB(pos).inflate(128,level.getHeight(),128),
            pet->pet.isAlive() && !pet.isTame() && pet.kind()==kind).size()>=MAX_LOCAL_KIND) return false;
        if(!access.getBlockState(pos.below()).isFaceSturdy(access,pos.below(),Direction.UP)) return false;
        if(!safeBody(level,new AABB(pos.below()))) return false;
        if(!safeBody(level,new AABB(pos.getX()+.15,pos.getY(),pos.getZ()+.15,pos.getX()+.85,pos.getY()+.85,pos.getZ()+.85))) return false;
        if(!level.noCollision(new AABB(pos))) return false;
        if(kind!=PetKind.MINER && access.getRawBrightness(pos,0)<8) return false;
        if(kind==PetKind.COURIER && !village(level,pos)) return false;
        if(kind==PetKind.MINER) {
            boolean mountain=level.getBiome(pos).is(net.minecraft.tags.BiomeTags.IS_MOUNTAIN);
            int surface=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos.getX(),pos.getZ());
            if(!mountain && pos.getY()>surface-8) return false;
        }
        return populationAllows(level,pos);
    }
    static boolean populationAllows(net.minecraft.server.level.ServerLevel level,BlockPos pos) {
        return level.getEntitiesOfClass(PetEntity.class,new AABB(pos).inflate(128,level.getHeight(),128),pet->pet.isAlive() && !pet.isTame()).size()<MAX_LOCAL_WILD;
    }
    static void tick(net.minecraft.server.level.ServerLevel level) {
        if(!level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS)) return;
        if(level.getGameTime()%100==0) tickArrivals(level);
        if(level.getGameTime()%SPAWN_INTERVAL!=0) return;
        var players=level.players().stream().filter(player->player.isAlive()).toList();
        if(players.isEmpty()) return;
        var player=players.get((int)(level.getGameTime()/SPAWN_INTERVAL%players.size()));
        attemptNearPlayer(level,player,level.getRandom());
    }
    static boolean attemptNearPlayer(net.minecraft.server.level.ServerLevel level,net.minecraft.server.level.ServerPlayer player,RandomSource random) {
        if(!player.isAlive() || !level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS)) return false;
        if(!populationAllows(level,player.blockPosition())) return false;
        for(int attempt=0;attempt<10;attempt++) {
            double angle=random.nextDouble()*Math.PI*2, radius=28+random.nextInt(29);
            int x=net.minecraft.util.Mth.floor(player.getX()+Math.cos(angle)*radius);
            int z=net.minecraft.util.Mth.floor(player.getZ()+Math.sin(angle)*radius);
            if(level.getChunkSource().getChunkNow(x>>4,z>>4)==null) continue;
            int surface=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            // Scan a small loaded column near underground players, or below the
            // surface, so miners can inhabit actual caves instead of only hilltops.
            int top=player.getY()<surface-8 ? Math.min(surface-8,player.blockPosition().getY()+16) : surface-8;
            if(attempt%2==0 || player.getY()<surface-8)
                for(int y=top;y>=Math.max(level.getMinY()+1,top-32);y--) {
                    BlockPos spot=new BlockPos(x,y,z);
                    if(farEnoughFromPlayers(level,spot) && trySpawnAt(level,spot,random)) return true;
                }
            BlockPos spot=new BlockPos(x,surface,z);
            if(!level.dimensionType().hasCeiling() && farEnoughFromPlayers(level,spot) && trySpawnAt(level,spot,random)) return true;
        }
        return false;
    }
    private static void tickArrivals(net.minecraft.server.level.ServerLevel level) {
        var pending=ARRIVALS.get(level);
        if(pending==null) return;
        var iterator=pending.entrySet().iterator();
        int inspected=0;
        while(iterator.hasNext() && inspected++<512) {
            var entry=iterator.next();var pos=PetCompat.chunk(entry.getKey());
            if(level.getGameTime()-entry.getValue()>2400 || level.getChunkSource().getChunkNow(pos.x(),pos.z())==null) {iterator.remove();continue;}
            // Wait for saved entities to enter the section index before counting existing pets.
            if(level.getGameTime()-entry.getValue()<40 || !level.areEntitiesLoaded(entry.getKey()) || level.players().stream().noneMatch(player->player.isAlive()
                && player.distanceToSqr(pos.getMiddleBlockX(),player.getY(),pos.getMiddleBlockZ())<=96*96)) continue;
            iterator.remove();
            attemptLoadedChunk(level,pos,level.getRandom());
            break; // At most one six-column arrival batch per world every five seconds.
        }
    }
    static boolean attemptLoadedChunk(net.minecraft.server.level.ServerLevel level,net.minecraft.world.level.ChunkPos pos,RandomSource random) {
        if(!level.getServer().isSameThread() || !level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS)
            || level.getChunkSource().getChunkNow(pos.x(),pos.z())==null || !level.areEntitiesLoaded(pos.pack())) return false;
        var player=level.players().stream().filter(p->p.isAlive())
            .min(java.util.Comparator.comparingDouble(p->p.distanceToSqr(pos.getMiddleBlockX(),p.getY(),pos.getMiddleBlockZ()))).orElse(null);
        if(player==null || player.distanceToSqr(pos.getMiddleBlockX(),player.getY(),pos.getMiddleBlockZ())>96*96
            || !populationAllows(level,new BlockPos(pos.getMiddleBlockX(),player.blockPosition().getY(),pos.getMiddleBlockZ()))) return false;
        for(int attempt=0;attempt<6;attempt++) {
            int x=pos.getMinBlockX()+random.nextInt(16),z=pos.getMinBlockZ()+random.nextInt(16);
            int surface=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            int top=Math.min(surface-8,player.blockPosition().getY()+16);
            for(int y=top;y>=Math.max(level.getMinY()+1,top-32);y--) {
                BlockPos spot=new BlockPos(x,y,z);
                if(farEnoughFromPlayers(level,spot) && trySpawnAt(level,spot,random)) return true;
            }
            BlockPos spot=new BlockPos(x,surface,z);
            if(!level.dimensionType().hasCeiling() && farEnoughFromPlayers(level,spot) && trySpawnAt(level,spot,random)) return true;
        }
        return false;
    }
    private static boolean farEnoughFromPlayers(net.minecraft.server.level.ServerLevel level,BlockPos pos) {
        double nearest=level.players().stream().filter(player->player.isAlive())
            .mapToDouble(player->player.isSpectator()
                ? Math.pow(player.getX()-pos.getX()-.5,2)+Math.pow(player.getZ()-pos.getZ()-.5,2)
                : player.distanceToSqr(pos.getX()+.5,pos.getY(),pos.getZ()+.5)).min().orElse(Double.POSITIVE_INFINITY);
        return nearest>=24*24 && nearest<=80*80;
    }
    static boolean trySpawnAt(net.minecraft.server.level.ServerLevel level,BlockPos pos,RandomSource random) {
        if(!level.getServer().isSameThread() || level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) return false;
        if(!level.areEntitiesLoaded(PetCompat.chunk(pos).pack())) return false;
        if(!cooldownAllows(level,pos) || !populationAllows(level,pos)) return false;
        if(!level.getBlockState(pos).getCollisionShape(level,pos).isEmpty() || !level.getFluidState(pos).isEmpty()
            || !level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)) return false;
        var kinds=PetKind.values();
        int first=random.nextInt(kinds.length);
        var present=java.util.EnumSet.noneOf(PetKind.class);
        for(var pet:level.getEntitiesOfClass(PetEntity.class,new AABB(pos).inflate(128,level.getHeight(),128),p->!p.isTame()))
            present.add(pet.kind());
        // Give an arriving village its postal pet before generic plains animals fill the local cap.
        if(level.getBiome(pos).is(biome(PetKind.COURIER)) && village(level,pos)
            && level.getEntitiesOfClass(PetEntity.class,new AABB(pos).inflate(128,level.getHeight(),128),pet->!pet.isTame() && pet.kind()==PetKind.COURIER).isEmpty())
            first=PetKind.COURIER.ordinal();
        for(int pass=0;pass<2;pass++) for(int offset=0;offset<kinds.length;offset++) {
            var kind=kinds[(first+offset)%kinds.length];
            if(pass==0 && present.contains(kind)) continue;
            var type=Sinek.PET_TYPES.get(kind);
            if(!check(type,level,EntitySpawnReason.NATURAL,pos,random)) continue;
            PetEntity pet=type.create(level,net.minecraft.world.entity.EntitySpawnReason.NATURAL);
            if(pet==null) continue;
            pet.snapTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,random.nextFloat()*360,0);
            pet.finalizeSpawn(level,level.getCurrentDifficultyAt(pos),EntitySpawnReason.NATURAL,null);
            return level.addFreshEntity(pet);
        }
        return false;
    }
    static boolean village(net.minecraft.server.level.ServerLevel level,BlockPos pos) {
        var registry=level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for(int dx=-16;dx<=16;dx+=16) for(int dz=-16;dz<=16;dz+=16) {
            BlockPos sample=pos.offset(dx,0,dz);
            var chunk=level.getChunkSource().getChunkNow(sample.getX()>>4,sample.getZ()>>4);
            if(chunk==null) continue;
            // StructureManager's convenience lookup can load a distant start chunk.
            // Resolve references only when both chunks are already present instead.
            for(var entry:chunk.getAllReferences().entrySet()) {
                if(!registry.wrapAsHolder(entry.getKey()).is(VILLAGES)) continue;
                for(long reference:entry.getValue()) {
                    var startChunk=level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(reference),net.minecraft.world.level.ChunkPos.getZ(reference));
                    if(startChunk!=null && contains(startChunk.getStartForStructure(entry.getKey()),sample)) return true;
                }
            }
            for(var entry:chunk.getAllStarts().entrySet())
                if(registry.wrapAsHolder(entry.getKey()).is(VILLAGES) && contains(entry.getValue(),sample)) return true;
        }
        return false;
    }
    private static boolean contains(net.minecraft.world.level.levelgen.structure.StructureStart start,BlockPos pos) {
        return start!=null && !start.getPieces().isEmpty() && start.getPieces().stream().anyMatch(piece->piece.getBoundingBox().isInside(pos));
    }
    static boolean safeBody(Level level,AABB body) {
        for(BlockPos pos:BlockPos.betweenClosed(BlockPos.containing(body.minX,body.minY,body.minZ),BlockPos.containing(body.maxX,body.maxY,body.maxZ))) {
            boolean loaded=level instanceof net.minecraft.server.level.ServerLevel server
                ? server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null : level.hasChunkAt(pos);
            if(!loaded || !level.getFluidState(pos).isEmpty()) return false;
            var state=level.getBlockState(pos);
            if(state.is(Blocks.FIRE)||state.is(Blocks.SOUL_FIRE)||state.is(Blocks.CACTUS)||state.is(Blocks.MAGMA_BLOCK)||state.is(Blocks.POWDER_SNOW)) return false;
        }
        return true;
    }
    static void wander(PetEntity pet) {
        if(pet.tickCount%100!=0 || !pet.getNavigation().isDone()) return;
        BlockPos target=pet.blockPosition().offset(pet.getRandom().nextInt(17)-8,pet.getRandom().nextInt(5)-2,pet.getRandom().nextInt(17)-8);
        var body=pet.getBoundingBox().move(target.getX()+.5-pet.getX(),target.getY()+.2-pet.getY(),target.getZ()+.5-pet.getZ());
        if(safeBody(pet.level(),body) && pet.level().noCollision(pet,body))
            pet.getNavigation().moveTo(target.getX()+.5,target.getY()+.2,target.getZ()+.5,.7);
    }
}

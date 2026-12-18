package com.mayk.sinek;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.saveddata.SavedData;

/** Asynchronous, bounded tickets for assigned tame workers; never a world-generation callback. */
final class PetWorkChunks extends SavedData {
    private static final TicketType WORK = PetTickets.WORK;
    /** chunk -> radius -> pets holding that ticket; 26.x merges equal tickets, so release only when nobody holds it. */
    private final Map<Long, Map<Integer, Set<UUID>>> holders = new HashMap<>();
    static final int MAX_CENTERS = 10;
    private record Job(UUID owner, BlockPos position, boolean loader) { }
    private final Map<UUID, Job> jobs = new HashMap<>();
    private final Map<UUID, Map<Long, Integer>> leases = new HashMap<>();
    private final Map<UUID, Long> missingSince = new HashMap<>();
    private final Set<Long> growing = new HashSet<>();

    static PetWorkChunks get(ServerLevel level) {
        return PetCompat.savedData(level, "sinek_work_chunks", PetWorkChunks::new, PetWorkChunks::load, (data, registries) -> data.save(new CompoundTag(), registries));
    }

    static boolean eligible(PetEntity pet) {
        return pet.isTame() && pet.getOwnerUUID() != null && pet.isAlive() && !pet.isRemoved()
            && pet.workEnabled() && pet.hasWorkLocation();
    }

    static void track(PetEntity pet) {
        if (!(pet.level() instanceof ServerLevel level)) return;
        PetWorkChunks data = get(level);
        if (!eligible(pet)) { data.forget(level, pet.getUUID()); return; }
        Job job = new Job(pet.getOwnerUUID(), pet.blockPosition().immutable(), pet.kind()==PetKind.LOADER);
        if (!job.equals(data.jobs.put(pet.getUUID(), job))) data.setDirty();
    }

    static void forget(PetEntity pet) {
        if (pet.level() instanceof ServerLevel level) get(level).forget(level, pet.getUUID());
    }

    private void forget(ServerLevel level, UUID id) {
        if (jobs.remove(id) != null) setDirty();
        release(level, id);
        missingSince.remove(id);
    }

    private void release(ServerLevel level, UUID id) {
        Map<Long, Integer> old = leases.remove(id);
        if (old != null) old.forEach((pos, radius) ->
            releaseTicket(level, pos, radius, id));
    }

    static void tick(ServerLevel level) {
        PetWorkChunks data = get(level);
        if (level.getGameTime() % 20 == 0) data.refresh(level);
        // ServerLevel otherwise sleeps entity/block-entity ticks after 300 ticks without players,
        // even when region tickets exist. Assigned workers must also keep ticking without their owner.
        if(!data.jobs.isEmpty() && !data.leases.isEmpty()) level.resetEmptyTime();
        // Vanilla random crop/sapling ticks require a nearby player even in ticketed chunks.
        // Tick just our loaded growing chunks when vanilla's player-distance gate would skip them.
        int speed = level.getGameRules().get(GameRules.RANDOM_TICK_SPEED);
        if (speed <= 0) return;
        for (long packed : data.growing) {
            ChunkPos pos = PetCompat.chunk(packed);
            if (!level.shouldTickBlocksAt(packed)) continue;
            boolean vanillaTicks = level.canSpawnEntitiesInChunk(pos) && level.players().stream().anyMatch(player ->
                !player.isSpectator() && player.distanceToSqr(pos.getMiddleBlockX(), player.getY(), pos.getMiddleBlockZ()) < 128 * 128);
            var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (!vanillaTicks && chunk != null) level.tickChunk(chunk, speed);
        }
    }

    private void refresh(ServerLevel level) {
        growing.clear();
        for (UUID id : new ArrayList<>(jobs.keySet())) {
            Job job = jobs.get(id);
            var entity = level.getEntity(id);
            PetEntity pet = entity instanceof PetEntity worker ? worker : null;
            if (pet != null && !eligible(pet)) { forget(level, id); continue; }
            Map<Long, Integer> wanted = new LinkedHashMap<>();
            // Radius 3: a 3x3 entity-ticking neighborhood, so crossing a chunk edge cannot freeze a worker.
            add(wanted, pet == null ? job.position() : pet.blockPosition(), job.loader() && (pet==null || pet.satiety()>0)?2:3);
            if (pet == null) {
                if (level.isPositionEntityTicking(job.position())) {
                    long since = missingSince.computeIfAbsent(id, key -> level.getGameTime());
                    if (level.getGameTime() - since > 1200) { forget(level, id); continue; }
                }
            } else {
                missingSince.remove(id);
                track(pet);
                // A hungry keeper retains its own food trip, but stops maintaining the selected farm chunks.
                if(pet.kind()==PetKind.LOADER && pet.satiety()>0) {
                    for(long key:pet.keeper().chunks) wanted.put(key,2);
                    growing.addAll(pet.keeper().chunks);
                }
                add(wanted, pet.chestPos(), 2);
                add(wanted, pet.ingredientPos(), 2);
                add(wanted, pet.foodBasketPos(), 2);
                if(pet.kind()==PetKind.ENERGY && pet.energy().here(pet)) add(wanted,pet.energy().station,3);
                if(pet.kind()!=PetKind.LOADER) add(wanted, PetWork.chunkTarget(pet), 3);
                if(pet.kind()!=PetKind.LOADER || pet.foodDetour()) add(wanted, PetFlightPath.chunkTarget(pet), 3);
                var path = pet.getNavigation().getPath();
                if (pet.kind()!=PetKind.LOADER && path != null && !path.isDone()) add(wanted, path.getNextNodePos(), 3);
                BlockPos destination = pet.getNavigation().getTargetPos();
                if (pet.kind()!=PetKind.LOADER && destination != null && !pet.getNavigation().isDone()) add(wanted, destination, 2);
                NewPetWork.chunkTargets(pet).forEach(pos -> add(wanted, pos, 2));
                probe(level, pet, wanted);
                if (pet.kind() == PetKind.FARMER || pet.kind() == PetKind.WOODCUTTER) {
                    for (var center : wanted.entrySet()) {
                        ChunkPos chunk = PetCompat.chunk(center.getKey());
                        // Only assigned field/tree columns receive remote random ticks.
                        for (int dx = -center.getValue() + 1; dx < center.getValue(); dx++)
                            for (int dz = -center.getValue() + 1; dz < center.getValue(); dz++) {
                                ChunkPos nearby = new ChunkPos(chunk.x() + dx, chunk.z() + dz);
                                if (inArea(pet, nearby)) growing.add(nearby.pack());
                            }
                    }
                }
            }
            Map<Long, Integer> old = leases.getOrDefault(id, Map.of());
            old.forEach((pos, radius) -> {
                if (!radius.equals(wanted.get(pos)))
                    releaseTicket(level, pos, radius, id);
            });
            wanted.forEach((pos, radius) -> acquireTicket(level, pos, radius, id));
            leases.put(id, wanted);
        }
    }

    private void acquireTicket(ServerLevel level, long pos, int radius, UUID id) {
        holders.computeIfAbsent(pos, key -> new HashMap<>()).computeIfAbsent(radius, key -> new HashSet<>()).add(id);
        level.getChunkSource().addTicketWithRadius(WORK, PetCompat.chunk(pos), radius); // also refreshes the timeout
    }

    private void releaseTicket(ServerLevel level, long pos, int radius, UUID id) {
        var byRadius = holders.get(pos);
        if (byRadius == null) return;
        var ids = byRadius.get(radius);
        if (ids == null || !ids.remove(id) || !ids.isEmpty()) return;
        byRadius.remove(radius);
        if (byRadius.isEmpty()) holders.remove(pos);
        level.getChunkSource().removeTicketWithRadius(WORK, PetCompat.chunk(pos), radius);
    }

    private static void add(Map<Long, Integer> wanted, BlockPos pos, int radius) {
        if (pos == null) return;
        long chunk = PetCompat.chunk(pos).pack();
        if (wanted.containsKey(chunk) || wanted.size() < MAX_CENTERS) wanted.merge(chunk, radius, Math::max);
    }

    private static boolean inArea(PetEntity pet, ChunkPos chunk) {
        BlockPos one = pet.cornerOne(), two = pet.cornerTwo();
        return one != null && two != null
            && chunk.x() >= (Math.min(one.getX(), two.getX()) >> 4) && chunk.x() <= (Math.max(one.getX(), two.getX()) >> 4)
            && chunk.z() >= (Math.min(one.getZ(), two.getZ()) >> 4) && chunk.z() <= (Math.max(one.getZ(), two.getZ()) >> 4);
    }

    private static void probe(ServerLevel level, PetEntity pet, Map<Long, Integer> wanted) {
        long turn = level.getGameTime() / 200 + Integer.toUnsignedLong(pet.getUUID().hashCode());
        if (pet.kind() == PetKind.COURIER) {
            PetRosterData roster = PetRosterData.get(level.getServer());
            List<BlockPos> sources = roster.inventorySources(pet.getUUID(), level).stream()
                .filter(source -> roster.selectedSource(pet.getUUID(), source) && CourierRange.contains(pet, source.pos()))
                .map(CourierSource::pos).toList();
            if (!sources.isEmpty()) add(wanted, sources.get((int) (turn % sources.size())), 2);
            List<BlockPos> baskets = ChestRegistry.get(level.getServer()).foodBaskets(level.dimension().identifier().toString()).stream()
                .filter(entry -> roster.courierBasketSelected(pet.getUUID(), entry.pos().asLong()) && CourierRange.contains(pet, entry.pos()))
                .map(ChestRegistry.Entry::pos).toList();
            if (!baskets.isEmpty()) add(wanted, baskets.get((int) (turn % baskets.size())), 2);
        } else if (pet.cornerOne() != null && pet.cornerTwo() != null) {
            int minX = Math.min(pet.cornerOne().getX(), pet.cornerTwo().getX()) >> 4;
            int minZ = Math.min(pet.cornerOne().getZ(), pet.cornerTwo().getZ()) >> 4;
            long width = (Math.max(pet.cornerOne().getX(), pet.cornerTwo().getX()) >> 4) - (long) minX + 1;
            long depth = (Math.max(pet.cornerOne().getZ(), pet.cornerTwo().getZ()) >> 4) - (long) minZ + 1;
            long index = turn % (width * depth);
            add(wanted, new BlockPos((int) (minX + index % width) * 16, pet.getBlockY(),
                (int) (minZ + index / width) * 16), pet.kind() == PetKind.CARETAKER ? 3 : 2);
        }
    }

    int centerCount(UUID id) { return leases.getOrDefault(id, Map.of()).size(); }
    boolean remembers(UUID id) { return jobs.containsKey(id); }

    static PetWorkChunks load(CompoundTag tag) {
        PetWorkChunks data = new PetWorkChunks();
        ListTag rows = tag.getListOrEmpty("Jobs");
        for (int i = 0; i < rows.size(); i++) {
            CompoundTag row = rows.getCompoundOrEmpty(i);
            if (PetCompat.hasUUID(row, "Pet") && PetCompat.hasUUID(row, "Owner"))
                data.jobs.put(PetCompat.getUUID(row, "Pet"), new Job(PetCompat.getUUID(row, "Owner"), BlockPos.of(row.getLongOr("Position", 0L)), row.getBooleanOr("Loader", false)));
        }
        return data;
    }

     public CompoundTag save(net.minecraft.core.HolderLookup.Provider registries)
    { return save(new CompoundTag(), registries); }
    CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag rows = new ListTag();
        jobs.forEach((id, job) -> {
            CompoundTag row = new CompoundTag();
            row.putBoolean("Loader",job.loader());
            PetCompat.putUUID(row, "Pet", id); PetCompat.putUUID(row, "Owner", job.owner()); row.putLong("Position", job.position().asLong());
            rows.add(row);
        });
        tag.put("Jobs", rows);
        return tag;
    }
}

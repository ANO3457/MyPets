package com.mayk.sinek;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Wires have no duplicated battery. Every branch shares the station's transactional tick budget. */
final class EnergyCableNetwork {
    private record Endpoint(BlockPos pos, Direction face) { }
    private record Topology(long epoch, long time, Set<BlockPos> stations, Set<Endpoint> endpoints) { }
    private static final Map<Level, Map<BlockPos, Topology>> CACHE = new WeakHashMap<>();
    private static final Map<Level, Long> EPOCH = new WeakHashMap<>();

    static void invalidate(Level level) { EPOCH.merge(level, 1L, Long::sum); CACHE.remove(level); }

    private static IEnergyStorage findEnergy(Level level, BlockPos pos, Direction face) {
        if (!level.hasChunkAt(pos)) return null;
        return level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, pos, face);
    }

    private static Topology topology(Level level, BlockPos start) {
        var cache = CACHE.computeIfAbsent(level, key -> new HashMap<>());
        long epoch = EPOCH.getOrDefault(level, 0L);
        var old = cache.get(start);
        if (old != null && old.epoch == epoch && level.getGameTime() - old.time < 20) return old;
        Set<BlockPos> visited = new LinkedHashSet<>(), stations = new LinkedHashSet<>();
        Set<Endpoint> endpoints = new LinkedHashSet<>();
        var pending = new ArrayDeque<BlockPos>();
        pending.add(start.immutable());
        visited.add(start.immutable());
        while (!pending.isEmpty()) {
            var pos = pending.removeFirst();
            if (!level.hasChunkAt(pos)) continue;
            if (level.getBlockState(pos).is(EnergySystem.STATION)) stations.add(pos);
            for (Direction side : Direction.values()) {
                var next = pos.relative(side);
                if (!level.hasChunkAt(next)) continue;
                var state = level.getBlockState(next);
                if (state.is(EnergySystem.CABLE)) {
                    if (visited.size() < 4096 && visited.add(next)) pending.addLast(next);
                } else if (state.is(EnergySystem.STATION)) {
                    stations.add(next);
                } else if (findEnergy(level, next, side.getOpposite()) != null) {
                    endpoints.add(new Endpoint(next, side.getOpposite()));
                }
            }
        }
        var result = new Topology(epoch, level.getGameTime(), stations, endpoints);
        // A station is an endpoint, not a bridge between two otherwise separate cable networks.
        for (var pos : visited) if (level.hasChunkAt(pos) && level.getBlockState(pos).is(EnergySystem.CABLE)) cache.put(pos, result);
        if (cache.size() > 16384) cache.clear();
        return result;
    }

    static IEnergyStorage storage(Level level, BlockPos cable) {
        return new IEnergyStorage() {
            private List<EnergyStationBlockEntity> sources() {
                if (level == null) return List.of();
                return topology(level, cable).stations.stream()
                    .filter(level::hasChunkAt)
                    .map(level::getBlockEntity)
                    .filter(EnergyStationBlockEntity.class::isInstance)
                    .map(EnergyStationBlockEntity.class::cast)
                    .toList();
            }

            @Override public boolean canReceive() { return false; }
            @Override public int receiveEnergy(int maxReceive, boolean simulate) { return 0; }
            @Override public boolean canExtract() { return true; }

            @Override public int extractEnergy(int maxExtract, boolean simulate) {
                if (maxExtract <= 0 || level == null || !level.hasChunkAt(cable) || !level.getBlockState(cable).is(EnergySystem.CABLE)) return 0;
                int taken = 0;
                for (var station : sources()) {
                    taken += station.source.extractEnergy(maxExtract - taken, simulate);
                    if (taken >= maxExtract) break;
                }
                return taken;
            }

            @Override public int getEnergyStored() {
                return (int) Math.min(Integer.MAX_VALUE, sources().stream().mapToLong(station -> station.energy).sum());
            }

            @Override public int getMaxEnergyStored() {
                return (int) Math.min(Integer.MAX_VALUE, sources().stream().mapToLong(EnergyStationBlockEntity::capacity).sum());
            }
        };
    }

    static void push(EnergyStationBlockEntity station, Level level) {
        if (station.energy <= 0) return;
        Set<Endpoint> targets = new LinkedHashSet<>();
        for (Direction side : Direction.values()) {
            var pos = station.getBlockPos().relative(side);
            if (!level.hasChunkAt(pos)) continue;
            if (level.getBlockState(pos).is(EnergySystem.CABLE)) targets.addAll(topology(level, pos).endpoints);
            else if (!level.getBlockState(pos).is(EnergySystem.STATION)) targets.add(new Endpoint(pos, side.getOpposite()));
        }
        if (targets.isEmpty()) return;
        var ordered = new ArrayList<>(targets);
        Collections.rotate(ordered, (int) (level.getGameTime() % ordered.size()));
        for (var target : ordered) {
            var sink = findEnergy(level, target.pos, target.face);
            if (sink == null || !sink.canReceive()) continue;
            int available = station.source.extractEnergy(station.output(), true);
            if (available <= 0) return;
            int accepted = sink.receiveEnergy(available, true);
            if (accepted > 0) {
                int extracted = station.source.extractEnergy(accepted, false);
                if (extracted > 0) {
                    int delivered = sink.receiveEnergy(extracted, false);
                    if (delivered < extracted) {
                        station.energy += (extracted - delivered);
                        station.setChanged();
                    }
                }
            }
        }
    }
}

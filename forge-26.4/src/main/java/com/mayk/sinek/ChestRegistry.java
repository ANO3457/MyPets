package com.mayk.sinek;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** World-persistent ownership and job of a marked chest, including unloaded sources. */
public final class ChestRegistry extends SavedData {
    public record Entry(UUID owner, ChestRole role, String dimension, BlockPos pos, BlockPos partner) {
        public boolean contains(long position) {
            return pos.asLong() == position || partner != null && partner.asLong() == position;
        }
    }
    private final Map<String, Entry> entries = new HashMap<>();
    public record Binding(UUID owner, String dimension, BlockPos chest, BlockPos ingredient) { }
    private final Map<UUID, Binding> bindings = new HashMap<>();
    private final Map<String, Entry> pendingRestores = new HashMap<>();

    public static ChestRegistry get(MinecraftServer server) {
        return PetCompat.savedData(server.overworld(), "sinek_chest_roles", ChestRegistry::new, ChestRegistry::load, (data, registries) -> data.save(new CompoundTag(), registries));
    }

    private static String key(String dimension, BlockPos pos) {
        return dimension + "@" + pos.asLong();
    }

    public Entry at(ServerLevel level, BlockPos pos) {
        return at(level.dimension().identifier().toString(), pos);
    }

    Entry at(String dimension, BlockPos pos) { return pos == null ? null : entries.get(key(dimension, pos)); }
    Binding binding(UUID pet) { return bindings.get(pet); }
    void bind(UUID pet, Binding binding) {
        if (!binding.equals(bindings.put(pet, binding))) setDirty();
    }
    Binding forget(UUID pet) {
        Binding old = bindings.remove(pet);
        if (old != null) setDirty();
        return old;
    }
    Set<BlockPos> group(String dimension, BlockPos pos) {
        Set<BlockPos> positions = new HashSet<>(Set.of(pos));
        Entry entry = at(dimension, pos);
        Entry other = entry == null || entry.partner() == null ? null : at(dimension, entry.partner());
        if (other != null && pos.equals(other.partner()) && entry.owner().equals(other.owner()) && entry.role() == other.role())
            positions.add(other.pos());
        return positions;
    }
    boolean hasUsers(String dimension, Set<BlockPos> group) {
        return bindings.values().stream().anyMatch(binding -> binding.dimension().equals(dimension)
            && (binding.chest() != null && group.contains(binding.chest())
                || binding.ingredient() != null && group.contains(binding.ingredient())));
    }
    Set<UUID> invalidate(String dimension, Set<BlockPos> group) {
        Set<UUID> changed = new HashSet<>();
        bindings.replaceAll((id, binding) -> {
            if (!binding.dimension().equals(dimension)) return binding;
            BlockPos chest = binding.chest() != null && group.contains(binding.chest()) ? null : binding.chest();
            BlockPos ingredient = binding.ingredient() != null && group.contains(binding.ingredient()) ? null : binding.ingredient();
            if (java.util.Objects.equals(chest, binding.chest()) && java.util.Objects.equals(ingredient, binding.ingredient())) return binding;
            changed.add(id);
            return new Binding(binding.owner(), dimension, chest, ingredient);
        });
        if (!changed.isEmpty()) setDirty();
        return changed;
    }
    void removeGroup(String dimension, Set<BlockPos> group) {
        boolean changed = false;
        for (BlockPos pos : group) {
            changed |= entries.remove(key(dimension, pos)) != null;
            changed |= pendingRestores.remove(key(dimension, pos)) != null;
        }
        if (changed) setDirty();
    }
    void queueRestore(Entry entry) {
        if (!entry.equals(pendingRestores.put(key(entry.dimension(), entry.pos()), entry))) setDirty();
    }
    void finishRestore(String dimension, Set<BlockPos> group) {
        if (pendingRestores.entrySet().removeIf(row -> row.getValue().dimension().equals(dimension)
            && group.contains(row.getValue().pos()))) setDirty();
    }
    List<Entry> pendingRestores(String dimension) {
        return pendingRestores.values().stream().filter(entry -> entry.dimension().equals(dimension)).toList();
    }

    public void put(ServerLevel level, BlockPos pos, UUID owner, ChestRole role) {
        String dimension = level.dimension().identifier().toString();
        Entry previous = at(level, pos);
        entries.put(key(dimension, pos), new Entry(owner, role, dimension, pos.immutable(),
            previous != null && previous.owner().equals(owner) && previous.role() == role ? previous.partner() : null));
        setDirty();
    }

    public void link(ServerLevel level, BlockPos first, BlockPos second) {
        Entry a = at(level, first), b = at(level, second);
        if (a == null || b == null || !a.owner().equals(b.owner()) || a.role() != b.role()) return;
        if (second.equals(a.partner()) && first.equals(b.partner())) return;
        entries.put(key(a.dimension(), first), new Entry(a.owner(), a.role(), a.dimension(), a.pos(), second.immutable()));
        entries.put(key(b.dimension(), second), new Entry(b.owner(), b.role(), b.dimension(), b.pos(), first.immutable()));
        setDirty();
    }

    public void remove(ServerLevel level, BlockPos pos) {
        Entry removed = entries.remove(key(level.dimension().identifier().toString(), pos));
        if (removed == null) return;
        if (removed.partner() != null) {
            Entry other = at(level, removed.partner());
            if (other != null && pos.equals(other.partner()))
                entries.put(key(other.dimension(), other.pos()),
                    new Entry(other.owner(), other.role(), other.dimension(), other.pos(), null));
        }
        setDirty();
    }

    public List<Entry> sources(UUID owner, ServerLevel level) {
        String dimension = level.dimension().identifier().toString();
        for (Entry entry : new ArrayList<>(entries.values())) {
            if (!entry.owner().equals(owner) || !entry.dimension().equals(dimension) || !level.hasChunkAt(entry.pos())) continue;
            BlockPos partner = WorkChestAccess.partner(level, entry.pos());
            if (partner != null) link(level, entry.pos(), partner);
        }
        return logicalSources(owner, dimension);
    }

    List<Entry> logicalSources(UUID owner, String dimension) {
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries.values()) {
            if (entry.owner().equals(owner) && entry.dimension().equals(dimension)
                && (entry.role() == ChestRole.FARMER || entry.role() == ChestRole.WOODCUTTER
                    || entry.role() == ChestRole.MINER || entry.role() == ChestRole.ALCHEMIST_OUTPUT)) {
                Entry other = entry.partner() == null ? null : entries.get(key(dimension, entry.partner()));
                boolean paired = other != null && entry.pos().equals(other.partner())
                    && other.owner().equals(entry.owner()) && other.role() == entry.role();
                if (!paired || entry.pos().compareTo(other.pos()) < 0) result.add(entry);
            }
        }
        return result;
    }

    List<Entry> foodBaskets(String dimension) {
        return entries.values().stream().filter(entry -> entry.dimension().equals(dimension) && entry.role() == ChestRole.FOOD)
            .sorted(java.util.Comparator.comparing(Entry::pos)).toList();
    }

    static ChestRegistry load(CompoundTag tag) {
        ChestRegistry data = new ChestRegistry();
        ListTag rows = tag.getListOrEmpty("Chests");
        for (int i = 0; i < rows.size(); i++) {
            CompoundTag row = rows.getCompoundOrEmpty(i);
            ChestRole role = ChestRole.fromId(row.getStringOr("Role", ""));
            if (role == null || !PetCompat.hasUUID(row, "Owner") || !row.contains("Pos")) continue;
            String dimension = row.getStringOr("Dimension", "");
            BlockPos pos = PetPositions.read(row.getCompoundOrEmpty("Pos"));
            BlockPos partner = row.contains("Partner") ? PetPositions.read(row.getCompoundOrEmpty("Partner")) : null;
            data.entries.put(key(dimension, pos), new Entry(PetCompat.getUUID(row, "Owner"), role, dimension, pos, partner));
        }
        ListTag links = tag.getListOrEmpty("PetBindings");
        for (int i = 0; i < links.size(); i++) {
            CompoundTag row = links.getCompoundOrEmpty(i);
            if (!PetCompat.hasUUID(row, "Id") || !PetCompat.hasUUID(row, "Owner")) continue;
            data.bindings.put(PetCompat.getUUID(row, "Id"), new Binding(PetCompat.getUUID(row, "Owner"), row.getStringOr("Dimension", ""),
                row.contains("Chest") ? PetPositions.read(row.getCompoundOrEmpty("Chest")) : null,
                row.contains("Ingredient") ? PetPositions.read(row.getCompoundOrEmpty("Ingredient")) : null));
        }
        ListTag restores = tag.getListOrEmpty("PendingRestores");
        for (int i = 0; i < restores.size(); i++) {
            CompoundTag row = restores.getCompoundOrEmpty(i);
            ChestRole role = ChestRole.fromId(row.getStringOr("Role", ""));
            if (role == null || !PetCompat.hasUUID(row, "Owner") || !row.contains("Pos")) continue;
            String dimension = row.getStringOr("Dimension", "");
            BlockPos pos = PetPositions.read(row.getCompoundOrEmpty("Pos"));
            data.pendingRestores.put(key(dimension, pos), new Entry(PetCompat.getUUID(row, "Owner"), role, dimension, pos,
                row.contains("Partner") ? PetPositions.read(row.getCompoundOrEmpty("Partner")) : null));
        }
        return data;
    }

    
    public CompoundTag save(net.minecraft.core.HolderLookup.Provider registries)
    { return save(new CompoundTag(), registries); }
    CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag rows = new ListTag();
        for (Entry entry : entries.values()) {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Owner", entry.owner());
            row.putString("Role", entry.role().id);
            row.putString("Dimension", entry.dimension());
            row.put("Pos", PetPositions.write(entry.pos()));
            if (entry.partner() != null) row.put("Partner", PetPositions.write(entry.partner()));
            rows.add(row);
        }
        tag.put("Chests", rows);
        ListTag links = new ListTag();
        bindings.forEach((id, binding) -> {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Id", id); PetCompat.putUUID(row, "Owner", binding.owner()); row.putString("Dimension", binding.dimension());
            if (binding.chest() != null) row.put("Chest", PetPositions.write(binding.chest()));
            if (binding.ingredient() != null) row.put("Ingredient", PetPositions.write(binding.ingredient()));
            links.add(row);
        });
        tag.put("PetBindings", links);
        ListTag restores = new ListTag();
        pendingRestores.values().forEach(entry -> {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Owner", entry.owner()); row.putString("Role", entry.role().id); row.putString("Dimension", entry.dimension());
            row.put("Pos", PetPositions.write(entry.pos()));
            if (entry.partner() != null) row.put("Partner", PetPositions.write(entry.partner()));
            restores.add(row);
        });
        tag.put("PendingRestores", restores);
        return tag;
    }
}

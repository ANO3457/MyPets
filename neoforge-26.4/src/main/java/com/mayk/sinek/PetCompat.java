package com.mayk.sinek;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Small helpers that keep the 1.20.1/1.21.1 behaviour and save format on Minecraft 26.x,
 * where several helpers were removed or now return Optional.
 */
public final class PetCompat {
    private PetCompat() {}

    // Mth.clamp was removed; Math.clamp throws when min > max, the old helper did not.
    public static int clamp(int value, int min, int max) { return value < min ? min : Math.min(value, max); }
    public static long clamp(long value, long min, long max) { return value < min ? min : Math.min(value, max); }
    public static float clamp(float value, float min, float max) { return value < min ? min : Math.min(value, max); }
    public static double clamp(double value, double min, double max) { return value < min ? min : Math.min(value, max); }

    public static ChunkPos chunk(BlockPos pos) { return ChunkPos.containing(pos); }

    /** Old ServerPlayer.displayClientMessage(message, overlay). */
    public static void overlay(net.minecraft.server.level.ServerPlayer player, net.minecraft.network.chat.Component message, boolean overlay) {
        player.sendSystemMessage(message, overlay);
    }

    /** Old ServerPlayer.playNotifySound: a sound only this player hears, at its own position. */
    public static void playNotifySound(net.minecraft.server.level.ServerPlayer player, net.minecraft.sounds.SoundEvent sound,
            net.minecraft.sounds.SoundSource source, float volume, float pitch) {
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
            net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), source,
            player.getX(), player.getY(), player.getZ(), volume, pitch, player.getRandom().nextLong()));
    }
    public static ChunkPos chunk(long packed) { return ChunkPos.unpack(packed); }

    // CompoundTag lost its UUID helpers; UUIDUtil.CODEC uses the same int[4] layout as before.
    public static boolean hasUUID(CompoundTag tag, String key) {
        return tag.get(key) instanceof net.minecraft.nbt.IntArrayTag array && array.size() == 4;
    }
    public static UUID getUUID(CompoundTag tag, String key) {
        return tag.read(key, UUIDUtil.CODEC).orElseThrow(() -> new IllegalArgumentException("Missing UUID " + key));
    }
    public static void putUUID(CompoundTag tag, String key, UUID value) { tag.store(key, UUIDUtil.CODEC, value); }

    // ItemStack.save/parseOptional were removed; keep the same "stack fields merged into the row" layout.
    public static CompoundTag saveStack(net.minecraft.core.HolderGetter.Provider registries, ItemStack stack, CompoundTag into) {
        if (stack.isEmpty()) return into;
        Tag encoded = ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow();
        if (encoded instanceof CompoundTag compound) into.merge(compound);
        return into;
    }
    public static Tag saveStack(net.minecraft.core.HolderGetter.Provider registries, ItemStack stack) {
        return saveStack(registries, stack, new CompoundTag());
    }
    public static ItemStack parseStack(net.minecraft.core.HolderGetter.Provider registries, Tag tag) {
        if (!(tag instanceof CompoundTag compound) || compound.isEmpty()) return ItemStack.EMPTY;
        return ItemStack.OPTIONAL_CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), compound)
            .resultOrPartial(error -> Sinek.LOGGER.warn("Could not read item stack: {}", error)).orElse(ItemStack.EMPTY);
    }

    private static final java.util.Map<String, net.minecraft.world.level.saveddata.SavedDataType<?>> SAVED_TYPES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * SavedData with the old CompoundTag load/save code. New files live in data/pet/&lt;name&gt;.dat; a file left at the
     * 1.20/1.21 location (data/&lt;name&gt;.dat) is read once and then saved at the new location.
     */
    @SuppressWarnings("unchecked")
    public static <T extends net.minecraft.world.level.saveddata.SavedData> T savedData(net.minecraft.server.level.ServerLevel level, String name,
            java.util.function.Supplier<T> constructor, java.util.function.Function<CompoundTag, T> load,
            java.util.function.BiFunction<T, HolderLookup.Provider, CompoundTag> save) {
        var type = (net.minecraft.world.level.saveddata.SavedDataType<T>) SAVED_TYPES.computeIfAbsent(name, key ->
            new net.minecraft.world.level.saveddata.SavedDataType<>(net.minecraft.resources.Identifier.fromNamespaceAndPath("pet", key), constructor,
                CompoundTag.CODEC.xmap(load, data -> save.apply(data, level.registryAccess())),
                net.minecraft.util.datafix.DataFixTypes.SAVED_DATA_COMMAND_STORAGE));
        var storage = level.getDataStorage();
        T existing = storage.get(type);
        if (existing != null) return existing;
        T legacy = readLegacy(level, name, load);
        if (legacy != null) {
            storage.set(type, legacy);
            return legacy;
        }
        return storage.computeIfAbsent(type);
    }

    private static <T> T readLegacy(net.minecraft.server.level.ServerLevel level, String name, java.util.function.Function<CompoundTag, T> load) {
        java.nio.file.Path root = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        var dimension = level.dimension();
        java.nio.file.Path oldFolder = dimension == net.minecraft.world.level.Level.OVERWORLD ? root
            : dimension == net.minecraft.world.level.Level.NETHER ? root.resolve("DIM-1")
            : dimension == net.minecraft.world.level.Level.END ? root.resolve("DIM1")
            : root.resolve("dimensions").resolve(dimension.identifier().getNamespace()).resolve(dimension.identifier().getPath());
        for (java.nio.file.Path folder : java.util.List.of(oldFolder,
                net.minecraft.world.level.dimension.DimensionType.getStorageFolder(dimension, root))) {
            java.nio.file.Path file = folder.resolve("data").resolve(name + ".dat");
            if (!java.nio.file.Files.isRegularFile(file)) continue;
            try {
                CompoundTag whole = net.minecraft.nbt.NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                Sinek.LOGGER.info("Migrating MyPets data from {}", file);
                return load.apply(whole.getCompoundOrEmpty("data"));
            } catch (java.io.IOException | RuntimeException error) {
                Sinek.LOGGER.error("Could not read old MyPets data {}", file, error);
            }
        }
        return null;
    }

    /** Same list layout as the removed SimpleContainer.createTag(provider). */
    public static net.minecraft.nbt.ListTag containerTag(net.minecraft.core.HolderGetter.Provider registries, net.minecraft.world.SimpleContainer container) {
        var list = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) list.add(saveStack(registries, stack));
        }
        return list;
    }
    /** Same behaviour as the removed SimpleContainer.fromTag(list, provider): clear, then add each stack. */
    public static void containerFromTag(net.minecraft.core.HolderGetter.Provider registries, net.minecraft.world.SimpleContainer container, net.minecraft.nbt.ListTag list) {
        container.clearContent();
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = parseStack(registries, list.getCompoundOrEmpty(i));
            if (!stack.isEmpty()) container.addItem(stack);
        }
    }

    /** Reads/writes every root key of an entity or block entity tag, so old CompoundTag code keeps its layout. */
    public static final MapCodec<CompoundTag> ROOT = new MapCodec<>() {
        @Override public <T> Stream<T> keys(DynamicOps<T> ops) { return Stream.empty(); }
        @Override public <T> DataResult<CompoundTag> decode(DynamicOps<T> ops, MapLike<T> input) {
            CompoundTag tag = new CompoundTag();
            input.entries().forEach(entry -> ops.getStringValue(entry.getFirst()).result()
                .ifPresent(key -> tag.put(key, ops.convertTo(NbtOps.INSTANCE, entry.getSecond()))));
            return DataResult.success(tag);
        }
        @Override public <T> RecordBuilder<T> encode(CompoundTag tag, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            for (String key : tag.keySet()) prefix.add(key, NbtOps.INSTANCE.convertTo(ops, tag.get(key)));
            return prefix;
        }
    };
    public static CompoundTag read(ValueInput input) { return input.read(ROOT).orElseGet(CompoundTag::new); }
    public static void write(ValueOutput output, CompoundTag tag) { if (!tag.isEmpty()) output.store(ROOT, tag); }
}

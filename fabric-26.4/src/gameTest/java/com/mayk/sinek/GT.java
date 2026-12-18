package com.mayk.sinek;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * 26.x bridges for the 1.20.1 test vocabulary: item NBT became data components and entity/block entity
 * NBT now goes through ValueInput/ValueOutput. Behaviour under test is unchanged; only access is adapted.
 */
final class GT {
    static MinecraftServer server;

    private GT() {}

    static HolderLookup.Provider access() {
        if (server == null) throw new IllegalStateException("test server not started");
        return server.registryAccess();
    }

    private static HolderLookup.Provider access(BlockEntity entity) {
        return entity.getLevel() != null ? entity.getLevel().registryAccess() : access();
    }

    /** Old ItemStack.getTag()/getOrCreateTag(): the stack's custom NBT (empty when absent). */
    /** Old stack.getOrCreateTag().put(key, value): writes into the stack's custom data component. */
    static void put(ItemStack stack, String key, net.minecraft.nbt.Tag value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(key, value));
    }

    static CompoundTag tag(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    /** Old ItemStack.hasTag(): the stack carries any non-default data. */
    static boolean hasTag(ItemStack stack) {
        return !stack.getComponentsPatch().isEmpty();
    }

    static ItemStack named(ItemStack stack, Component name) {
        stack.set(DataComponents.CUSTOM_NAME, name);
        return stack;
    }

    static CompoundTag save(BlockEntity entity) { return entity.saveWithoutMetadata(access(entity)); }

    static CompoundTag saveFull(BlockEntity entity) { return entity.saveWithFullMetadata(access(entity)); }

    static void load(BlockEntity entity, CompoundTag tag) {
        entity.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, access(entity), tag));
    }

    static void saveAdditional(PetEntity pet, CompoundTag tag) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, pet.level().registryAccess());
        pet.addAdditionalSaveData(output);
        tag.merge(output.buildResult());
    }

    static void readAdditional(PetEntity pet, CompoundTag tag) {
        pet.readAdditionalSaveData(TagValueInput.create(ProblemReporter.DISCARDING, pet.level().registryAccess(), tag));
    }

    /** Old Entity.save(CompoundTag): writes id + data into the tag, false when the entity must not be saved. */
    static boolean saveEntity(net.minecraft.world.entity.Entity entity, CompoundTag tag) {
        var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.level().registryAccess());
        boolean saved = entity.save(output);
        tag.merge(output.buildResult());
        return saved;
    }

    static void loadEntity(net.minecraft.world.entity.Entity entity, CompoundTag tag) {
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.level().registryAccess(), tag));
    }

    static net.minecraft.world.entity.Entity loadRecursive(CompoundTag tag, net.minecraft.server.level.ServerLevel level) {
        return net.minecraft.world.entity.EntityType.loadEntityRecursive(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag),
            level, net.minecraft.world.entity.EntitySpawnReason.LOAD, entity -> entity);
    }

    /** Old new AABB(BlockPos, BlockPos): the two corners' block coordinates, not their full blocks. */
    static net.minecraft.world.phys.AABB box(net.minecraft.core.BlockPos a, net.minecraft.core.BlockPos b) {
        return new net.minecraft.world.phys.AABB(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ());
    }

    /** Old Properties.copy(block); 26.x blocks need their registry id before construction. */
    static net.minecraft.world.level.block.state.BlockBehaviour.Properties props(net.minecraft.world.level.block.Block block) {
        return net.minecraft.world.level.block.state.BlockBehaviour.Properties.ofFullCopy(block);
    }

    static net.minecraft.resources.ResourceKey<net.minecraft.world.item.crafting.Recipe<?>> recipe(net.minecraft.resources.Identifier id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, id);
    }

    static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> loot(net.minecraft.resources.Identifier id) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
    }

    /** Old LootDataManager view: tables by id from the server's reloadable registries. */
    static final class LootTables {
        net.minecraft.world.level.storage.loot.LootTable getLootTable(net.minecraft.resources.Identifier id) {
            return server.reloadableRegistries().getLootTable(loot(id));
        }
    }

    static LootTables lootTables() { return new LootTables(); }

    /** Old Biome.getMobSettings(): natural spawns now live in the biome's environment attributes. */
    static net.minecraft.world.level.biome.MobSpawnSettings spawns(net.minecraft.world.level.biome.Biome biome) {
        return biome.getAttributes().applyModifier(net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS,
            net.minecraft.world.level.biome.MobSpawnSettings.EMPTY);
    }

    static int poolCount(net.minecraft.world.level.storage.loot.LootTable table) {
        try {
            var field = net.minecraft.world.level.storage.loot.LootTable.class.getDeclaredField("pools");
            field.setAccessible(true);
            return ((java.util.List<?>) field.get(table)).size();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static net.minecraft.network.Connection connection() {
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        return connection;
    }

    /** Old Block.use(state, level, pos, player, hand, hit): held item first, then the empty-hand interaction. */
    static net.minecraft.world.InteractionResult use(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.Level level,
                                                     net.minecraft.core.BlockPos pos, net.minecraft.world.entity.player.Player player,
                                                     net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        var result = state.useItemOn(player.getItemInHand(hand), level, player, hand, hit);
        if (result instanceof net.minecraft.world.InteractionResult.TryEmptyHandInteraction && hand == net.minecraft.world.InteractionHand.MAIN_HAND)
            return state.useWithoutItem(level, player, hit);
        return result;
    }
    static String clipInfo(PetEntity pet, net.minecraft.core.BlockPos chest) {
        var eye = pet.position().add(0, pet.getBbHeight() * .5, 0);
        var hit = pet.level().clip(new net.minecraft.world.level.ClipContext(eye, net.minecraft.world.phys.Vec3.atCenterOf(chest),
            net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, pet));
        var shape = pet.level().getBlockState(chest).getCollisionShape(pet.level(), chest, net.minecraft.world.phys.shapes.CollisionContext.of(pet));
        var above=chest.above();return hit.getType() + "@" + hit.getBlockPos() + " loc=" + hit.getLocation() + " dir=" + hit.getDirection() + " above=" + pet.level().getBlockState(above) + " aboveShape=" + pet.level().getBlockState(above).getCollisionShape(pet.level(), above, net.minecraft.world.phys.shapes.CollisionContext.of(pet)) + " state=" + pet.level().getBlockState(chest) + " shape=" + shape;
    }

    static final HolderLookup.Provider STATIC = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);

    static net.minecraft.core.Holder<net.minecraft.world.item.enchantment.Enchantment> enchantment(net.minecraft.world.level.Level level, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key) {
        return level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(key);
    }

    static int enchantmentLevel(net.minecraft.world.level.Level level, net.minecraft.resources.ResourceKey<net.minecraft.world.item.enchantment.Enchantment> key, ItemStack stack) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(enchantment(level, key), stack);
    }

    /** Since 1.21 the game-test server turns randomTickSpeed to 0; 1.20.1 (where these tests were written) keeps the vanilla 3. */
    static void vanillaRandomTicks(net.minecraft.server.level.ServerLevel level) {
        if(level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED)==0) level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED,3,level.getServer());
    }

    /** The default client asks for a 2-chunk view; since 1.20.2 the server honours that, so test observers ask for more. */
    static net.minecraft.server.level.ClientInformation clientWithView(int chunks) {
        var base = net.minecraft.server.level.ClientInformation.createDefault();
        try {
            var components = base.getClass().getRecordComponents();
            var types = new Class<?>[components.length];
            var values = new Object[components.length];
            for (int i = 0; i < components.length; i++) {
                types[i] = components[i].getType();
                values[i] = components[i].getAccessor().invoke(base);
                if (components[i].getName().equals("viewDistance")) values[i] = chunks;
            }
            return (net.minecraft.server.level.ClientInformation) base.getClass().getDeclaredConstructor(types).newInstance(values);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
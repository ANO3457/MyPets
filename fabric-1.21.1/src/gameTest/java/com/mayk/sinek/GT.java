package com.mayk.sinek;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;

/** 1.21.1 helpers for the game tests that were written against the 1.20.1 item-tag and loot APIs. */
final class GT {
    private GT() {}

    /** Built-in registries only: enough to encode plain items in tests that have no level at hand. */
    static final HolderLookup.Provider STATIC = net.minecraft.core.RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);

    /** LootTable.pools is private in 1.21.1; game tests run with Mojang names, so reflection is enough. */
    static int poolCount(LootTable table) {
        try { var f = LootTable.class.getDeclaredField("pools"); f.setAccessible(true); return ((java.util.List<?>) f.get(table)).size(); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    /** Read-only view of an item's custom data (an empty tag when there is none). */
    static CompoundTag tag(ItemStack stack) {
        var tag = PetItemData.nullable(stack);
        return tag == null ? new CompoundTag() : tag;
    }

    /** A server-side connection backed by an embedded channel, so a real player can join the test world. */
    static net.minecraft.network.Connection connection() {
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
        return connection;
    }

    static boolean hasTag(ItemStack stack) { return PetItemData.has(stack); }

    static ItemStack named(ItemStack stack, Component name) { stack.set(DataComponents.CUSTOM_NAME, name); return stack; }

    static HolderLookup.Provider reg(Level level) { return level.registryAccess(); }

    static LootTable loot(MinecraftServer server, ResourceLocation id) {
        return server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
    }

    static ResourceKey<LootTable> lootKey(ResourceLocation id) { return ResourceKey.create(Registries.LOOT_TABLE, id); }

    static Holder<Enchantment> enchantment(Level level, ResourceKey<Enchantment> key) {
        return level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(key);
    }

    static int enchantmentLevel(Level level, ResourceKey<Enchantment> key, ItemStack stack) {
        return EnchantmentHelper.getItemEnchantmentLevel(enchantment(level, key), stack);
    }

    static Object field(Object owner,String name) {
        try {var field=owner.getClass().getDeclaredField(name);field.setAccessible(true);return field.get(owner);} catch(ReflectiveOperationException e) {return e.toString();}
    }

    /** Since 1.21 the game-test server turns randomTickSpeed to 0; 1.20.1 (where these tests were written) keeps the vanilla 3. */
    static void vanillaRandomTicks(net.minecraft.server.level.ServerLevel level) {
        if(level.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING)==0) level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_RANDOMTICKING).set(3,level.getServer());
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
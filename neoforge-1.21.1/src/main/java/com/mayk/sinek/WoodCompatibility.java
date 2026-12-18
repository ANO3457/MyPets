package com.mayk.sinek;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Tags are reloadable and allow packs to describe trees without a hard dependency on their mod. */
final class WoodCompatibility {
    static final TagKey<Block> LOGS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("pet", "worker_logs"));
    static final TagKey<Block> SOILS = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("pet", "tree_soils"));
    static final TagKey<Block> CANOPIES = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("pet", "tree_canopies"));
    static boolean log(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return (state.is(BlockTags.LOGS) || state.is(LOGS)) && !path.startsWith("stripped_");
    }
    static boolean soil(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.NYLIUM) || state.is(SOILS)
            || state.is(Blocks.MYCELIUM) || state.is(Blocks.MUD) || state.is(Blocks.MANGROVE_ROOTS) || state.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }
    static boolean canopy(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.is(CANOPIES) || state.is(Blocks.NETHER_WART_BLOCK) || state.is(Blocks.WARPED_WART_BLOCK) || state.is(Blocks.SHROOMLIGHT);
    }
    static String key(BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
    }
    static String species(BlockState state) {
        if (!state.is(BlockTags.LOGS) && !state.is(LOGS)) return "";
        String key = key(state);
        if (key.endsWith("_wood")) return key.substring(0,key.length()-5)+"_log";
        if (key.endsWith("_hyphae")) return key.substring(0,key.length()-7)+"_stem";
        return key;
    }
    /** A vanilla trunk may be used by a modded tree. Require a clear crown before giving it a separate identity. */
    static String crownSpecies(String trunk, java.util.Map<Block, Integer> leaves) {
        if (trunk.indexOf(':') >= 0) return trunk;
        String winner = trunk;
        int best = 1;
        boolean tied = false;
        for (var entry : leaves.entrySet()) {
            int count = entry.getValue();
            if (count < best) continue;
            ResourceLocation leaf = BuiltInRegistries.BLOCK.getKey(entry.getKey());
            String key = trunk;
            if (!leaf.getNamespace().equals("minecraft") && leaf.getPath().endsWith("_leaves")) {
                String seedPath = leaf.getPath().substring(0, leaf.getPath().length() - "_leaves".length()) + "_sapling";
                var seed = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(leaf.getNamespace(), seedPath));
                String seedKey = WoodSaplings.key(seed);
                if (seedKey == null) continue;
                key = seedKey;
            }
            if (count > best) {
                winner = key;
                best = count;
                tied = false;
            } else if (!winner.equals(key)) {
                tied = true;
            }
        }
        return best >= 2 && !tied ? winner : trunk;
    }

    static Item sapling(String wood) {
        ResourceLocation log = ResourceLocation.tryParse(wood);
        if (log == null) return null;
        String path = log.getPath();
        String seed = path.equals("mangrove_log") ? "mangrove_propagule" : path.equals("crimson_stem") ? "crimson_fungus"
            : path.equals("warped_stem") ? "warped_fungus" : path.endsWith("_log") ? path.substring(0,path.length()-4)+"_sapling" : "";
        if (seed.isEmpty()) return null;
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(log.getNamespace(),seed));
        return item == Items.AIR ? null : item;
    }
}

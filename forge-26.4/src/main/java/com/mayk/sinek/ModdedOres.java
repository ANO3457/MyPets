package com.mayk.sinek;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Common ore tags and registry identities keep modded ores and their raw drops together. */
final class ModdedOres {
    private static final TagKey<net.minecraft.world.level.block.Block> COMMON =
        TagKey.create(Registries.BLOCK,Identifier.parse("c:ores"));
    private static final TagKey<net.minecraft.world.level.block.Block> FORGE =
        TagKey.create(Registries.BLOCK,Identifier.parse("forge:ores"));
    private ModdedOres() { }

    private static boolean ore(BlockState state) {
        // Some mods implement EntityBlock for every block but return null for ores.
        // MinerWork.diggable checks the actual world block entity before any excavation.
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return state.is(COMMON) || state.is(FORGE)
            || (id.getPath().endsWith("_ore") && state.is(BlockTags.MINEABLE_WITH_PICKAXE));
    }
    static String key(BlockState state) {
        if(!ore(state)) return null;
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());var path=id.getPath();
        // Only combine a deepslate variant with a real ore from the same mod.
        if(path.startsWith("deepslate_")) {
            var base=Identifier.fromNamespaceAndPath(id.getNamespace(),path.substring("deepslate_".length()));
            if(BuiltInRegistries.BLOCK.containsKey(base) && ore(BuiltInRegistries.BLOCK.getValue(base).defaultBlockState())) id=base;
        }
        return id.toString();
    }
    static String materialKey(ItemStack stack) {
        if(stack.getItem() instanceof BlockItem blockItem) {
            var key=MinerWork.oreKey(blockItem.getBlock().defaultBlockState());if(key!=null) return key;
        }
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());var path=id.getPath();
        String material=path.startsWith("raw_")?path.substring(4):path.endsWith("_raw")?path.substring(0,path.length()-4):null;
        if(material!=null) {
            var oreId=Identifier.fromNamespaceAndPath(id.getNamespace(),material+"_ore");
            if(BuiltInRegistries.BLOCK.containsKey(oreId)) return MinerWork.oreKey(BuiltInRegistries.BLOCK.getValue(oreId).defaultBlockState());
        }
        return null;
    }
}

package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;

/** One explicitly chosen physical inventory, including both halves of native doubles. */
record CourierSource(BlockPos pos, BlockPos partner, String block, String name) {
    boolean contains(long key) { return pos.asLong() == key || partner != null && partner.asLong() == key; }
    boolean valid(ServerLevel level) {
        return !level.hasChunkAt(pos) || (block.equals(BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString())
            || (block.equals("minecraft:chest") || block.startsWith("pet:")) && (level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.ChestBlock
                || level.getBlockState(pos).getBlock() instanceof WorkChestBlock));
    }
    CompoundTag save() {
        CompoundTag tag = new CompoundTag(); tag.putLong("Pos", pos.asLong());
        if (partner != null) tag.putLong("Partner", partner.asLong());
        tag.putString("Block", block); tag.putString("Name", name); return tag;
    }
    static CourierSource load(CompoundTag tag) {
        return new CourierSource(BlockPos.of(tag.getLongOr("Pos", 0L)), tag.contains("Partner") ? BlockPos.of(tag.getLongOr("Partner", 0L)) : null,
            tag.getStringOr("Block", ""), tag.getStringOr("Name", ""));
    }
    static CourierSource capture(ServerLevel level, BlockPos clicked) {
        BlockPos partner = WorkChestAccess.partner(level, clicked);
        BlockPos pos = partner != null && partner.compareTo(clicked) < 0 ? partner : clicked;
        BlockPos other = partner == null ? null : pos.equals(clicked) ? partner : clicked;
        return new CourierSource(pos.immutable(), other, BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).toString(),
            level.getBlockState(pos).getBlock().getName().getString() + (other == null ? "" : " (Çift)"));
    }
}

package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

public final class WorkChestAccess {
    private WorkChestAccess() { }

    /** Only the explicit, reciprocal pair can share inventory or lid animation. */
    public static BlockPos partner(net.minecraft.world.level.Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof ChestBlock) && !(state.getBlock() instanceof WorkChestBlock)) return null;
        if (!state.hasProperty(WorkChestBlock.TYPE) || state.getValue(WorkChestBlock.TYPE) == ChestType.SINGLE) return null;
        BlockPos second = pos.relative(WorkChestBlock.connectedDirection(state));
        if (!level.hasChunkAt(second)) return null;
        BlockState other = level.getBlockState(second);
        if (other.getBlock() != state.getBlock() || other.getValue(WorkChestBlock.FACING) != state.getValue(WorkChestBlock.FACING)
            || other.getValue(WorkChestBlock.TYPE) != state.getValue(WorkChestBlock.TYPE).getOpposite()
            || !second.relative(WorkChestBlock.connectedDirection(other)).equals(pos)) return null;
        return second;
    }

    public static Container at(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return null;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof ChestBlock chestBlock)
            return ChestBlock.getContainer(chestBlock, state, level, pos, true);
        BlockEntity entity = level.getBlockEntity(pos);
        if (!(entity instanceof Container container)) return null;
        if (!(state.getBlock() instanceof WorkChestBlock workBlock) || workBlock.role() == ChestRole.FOOD)
            return container;
        ChestRegistry.Entry owner = ChestRegistry.get(level.getServer()).at(level, pos);
        if (owner == null) return container;
        BlockPos neighbor = partner(level, pos);
        if (neighbor != null) {
            ChestRegistry.Entry other = ChestRegistry.get(level.getServer()).at(level, neighbor);
            if (other != null && other.owner().equals(owner.owner()) && other.role() == owner.role()
                && level.getBlockEntity(neighbor) instanceof Container second) {
                ChestRegistry.get(level.getServer()).link(level, pos, neighbor);
                return state.getValue(WorkChestBlock.TYPE) == ChestType.LEFT
                    ? new CompoundContainer(container, second) : new CompoundContainer(second, container);
            }
        }
        return container;
    }

    public static boolean mark(ServerLevel level, BlockPos clicked, UUID owner, ChestRole role) {
        if (!level.hasChunkAt(clicked)) return false;
        List<BlockPos> halves = new ArrayList<>();
        halves.add(clicked);
        BlockState state = level.getBlockState(clicked);
        if (level.getBlockEntity(clicked) instanceof WorkChestBlockEntity chest && chest.needsLegacyPairCheck())
            repairLegacyPair(level, clicked);
        state = level.getBlockState(clicked);
        if (state.hasProperty(WorkChestBlock.TYPE) && state.getValue(WorkChestBlock.TYPE) != ChestType.SINGLE) {
            BlockPos other = partner(level, clicked);
            if (other == null || role == ChestRole.FOOD) return false;
            halves.add(other);
        }
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        for (BlockPos pos : halves) {
            ChestRegistry.Entry existing = registry.at(level, pos);
            if (existing != null && (!existing.owner().equals(owner) || existing.role() != role)) return false;
            BlockState part = level.getBlockState(pos);
            if (!(level.getBlockEntity(pos) instanceof Container) ||
                (!part.is(Blocks.CHEST) && !(part.getBlock() instanceof WorkChestBlock))) return false;
            if (part.getBlock() instanceof WorkChestBlock block && block.role() != role) return false;
        }
        // Snapshot BOTH halves before replacing either: vanilla updates its neighbor when removed.
        List<BlockState> states = new ArrayList<>();
        List<ItemStack[]> inventories = new ArrayList<>();
        for (BlockPos pos : halves) {
            states.add(level.getBlockState(pos));
            Container old = (Container) level.getBlockEntity(pos);
            ItemStack[] contents = new ItemStack[old.getContainerSize()];
            for (int i = 0; i < contents.length; i++) contents[i] = old.getItem(i).copy();
            inventories.add(contents);
        }
        for (int index = 0; index < halves.size(); index++) {
            BlockPos pos = halves.get(index);
            BlockState part = states.get(index);
            if (!(part.getBlock() instanceof WorkChestBlock)) {
                Container old = (Container) level.getBlockEntity(pos);
                ItemStack[] contents = inventories.get(index);
                old.clearContent();
                BlockState replacementState = Sinek.WORK_CHESTS.get(role).defaultBlockState();
                if (part.hasProperty(ChestBlock.FACING))
                    replacementState = replacementState.setValue(WorkChestBlock.FACING, part.getValue(ChestBlock.FACING));
                if (part.hasProperty(ChestBlock.TYPE)) replacementState = replacementState.setValue(WorkChestBlock.TYPE, part.getValue(ChestBlock.TYPE));
                level.setBlock(pos, replacementState, 2);
                if (!(level.getBlockEntity(pos) instanceof WorkChestBlockEntity replacement)) return false;
                for (int i = 0; i < Math.min(contents.length, replacement.getContainerSize()); i++)
                    replacement.setItem(i, contents[i]);
                replacement.setChanged();
            }
            registry.put(level, pos, owner, role);
        }
        if (halves.size() == 2) registry.link(level, halves.get(0), halves.get(1));
        for (BlockPos pos : halves) level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        return true;
    }

    public static boolean reserveOutput(ServerLevel level, BlockPos pos, UUID owner) {
        return mark(level,pos,owner,ChestRole.ALCHEMIST_OUTPUT);
    }

    /** Repairs pre-1.11 marked doubles, without moving or recreating either inventory. */
    public static boolean repairLegacyPair(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof WorkChestBlock block) || block.role() == ChestRole.FOOD) return true;
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        ChestRegistry.Entry entry = registry.at(level, pos);
        if (entry == null) return true;
        BlockPos paired = partner(level, pos);
        if (paired != null) { registry.link(level, pos, paired); return true; }
        if (state.getValue(WorkChestBlock.TYPE) != ChestType.SINGLE) return false;
        Direction facing = state.getValue(WorkChestBlock.FACING);
        List<BlockPos> candidates = new ArrayList<>();
        for (Direction side : new Direction[] {facing.getClockWise(), facing.getCounterClockWise()}) {
            BlockPos next = pos.relative(side);
            if (!level.hasChunkAt(next)) return false;
            BlockState neighbor = level.getBlockState(next);
            ChestRegistry.Entry other = registry.at(level, next);
            if (neighbor.is(block) && neighbor.getValue(WorkChestBlock.FACING) == facing
                && neighbor.getValue(WorkChestBlock.TYPE) == ChestType.SINGLE
                && other != null && other.owner().equals(entry.owner()) && other.role() == entry.role()) candidates.add(next);
        }
        // An ambiguous row of three is kept separate rather than joining arbitrary inventories.
        if (candidates.size() != 1) return true;
        BlockPos next = candidates.get(0);
        Direction side = next.getX() == pos.getX() ? (next.getZ() > pos.getZ() ? Direction.SOUTH : Direction.NORTH)
            : (next.getX() > pos.getX() ? Direction.EAST : Direction.WEST);
        BlockPos beyond = next.relative(side);
        if (!level.hasChunkAt(beyond)) return false;
        if (level.getBlockState(beyond).is(block)) return true;
        ChestType type = side == facing.getClockWise() ? ChestType.LEFT : ChestType.RIGHT;
        level.setBlock(pos, state.setValue(WorkChestBlock.TYPE, type), 2);
        level.setBlock(next, level.getBlockState(next).setValue(WorkChestBlock.TYPE, type.getOpposite()), 2);
        registry.link(level, pos, next);
        level.updateNeighborsAt(pos, block);
        level.updateNeighborsAt(next, block);
        return true;
    }
}

package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class EnergyCableBlock extends Block implements EntityBlock {
    static final java.util.Map<Direction, BooleanProperty> CONNECTIONS = new java.util.EnumMap<>(Direction.class);
    static { for (Direction side : Direction.values()) CONNECTIONS.put(side, BooleanProperty.create(side.getName())); }

    EnergyCableBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any();
        for (var property : CONNECTIONS.values()) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        CONNECTIONS.values().forEach(builder::add);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new EnergyCableBlockEntity(pos, state);
    }

    private boolean connects(LevelAccessor level, BlockPos pos, Direction side) {
        BlockPos next = pos.relative(side);
        if (!level.hasChunkAt(next)) return false;
        var state = level.getBlockState(next);
        if (state.is(this) || state.is(EnergySystem.STATION)) return true;
        if (level instanceof Level world) {
            return world.getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK, next, side.getOpposite()) != null;
        }
        return false;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state = defaultBlockState();
        for (Direction side : Direction.values())
            state = state.setValue(CONNECTIONS.get(side), connects(context.getLevel(), context.getClickedPos(), side));
        return state;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction side, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return state.setValue(CONNECTIONS.get(side), connects(level, pos, side));
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        if (!old.is(this)) EnergyCableNetwork.invalidate(level);
        super.onPlace(state, level, pos, old, moving);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this)) EnergyCableNetwork.invalidate(level);
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos other, boolean moving) {
        EnergyCableNetwork.invalidate(level);
        super.neighborChanged(state, level, pos, block, other, moving);
    }

    @Override
    public VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = box(5.5, 5.5, 5.5, 10.5, 10.5, 10.5);
        for (Direction side : Direction.values()) if (state.getValue(CONNECTIONS.get(side))) shape = Shapes.or(shape, switch (side) {
            case DOWN -> box(6, 0, 6, 10, 5.75, 10);
            case UP -> box(6, 10.25, 6, 10, 16, 10);
            case NORTH -> box(6, 6, 0, 10, 10, 5.75);
            case SOUTH -> box(6, 6, 10.25, 10, 10, 16);
            case WEST -> box(0, 6, 6, 5.75, 10, 10);
            case EAST -> box(10.25, 6, 6, 16, 10, 10);
        });
        return shape;
    }
}

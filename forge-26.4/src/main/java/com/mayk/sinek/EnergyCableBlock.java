package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class EnergyCableBlock extends Block {
    static final java.util.Map<Direction,BooleanProperty> CONNECTIONS=new java.util.EnumMap<>(Direction.class);
    static {for(Direction side:Direction.values()) CONNECTIONS.put(side,BooleanProperty.create(side.getName()));}
    EnergyCableBlock(Properties properties) {super(properties);BlockState state=stateDefinition.any();for(var property:CONNECTIONS.values()) state=state.setValue(property,false);registerDefaultState(state);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {CONNECTIONS.values().forEach(builder::add);}
    private boolean connects(net.minecraft.world.level.LevelReader level,BlockPos pos,Direction side) {
        BlockPos next=pos.relative(side);if(!level.hasChunkAt(next)) return false;
        var state=level.getBlockState(next);
        if(state.is(this) || state.is(EnergySystem.STATION)) return true;
        return level instanceof Level world && world.hasChunkAt(next) && world.getBlockEntity(next) instanceof net.minecraft.world.level.block.entity.BlockEntity entity && entity.getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY,side.getOpposite()).isPresent();
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var state=defaultBlockState();for(Direction side:Direction.values()) state=state.setValue(CONNECTIONS.get(side),connects(context.getLevel(),context.getClickedPos(),side));return state;
    }
    @Override public BlockState updateShape(BlockState state,net.minecraft.world.level.LevelReader level,net.minecraft.world.level.ScheduledTickAccess ticks,
                                            BlockPos pos,Direction side,BlockPos otherPos,BlockState other,net.minecraft.util.RandomSource random) {return state.setValue(CONNECTIONS.get(side),connects(level,pos,side));}
    @Override public void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving) {if(!old.is(this)) EnergyCableNetwork.invalidate(level);super.onPlace(state,level,pos,old,moving);}
    @Override protected void affectNeighborsAfterRemoval(BlockState state,net.minecraft.server.level.ServerLevel level,BlockPos pos,boolean moving) {EnergyCableNetwork.invalidate(level);super.affectNeighborsAfterRemoval(state,level,pos,moving);}
    @Override public void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,net.minecraft.world.level.redstone.Orientation orientation,boolean moving) {EnergyCableNetwork.invalidate(level);super.neighborChanged(state,level,pos,block,orientation,moving);}
    @Override public VoxelShape getShape(BlockState state,net.minecraft.world.level.BlockGetter level,BlockPos pos,CollisionContext context) {
        VoxelShape shape=box(5.5,5.5,5.5,10.5,10.5,10.5);
        for(Direction side:Direction.values()) if(state.getValue(CONNECTIONS.get(side))) shape=Shapes.or(shape,switch(side) {
            case DOWN->box(6,0,6,10,5.75,10);case UP->box(6,10.25,6,10,16,10);case NORTH->box(6,6,0,10,10,5.75);
            case SOUTH->box(6,6,10.25,10,10,16);case WEST->box(0,6,6,5.75,10,10);case EAST->box(10.25,6,6,16,10,10);
        });return shape;
    }
}

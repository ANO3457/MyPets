package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

public final class EnergyStationBlock extends BaseEntityBlock implements net.minecraft.world.WorldlyContainerHolder {
    private static final com.mojang.serialization.MapCodec<EnergyStationBlock> CODEC = simpleCodec(EnergyStationBlock::new);

    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty ACTIVE=BooleanProperty.create("active");
    static final IntegerProperty CHARGE=IntegerProperty.create("charge",0,3),UPGRADE=IntegerProperty.create("upgrade",0,3);
    EnergyStationBlock(Properties properties) {super(properties);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(ACTIVE,false).setValue(CHARGE,0).setValue(UPGRADE,0));}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {builder.add(FACING,ACTIVE,CHARGE,UPGRADE);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());}
    @Override public BlockState rotate(BlockState state,net.minecraft.world.level.block.Rotation rotation) {return state.setValue(FACING,rotation.rotate(state.getValue(FACING)));}
    @Override public BlockState mirror(BlockState state,net.minecraft.world.level.block.Mirror mirror) {return state.rotate(mirror.getRotation(state.getValue(FACING)));}
    @Override public void animateTick(BlockState state,Level level,BlockPos pos,net.minecraft.util.RandomSource random) {
        if(!state.getValue(ACTIVE))return;
        double x=pos.getX()+.28+random.nextDouble()*.44,z=pos.getZ()+.28+random.nextDouble()*.44;
        level.addParticle(EnergyParticles.ARC,x,pos.getY()+.98,z,(random.nextDouble()-.5)*.035,.012,(random.nextDouble()-.5)*.035);
        if(random.nextInt(4)==0) {var front=state.getValue(FACING);level.addParticle(EnergyParticles.ARC,pos.getX()+.5+front.getStepX()*.52,pos.getY()+.34,pos.getZ()+.5+front.getStepZ()*.52,front.getStepX()*.012,.005,front.getStepZ()*.012);}
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack) {
        if(!level.isClientSide && placer instanceof Player player && level.getBlockEntity(pos) instanceof EnergyStationBlockEntity station) {station.owner=player.getUUID();station.setChanged();}
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new EnergyStationBlockEntity(pos,state);}
    @Override public RenderShape getRenderShape(BlockState state) {return RenderShape.MODEL;}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {return level.isClientSide?null:createTickerHelper(type,EnergySystem.STATION_ENTITY,EnergyStationBlockEntity::tick);}
    @Override public InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if(player instanceof net.minecraft.server.level.ServerPlayer server && level.getBlockEntity(pos) instanceof EnergyStationBlockEntity station) {
            if(station.canUse(player)) server.openMenu(station);else WorkFeedback.error(server,PetText.message("feedback.pet.bu_istasyon_baska_oyuncuya_ait"));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving) {
        if(!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof EnergyStationBlockEntity station) {
            if(level instanceof net.minecraft.server.level.ServerLevel server && station.petId!=null && server.getEntity(station.petId) instanceof PetEntity pet) EnergySystem.unbind(pet);
            Containers.dropContents(level,pos,station);EnergyCableNetwork.invalidate(level);
        }
        super.onRemove(state,level,pos,next,moving);
    }
    @Override public net.minecraft.world.WorldlyContainer getContainer(BlockState state,net.minecraft.world.level.LevelAccessor level,BlockPos pos) {return level.getBlockEntity(pos) instanceof EnergyStationBlockEntity station?station:null;}
}

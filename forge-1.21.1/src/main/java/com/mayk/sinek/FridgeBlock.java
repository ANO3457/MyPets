package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** Vertical pairs retain two independent inventories, so breaking one never loses the other. */
public final class FridgeBlock extends BaseEntityBlock implements net.minecraft.world.WorldlyContainerHolder {
    private static final com.mojang.serialization.MapCodec<FridgeBlock> CODEC = simpleCodec(FridgeBlock::new);

    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    public enum Part implements net.minecraft.util.StringRepresentable {
        SINGLE, LOWER, UPPER;
        @Override public String getSerializedName() {return name().toLowerCase(java.util.Locale.ROOT);}
    }
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OPEN=BooleanProperty.create("open");
    public static final EnumProperty<Part> PART=EnumProperty.create("part",Part.class);
    public FridgeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(PART,Part.SINGLE).setValue(OPEN,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {builder.add(FACING,PART,OPEN);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level=context.getLevel();var pos=context.getClickedPos();
        var state=defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());
        for(var direction:new Direction[]{Direction.DOWN,Direction.UP}) {
            var neighbor=level.getBlockState(pos.relative(direction));
            if(neighbor.is(this) && neighbor.getValue(PART)==Part.SINGLE)
                return state.setValue(FACING,neighbor.getValue(FACING)).setValue(PART,direction==Direction.DOWN?Part.UPPER:Part.LOWER);
        }
        return state;
    }
    @Override public BlockState updateShape(BlockState state,Direction side,BlockState neighbor,LevelAccessor level,BlockPos pos,BlockPos other) {
        Part part=state.getValue(PART);
        boolean matching=neighbor.is(this) && neighbor.getValue(FACING)==state.getValue(FACING);
        if(part==Part.SINGLE && matching) {
            if(side==Direction.UP && neighbor.getValue(PART)==Part.UPPER) return state.setValue(PART,Part.LOWER);
            if(side==Direction.DOWN && neighbor.getValue(PART)==Part.LOWER) return state.setValue(PART,Part.UPPER);
        }
        if((part==Part.LOWER && side==Direction.UP) || (part==Part.UPPER && side==Direction.DOWN)) {
            Part expected=part==Part.LOWER?Part.UPPER:Part.LOWER;
            if(!matching || neighbor.getValue(PART)!=expected) return state.setValue(PART,Part.SINGLE);
        }
        return super.updateShape(state,side,neighbor,level,pos,other);
    }
    static BlockPos partner(LevelAccessor level,BlockPos pos) {
        var state=level.getBlockState(pos);
        if(!(state.getBlock() instanceof FridgeBlock) || state.getValue(PART)==Part.SINGLE) return null;
        var other=state.getValue(PART)==Part.LOWER?pos.above():pos.below();var neighbor=level.getBlockState(other);
        return neighbor.is(state.getBlock()) && neighbor.getValue(FACING)==state.getValue(FACING)
            && neighbor.getValue(PART)==(state.getValue(PART)==Part.LOWER?Part.UPPER:Part.LOWER)?other:null;
    }
    static Container inventory(LevelAccessor level,BlockPos pos) {
        if(!(level.getBlockEntity(pos) instanceof FridgeBlockEntity fridge)) return null;
        var other=partner(level,pos);
        if(other!=null && level.getBlockEntity(other) instanceof FridgeBlockEntity second)
            return other.getY()>pos.getY()?new CompoundContainer(second,fridge):new CompoundContainer(fridge,second);
        return fridge;
    }
    @Override public net.minecraft.world.WorldlyContainer getContainer(BlockState state,LevelAccessor level,BlockPos pos) {
        var inventory=inventory(level,pos);return inventory==null?null:new HopperChestContainer(inventory);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) {return new FridgeBlockEntity(pos,state);}
    @Override public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level,BlockState state,net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide?createTickerHelper(type,Sinek.FRIDGE_ENTITY,FridgeBlockEntity::clientTick)
            :createTickerHelper(type,Sinek.FRIDGE_ENTITY,(world,pos,current,fridge)->{if(world.getGameTime()%20==0) fridge.updateOpen();});
    }
    @Override public RenderShape getRenderShape(BlockState state) {return RenderShape.MODEL;}
    @Override public InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if(player instanceof ServerPlayer server) {
            var storage=inventory(level,pos);
            if(storage!=null) server.openMenu(new SimpleMenuProvider((id,inv,opener)->storage.getContainerSize()==54
                ?ChestMenu.sixRows(id,inv,storage):ChestMenu.threeRows(id,inv,storage),
                Component.translatable(storage.getContainerSize()==54?"container.pet.large_fridge":"block.pet.buzdolabi")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public boolean hasAnalogOutputSignal(BlockState state) {return true;}
    @Override public int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos) {return AbstractContainerMenu.getRedstoneSignalFromContainer(inventory(level,pos));}
    @Override public void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving) {
        if(!state.is(replacement.getBlock()) && level.getBlockEntity(pos) instanceof FridgeBlockEntity fridge) {
            if(level instanceof net.minecraft.server.level.ServerLevel server)
                for(var player:server.players()) if(player.containerMenu.slots.stream().anyMatch(slot->slot.container==fridge
                    || slot.container instanceof CompoundContainer pair && pair.contains(fridge))) player.closeContainer();
            Containers.dropContents(level,pos,fridge);
            level.updateNeighbourForOutputSignal(pos,this);
        }
        super.onRemove(state,level,pos,replacement,moving);
    }
}

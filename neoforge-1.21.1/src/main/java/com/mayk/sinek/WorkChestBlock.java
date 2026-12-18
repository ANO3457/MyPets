package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.BlockHitResult;

public class WorkChestBlock extends BaseEntityBlock implements net.minecraft.world.WorldlyContainerHolder {
    private static final com.mojang.serialization.MapCodec<WorkChestBlock> CODEC =
        com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(instance -> instance.group(
            com.mojang.serialization.Codec.STRING.xmap(ChestRole::valueOf, ChestRole::name)
                .fieldOf("role").forGetter(block -> block.role),
            propertiesCodec()).apply(instance, WorkChestBlock::new));

    @Override protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<ChestType> TYPE = BlockStateProperties.CHEST_TYPE;
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 14, 15);
    private final ChestRole role;

    public WorkChestBlock(ChestRole role, BlockBehaviour.Properties properties) {
        super(properties);
        this.role = role;
        registerDefaultState(stateDefinition.any().setValue(OPEN, false).setValue(FACING, Direction.NORTH)
            .setValue(TYPE, ChestType.SINGLE));
    }

    public ChestRole role() { return role; }
    @Override public net.minecraft.world.WorldlyContainer getContainer(BlockState state, LevelAccessor level, BlockPos pos) {
        Container inventory = level instanceof ServerLevel serverLevel ? WorkChestAccess.at(serverLevel, pos)
            : level.getBlockEntity(pos) instanceof Container container ? container : null;
        return inventory == null ? null : new HopperChestContainer(inventory);
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(OPEN, FACING, TYPE);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        if (role != ChestRole.FOOD && context.getPlayer() != null && !context.getPlayer().getAbilities().instabuild)
            return Blocks.CHEST.getStateForPlacement(context);
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockState state = defaultBlockState().setValue(FACING, facing);
        if (role != ChestRole.FOOD && !context.isSecondaryUseActive()) {
            for (Direction side : new Direction[] {facing.getClockWise(), facing.getCounterClockWise()}) {
                BlockState neighbor = context.getLevel().getBlockState(context.getClickedPos().relative(side));
                if (neighbor.is(this) && neighbor.getValue(FACING) == facing && neighbor.getValue(TYPE) == ChestType.SINGLE)
                    return state.setValue(TYPE, side == facing.getClockWise() ? ChestType.LEFT : ChestType.RIGHT);
            }
        }
        return state;
    }
    public static Direction connectedDirection(BlockState state) {
        return state.getValue(TYPE) == ChestType.LEFT ? state.getValue(FACING).getClockWise()
            : state.getValue(FACING).getCounterClockWise();
    }
    @Override public BlockState updateShape(BlockState state, Direction side, BlockState neighbor,
                                            LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (side.getAxis().isHorizontal()) {
            ChestType type = state.getValue(TYPE);
            if (neighbor.is(this) && neighbor.getValue(FACING) == state.getValue(FACING)) {
                ChestType otherType = neighbor.getValue(TYPE);
                if (type == ChestType.SINGLE && otherType != ChestType.SINGLE
                    && connectedDirection(neighbor) == side.getOpposite())
                    return state.setValue(TYPE, otherType == ChestType.LEFT ? ChestType.RIGHT : ChestType.LEFT);
                if (type != ChestType.SINGLE && connectedDirection(state) == side
                    && otherType != ChestType.SINGLE && otherType != type) return state;
            }
            if (type != ChestType.SINGLE && connectedDirection(state) == side)
                return state.setValue(TYPE, ChestType.SINGLE);
        }
        return super.updateShape(state, side, neighbor, level, pos, otherPos);
    }
    @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (role == ChestRole.FOOD) return net.minecraft.world.phys.shapes.Shapes.or(
            box(1, 0, 1, 15, 9, 15), box(1.5, 9, 7, 3, 14, 9),
            box(13, 9, 7, 14.5, 14, 9), box(3, 13, 7, 13, 15, 9));
        if (state.getValue(TYPE) == ChestType.SINGLE) return SHAPE;
        return switch (connectedDirection(state)) {
            case EAST -> box(1, 0, 1, 16, 14, 15);
            case WEST -> box(0, 0, 1, 15, 14, 15);
            case SOUTH -> box(1, 0, 1, 15, 14, 16);
            default -> box(1, 0, 0, 15, 14, 15);
        };
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide
            ? createTickerHelper(type, Sinek.WORK_CHEST_ENTITY, WorkChestBlockEntity::clientTick)
            : createTickerHelper(type, Sinek.WORK_CHEST_ENTITY, WorkChestBlockEntity::serverTick);
    }
    public static void setPetOpen(ServerLevel level, BlockPos pos, boolean open) {
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) instanceof WorkChestBlockEntity chest)
            chest.setPetOpen(open);
        else if (level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity)
            level.blockEvent(pos, state.getBlock(), 1, open ? 1 : 0);
        BlockPos partner = WorkChestAccess.partner(level, pos);
        if (partner != null) {
            if (level.getBlockEntity(partner) instanceof WorkChestBlockEntity second) second.setPetOpen(open);
            else if (level.getBlockEntity(partner) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity)
                level.blockEvent(partner, level.getBlockState(partner).getBlock(), 1, open ? 1 : 0);
        }
    }
    @Override public RenderShape getRenderShape(BlockState state) {
        return role == ChestRole.FOOD ? RenderShape.MODEL : RenderShape.ENTITYBLOCK_ANIMATED;
    }
    @Override public net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, BlockPos pos, BlockState state) {
        return role == ChestRole.FOOD ? super.getCloneItemStack(level, pos, state)
            : new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CHEST);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WorkChestBlockEntity(pos, state);
    }
    @Override public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                           Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer
            && level.getBlockEntity(pos) instanceof WorkChestBlockEntity chest) {
            Container inventory = WorkChestAccess.at((ServerLevel) level, pos);
            if(inventory!=null && role==ChestRole.FOOD)
                serverPlayer.openMenu(new SimpleMenuProvider((id,playerInventory,opener)->new FoodBasketMenu(id,playerInventory,inventory,(ServerLevel)level,pos),chest.getDisplayName()));
            else if (inventory != null && (role == ChestRole.COURIER || inventory.getContainerSize()>54))
                serverPlayer.openMenu(new SimpleMenuProvider(
                    (id, playerInventory, opener) -> new DepotMenu(id, playerInventory, inventory), chest.getDisplayName()));
            else if (inventory != null)
                serverPlayer.openMenu(new SimpleMenuProvider(
                    (id, playerInventory, opener) -> new ChestMenu(new net.minecraft.world.inventory.MenuType[]{net.minecraft.world.inventory.MenuType.GENERIC_9x3,net.minecraft.world.inventory.MenuType.GENERIC_9x4,net.minecraft.world.inventory.MenuType.GENERIC_9x5,net.minecraft.world.inventory.MenuType.GENERIC_9x6}[inventory.getContainerSize()/9-3],id,playerInventory,inventory,inventory.getContainerSize()/9),
                    chest.getDisplayName()));
            else serverPlayer.openMenu(chest);
            level.playSound(null, pos, role == ChestRole.FOOD ? SoundEvents.WOOL_HIT : SoundEvents.CHEST_OPEN,
                SoundSource.BLOCKS, role == ChestRole.FOOD ? 0.25F : 0.5F, 1F);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
        if (!state.is(replacement.getBlock())) {
            if (level instanceof ServerLevel serverLevel && !ChestLifecycle.converting())
                ChestLifecycle.removed(serverLevel, pos, state);
            if (level.getBlockEntity(pos) instanceof WorkChestBlockEntity chest) {
                Containers.dropContents(level, pos, chest);
                level.updateNeighbourForOutputSignal(pos, this);
            }
            if (level instanceof ServerLevel serverLevel && !ChestLifecycle.converting())
                ChestRegistry.get(serverLevel.getServer()).remove(serverLevel, pos);
        }
        super.onRemove(state, level, pos, replacement, moving);
    }
}

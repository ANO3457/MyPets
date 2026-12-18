package com.mayk.sinek;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Test-only external-mod style block: Fabric storage, no vanilla Container implementation. */
public final class CompatibilityFixtures implements ModInitializer {
    static final net.minecraft.world.level.block.Block BERRY = Registry.register(BuiltInRegistries.BLOCK,ResourceLocation.fromNamespaceAndPath("sinek_test","untagged_berry_bush"),new net.minecraft.world.level.block.SweetBerryBushBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.SWEET_BERRY_BUSH)));
    static final net.minecraft.world.level.block.Block FRUIT_BUSH=Registry.register(BuiltInRegistries.BLOCK,ResourceLocation.fromNamespaceAndPath("sinek_test","fruit_bush"),new FruitBush(true));
    static final net.minecraft.world.level.block.Block EMPTY_BUSH=Registry.register(BuiltInRegistries.BLOCK,ResourceLocation.fromNamespaceAndPath("sinek_test","empty_bush"),new FruitBush(false));
    static final class FruitBush extends net.minecraft.world.level.block.BushBlock implements net.minecraft.world.level.block.BonemealableBlock {
        private final boolean productive;
        @Override public com.mojang.serialization.MapCodec<FruitBush> codec() {return simpleCodec(p->new FruitBush(productive));}
        FruitBush(boolean productive) {super(BlockBehaviour.Properties.ofFullCopy(Blocks.SWEET_BERRY_BUSH));this.productive=productive;registerDefaultState(stateDefinition.any().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,0));}
        @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {builder.add(net.minecraft.world.level.block.SweetBerryBushBlock.AGE);}
        @Override protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state,net.minecraft.world.level.Level level,BlockPos pos,net.minecraft.world.entity.player.Player actor,net.minecraft.world.phys.BlockHitResult hit) {
            if(productive && state.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)==3) {
                popResource(level,pos,new net.minecraft.world.item.ItemStack(MOD_FRUIT,2));level.setBlock(pos,state.setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,1),3);
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        @Override public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state) {return state.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)<3;}
        @Override public boolean isBonemealSuccess(net.minecraft.world.level.Level level,net.minecraft.util.RandomSource random,BlockPos pos,BlockState state) {return true;}
        @Override public void performBonemeal(net.minecraft.server.level.ServerLevel level,net.minecraft.util.RandomSource random,BlockPos pos,BlockState state) {level.setBlock(pos,state.setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,Math.min(3,state.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)+1)),3);}
    }
    static final java.util.Map<Long,Integer> GROWTH_TICKS=new java.util.HashMap<>();
    static final net.minecraft.world.level.block.Block GROWING_BLOCK = Registry.register(BuiltInRegistries.BLOCK,
        ResourceLocation.fromNamespaceAndPath("sinek_test","growing_block"),new net.minecraft.world.level.block.Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE).randomTicks()) {
            @Override public void randomTick(BlockState state,net.minecraft.server.level.ServerLevel level,BlockPos pos,net.minecraft.util.RandomSource random) {
                GROWTH_TICKS.merge(new net.minecraft.world.level.ChunkPos(pos).toLong(),1,Integer::sum);
            }
        });
    static final net.minecraft.world.item.Item MOD_FRUIT = Registry.register(BuiltInRegistries.ITEM,
        ResourceLocation.fromNamespaceAndPath("sinek_test", "mod_fruit"), new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties()));
    static final net.minecraft.world.level.block.Block CAVE_SPIKE = Registry.register(BuiltInRegistries.BLOCK,
        ResourceLocation.fromNamespaceAndPath("sinek_test", "cave_spike"), new net.minecraft.world.level.block.Block(BlockBehaviour.Properties.ofFullCopy(Blocks.STONE)) {
            @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) { return box(5, 0, 5, 11, 16, 11); }
        });
    static final StorageBlock BLOCK = Registry.register(BuiltInRegistries.BLOCK,ResourceLocation.fromNamespaceAndPath("sinek_test","api_storage"),new StorageBlock());
    static final BlockEntityType<StorageEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,ResourceLocation.fromNamespaceAndPath("sinek_test","api_storage"),BlockEntityType.Builder.of(StorageEntity::new,BLOCK).build(null));
    @Override public void onInitialize() { ItemStorage.SIDED.registerForBlockEntity((entity,side)->entity.storage,ENTITY); }
    static final class StorageBlock extends BaseEntityBlock {
        StorageBlock() { super(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL)); }
        @Override protected com.mojang.serialization.MapCodec<StorageBlock> codec() { return simpleCodec(p->new StorageBlock()); }
        @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new StorageEntity(pos,state); }
        @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    }
    static final class StorageEntity extends BlockEntity {
        boolean extractable=true;
        final SingleVariantStorage<ItemVariant> storage=new SingleVariantStorage<>() {
            @Override protected ItemVariant getBlankVariant() { return ItemVariant.blank(); }
            @Override protected long getCapacity(ItemVariant variant) { return 256; }
            @Override public boolean supportsExtraction() { return extractable; }
            @Override public long extract(ItemVariant variant,long maximum,net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext tx) {
                return extractable ? super.extract(variant,maximum,tx) : 0;
            }
        };
        StorageEntity(BlockPos pos,BlockState state) { super(ENTITY,pos,state); }
    }
}

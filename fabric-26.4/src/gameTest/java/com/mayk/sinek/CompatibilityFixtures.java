package com.mayk.sinek;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Test-only external-mod style block: Fabric storage, no vanilla Container implementation. */
public final class CompatibilityFixtures implements ModInitializer {
    private static Identifier id(String path) { return Identifier.fromNamespaceAndPath("sinek_test", path); }
    /** 26.x block properties must know their registry id before the block is constructed. */
    private static BlockBehaviour.Properties props(Block copy, String path) {
        return BlockBehaviour.Properties.ofFullCopy(copy).setId(ResourceKey.create(Registries.BLOCK, id(path)));
    }

    static final Block BERRY = Registry.register(BuiltInRegistries.BLOCK,id("untagged_berry_bush"),new net.minecraft.world.level.block.SweetBerryBushBlock(props(Blocks.SWEET_BERRY_BUSH,"untagged_berry_bush")));
    static final Block FRUIT_BUSH=Registry.register(BuiltInRegistries.BLOCK,id("fruit_bush"),new FruitBush(true,"fruit_bush"));
    static final Block EMPTY_BUSH=Registry.register(BuiltInRegistries.BLOCK,id("empty_bush"),new FruitBush(false,"empty_bush"));
    static final class FruitBush extends net.minecraft.world.level.block.VegetationBlock implements net.minecraft.world.level.block.BonemealableBlock {
        private final boolean productive;
        FruitBush(boolean productive,String path) {super(props(Blocks.SWEET_BERRY_BUSH,path));this.productive=productive;registerDefaultState(stateDefinition.any().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,0));}
        @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,BlockState> builder) {builder.add(net.minecraft.world.level.block.SweetBerryBushBlock.AGE);}
        @Override protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state,net.minecraft.world.level.Level level,BlockPos pos,net.minecraft.world.entity.player.Player actor,net.minecraft.world.phys.BlockHitResult hit) {
            if(productive && state.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)==3) {
                popResource(level,pos,new net.minecraft.world.item.ItemStack(MOD_FRUIT,2));level.setBlock(pos,state.setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,1),3);
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
        @Override public boolean isValidBonemealTarget(net.minecraft.world.level.LevelReader level,BlockPos pos,BlockState state,BonemealSource source) {return state.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)<3;}
        @Override public boolean isBonemealSuccess(net.minecraft.world.level.Level level,net.minecraft.util.RandomSource random,BlockPos pos,BlockState state,BonemealSource source) {return true;}
        @Override public void performBonemeal(net.minecraft.server.level.ServerLevel level,net.minecraft.util.RandomSource random,BlockPos pos,BlockState state,BonemealSource source) {level.setBlock(pos,state.setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,Math.min(3,state.getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)+1)),3);}
    }
    static final java.util.Map<Long,Integer> GROWTH_TICKS=new java.util.HashMap<>();
    static final Block GROWING_BLOCK = Registry.register(BuiltInRegistries.BLOCK,
        id("growing_block"),new Block(props(Blocks.STONE,"growing_block").randomTicks()) {
            @Override protected void randomTick(BlockState state,net.minecraft.server.level.ServerLevel level,BlockPos pos,net.minecraft.util.RandomSource random) {
                GROWTH_TICKS.merge(PetCompat.chunk(pos).pack(),1,Integer::sum);
            }
        });
    static final net.minecraft.world.item.Item MOD_FRUIT = Registry.register(BuiltInRegistries.ITEM,
        id("mod_fruit"), new net.minecraft.world.item.Item(new net.minecraft.world.item.Item.Properties().setId(ResourceKey.create(Registries.ITEM,id("mod_fruit")))));
    static final Block CAVE_SPIKE = Registry.register(BuiltInRegistries.BLOCK,
        id("cave_spike"), new Block(props(Blocks.STONE,"cave_spike")) {
            @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level,
                BlockPos pos, net.minecraft.world.phys.shapes.CollisionContext context) { return box(5, 0, 5, 11, 16, 11); }
        });
    static final StorageBlock BLOCK = Registry.register(BuiltInRegistries.BLOCK,id("api_storage"),new StorageBlock());
    static final BlockEntityType<StorageEntity> ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,id("api_storage"),
        net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(StorageEntity::new,BLOCK).build());
    @Override public void onInitialize() { net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTING.register(s->GT.server=s); ItemStorage.SIDED.registerForBlockEntity((entity,side)->entity.storage,ENTITY); }
    static final class StorageBlock extends BaseEntityBlock {
        StorageBlock() { super(props(Blocks.BARREL,"api_storage")); }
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

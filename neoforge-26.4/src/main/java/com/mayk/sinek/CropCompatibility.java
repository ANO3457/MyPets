package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Mature CropBlock crops work in automatic mode; Farmer's Delight rice keeps its submerged base. */
final class CropCompatibility {
    static final net.minecraft.tags.TagKey<Block> PICKABLE=net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,Identifier.fromNamespaceAndPath("pet","pickable_crops"));
    static boolean pickable(BlockState state) {
        if(state.is(PICKABLE) || state.getBlock() instanceof net.minecraft.world.level.block.SweetBerryBushBlock) return true;
        // Berry mods often implement their own BushBlock or VineBlock instead of CropBlock.
        // Require a growth interface and fruit stage; saplings must stay with the woodcutter.
        Block block=state.getBlock();
        if(block instanceof CropBlock || block instanceof net.minecraft.world.level.block.SaplingBlock
            || state.hasBlockEntity() || !(block instanceof net.minecraft.world.level.block.BonemealableBlock)
            || !(block instanceof net.minecraft.world.level.block.VegetationBlock || block instanceof net.minecraft.world.level.block.VineBlock)) return false;
        for(var property:state.getProperties()) {
            if(property.getName().equals("berries") && property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty) return true;
            if(property.getName().equals("age") && property instanceof IntegerProperty age
                && age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0)>=2) return true;
        }
        return false;
    }
    static String id(BlockState state) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (id.getNamespace().equals("farmersdelight") && (id.getPath().equals("rice") || id.getPath().equals("rice_crop"))) return "farmersdelight:rice";
        if(id.getNamespace().equals("farmersdelight") && (id.getPath().contains("tomato") && (id.getPath().equals("budding_tomatoes") || pickable(state)))) return "farmersdelight:tomatoes";
        if (state.getBlock() instanceof CropBlock || pickable(state)) return id.toString();
        if (isStemFruit(state)) {
            if (id.toString().equals("minecraft:pumpkin")) return "pumpkins";
            if (id.toString().equals("minecraft:melon")) return "melons";
            return id.toString();
        }
        return null;
    }
    private record StemPair(Block stem, Block attachedStem) { }

    // 1.21 registers fruit relationships on the stems instead of a StemGrownBlock superclass.
    private static class FruitStems {
        static final java.util.Map<Block, StemPair> BY_FRUIT = create();

        private static java.util.Map<Block, StemPair> create() {
            var result = new java.util.IdentityHashMap<Block, StemPair>();
            result.put(net.minecraft.world.level.block.Blocks.PUMPKIN,
                new StemPair(net.minecraft.world.level.block.Blocks.PUMPKIN_STEM,
                    net.minecraft.world.level.block.Blocks.ATTACHED_PUMPKIN_STEM));
            result.put(net.minecraft.world.level.block.Blocks.MELON,
                new StemPair(net.minecraft.world.level.block.Blocks.MELON_STEM,
                    net.minecraft.world.level.block.Blocks.ATTACHED_MELON_STEM));
            for (var block : BuiltInRegistries.BLOCK) {
                if (block instanceof net.minecraft.world.level.block.StemBlock
                    && block instanceof com.mayk.sinek.mixin.StemBlockAccess keys) {
                    var fruit = BuiltInRegistries.BLOCK.getValue(keys.mypets$fruit());
                    var attached = BuiltInRegistries.BLOCK.getValue(keys.mypets$attachedStem());
                    result.put(fruit, new StemPair(block, attached));
                }
            }
            return java.util.Collections.unmodifiableMap(result);
        }
    }

    static boolean isStemFruit(BlockState state) {
        return FruitStems.BY_FRUIT.containsKey(state.getBlock());
    }

    static boolean fruit(ServerLevel level, BlockPos pos, BlockState state) {
        var fruit = FruitStems.BY_FRUIT.get(state.getBlock());
        if (fruit == null) return false;
        for (net.minecraft.core.Direction direction : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockState stem = level.getBlockState(pos.relative(direction));
            if (stem.is(fruit.stem())) return true;
            if (stem.is(fruit.attachedStem()) && stem.getValue(net.minecraft.world.level.block.AttachedStemBlock.FACING) == direction.getOpposite()) return true;
        }
        return false;
    }
    static boolean mature(ServerLevel level, BlockPos pos, BlockState state) { return mature(state) || fruit(level,pos,state); }
    static boolean riceTop(BlockState state) {
        Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id.getNamespace().equals("farmersdelight") && (id.getPath().equals("rice_panicles") || id.getPath().equals("rice_crop_panicles") || id.getPath().equals("rice_upper_crop"));
    }
    static boolean mature(BlockState state) {
        if (id(state) != null && id(state).equals("farmersdelight:rice")) return false;
        if(state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        if(pickable(state)) {
            for(var property:state.getProperties()) {
                if(property instanceof net.minecraft.world.level.block.state.properties.BooleanProperty berries && property.getName().equals("berries")) return state.getValue(berries);
                if(property instanceof IntegerProperty age && property.getName().equals("age")) {
                    int maximum=age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
                    return state.getValue(age)>=(state.getBlock() instanceof net.minecraft.world.level.block.SweetBerryBushBlock?2:maximum);
                }
            }
        }
        return false;
    }
    /** Invoke the crop's own right-click harvest with an empty hand; never destroy a tagged vine. */
    static java.util.List<net.minecraft.world.item.ItemStack> pick(PetEntity pet,ServerLevel level,BlockPos pos,BlockState state) {
        var bounds=new net.minecraft.world.phys.AABB(pos).inflate(1.5);
        var existing=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,bounds).stream()
            .map(net.minecraft.world.entity.Entity::getUUID).collect(java.util.stream.Collectors.toSet());
        var actor=new net.minecraft.world.entity.player.Player(level,new com.mojang.authlib.GameProfile(
            pet.getOwnerUUID()==null?pet.getUUID():pet.getOwnerUUID(),"SinekFarmer")) {
            @Override public boolean isSpectator() {return false;}
            @Override public boolean isCreative() {return false;}
            @Override public net.minecraft.world.level.GameType gameMode() {return net.minecraft.world.level.GameType.SURVIVAL;}
        };
        actor.setPos(pet.getX(),pet.getY(),pet.getZ());
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
            net.minecraft.core.Direction.UP, pos, false);
        var itemResult = state.useItemOn(net.minecraft.world.item.ItemStack.EMPTY, level, actor,
            net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        boolean consumed = itemResult.consumesAction()
            || itemResult == net.minecraft.world.InteractionResult.TRY_WITH_EMPTY_HAND
                && state.useWithoutItem(level, actor, hit).consumesAction();
        if (!consumed) return null;
        var drops=new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        for(var item:level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,bounds))
            if(!existing.contains(item.getUUID())) {drops.add(item.getItem().copy());item.discard();}
        for(int slot=0;slot<actor.getInventory().getContainerSize();slot++)
            if(!actor.getInventory().getItem(slot).isEmpty()) drops.add(actor.getInventory().getItem(slot).copy());
        // A mod can return SUCCESS for an interaction without producing fruit. Do not
        // award work or retry forever in that case; the caller temporarily skips it.
        return drops.isEmpty()?null:drops;
    }
    static BlockState placement(PetEntity pet,ServerLevel level,BlockPos pos,BlockState plant) {
        if(!(plant.getBlock() instanceof net.minecraft.world.level.block.VineBlock))
            return plant.canSurvive(level,pos)?plant:null;
        boolean nearbySupport=false;
        for(var direction:net.minecraft.core.Direction.values()) {
            if(direction==net.minecraft.core.Direction.DOWN) continue;
            var support=pos.relative(direction);
            if(level.hasChunkAt(support) && !level.isEmptyBlock(support)) {nearbySupport=true;break;}
        }
        if(!nearbySupport) return null;
        var seed=seed(level,pos,plant);
        if(seed==Items.AIR) return null;
        var actor=new net.minecraft.world.entity.player.Player(level,new com.mojang.authlib.GameProfile(
            pet.getOwnerUUID()==null?pet.getUUID():pet.getOwnerUUID(),"SinekFarmer")) {
            @Override public boolean isSpectator() {return false;}
            @Override public boolean isCreative() {return false;}
            @Override public net.minecraft.world.level.GameType gameMode() {return net.minecraft.world.level.GameType.SURVIVAL;}
        };
        actor.setPos(pet.getX(),pet.getY(),pet.getZ());
        for(var direction:net.minecraft.core.Direction.values()) {
            var support=pos.relative(direction);if(!level.hasChunkAt(support)) continue;
            var face=direction.getOpposite();
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(support)
                .add(net.minecraft.world.phys.Vec3.atLowerCornerOf(face.getUnitVec3i()).scale(.5)),face,support,false);
            var context=new net.minecraft.world.item.context.BlockPlaceContext(actor,net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(seed),hit);
            if(!context.getClickedPos().equals(pos)) continue;
            var placed=plant.getBlock().getStateForPlacement(context);
            if(placed!=null && placed.is(plant.getBlock()) && placed.canSurvive(level,pos)) return placed;
        }
        return null;
    }
    static BlockState plantingState(Item item) {
        if(!(item instanceof net.minecraft.world.item.BlockItem blockItem)) return null;
        var state=blockItem.getBlock().defaultBlockState();
        return id(state)!=null && !(isStemFruit(state)) ? state:null;
    }
    static Block block(String id) {
        Identifier key = Identifier.tryParse(id);
        return key == null ? net.minecraft.world.level.block.Blocks.AIR : BuiltInRegistries.BLOCK.getValue(key);
    }
    static Item seed(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getCloneItemStack(level,pos,false).getItem();
    }
    static BlockState replant(BlockState mature) {
        if (!(mature.getBlock() instanceof CropBlock crop)) return null;
        // Keep waterlogged/rope state and other mod properties instead of forcing the vanilla default.
        BlockState young = crop.getStateForAge(0), next = crop.getStateForAge(1);
        for (var property : young.getProperties()) {
            if (property instanceof IntegerProperty age && !young.getValue(age).equals(next.getValue(age)))
                return mature.setValue(age, young.getValue(age));
        }
        return null;
    }
}

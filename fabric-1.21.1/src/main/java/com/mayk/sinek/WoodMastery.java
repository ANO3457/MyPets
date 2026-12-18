package com.mayk.sinek;

import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.AABB;

/** Fallen fruit and optional sheared leaves; both are bounded to the assigned working area. */
final class WoodMastery {
    private static final java.util.List<TagKey<Item>> FRUITS=java.util.List.of("pet:tree_fruits","c:fruits","c:foods/fruits","forge:fruits").stream()
        .map(id->TagKey.create(Registries.ITEM,ResourceLocation.parse(id))).toList();
    static boolean fruit(ItemStack stack) {return stack.is(Items.APPLE) || FRUITS.stream().anyMatch(stack::is);}
    static boolean take(PetEntity pet,ServerLevel level,java.util.function.Predicate<ItemStack> accepts,String status) {
        if(pet.cornerOne()==null || pet.cornerTwo()==null) return false;
        var item=level.getEntitiesOfClass(ItemEntity.class,new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerOne()), net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerTwo())).inflate(1,4,1),
            entity->entity.isAlive() && !entity.hasPickUpDelay() && (pet.kind()==PetKind.WOODCUTTER?WoodReplanting.inArea(pet,entity.blockPosition()):pet.inArea(entity.blockPosition())) && accepts.test(entity.getItem()))
            .stream().filter(entity->pet.inventory().canAddItem(entity.getItem())).min(Comparator.comparingDouble(pet::distanceToSqr)).orElse(null);
        if(item==null) return false;
        if(pet.distanceToSqr(item)>4) {pet.status(status+": yaklaşıyor");return WoodReplanting.approach(pet,level,item.blockPosition());}
        var remaining=pet.inventory().addItem(item.getItem().copy());
        if(remaining.getCount()==item.getItem().getCount()) return false;
        if(remaining.isEmpty()) item.discard();else item.setItem(remaining);
        pet.workTarget(null);pet.status(status);return true;
    }
    static void rememberLeaves(PetEntity pet,ServerLevel level,BlockPos log) {
        if(pet.workLevel()<3 || !pet.collectLeaves()) return;
        for(BlockPos pos:BlockPos.betweenClosed(log.offset(-2,-2,-2),log.offset(2,2,2))) {
            if(pet.woodLeaves().size()>=4096) break;
            if(!pet.inArea(pos) || level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) continue;
            var state=level.getBlockState(pos);
            if(state.is(BlockTags.LEAVES) && (!state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT))) pet.woodLeaves().add(pos.asLong());
        }
    }
    static boolean tick(PetEntity pet,ServerLevel level) {
        if(pet.workLevel()<3) return false;
        if(take(pet,level,WoodMastery::fruit,"Ustalık: yere düşen meyveyi topladı")) return true;
        if(!pet.collectLeaves()) return false;
        BlockPos target=null;double distance=Double.POSITIVE_INFINITY;
        for(long key:java.util.List.copyOf(pet.woodLeaves())) {
            var pos=BlockPos.of(key);
            if(!pet.inArea(pos)) {pet.woodLeaves().remove(key);continue;}
            if(level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) continue;
            var state=level.getBlockState(pos);
            if(!state.is(BlockTags.LEAVES) || level.getBlockEntity(pos)!=null || state.hasProperty(LeavesBlock.PERSISTENT) && state.getValue(LeavesBlock.PERSISTENT)) {pet.woodLeaves().remove(key);continue;}
            double next=pet.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5);
            if(next<distance) {target=pos;distance=next;}
        }
        if(target==null) return false;
        if(distance>12.25) {pet.status("Ustalık: yaprağa yaklaşıyor");return WoodReplanting.approach(pet,level,target);}
        if(!PetWork.breakProgress(pet,level,target,1)) return true;
        var state=level.getBlockState(target);
        var drops=Block.getDrops(state,level,target,null,pet,new ItemStack(Items.SHEARS));
        if(level.setBlock(target,Blocks.AIR.defaultBlockState(),3)) {
            for(var stack:drops) {var remaining=pet.inventory().addItem(stack);if(!remaining.isEmpty()) Block.popResource(level,target,remaining);}
            level.levelEvent(2001,target,Block.getId(state));pet.woodLeaves().remove(target.asLong());pet.status("Ustalık: yaprakları topladı");
        }
        return true;
    }
}

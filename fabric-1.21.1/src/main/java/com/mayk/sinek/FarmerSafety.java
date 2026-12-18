package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** Packs can explicitly identify harmful crop blocks and their contact damage types. */
final class FarmerSafety {
    static final TagKey<Block> HAZARDS=TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath("pet","hazardous_crops"));
    static final TagKey<DamageType> DAMAGE=TagKey.create(Registries.DAMAGE_TYPE,ResourceLocation.fromNamespaceAndPath("pet","plant_damage"));
    static boolean avoids(PetEntity pet,BlockState state) {return pet.kind()==PetKind.FARMER && pet.workLevel()<1 && state.is(HAZARDS);}
    static boolean safePath(PetEntity pet) {
        if(pet.workLevel()>=1) return true;
        var path=pet.getNavigation().getPath();if(path==null) return true;
        for(int i=path.getNextNodeIndex();i<path.getNodeCount();i++) {
            BlockPos center=path.getNodePos(i);
            for(BlockPos pos:BlockPos.betweenClosed(center,center.above()))
                if(pet.level().hasChunkAt(pos) && avoids(pet,pet.level().getBlockState(pos))) return false;
        }
        return true;
    }
    static boolean touching(PetEntity pet) {
        for(BlockPos pos:BlockPos.betweenClosed(BlockPos.containing(pet.getBoundingBox().minX,pet.getBoundingBox().minY,pet.getBoundingBox().minZ),
            BlockPos.containing(pet.getBoundingBox().maxX,pet.getBoundingBox().maxY,pet.getBoundingBox().maxZ)))
            if(pet.level().hasChunkAt(pos) && pet.level().getBlockState(pos).is(HAZARDS)) return true;
        return false;
    }
}

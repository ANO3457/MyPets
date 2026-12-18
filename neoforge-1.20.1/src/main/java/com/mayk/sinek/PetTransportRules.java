package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;

final class PetTransportRules {
    static final int CAPACITY=4;
    static boolean distant(CompoundTag pet, String origin, String destination, BlockPos pos) {
        if(!origin.equals(destination)) return true;
        if(pet.getCompound("EnergyPet").contains("Station")) {
            BlockPos station=NbtUtils.readBlockPos(pet.getCompound("EnergyPet").getCompound("Station"));
            return station.distSqr(pos)>128L*128;
        }
        if(pet.contains("CornerOne") && pet.contains("CornerTwo")) {
            BlockPos a=NbtUtils.readBlockPos(pet.getCompound("CornerOne")),b=NbtUtils.readBlockPos(pet.getCompound("CornerTwo"));
            long x=Math.max(Math.min(a.getX(),b.getX()),Math.min(Math.max(a.getX(),b.getX()),pos.getX()));
            long z=Math.max(Math.min(a.getZ(),b.getZ()),Math.min(Math.max(a.getZ(),b.getZ()),pos.getZ()));
            long dx=pos.getX()-x,dz=pos.getZ()-z;
            return dx*dx+dz*dz>128L*128;
        }
        long[] selected=pet.getLongArray("KeeperChunks");
        if(selected.length>0) {
            var chunk=new net.minecraft.world.level.ChunkPos(pos);
            for(long key:selected) {var c=new net.minecraft.world.level.ChunkPos(key);long dx=(long)chunk.x-c.x,dz=(long)chunk.z-c.z;if(dx*dx+dz*dz<=64) return false;}
            return true;
        }
        if(pet.contains("Chest")) {
            BlockPos chest=NbtUtils.readBlockPos(pet.getCompound("Chest"));
            long dx=(long)pos.getX()-chest.getX(),dz=(long)pos.getZ()-chest.getZ();
            return dx*dx+dz*dz>128L*128;
        }
        return false;
    }
}

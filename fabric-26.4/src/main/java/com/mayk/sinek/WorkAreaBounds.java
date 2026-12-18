package com.mayk.sinek;

import net.minecraft.nbt.CompoundTag;

/** Visual selection data only; does not load or tick chunks. */
final class WorkAreaBounds {
    static CompoundTag snapshot(PetEntity pet) {
        var tag=new CompoundTag();
        if(pet.kind()==PetKind.COURIER && pet.chestPos()!=null) {
            var center=pet.chestPos();int radius=CourierRange.REACH;
            tag.putInt("MinX",center.getX()-radius);tag.putInt("MaxX",center.getX()+radius+1);
            tag.putInt("MinZ",center.getZ()-radius);tag.putInt("MaxZ",center.getZ()+radius+1);
            tag.putInt("MinY",pet.level().getMinY());tag.putInt("MaxY",pet.level().getMaxY()+1);
        } else if(pet.kind().requiresWorkArea() && pet.cornerOne()!=null && pet.cornerTwo()!=null) {
            var one=pet.cornerOne();var two=pet.cornerTwo();
            tag.putInt("MinX",Math.min(one.getX(),two.getX()));tag.putInt("MaxX",Math.max(one.getX(),two.getX())+1);
            tag.putInt("MinY",Math.min(one.getY(),two.getY()));tag.putInt("MaxY",pet.areaMaxY()+1);
            tag.putInt("MinZ",Math.min(one.getZ(),two.getZ()));tag.putInt("MaxZ",Math.max(one.getZ(),two.getZ())+1);
        }
        return tag;
    }
}

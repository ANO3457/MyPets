package com.mayk.sinek;

import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.*;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;

/** Sanitized hanging furnishing, never arbitrary entity NBT, owners, inventories or enchantments. */
record BlueprintDecoration(BlockPos offset,String type,Direction facing,String variant,Item display,int rotation) {
    BlueprintDecoration {
        if(!java.util.Set.of("frame","glow_frame","painting").contains(type))throw new IllegalArgumentException("Desteklenmeyen asılı eşya");
        if(type.equals("painting") && (facing.getAxis().isVertical() || Identifier.tryParse(variant)==null))throw new IllegalArgumentException("Tablo türü tanınmıyor");
        rotation=Math.floorMod(rotation,8);
    }
    Item item(){return type.equals("painting")?Items.PAINTING:type.equals("glow_frame")?Items.GLOW_ITEM_FRAME:Items.ITEM_FRAME;}
    static BlueprintDecoration capture(HangingEntity entity,BlockPos origin) {
        if(entity instanceof Painting p)return new BlueprintDecoration(p.getPos().subtract(origin),"painting",p.getDirection(),p.getVariant().unwrapKey().orElseThrow().identifier().toString(),Items.AIR,0);
        var f=(ItemFrame)entity;var item=f.getItem();
        if(!item.isEmpty() && !CopierWork.material(item,item.getItem()))throw new IllegalArgumentException("Çerçevedeki özel / hasarlı eşya önce çıkarılmalı; içerik veya büyü kopyalanmaz");
        return new BlueprintDecoration(f.getPos().subtract(origin),f instanceof GlowItemFrame?"glow_frame":"frame",f.getDirection(),"",item.isEmpty()?Items.AIR:item.getItem(),f.getRotation());
    }
    BlueprintDecoration transform(BlueprintData bp,BlockPos origin,int turns){Direction dir=facing;if(dir.getAxis().isHorizontal())for(int i=0;i<Math.floorMod(turns,4);i++)dir=dir.getClockWise();return new BlueprintDecoration(origin.offset(bp.rotate(offset,turns)),type,dir,variant,display,rotation);}
    boolean exists(ServerLevel level) {
        for(var e:level.getEntitiesOfClass(HangingEntity.class,new AABB(offset).inflate(2))) {
            if(!e.getPos().equals(offset) || e.getDirection()!=facing)continue;
            if(type.equals("painting") && e instanceof Painting p && p.getVariant().unwrapKey().orElseThrow().identifier().toString().equals(variant))return true;
            if(e instanceof ItemFrame f && (f instanceof GlowItemFrame)==type.equals("glow_frame") && !type.equals("painting") && f.getItem().getItem()==display && f.getRotation()==rotation)return true;
        }return false;
    }
    boolean place(ServerLevel level) {
        HangingEntity entity;
        if(type.equals("painting")) {
            var holder=level.registryAccess().lookupOrThrow(Registries.PAINTING_VARIANT)
                .get(ResourceKey.create(Registries.PAINTING_VARIANT,Identifier.parse(variant)));
            if(holder.isEmpty()) return false;
            entity=new Painting(level,offset,facing,holder.get());
        }
        else {var f=type.equals("glow_frame")?new GlowItemFrame(level,offset,facing):new ItemFrame(level,offset,facing);if(display!=Items.AIR)f.setItem(new ItemStack(display),false);f.setRotation(rotation);entity=f;}
        if(!entity.survives())return false;
        if(!level.addFreshEntity(entity))return false;entity.playPlacementSound();return true;
    }
    CompoundTag save(){var n=new CompoundTag();n.put("Offset",PetPositions.write(offset));n.putString("Type",type);n.putInt("Facing",facing.get3DDataValue());n.putString("Variant",variant);n.putString("Display",BuiltInRegistries.ITEM.getKey(display).toString());n.putInt("Rotation",rotation);return n;}
    static BlueprintDecoration load(CompoundTag n){var id=Identifier.tryParse(n.getStringOr("Display", ""));if(id==null || !BuiltInRegistries.ITEM.containsKey(id))throw new IllegalArgumentException("Çerçeve eşyası tanınmıyor");return new BlueprintDecoration(PetPositions.read(n.getCompoundOrEmpty("Offset")),n.getStringOr("Type", ""),Direction.from3DDataValue(n.getIntOr("Facing", 0)),n.getStringOr("Variant", ""),BuiltInRegistries.ITEM.getValue(id),n.getIntOr("Rotation", 0));}
}

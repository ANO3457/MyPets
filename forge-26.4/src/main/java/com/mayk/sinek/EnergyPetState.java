package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Progress belongs to the creature; fuel and electrical energy belong to its station. */
final class EnergyPetState {
    static final int[] PRODUCTION={40,80,160,300,600,1000,1300};
    static final int[] CAPACITY={125000,250000,500000,1000000,2000000,3000000,4000000};
    BlockPos station;
    String dimension="";
    int upgrade;
    int productiveTicks;
    long totalGenerated;
    final SimpleContainer materials=new SimpleContainer(3);

    int stage(PetEntity pet) {return pet.workLevel()<3?pet.workLevel():3+upgrade;}
    boolean here(PetEntity pet) {return station!=null && dimension.equals(pet.level().dimension().identifier().toString());}
    static ItemStack[] requirements(int upgrade) {
        return switch(upgrade) {
            case 0 -> new ItemStack[]{new ItemStack(Items.GOLD_INGOT,16),new ItemStack(Items.REDSTONE,8),new ItemStack(Items.DIAMOND,4)};
            case 1 -> new ItemStack[]{new ItemStack(Items.DIAMOND,16),new ItemStack(Items.GOLD_BLOCK,4),new ItemStack(Items.QUARTZ,16)};
            case 2 -> new ItemStack[]{new ItemStack(Items.NETHERITE_INGOT,2),new ItemStack(Items.DIAMOND_BLOCK,2),new ItemStack(Items.GOLD_BLOCK,4)};
            default -> new ItemStack[]{ItemStack.EMPTY,ItemStack.EMPTY,ItemStack.EMPTY};
        };
    }
    boolean canUpgrade(PetEntity pet) {
        if(pet.workLevel()<3 || upgrade>=3) return false;
        var recipe=requirements(upgrade);
        for(int i=0;i<3;i++) if(!ItemStack.isSameItemSameComponents(materials.getItem(i),recipe[i]) || materials.getItem(i).getCount()<recipe[i].getCount()) return false;
        return true;
    }
    boolean upgrade(PetEntity pet) {
        if(!canUpgrade(pet)) return false;
        var recipe=requirements(upgrade);
        for(int i=0;i<3;i++) materials.removeItem(i,recipe[i].getCount());
        upgrade++;pet.status("Enerji geliştirmesi "+upgrade+" açıldı");return true;
    }
    void save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        if(station!=null) tag.put("Station",PetPositions.write(station));
        tag.putString("Dimension",dimension);tag.putInt("Upgrade",upgrade);
        tag.putInt("ProductiveTicks",productiveTicks);tag.putLong("TotalGenerated",totalGenerated);tag.put("Materials",PetCompat.containerTag(registries,materials));
    }
    void load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        station=tag.contains("Station")?PetPositions.read(tag.getCompoundOrEmpty("Station")):null;
        dimension=tag.getStringOr("Dimension", "");upgrade=Math.max(0,Math.min(3,tag.getIntOr("Upgrade", 0)));
        productiveTicks=Math.max(0,Math.min(199,tag.getIntOr("ProductiveTicks", 0)));
        totalGenerated=Math.max(0,tag.getLongOr("TotalGenerated", 0L));
        PetCompat.containerFromTag(registries, materials, tag.getListOrEmpty("Materials"));
    }
    void screen(PetEntity pet,CompoundTag tag) {
        int stage=stage(pet);tag.putInt("EnergyStage",stage);tag.putInt("EnergyUpgrade",upgrade);
        tag.putInt("EnergyProduction",PRODUCTION[stage]);tag.putInt("EnergyCapacity",CAPACITY[stage]);
        tag.putInt("EnergyOutput",PRODUCTION[stage]*4);
        tag.putString("EnergyStation",here(pet)?station.toShortString():"Atanmadı");
        tag.putLong("EnergyTotalGenerated",totalGenerated);
        if(here(pet) && pet.level().hasChunkAt(station) && pet.level().getBlockEntity(station) instanceof EnergyStationBlockEntity power && pet.getUUID().equals(power.petId)) {
            tag.putBoolean("EnergyAssigned",true);tag.putLong("EnergyStored",power.energy);tag.putInt("EnergyCapacity",power.capacity());
            tag.putInt("EnergyActualProduction",power.generated);tag.putInt("EnergyOutput",power.output());
            tag.putInt("EnergyBurnRemaining",power.burnRemaining);tag.putInt("EnergyBurnTotal",power.burnTotal);
            var active=power.getItem(EnergyStationBlockEntity.ACTIVE_FUEL);
            tag.putString("EnergyFuel",active.isEmpty()?"Yok":active.getHoverName().getString()+" ×"+active.getCount());
            int reserves=0;for(int i=0;i<4;i++) reserves+=power.getItem(i).getCount();tag.putInt("EnergyReserveFuel",reserves);
        }
    }
}

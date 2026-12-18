package com.mayk.sinek;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;

/** Job perks share the saved 0-3 mastery level; they never alter the original job goals. */
final class PetMastery {
    private PetMastery() { }
    static int level(int value) { return Math.max(0, Math.min(3, value)); }
    static boolean slower(PetKind kind) {return kind==PetKind.FARMER || kind==PetKind.COURIER;}
    static int experienceMultiplier(PetKind kind) { return kind==PetKind.MINER?5:kind==PetKind.ALCHEMIST?2:1; }
    static int fromExperience(PetKind kind,int xp) {
        int scaled=xp/experienceMultiplier(kind);
        return slower(kind)?(scaled>=1800?3:scaled>=700?2:scaled>=200?1:0):(scaled>=600?3:scaled>=250?2:scaled>=80?1:0);
    }
    static int migrateExperience(PetKind kind,int old) {
        if(!slower(kind)) return migrateVersionTwoExperience(kind,old);
        long migrated=old<80?(long)old*200/80:old<250?200+(long)(old-80)*500/170:old<600?700+(long)(old-250)*1100/350:1800+(long)(old-600)*3;
        return (int)Math.min(1_000_000,Math.max(0,migrated));
    }
    static int migrateVersionTwoExperience(PetKind kind,int old) {
        return (int)Math.min(1_000_000,Math.max(0,(long)old*experienceMultiplier(kind)));
    }
    static int farmerActions(int level) { return level >= 3 ? 3 : level >= 1 ? 2 : 1; }
    static int courierCapacity(int level) { return level >= 3 ? 192 : level >= 2 ? 128 : 64; }
    static int woodEfficiency(int level) { return new int[]{0,1,3,5}[level(level)]; }
    static ItemStack woodTool(int level, net.minecraft.world.level.Level world) {
        var axe=new ItemStack(Items.IRON_AXE);int efficiency=woodEfficiency(level);
        if(efficiency>0) axe.enchant(world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(Enchantments.EFFICIENCY),efficiency);
        return axe;
    }
    /** Same tool/strength formula as a grounded player; flight does not penalize the pet. */
    static int woodCutTicks(int mastery,net.minecraft.world.level.block.state.BlockState state,
        net.minecraft.world.level.Level world,net.minecraft.core.BlockPos pos) {
        float hardness=state.getDestroySpeed(world,pos);
        if(hardness<0) return Integer.MAX_VALUE;
        if(hardness==0) return 1;
        var axe=woodTool(mastery, world);float speed=axe.getDestroySpeed(state);
        int efficiency=woodEfficiency(mastery);
        if(speed>1 && efficiency>0) speed+=efficiency*efficiency+1;
        int divisor=!state.requiresCorrectToolForDrops() || axe.isCorrectToolForDrops(state)?30:100;
        float progress=speed/hardness/divisor;
        return progress<=0?Integer.MAX_VALUE:(int)Math.max(1,Math.min(Integer.MAX_VALUE,Math.ceil(1D/progress)));
    }
    static boolean breedingSupply(ItemStack stack) {
        return stack.is(Items.WHEAT) || stack.is(Items.CARROT) || stack.is(Items.POTATO) || stack.is(Items.BEETROOT)
            || stack.is(Items.WHEAT_SEEDS) || stack.is(Items.MELON_SEEDS) || stack.is(Items.PUMPKIN_SEEDS)
            || stack.is(Items.BEETROOT_SEEDS) || stack.is(Items.TORCHFLOWER_SEEDS);
    }
    // Half-point units: common ingredients retain their mastery bonus and half-point rewards;
    // valuable ingredients receive twice the 1.17.9 reward.
    static int alchemyHalfUnits(int base, int level) {
        int learned=base<=4?base*(1+level(level)):base;
        int units=learned+(learned+3)/4;
        return base>4?units*2:units;
    }
    static ItemStack miningTool(int level, net.minecraft.world.level.Level world) {
        ItemStack tool = new ItemStack(Items.NETHERITE_PICKAXE);
        if (level > 0) tool.enchant(world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE), level(level));
        return tool;
    }
    static ItemStack caretakerTool(int level, boolean fire, boolean looting, net.minecraft.world.level.Level world) {
        ItemStack tool = new ItemStack(Items.IRON_SWORD);
        if (looting && level >= 2) tool.enchant(world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(Enchantments.LOOTING), level>=3?3:1);
        if (fire && level >= 3) tool.enchant(world.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(Enchantments.FIRE_ASPECT), 1);
        return tool;
    }
}

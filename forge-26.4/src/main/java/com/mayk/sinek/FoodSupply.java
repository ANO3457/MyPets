package com.mayk.sinek;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Fills the reserved three-slot food pack when a pet visits its linked basket. */
public final class FoodSupply {
    private static final WeakHashMap<PetEntity, Boolean> OPEN = new WeakHashMap<>();
    private FoodSupply() { }

    public static void cancel(PetEntity pet) {
        if (!OPEN.getOrDefault(pet, false)) return;
        OPEN.remove(pet);
        if (pet.level() instanceof ServerLevel level && pet.foodBasketPos() != null
            && level.hasChunkAt(pet.foodBasketPos())) {
            WorkChestBlock.setPetOpen(level, pet.foodBasketPos(), false);
        }
    }

    public static void tick(PetEntity pet, ServerLevel level) {
        BlockPos pos = pet.foodBasketPos();
        if (pos == null || !level.hasChunkAt(pos) || pet.getOwnerUUID() == null) {
            cancel(pet); return;
        }
        ChestRegistry.Entry role = ChestRegistry.get(level.getServer()).at(level, pos);
        if (role == null || role.role() != ChestRole.FOOD) {
            cancel(pet); return;
        }
        if (pet.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 1D, pos.getZ() + 0.5D) > 12D
            || PetFlightPath.completeRoutes(pet) && !PetFlightPath.chestReachableAt(pet,level,pet.position(),pos,12)) {
            cancel(pet); return;
        }
        Container basket = WorkChestAccess.at(level, pos);
        if (basket == null) return;
        int allowance=PetRosterData.get(level.getServer()).foodAllowance(pet,level,pos,basket);
        if(allowance<=0) {cancel(pet);return;}
        boolean needed = false;
        for (int i = 0; i < pet.foodInventory().getContainerSize(); i++) {
            ItemStack stack = pet.foodInventory().getItem(i);
            if (stack.isEmpty() || stack.getCount() < stack.getMaxStackSize()) needed = true;
        }
        if (!needed) { cancel(pet); return; }
        boolean available = false;
        for (int i = 0; i < basket.getContainerSize(); i++) {
            ItemStack stack = basket.getItem(i);
            if (food(stack) && pet.foodInventory().canAddItem(stack)) { available = true; break; }
        }
        if (!available) { cancel(pet); return; }
        if (!OPEN.getOrDefault(pet, false)) {
            OPEN.put(pet, true);
            WorkChestBlock.setPetOpen(level, pos, true);
            level.playSound(null, pos, SoundEvents.WOOL.hitSound().orElseThrow().value(), SoundSource.BLOCKS, 0.25F, 1F);
            return;
        }
        for (int i = 0; i < basket.getContainerSize(); i++) {
            if(allowance<=0)break;
            ItemStack stack = basket.getItem(i);
            if (stack.isEmpty() || !food(stack)) continue;
            ItemStack moved = stack.copy();
            int requested = Math.min(moved.getCount(),allowance);moved.setCount(requested);
            ItemStack left = pet.foodInventory().addItem(moved);
            int taken = requested - left.getCount();
            if (taken > 0) { stack.shrink(taken); basket.setChanged();allowance-=taken; }
        }
        cancel(pet);
    }

    static int foodCount(Container container) {
        int count=0;for(int i=0;i<container.getContainerSize();i++)if(food(container.getItem(i)))count+=container.getItem(i).getCount();return count;
    }

    static boolean food(ItemStack stack) {
        if(stack.isEmpty() || stack.is(Items.POISONOUS_POTATO) || stack.is(Items.ROTTEN_FLESH)
            || stack.is(Items.SPIDER_EYE) || stack.is(Items.PUFFERFISH)) return false;
        // 26.x moved food status effects to the consumable component; same "only beneficial effects" rule.
        var food = stack.get(net.minecraft.core.component.DataComponents.FOOD);
        var consumable = stack.get(net.minecraft.core.component.DataComponents.CONSUMABLE);
        if(food != null && (consumable == null || consumable.onConsumeEffects().stream()
            .filter(effect -> effect instanceof net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect)
            .flatMap(effect -> ((net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect) effect).effects().stream())
            .noneMatch(effect->!effect.getEffect().value().isBeneficial()))) return true;
        return stack.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.Identifier.fromNamespaceAndPath("pet", "pet_food"))) || stack.is(Items.APPLE) || stack.is(Items.CARROT) || stack.is(Items.POTATO)
            || stack.is(Items.BEETROOT) || stack.is(Items.MELON_SLICE)
            || stack.is(Items.SWEET_BERRIES) || stack.is(Items.GLOW_BERRIES)
            || stack.is(Items.CHORUS_FRUIT) || stack.is(Items.PUMPKIN)
            || stack.is(Items.GOLDEN_APPLE) || stack.is(Items.GOLDEN_CARROT);
    }
}

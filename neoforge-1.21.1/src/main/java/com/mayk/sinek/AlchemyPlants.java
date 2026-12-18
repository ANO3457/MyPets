package com.mayk.sinek;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Seed inputs are worth less than harvested produce, including non-edible crops. */
final class AlchemyPlants {
    private static final List<TagKey<Item>> SEEDS=tags("pet:alchemy_seeds","c:seeds","forge:seeds");
    private static final List<TagKey<Item>> PRODUCE=tags("pet:alchemy_produce","c:crops","c:fruits","c:vegetables","c:grains","c:grains/rices","forge:crops","forge:fruits","forge:vegetables");
    private static final List<Item> HARVESTS=List.of(Items.WHEAT,Items.PUMPKIN,Items.MELON,
        Items.TORCHFLOWER,Items.PITCHER_PLANT,Items.SUGAR_CANE,Items.KELP,Items.COCOA_BEANS,
        Items.NETHER_WART,Items.RED_MUSHROOM,Items.BROWN_MUSHROOM);

    private AlchemyPlants() { }
    private static List<TagKey<Item>> tags(String... ids) {
        return java.util.Arrays.stream(ids).map(id->TagKey.create(Registries.ITEM,ResourceLocation.parse(id))).toList();
    }
    static int basePoints(ItemStack stack) {
        if(stack.is(Items.PITCHER_POD) || stack.is(SEEDS.get(0))) return 1;
        Item item=stack.getItem();
        String path=BuiltInRegistries.ITEM.getKey(item).getPath();
        boolean seedName=java.util.Arrays.stream(path.split("_")).anyMatch(token->token.equals("seed") || token.equals("seeds"));
        // Plantable seeds can be edible. Prepared seed foods (e.g. roasted seeds)
        // are ordinary food, not sowing material. Also support seeds_red naming.
        boolean prepared=path.startsWith("roasted_") || path.startsWith("cooked_") || path.startsWith("toasted_");
        if(seedName && (item instanceof BlockItem || (!prepared && (path.endsWith("_seed") || path.endsWith("_seeds"))))) return 1;
        // Rice, carrots and potatoes are harvested products even when mods tag
        // the same item as a seed. Explicit seed names above still take priority.
        if(stack.has(net.minecraft.core.component.DataComponents.FOOD) || HARVESTS.contains(item) || PRODUCE.stream().anyMatch(stack::is)) return 2;
        if(CropCompatibility.plantingState(item)!=null && !SEEDS.stream().anyMatch(stack::is)) return 2;
        if(SEEDS.stream().anyMatch(stack::is)) return 1;
        return 0;
    }
}

package com.mayk.sinek;

import java.util.List;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/** Uses the real survival crafting menu and advancement listeners, not just JSON parsing. */
public class CraftingGameTests {
    private static Identifier id(String name) { return net.minecraft.resources.Identifier.fromNamespaceAndPath("pet", name); }

    @GameTest(skyAccess=true,maxTicks=100)
    public void utilitiesCraftInSurvivalAndAreDiscoverable(GameTestHelper h) {
        // Staffs use the mirrored layout; basket planks are mixed, pouch wool is non-white.
        String[] names = {"alan_araci", "kargocu_asasi", "yemek_cubugu", "pet_kesesi", "yemek_sepeti", "sinir_haritasi", "bekci_asasi", "buzdolabi", "insaatci_asasi"};
        Item[][] grids = {
            {Items.AMETHYST_SHARD, null, null, null, Items.STICK, null, null, null, Items.STICK},
            {Items.LAPIS_LAZULI, null, null, null, Items.STICK, null, null, null, Items.STICK},
            {Items.CARROT, null, null, null, Items.STICK, null, null, null, Items.STICK},
            {null, Items.STRING, null, Items.LEATHER, Items.WOOL.red(), Items.LEATHER, null, Items.LEATHER, null},
            {Items.STRING, Items.WHEAT, Items.STRING, Items.OAK_PLANKS, Items.WHEAT, Items.CRIMSON_PLANKS,
                Items.BIRCH_PLANKS, Items.WHEAT, Items.WARPED_PLANKS},
            {null, Items.PAPER, null, Items.PAPER, Items.REDSTONE, Items.PAPER, null, Items.PAPER, null},
            {null,Items.ENDER_PEARL,null,Items.REDSTONE,Items.STICK,null,null,Items.STICK,null},
            {Items.IRON_INGOT,Items.IRON_INGOT,Items.IRON_INGOT,Items.CARROT,Items.CHEST,Items.CARROT,Items.IRON_INGOT,Items.IRON_BLOCK,Items.IRON_INGOT},
            {Items.BRICK,null,null,null,Items.STICK,null,null,null,Items.STICK}
        };
        var level = h.getLevel();
        var player = h.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        BlockPos table = h.absolutePos(new BlockPos(1, 1, 1));
        level.setBlock(table, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        var recipes = level.getServer().getRecipeManager();
        for (int n = 0; n < names.length; n++) {
            String name = names[n];
            var recipe = recipes.byKey(GT.recipe(id(name))).filter(r -> r.value().getType() == RecipeType.CRAFTING).orElseThrow().value();
            h.assertTrue(!recipe.isSpecial() && !recipe.placementInfo().isImpossibleToPlace(), name + " is a standard, complete JEI-discoverable crafting recipe");
            Item expected = BuiltInRegistries.ITEM.getValue(id(name));
            int before = player.getInventory().countItem(expected);
            var menu = new CraftingMenu(n + 1, player.getInventory(), ContainerLevelAccess.create(level, table));
            player.containerMenu = menu;
            for (int slot = 0; slot < 9; slot++)
                menu.getSlot(slot + 1).set(grids[n][slot] == null ? ItemStack.EMPTY : new ItemStack(grids[n][slot]));
            menu.slotsChanged(menu.getSlot(1).container);
            ItemStack output = menu.getSlot(0).getItem();
            h.assertTrue(output.is(expected) && output.getCount() == 1, name + " produces exactly one matching item");
            h.assertTrue(!GT.hasTag(output), name + " starts without another pet, bag or chest binding");
            menu.quickMoveStack(player, 0);
            h.assertTrue(player.getInventory().countItem(expected) == before + 1, name + " can actually be taken by a survival player");
            for (int slot = 1; slot <= 9; slot++)
                h.assertTrue(menu.getSlot(slot).getItem().isEmpty(), name + " consumes every input once");
        }
        // A plain chip cannot hold experience; assigned chests are created through pet assignment.
        for (var holder : recipes.getRecipes()) {
            if (holder.value().getType() != RecipeType.CRAFTING) continue;
            for (var display : holder.value().display()) {
            Item item = display.result().resolveForFirstStack(net.minecraft.world.item.crafting.display.SlotDisplayContext.fromLevel(level)).getItem();
            h.assertTrue(item != Sinek.PET_MEMORY, "memory is obtained with pet experience, never manufactured empty");
            for (ChestRole role : List.of(ChestRole.FARMER, ChestRole.WOODCUTTER, ChestRole.MINER,
                    ChestRole.CARETAKER, ChestRole.ALCHEMIST, ChestRole.COURIER))
                h.assertTrue(item != Sinek.WORK_CHESTS.get(role).asItem(), "profession chests remain assignment-only");
            }
        }
        h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void collectingMaterialsUnlocksVanillaRecipeBook(GameTestHelper h) {
        String[] names = {"alan_araci", "kargocu_asasi", "yemek_cubugu", "pet_kesesi", "yemek_sepeti", "sinir_haritasi", "bekci_asasi", "buzdolabi"};
        Item[] materials = {Items.AMETHYST_SHARD, Items.LAPIS_LAZULI, Items.CARROT, Items.LEATHER, Items.WHEAT, Items.PAPER, Items.ENDER_PEARL, Items.IRON_INGOT};
        var player = h.makeMockServerPlayerInLevel();
        for (int n = 0; n < names.length; n++) {
            var recipe = h.getLevel().getServer().getRecipeManager().byKey(GT.recipe(id(names[n]))).orElseThrow();
            h.assertTrue(!player.getRecipeBook().contains(recipe.id()), names[n] + " initially undiscovered");
            var material = new ItemStack(materials[n]);
            player.getInventory().setItem(n, material);
            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), material);
            h.assertTrue(player.getRecipeBook().contains(recipe.id()), names[n] + " unlocked by obtaining its material");
            var advancement = h.getLevel().getServer().getAdvancements().get(id("recipes/" + names[n]));
            h.assertTrue(advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone(),
                names[n] + " advancement reward reaches the actual recipe book");
        }
        h.succeed();
    }
}

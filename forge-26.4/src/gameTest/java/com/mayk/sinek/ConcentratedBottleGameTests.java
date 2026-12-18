package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

public class ConcentratedBottleGameTests {
    private static Item bottle(GameTestHelper helper) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("pet", "yogun_xp_sisesi"));
        helper.assertTrue(item != Items.AIR, "concentrated bottle is registered");
        return item;
    }

    public void craftingRoundTripConsumesInputs(GameTestHelper helper) {
        Item item = bottle(helper);
        var player = helper.makeMockServerPlayerInLevel();
        // Same as the Fabric 26.4 suite: the vanilla mock player reports CREATIVE unless told otherwise.
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos table = helper.absolutePos(new BlockPos(1, 1, 1));
        helper.getLevel().setBlock(table, Blocks.CRAFTING_TABLE.defaultBlockState(), 3);
        var menu = new CraftingMenu(1, player.getInventory(),
            ContainerLevelAccess.create(helper.getLevel(), table));
        player.containerMenu = menu;
        for (int slot = 1; slot <= 9; slot++) {
            menu.getSlot(slot).set(new ItemStack(Items.EXPERIENCE_BOTTLE));
        }
        menu.slotsChanged(menu.getSlot(1).container);
        helper.assertTrue(menu.getSlot(0).getItem().is(item)
            && menu.getSlot(0).getItem().getCount() == 1, "nine bottles yield one");
        menu.quickMoveStack(player, 0);
        helper.assertTrue(player.getInventory().countItem(item) == 1, "survival craft delivers one");
        for (int slot = 1; slot <= 9; slot++) {
            helper.assertTrue(menu.getSlot(slot).getItem().isEmpty(), "each input consumed once");
        }
        player.getInventory().clearContent();
        menu.getSlot(5).set(new ItemStack(item));
        menu.slotsChanged(menu.getSlot(5).container);
        helper.assertTrue(menu.getSlot(0).getItem().is(Items.EXPERIENCE_BOTTLE)
            && menu.getSlot(0).getItem().getCount() == 9, "one bottle unpacks to nine");
        menu.quickMoveStack(player, 0);
        helper.assertTrue(player.getInventory().countItem(Items.EXPERIENCE_BOTTLE) == 9,
            "unpacking delivers exactly nine");
        helper.assertTrue(menu.getSlot(5).getItem().isEmpty(), "unpacking consumes the bottle");
        helper.succeed();
    }

    public void survivalUseFromBothHandsGrantsNineVanillaRolls(GameTestHelper helper) {
        Item item = bottle(helper);
        var player = helper.makeMockServerPlayerInLevel();
        // Same as the Fabric 26.4 suite: the vanilla mock player reports CREATIVE unless told otherwise.
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setGameMode(GameType.SURVIVAL);
        for (InteractionHand hand : InteractionHand.values()) {
            player.setItemInHand(hand, new ItemStack(item, 2));
            player.getCooldowns().removeCooldown(player.getCooldowns().getCooldownGroup(player.getItemInHand(hand)));
            player.getRandom().setSeed(31927L);
            var expectedRandom = net.minecraft.util.RandomSource.create(31927L);
            int expected = 0;
            for (int i = 0; i < 9; i++) {
                expected += 3 + expectedRandom.nextInt(5) + expectedRandom.nextInt(5);
            }
            int before = player.totalExperience;
            item.use(helper.getLevel(), player, hand);
            helper.assertTrue(player.totalExperience == before + expected, "nine vanilla XP rolls granted");
            helper.assertTrue(player.getItemInHand(hand).getCount() == 1, "one bottle consumed");
            helper.assertTrue(player.getCooldowns().isOnCooldown(player.getItemInHand(hand)), "use cooldown is active");
            item.use(helper.getLevel(), player, hand);
            helper.assertTrue(player.totalExperience == before + expected
                && player.getItemInHand(hand).getCount() == 1, "repeat use during cooldown is ignored");
        }
        helper.succeed();
    }

    public void creativeUseKeepsBottle(GameTestHelper helper) {
        Item item = bottle(helper);
        var player = helper.makeMockServerPlayerInLevel();
        // Same as the Fabric 26.4 suite: the vanilla mock player reports CREATIVE unless told otherwise.
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        player.setGameMode(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
        item.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "creative use keeps the bottle");
        helper.assertTrue(player.totalExperience >= 27 && player.totalExperience <= 99,
            "creative use grants the nine-bottle XP range");
        helper.succeed();
    }

    public void myPetsPublishesNewRegistryIds(GameTestHelper helper) {
        var woodcutter = Identifier.fromNamespaceAndPath("pet", "woodcutter");
        var egg = Identifier.fromNamespaceAndPath("pet", "woodcutter_spawn_egg");
        helper.assertTrue(BuiltInRegistries.ENTITY_TYPE.getValue(woodcutter) == Sinek.PET_TYPES.get(PetKind.WOODCUTTER),
            "pet:woodcutter resolves to the woodcutter entity");
        helper.assertTrue(BuiltInRegistries.ITEM.getValue(egg) == Sinek.PET_EGGS.get(PetKind.WOODCUTTER),
            "pet:woodcutter_spawn_egg resolves to the woodcutter egg");
        helper.assertTrue(!BuiltInRegistries.ENTITY_TYPE.containsKey(Identifier.parse("sinek:oduncu_peti")),
            "the old entity ID is absent from new worlds");
        helper.succeed();
    }
}

package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class RiftfruitGameTests {
    @GameTest(template = "empty")
    public void fruitGivesXpAndFillsTheHighestShelf(GameTestHelper helper) {
        var level = helper.getLevel();
        var bottomPos = helper.absolutePos(new BlockPos(1, 2, 1));
        var topPos = bottomPos.above();
        level.setBlock(bottomPos, Sinek.FRIDGE.defaultBlockState().setValue(FridgeBlock.PART, FridgeBlock.Part.LOWER), 18);
        level.setBlock(topPos, Sinek.FRIDGE.defaultBlockState().setValue(FridgeBlock.PART, FridgeBlock.Part.UPPER), 18);
        var bottom = (FridgeBlockEntity) level.getBlockEntity(bottomPos);
        var top = (FridgeBlockEntity) level.getBlockEntity(topPos);
        var fruit = BuiltInRegistries.ITEM.get(Sinek.id("yogun_xp_sisesi"));
        var storage = FridgeBlock.inventory(level, bottomPos);
        helper.assertTrue(storage.getContainerSize() == 54, "two halves form one fridge");
        storage.setItem(0, new ItemStack(fruit, 3));
        helper.assertTrue(top.getItem(0).is(fruit) && bottom.isEmpty(), "first slot belongs to the top half");

        var display = new FridgeBlockEntity(topPos, top.getBlockState());
        display.loadAdditional(top.getUpdateTag(level.registryAccess()), level.registryAccess());
        var group = display.shelfGroups().get(0);
        helper.assertTrue(group.item().is(fruit) && group.counts().equals(java.util.List.of(3)),
            "update data has the fruit and exact count");
        var tray = FridgeShelfDisplay.tray(group, 0, FridgeBlock.Part.UPPER, false);
        helper.assertTrue(tray.y() > .46875F && tray.layers().size() == 3,
            "the first item is rendered on the high shelf");
        storage.setItem(27, new ItemStack(net.minecraft.world.item.Items.APPLE, 2));
        helper.assertTrue(bottom.getItem(0).getCount() == 2, "lower storage follows upper storage");

        var player = new net.neoforged.neoforge.common.util.FakePlayer(level,
            new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "riftfruit-test"));
        player.setItemInHand(InteractionHand.MAIN_HAND, storage.removeItem(0, 1));
        player.getRandom().setSeed(9307L);
        var expectedRandom = RandomSource.create(9307L);
        int expectedExperience = 0;
        for (int bottle = 0; bottle < 9; bottle++) {
            expectedExperience += 3 + expectedRandom.nextInt(5) + expectedRandom.nextInt(5);
        }
        int before = player.totalExperience;
        fruit.use(level, player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.totalExperience - before == expectedExperience, "fruit grants nine independent bottle rolls");
        helper.assertTrue(player.getMainHandItem().isEmpty() && top.getItem(0).getCount() == 2,
            "one fruit is consumed and the rest stays in the fridge");
        helper.succeed();
    }
}

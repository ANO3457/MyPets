package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;

public class BuilderCreateGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void realCreateBrassBlocksUseNativePlacementAndExactSupply(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("create")){h.succeed();return;}
        var f=BuilderGameTests.fixture(h);var id=net.minecraft.resources.ResourceLocation.parse("create:brass_block");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id),"real Create loaded");var block=net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(id);
        var target=f.chest().east(3);BuilderGameTests.choose(f,target,target.south(),block.asItem());f.pet().chest().setItem(0,new ItemStack(block,3));BuilderWork.start(f.pet());
        h.succeedWhen(()-> {h.assertTrue(f.pet().builder().done,"real mod placement completes: "+f.pet().status());h.assertTrue(h.getLevel().getBlockState(target).is(block) && h.getLevel().getBlockState(target.south()).is(block) && BuilderGameTests.count(f.pet().chest(),block.asItem())+BuilderGameTests.count(f.pet().inventory(),block.asItem())==1,"Create native block state and material count preserved");});
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=500) public void naturalSpawnerCreatesIndependentBuilder(GameTestHelper h) {PetSpawnGameTests.builderController(h);}
}

package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

public class CopierOfflineGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1200) public void lateSupplyContinuesConstructionWithZeroPlayersAndOnlyWorkChunkTickets(GameTestHelper h) {
        var f=CopierGameTests.fixture(h);var level=h.getLevel();var target=f.chest().east(8);CopierGameTests.install(f,CopierGameTests.single(Blocks.BRICKS.defaultBlockState()),target);f.pet().copier().confirm(f.pet(),f.owner());PetWorkChunks.track(f.pet());
        level.removePlayerImmediately(f.owner(),net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);int[] age={0};var chunk=new net.minecraft.world.level.ChunkPos(f.chest());
        h.onEachTick(()->{age[0]++;h.assertTrue(TestPlayers.none(h,level),"there are truly no players in the world");
            if(age[0]==60)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setChunkForced(chunk.x+x,chunk.z+z,false);
            if(age[0]==400) {h.assertTrue(f.pet().copier().placed==0,"missing material does not generate free blocks while offline");f.pet().chest().setItem(0,new ItemStack(Items.BRICKS,3));}
            if(age[0]>500 && f.pet().builder().done && f.pet().inventory().isEmpty()) {
                h.assertTrue(level.isPositionEntityTicking(target) && level.getBlockState(target).is(Blocks.BRICKS) && f.pet().chest().countItem(Items.BRICKS)==2,"late refill builds and returns surplus beyond the empty-world timeout with only profession tickets");f.pet().setWorkEnabled(false);f.pet().discard();h.succeed();
            }
        });
    }
}

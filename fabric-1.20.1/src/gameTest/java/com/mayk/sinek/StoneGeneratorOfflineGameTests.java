package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class StoneGeneratorOfflineGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1100) public void realGeneratorKeepsMiningAfterAllPlayersAndBootstrapChunkForcingLeave(GameTestHelper h) {
        var f=StoneGeneratorGameTests.fixture(h);var level=h.getLevel();StoneGeneratorGameTests.enable(f);StoneGeneratorGameTests.machine(f,level);PetWorkChunks.track(f.pet());
        level.removePlayerImmediately(f.owner(),net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        int[] age={0};long[] before={0};var c=new net.minecraft.world.level.ChunkPos(f.chest());
        h.onEachTick(()-> {
            age[0]++;h.assertTrue(TestPlayers.none(h,level),"zero players remain in the dimension");
            if(age[0]==60)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setChunkForced(c.x+x,c.z+z,false);
            if(age[0]==350)before[0]=f.pet().generator().collected;
            if(age[0]>=700 && f.pet().generator().collected>=before[0]+5) {
                h.assertTrue(before[0]>0 && level.isPositionEntityTicking(f.target()) && f.pet().chest().countItem(net.minecraft.world.item.Items.COBBLESTONE)>0,"real fluid regeneration, mining and deposits continue well beyond empty-world sleep cutoff with only work tickets");
                f.pet().setWorkEnabled(false);f.pet().discard();h.succeed();
            }
        });
    }
}

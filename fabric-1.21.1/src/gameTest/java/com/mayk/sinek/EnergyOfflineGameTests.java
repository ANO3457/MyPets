package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Run alone: no real or mock player remains after setup, beyond spawn chunks and sleep cutoff. */
public class EnergyOfflineGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void noPlayersStillProducePastSleepCutoffUsingWorkerTickets(GameTestHelper h) {
        var level=h.getLevel();var base=new BlockPos(917504,-40,917504);var chunk=new ChunkPos(base);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        EnergyGameTests.Fixture[] live={null};int[] age={0};long[] earlier={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base)) return;
                for(var pos:BlockPos.betweenClosed(base.offset(-3,-1,-3),base.offset(3,3,4))) level.setBlock(pos,pos.getY()<base.getY()?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
                live[0]=EnergyGameTests.fixtureAt(h,6,base);PetWorkChunks.track(live[0].pet());
                level.removePlayerImmediately(live[0].owner(),net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);return;
            }
            age[0]++;h.assertTrue(TestPlayers.none(h,level),"actual zero players throughout production");
            if(age[0]==60)for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)level.setChunkForced(chunk.x+x,chunk.z+z,false);
            if(age[0]==320)earlier[0]=live[0].station().energy;
            if(age[0]==440) {
                h.assertTrue(level.isPositionEntityTicking(base) && earlier[0]>0 && live[0].station().energy>=earlier[0]+130000,"station and pet continue after 300 empty ticks without bootstrap tickets");
                live[0].pet().setWorkEnabled(false);live[0].pet().discard();h.succeed();
            }
        });
    }
}

package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Reflection keeps third-party classes out of the release and compile classpath. */
public class EnergyAe2GameTests implements FabricGameTest {
    private Block block(String id) {var key=ResourceLocation.parse(id);if(!BuiltInRegistries.BLOCK.containsKey(key)) throw new IllegalStateException("Real mod required: "+id);return BuiltInRegistries.BLOCK.get(key);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=240)
    public void ownCablePowersRealAe2EnergyAcceptorAndEnergyCell(GameTestHelper h) {
        var f=EnergyGameTests.fixture(h,6);var base=f.station().getBlockPos();
        for(int i=1;i<=3;i++)h.getLevel().setBlock(base.east(i),EnergySystem.CABLE.defaultBlockState(),3);
        var acceptor=base.east(4);var cell=acceptor.east();
        h.getLevel().setBlock(acceptor,block("ae2:energy_acceptor").defaultBlockState(),3);
        h.getLevel().setBlock(cell,block("ae2:energy_cell").defaultBlockState(),3);
        h.succeedWhen(()-> {
            try {Object entity=h.getLevel().getBlockEntity(cell);double energy=((Number)entity.getClass().getMethod("getAECurrentPower").invoke(entity)).doubleValue();
                h.assertTrue(energy>=10000,"real AE2 energy cell receives energy through acceptor and own cable: "+energy);
                h.assertTrue(f.station().burnRemaining>0 && f.station().getItem(4).getCount()==63,"actual pet and fuel powered AE2");
            } catch(ReflectiveOperationException e) {throw new IllegalStateException(e);}
        });
    }
}

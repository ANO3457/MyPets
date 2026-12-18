package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import team.reborn.energy.api.EnergyStorage;

public class EnergyPowahGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160) public void nativeCableCanChargePowahCellUsingSameNumericalEnergyUnits(GameTestHelper h) {
        var f=EnergyGameTests.fixture(h,6);var pos=f.station().getBlockPos();
        h.getLevel().setBlock(pos.east(),EnergySystem.CABLE.defaultBlockState(),3);
        var key=ResourceLocation.parse("powah:energy_cell_starter");h.assertTrue(BuiltInRegistries.BLOCK.containsKey(key),"real Powah cell available");
        h.getLevel().setBlock(pos.east(2),BuiltInRegistries.BLOCK.get(key).defaultBlockState(),3);
        h.succeedWhen(()-> {var sink=EnergyStorage.SIDED.find(h.getLevel(),pos.east(2),Direction.WEST);h.assertTrue(sink!=null && sink.getAmount()>=4000,"real Powah receives energy from own station and cable");});
    }
}

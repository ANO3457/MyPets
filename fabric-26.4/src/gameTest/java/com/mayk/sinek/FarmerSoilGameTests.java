package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmlandBlock;

/** Native farmland landing and real farmer round trips, including positive controls. */
public class FarmerSoilGameTests {
    @GameTest(skyAccess=true,maxTicks=100)
    public void farmerLandingsKeepSoilAtAllMasteriesWildAndTameWorkingAndIdle(GameTestHelper h) {
        var level=h.getLevel();var soil=h.absolutePos(new BlockPos(2,2,2));var owner=h.makeMockServerPlayerInLevel();
        int landings=0;
        for(int tier=0;tier<=3;tier++)for(boolean tame:new boolean[]{false,true})for(boolean working:new boolean[]{false,true}) {
            var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.setNoAi(true);pet.setPermanentlyInvulnerable(true);
            if(tame)pet.tame(owner);pet.setWorkEnabled(working);
            var data=new CompoundTag();GT.saveAdditional(pet,data);data.getCompoundOrEmpty("Experience").putInt("WorkExperience",new int[]{0,200,700,1800}[tier]);GT.readAdditional(pet,data);
            h.assertTrue(pet.workLevel()==tier,"actual farmer mastery tier");
            for(float fall:new float[]{0,1,1.5F,4,12})for(int repeat=0;repeat<16;repeat++) {
                var state=Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE,7);
                level.setBlock(soil,state,3);pet.setPos(soil.getX()+.5,soil.getY()+1,soil.getZ()+.5);
                Blocks.FARMLAND.fallOn(level,state,soil,pet,fall);landings++;
                h.assertTrue(level.getBlockState(soil).equals(state),"farmer must not trample farmland: tier="+tier+" tame="+tame+" work="+working+" fall="+fall);
            }
            pet.discard();
        }
        Sinek.LOGGER.info("Farmer soil review: {} native landings preserved farmland",landings);h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void nativeCowAndPlayerStillTrampleSoTheProtectionTestIsNotVacuous(GameTestHelper h) {
        var level=h.getLevel();var soil=h.absolutePos(new BlockPos(2,2,2));
        h.assertTrue(level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING),"normal mob griefing enabled for positive control");
        var cow=net.minecraft.world.entity.EntityTypes.COW.create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);cow.setPermanentlyInvulnerable(true);var player=h.makeMockServerPlayerInLevel();
        for(var actor:java.util.List.of(cow,player)) {
            var state=Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE,7);level.setBlock(soil,state,3);
            actor.setPos(soil.getX()+.5,soil.getY()+1,soil.getZ()+.5);Blocks.FARMLAND.fallOn(level,state,soil,actor,1.5F);
            h.assertTrue(level.getBlockState(soil).is(Blocks.DIRT),"real native farmland callback still tramples for "+actor.getType());
        }
        cow.discard();h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void emptyDryFarmlandCanRevertWithoutAnyPetWhileWaterAndCropRetainSoil(GameTestHelper h) {
        var level=h.getLevel();var soil=h.absolutePos(new BlockPos(2,2,2)).offset(128,5,128);
        for(var p:BlockPos.betweenClosed(soil.offset(-4,0,-4),soil.offset(4,1,4)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        var dry=Blocks.FARMLAND.defaultBlockState().setValue(FarmlandBlock.MOISTURE,0);level.setBlock(soil,dry,3);
        dry.randomTick(level,soil,level.getRandom());
        h.assertTrue(level.getBlockState(soil).is(Blocks.DIRT),"unwatered empty soil reverts naturally with no farmer present");
        level.setBlock(soil,dry,3);level.setBlock(soil.east(),Blocks.WATER.defaultBlockState(),3);
        dry.randomTick(level,soil,level.getRandom());
        h.assertTrue(level.getBlockState(soil).is(Blocks.FARMLAND) && level.getBlockState(soil).getValue(FarmlandBlock.MOISTURE)==7,"nearby water preserves and hydrates soil");
        level.setBlock(soil.east(),Blocks.AIR.defaultBlockState(),3);level.setBlock(soil,dry,3);level.setBlock(soil.above(),Blocks.WHEAT.defaultBlockState(),3);
        dry.randomTick(level,soil,level.getRandom());
        h.assertTrue(level.getBlockState(soil).is(Blocks.FARMLAND),"planted crop preserves dry soil without any pet");h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=5000)
    public void fencedHarvestReplantAndDeliveryPreserveEverySoilBlock(GameTestHelper h) {new WorkerObstacleGameTests().farmerCrossesClosedFenceGateCarpetAndLanternForMultipleCropsAndReturns(h);}
    @GameTest(skyAccess=true,maxTicks=4000)
    public void bentTunnelHarvestAndReturnPreserveSoil(GameTestHelper h) {new WorkerObstacleGameTests().farmerHarvestsReplantsAndDepositsThroughOneBlockWideBentTunnel(h);}
    @GameTest(skyAccess=true,maxTicks=4000)
    public void boneMealGrowthHarvestAndReturnPreserveSoil(GameTestHelper h) {new WorkerObstacleGameTests().farmerGetsBoneMealAcrossWallGrowsCropAndBringsHarvestHome(h);}
}

package com.mayk.sinek;

import net.minecraftforge.gametest.GameTestHolder;

import static com.mayk.sinek.PortTestPlayer.owner;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("pet")
public class EnergyLifecycleGameTests {
    @GameTest(template="pet:empty") public void menuSelectionThenBareHandRightClickBindsAndReassigns(GameTestHelper h) {
        var f=EnergyGameTests.fixture(h,4);EnergySystem.unbind(f.pet());
        var second=f.station().getBlockPos().west(3);h.getLevel().setBlock(second,EnergySystem.STATION.defaultBlockState(),3);
        f.owner().setPos(second.getX()+.5,second.getY()+1,second.getZ()+2);
        h.assertTrue(EnergySystem.action(f.owner(),f.pet().getUUID(),"assign"),"P assignment action accepted");
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(f.owner(),InteractionHand.MAIN_HAND,second,new BlockHitResult(Vec3.atCenterOf(second),Direction.UP,second,false)));
        h.assertTrue(second.equals(f.pet().energy().station),"bare hand right click binds selected pet");
        f.owner().setPos(f.station().getBlockPos().getX()+.5,f.station().getBlockPos().getY()+1,f.station().getBlockPos().getZ()+2);
        EnergySystem.action(f.owner(),f.pet().getUUID(),"assign");
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(f.owner(),InteractionHand.MAIN_HAND,f.station().getBlockPos(),new BlockHitResult(Vec3.atCenterOf(f.station().getBlockPos()),Direction.UP,f.station().getBlockPos(),false)));
        h.assertTrue(f.station().petId.equals(f.pet().getUUID()) && ((EnergyStationBlockEntity)h.getLevel().getBlockEntity(second)).petId==null && f.pet().energy().upgrade==1,"reassignment removes old link and retains upgrade");h.succeed();
    }
    @GameTest(template="pet:empty",timeoutTicks=500) public void energyPetNaturalSpawningRequiresAe2(GameTestHelper h) {
        boolean ae2Loaded=net.minecraftforge.fml.ModList.get().isLoaded("ae2");
        h.assertTrue(PetSpawning.natural(PetKind.ENERGY)==ae2Loaded,"natural Energy Pet spawning follows AE2");
        if(ae2Loaded) PetSpawnGameTests.energyController(h);
        else h.succeed();
    }
    @GameTest(template="pet:empty") public void generatedStructureChestContainsEnergyEggAndOriginalLoot(GameTestHelper h) {
        var table=h.getLevel().getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.ResourceLocation.parse("minecraft:chests/abandoned_mineshaft")));
        var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel()).withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,h.absolutePos(new BlockPos(1,2,1)).getCenter()).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        int eggs=0,normal=0;
        for(int sample=1;sample<=2048;sample++) for(var item:table.getRandomItems(params,sample*341873128712L)) {if(item.is(Sinek.PET_EGGS.get(PetKind.ENERGY))) eggs++;else if(!Sinek.PET_EGGS.values().stream().anyMatch(item::is)) normal+=item.getCount();}
        boolean ae2Loaded=net.minecraftforge.fml.ModList.get().isLoaded("ae2");
        h.assertTrue((eggs>0)==ae2Loaded && normal>0,"energy eggs require AE2 and original structure loot remains");h.succeed();
    }
    @GameTest(template="pet:empty",timeoutTicks=1200) public void hungryPetVisitsBasketAndResumesStationAfterRefill(GameTestHelper h) {
        var level=h.getLevel();
        var station=h.absolutePos(new BlockPos(2,16,2)).offset(16384,0,16384);
        var chunk=new net.minecraft.world.level.ChunkPos(station);
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            level.getChunk(chunk.x+dx,chunk.z+dz);
            level.setChunkForced(chunk.x+dx,chunk.z+dz,true);
        }
        h.addCleanup(success -> {
            for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) level.setChunkForced(chunk.x+dx,chunk.z+dz,false);
        });
        EnergyGameTests.Fixture[] fixture = {null};
        long[] started = {0};
        h.onEachTick(() -> {
            if (fixture[0] == null) {
                if (!level.isPositionEntityTicking(station)) return;
                fixture[0] = setupHungryFlight(h, station);
                started[0] = level.getGameTime();
                return;
            }
            var f = fixture[0];
            if (level.getGameTime() - started[0] == 60) {
                h.assertTrue(f.station().energy == 0, "empty basket and hunger stop all generation");
                WorkChestAccess.at(level, station.south(14)).setItem(0, new ItemStack(Items.APPLE, 64));
            }
        });
        h.succeedWhen(() -> {
            var f = fixture[0];
            h.assertTrue(f != null, "awaiting the isolated fixture");
            h.assertTrue(f.pet().satiety() >= 90 && f.station().energy > 1000,
                "food trip and return to power: " + f.pet().status() + " pos=" + f.pet().position()
                    + " energy=" + f.station().energy + " hunger=" + f.pet().satiety() + " " + PetFlightPath.debug(f.pet()));
            f.pet().discard();
        });
    }

    private static EnergyGameTests.Fixture setupHungryFlight(GameTestHelper h, BlockPos station) {
        var basket=station.south(14);
        for(var pos:BlockPos.betweenClosed(station.offset(-2,-1,-2),basket.offset(2,2,2))) {
            h.getLevel().setBlock(pos,(pos.getY()==basket.getY()-1?Blocks.STONE:Blocks.AIR).defaultBlockState(),2);
        }
        var f=EnergyGameTests.fixtureAt(h,0,station);
        f.pet().setNoAi(false);
        h.getLevel().setBlock(basket,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(h.getLevel(),basket,f.owner().getUUID(),ChestRole.FOOD);f.pet().setFoodBasket(basket);f.pet().satiety(0);
        return f;
    }
    @GameTest(template="pet:empty") public void upgradeEscrowSurvivesPouchAndDropsOnlyOnceOnDeath(GameTestHelper h) {
        var f=EnergyGameTests.fixture(h,5);f.pet().energy().materials.setItem(0,new ItemStack(Items.DIAMOND,2));var bag=new ItemStack(Sinek.PET_POUCH);
        PetPouchItem.capture(f.pet(),f.owner(),bag);var entries=PetPouchData.get(h.getLevel().getServer()).pets(PetPouchItem.bagId(bag));
        h.assertTrue(entries.size()==1 && entries.get(0).getCompound("Entity").getCompound("EnergyPet").getInt("Upgrade")==2,"pouch saves upgrades and escrow");
        h.assertTrue(f.station().generated==0 && f.pet().isRemoved(),"stored pet no longer operates station");
        var tag=entries.get(0).getCompound("Entity");var destination=f.station().getBlockPos().east(300);
        h.assertTrue(PetTransportRules.distant(tag,h.getLevel().dimension().location().toString(),h.getLevel().dimension().location().toString(),destination),"far release clears station assignments");
        var restored=Sinek.PET_TYPES.get(PetKind.ENERGY).create(h.getLevel());restored.readAdditionalSaveData(tag);restored.clearTransportAssignments();
        h.assertTrue(restored.energy().upgrade==2 && restored.energy().materials.countItem(Items.DIAMOND)==2 && restored.energy().station==null,"transport preserves progression and contributions");h.succeed();
    }
}

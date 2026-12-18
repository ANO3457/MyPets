package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Native checks with the installed Industrial Revolution loaded, including real ore loot and cargo. */
public class IndrevCompatibilityGameTests implements FabricGameTest {
    private static final String[] METALS={"lead","silver","tin","tungsten","nikolite"};
    private static Block block(String path) {
        var id=ResourceLocation.fromNamespaceAndPath("indrev",path);
        if(!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalStateException("Real Indrev block missing "+id);
        return BuiltInRegistries.BLOCK.get(id);
    }
    private static Item item(String path) {
        var id=ResourceLocation.fromNamespaceAndPath("indrev",path);
        if(!BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalStateException("Real Indrev item missing "+id);
        return BuiltInRegistries.ITEM.get(id);
    }
    private static BlockPos site(int zone) {return new BlockPos(589824+zone*512,-40,589824);}
    private static void clear(GameTestHelper h,int zone) {
        var site=site(zone);var level=h.getLevel();
        for(var p:BlockPos.betweenClosed(site.offset(-7,-6,-7),site.offset(28,7,7))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
    }
    private static PetEntity pet(GameTestHelper h,PetKind kind,BlockPos home) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
        if(kind==PetKind.ALCHEMIST) WorkChestAccess.reserveOutput(level,home,owner.getUUID());
        else WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.forPet(kind));
        var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);pet.setChest(home);pet.satiety(100);
        pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);return pet;
    }
    private static void chunks(GameTestHelper h,int zone,boolean forced) {
        var c=new ChunkPos(site(zone));for(int x=-1;x<=2;x++) for(int z=-1;z<=1;z++) {
            if(forced) h.getLevel().getChunk(c.x+x,c.z+z);h.getLevel().setChunkForced(c.x+x,c.z+z,forced);
        }
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void tenRealOresKeepLocalSensorForwardSightAndSettings(GameTestHelper h) {
        clear(h,10);var origin=site(10);var level=h.getLevel();var pet=pet(h,PetKind.MINER,origin.south(6));
        pet.setArea(origin.offset(-7,-6,-7),origin.offset(27,7,7));pet.setPos(origin.getX()+.5,origin.getY()+.18,origin.getZ()+.5);pet.setYRot(-90);pet.setNoAi(true);
        for(var metal:METALS) for(var prefix:new String[]{"","deepslate_"}) {
            var ore=block(prefix+metal+"_ore");var key="indrev:"+metal+"_ore";
            h.assertTrue(key.equals(MinerWork.oreKey(ore.defaultBlockState())),"real ore recognized "+prefix+metal);
            for(var direction:Direction.values()) {
                var target=origin.relative(direction,5);var wall=origin.relative(direction,2);
                level.setBlock(target,ore.defaultBlockState(),3);level.setBlock(wall,Blocks.STONE.defaultBlockState(),3);
                var route=MinerWork.sensedOreRoute(pet,level);h.assertTrue(route!=null && route.contains(target),"11 cube "+prefix+metal+" "+direction);
                pet.discover(key);PetPackets.apply(pet,"toggle",key);h.assertTrue(MinerWork.sensedOreRoute(pet,level)==null,"disabled ore ignored");PetPackets.apply(pet,"toggle",key);
                level.setBlock(target,Blocks.AIR.defaultBlockState(),3);level.setBlock(wall,Blocks.AIR.defaultBlockState(),3);
            }
            var target=origin.east(24);level.setBlock(target,ore.defaultBlockState(),3);
            h.assertTrue(MinerSight.visibleOres(pet,level).contains(target),"24 block eyes "+prefix+metal);
            pet.setYRot(90);h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"behind ignored");pet.setYRot(-90);
            for(var p:BlockPos.betweenClosed(origin.offset(10,-2,-2),origin.offset(10,3,2))) level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
            h.assertTrue(!MinerSight.visibleOres(pet,level).contains(target),"wall occludes ore");
            for(var p:BlockPos.betweenClosed(origin.offset(10,-2,-2),origin.offset(10,3,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
            level.setBlock(target,Blocks.AIR.defaultBlockState(),3);
        }
        level.setBlock(origin.west(3),Blocks.IRON_ORE.defaultBlockState(),3);level.setBlock(origin.east(5),block("tin_ore").defaultBlockState(),3);
        PetPackets.apply(pet,"priority","indrev:tin_ore");h.assertTrue(MinerWork.sensedOreRoute(pet,level).contains(origin.east(5)),"priority selects tin instead of iron");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void leadMinedAndDelivered(GameTestHelper h) {mine(h,0);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void silverMinedAndDelivered(GameTestHelper h) {mine(h,1);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void distantTinMinedAndDelivered(GameTestHelper h) {mine(h,2);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void tungstenMinedAndDelivered(GameTestHelper h) {mine(h,3);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void nikoliteMinedAndDelivered(GameTestHelper h) {mine(h,4);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void deepslateLeadMinedAndDelivered(GameTestHelper h) {mine(h,5);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void deepslateSilverMinedAndDelivered(GameTestHelper h) {mine(h,6);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void deepslateTinMinedAndDelivered(GameTestHelper h) {mine(h,7);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void deepslateTungstenMinedAndDelivered(GameTestHelper h) {mine(h,8);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000) public void deepslateNikoliteMinedAndDelivered(GameTestHelper h) {mine(h,9);}
    private static void mine(GameTestHelper h,int zone) {
        chunks(h,zone,true);var level=h.getLevel();var origin=site(zone);var target=origin.east(zone==2?20:5);
        var metal=METALS[zone%5];var ore=block((zone>=5?"deepslate_":"")+metal+"_ore");var drop=item(metal.equals("nikolite")?"nikolite_dust":"raw_"+metal);
        var live=new PetEntity[1];int[] yield={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(target)) return;clear(h,zone);
                var pet=pet(h,PetKind.MINER,origin.south(6));pet.setArea(origin.offset(-7,-6,-7),origin.offset(27,7,7));
                pet.setPos(origin.getX()+.5,origin.getY()+.18,origin.getZ()+.5);pet.setYRot(-90);
                level.setBlock(target,ore.defaultBlockState(),3);if(zone!=2) level.setBlock(origin.east(2),Blocks.STONE.defaultBlockState(),3);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];h.assertTrue(pet.isAlive(),"miner survives");
            if(yield[0]==0 && level.getBlockState(target).isAir() && pet.inventory().countItem(drop)>0) {
                yield[0]=pet.inventory().countItem(drop);h.assertTrue(metal.equals("nikolite")?yield[0]>=4 && yield[0]<=5:yield[0]==1,"real novice loot "+metal);
                h.assertTrue(pet.discoveries().containsKey("indrev:"+metal+"_ore"),"discovered");pet.miningTripMode(1);
            }
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && yield[0]>0 && pet.chest().countItem(drop)==yield[0],"real Indrev ore delivered "+metal);
            pet.setWorkEnabled(false);pet.discard();chunks(h,zone,false);h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void courierTransportsRealModItemsWithNamesAndCounts(GameTestHelper h) {
        int zone=11;chunks(h,zone,true);var level=h.getLevel();var home=site(zone);var source=home.east(18);
        var live=new PetEntity[1];var tin=item("raw_tin");var dust=item("nikolite_dust");var upgrade=item("tier_upgrade_mk2");
        h.onEachTick(()-> {
            if(live[0]!=null || !level.isPositionEntityTicking(source)) return;clear(h,zone);
            var pet=pet(h,PetKind.COURIER,home);level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);var input=(Container)level.getBlockEntity(source);
            var named=new ItemStack(tin,13);GT.named(named,net.minecraft.network.chat.Component.literal("Indrev shipment"));
            input.setItem(0,named);input.setItem(1,new ItemStack(dust,17));input.setItem(2,new ItemStack(upgrade,2));
            level.setBlock(home.east(9),block("machine_block").defaultBlockState(),3);
            level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);var roster=PetRosterData.get(level.getServer());roster.track(pet);
            h.assertTrue(roster.selectCourierChest((net.minecraft.server.level.ServerPlayer)pet.getOwner(),pet.getUUID(),source).success(),"source selected");live[0]=pet;
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && pet.chest().countItem(tin)==13 && pet.chest().countItem(dust)==17 && pet.chest().countItem(upgrade)==2,"all three actual Indrev items delivered");
            boolean named=false;for(int i=0;i<pet.chest().getContainerSize();i++) {var stack=pet.chest().getItem(i);if(stack.is(tin) && stack.getHoverName().getString().equals("Indrev shipment")) named=true;}
            h.assertTrue(named && ((Container)level.getBlockEntity(source)).isEmpty() && pet.inventory().isEmpty(),"NBT and counts conserved");
            h.assertTrue(level.getBlockState(home.east(9)).is(block("machine_block")),"machine material obstacle preserved");
            pet.setWorkEnabled(false);pet.discard();chunks(h,zone,false);h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void alchemistProcessesRealIndrevRawMetalAndReturnsBottle(GameTestHelper h) {
        int zone=12;chunks(h,zone,true);var level=h.getLevel();var home=site(zone);var input=home.east(18);var live=new PetEntity[1];
        h.onEachTick(()-> {
            if(live[0]!=null || !level.isPositionEntityTicking(input)) return;clear(h,zone);var pet=pet(h,PetKind.ALCHEMIST,home);
            level.setBlock(input,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,input,pet.getOwnerUUID(),ChestRole.ALCHEMIST);
            WorkChestAccess.at(level,input).setItem(0,new ItemStack(item("raw_silver"),1));pet.setIngredientChest(input);pet.alchemyPoints(159);
            level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && pet.chest().countItem(Items.EXPERIENCE_BOTTLE)==1 && pet.ingredientChest().isEmpty() && pet.inventory().isEmpty(),"real raw silver consumed once and XP bottle delivered");
            pet.setWorkEnabled(false);pet.discard();chunks(h,zone,false);h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3200)
    public void woodcutterStillFinishesFourOverlappingCherryTrees(GameTestHelper h) {new WoodOverlapGameTests().fourCherryTreesWithInterleavedBranchesAreFinished(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=3200)
    public void farmerStillHarvestsReplantsAndPreservesFencedSoil(GameTestHelper h) {new FarmerSoilGameTests().fencedHarvestReplantAndDeliveryPreserveEverySoilBlock(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1600)
    public void caretakerStillBreedsBothSpeciesInSeparatePens(GameTestHelper h) {new CaretakerBatchGameTests().fourNearbySheepAndFourFarCowsBothBreedThroughNativeFencedFlight(h);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2400)
    public void keeperStillTravelsMixedObstaclesEatsAndReturns(GameTestHelper h) {new KeeperMixedObstacleGameTests().keeperCrossesMixedObstaclesEatsAndReturnsWithoutPlayer(h);}
}

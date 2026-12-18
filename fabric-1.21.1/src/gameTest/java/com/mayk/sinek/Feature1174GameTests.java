package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

public class Feature1174GameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=850)
    public void fiveWorkerJobsContinueFarFromOwnerWithoutVanillaForceload(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        var kinds=java.util.List.of(PetKind.FARMER,PetKind.WOODCUTTER,PetKind.MINER,PetKind.CARETAKER,PetKind.COURIER);
        var ids=new java.util.ArrayList<java.util.UUID>();var homes=new java.util.ArrayList<BlockPos>();var prepared=new java.util.ArrayList<PetEntity>();boolean[] started={false};int[] startedAge={0};
        for(int index=0;index<kinds.size();index++) {
            var kind=kinds.get(index);var home=h.absolutePos(new BlockPos(2,16,2)).offset(65536+index*512,0,65536);homes.add(home);
            for(var p:BlockPos.betweenClosed(home.offset(-2,0,-2),home.offset(14,5,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
            for(var p:BlockPos.betweenClosed(home.offset(-2,-1,-2),home.offset(14,-1,2))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
            level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.forPet(kind));
            var worker=Sinek.PET_TYPES.get(kind).create(level);worker.tame(owner);worker.setFollowing(false);worker.setChest(home);
            level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(home),3,1800+index);
            worker.setArea(home.offset(-2,0,-2),home.offset(14,5,2));worker.setPos(home.getX()+.5,home.getY()+1,home.getZ()+.5);worker.satiety(100);
            if(kind==PetKind.FARMER) {
                var crop=home.east(2);level.setBlock(crop.below(),Blocks.FARMLAND.defaultBlockState(),3);
                level.setBlock(crop,Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE,7),3);worker.setArea(crop,crop);worker.workTarget(crop);
            } else if(kind==PetKind.WOODCUTTER) {
                var tree=home.east(2);level.setBlock(tree.below(),Blocks.DIRT.defaultBlockState(),3);
                for(int y=0;y<3;y++) level.setBlock(tree.above(y),Blocks.OAK_LOG.defaultBlockState(),3);
                level.setBlock(tree.above(3),Blocks.OAK_LEAVES.defaultBlockState(),3);
            } else if(kind==PetKind.MINER || kind==PetKind.CARETAKER) {
                worker.setPos(home.getX()+12.5,home.getY()+.18,home.getZ()+.5);
                worker.inventory().setItem(0,new ItemStack(kind==PetKind.MINER?Items.DIAMOND:Items.LEATHER,7));
                if(kind==PetKind.MINER) {worker.miningTripMode(1);worker.miningTripCursor(-1);}
            } else {
                var source=home.east(10);level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);
                WorkChestAccess.mark(level,source,owner.getUUID(),ChestRole.FARMER);
                ((net.minecraft.world.Container)level.getBlockEntity(source)).setItem(0,new ItemStack(Items.GOLD_INGOT,64));
            }
            prepared.add(worker);ids.add(worker.getUUID());
        }
        boolean[] courierSelected={false};
        h.onEachTick(()-> {
            if(!started[0]) {
                for(int i=0;i<homes.size();i++) level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(homes.get(i)),3,1800+i);
                if(homes.stream().anyMatch(home->!level.isPositionEntityTicking(home)) || prepared.stream().anyMatch(worker->!level.isPositionEntityTicking(worker.blockPosition()))) return;
                for(int i=0;i<prepared.size();i++) {
                    var worker=prepared.get(i);level.addFreshEntity(worker);worker.setWorkEnabled(true);PetWorkChunks.track(worker);PetRosterData.get(level.getServer()).track(worker);
                }
                started[0]=true;
            }
            if(++startedAge[0]<=40) for(int i=0;i<homes.size();i++) {
                if(startedAge[0]<40) level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(homes.get(i)),3,1800+i);
                else level.getChunkSource().removeRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new ChunkPos(homes.get(i)),3,1800+i);
            }
            if(courierSelected[0]) return;
            var courier=PetRosterData.findLoaded(level.getServer(),ids.get(4));
            if(courier==null || !level.isPositionEntityTicking(courier.blockPosition())) return;
            var result=PetRosterData.get(level.getServer()).selectCourierChest(owner,courier.getUUID(),homes.get(4).east(10));
            h.assertTrue(result.success(),"remote source selected explicitly: "+result.message());courierSelected[0]=true;
        });
        h.succeedWhen(()-> {
            h.assertTrue(started[0],"all fixture chunks finish loading before workers are spawned");
            h.assertTrue(startedAge[0]>=60,"temporary fixture tickets have expired; only production work tickets remain");
            var expected=java.util.List.of(Items.CARROT,Items.OAK_LOG,Items.DIAMOND,Items.LEATHER,Items.GOLD_INGOT);
            for(int index=0;index<kinds.size();index++) {
                var worker=PetRosterData.findLoaded(level.getServer(),ids.get(index));
                var original=prepared.get(index);
                h.assertTrue(worker!=null,"remote worker remains present: "+kinds.get(index)+" original="+original.position()+" health="+original.getHealth()+" removal="+original.getRemovalReason()+" status="+original.status()+" remembered="+PetWorkChunks.get(level).remembers(ids.get(index))+" tickets="+PetWorkChunks.get(level).centerCount(ids.get(index)));
                var stock=worker.chest();int count=stock==null?0:stock.countItem(expected.get(index));
                h.assertTrue(count>0,"remote job really produces/delivers items without a nearby player: "+kinds.get(index)+" "+worker.status()+" "+worker.position());
                h.assertTrue(worker.distanceToSqr(owner)>512*512 && level.isPositionEntityTicking(worker.blockPosition()),"normal remote entity ticking: "+kinds.get(index));
                h.assertTrue(!level.getForcedChunks().contains(new ChunkPos(homes.get(index)).toLong()),"job works without permanent vanilla forceload: "+kinds.get(index));
            }
            for(var id:ids) {var worker=PetRosterData.findLoaded(level.getServer(),id);worker.setWorkEnabled(false);worker.discard();}
            h.succeed();
        });
    }
    private static BlockPos site(GameTestHelper h,int zone) {
        var pos=h.absolutePos(new BlockPos(2,16,2)).offset(49152+zone*512,0,49152);
        for(var p:BlockPos.betweenClosed(pos.offset(-7,-6,-7),pos.offset(28,7,7))) h.getLevel().setBlock(p,Blocks.AIR.defaultBlockState(),2);
        return pos;
    }
    private static PetEntity pet(GameTestHelper h,PetKind kind,BlockPos home,int xp) {
        var owner=h.makeMockServerPlayerInLevel();var level=h.getLevel();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.forPet(kind));
        var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);pet.setWorkEnabled(false);
        pet.setChest(home);pet.setArea(home.offset(-7,-6,-7),home.offset(28,7,7));pet.setPos(home.getX()+.5,home.getY()+.18,home.getZ()+.5);
        var data=new CompoundTag();pet.addAdditionalSaveData(data);data.getCompound("Experience").putInt("WorkExperience",xp);pet.readAdditionalSaveData(data);
        return pet;
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void forwardEyesReach24BlocksButRejectBehindOccludedAndDisabledOre(GameTestHelper h) {
        var home=site(h,0);var level=h.getLevel();var miner=pet(h,PetKind.MINER,home.south(6),0);
        miner.setPos(home.getX()+.5,home.getY()+.18,home.getZ()+.5);miner.setYRot(-90);miner.setXRot(0);
        var far=home.east(24);level.setBlock(far,Blocks.IRON_ORE.defaultBlockState(),3);
        h.assertTrue(MinerSight.visibleOres(miner,level).contains(far),"exposed iron at the 24-block forward boundary is seen");
        miner.setYRot(90);h.assertTrue(!MinerSight.visibleOres(miner,level).contains(far),"eyes do not scan behind the pet");miner.setYRot(-90);
        miner.disabled().add("iron");h.assertTrue(!MinerSight.visibleOres(miner,level).contains(far),"disabled iron is ignored by eyes");miner.disabled().clear();
        for(var p:BlockPos.betweenClosed(home.offset(10,-2,-2),home.offset(10,3,2))) level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
        h.assertTrue(!MinerSight.visibleOres(miner,level).contains(far),"opaque blocks prevent remote wall vision");
        for(var p:BlockPos.betweenClosed(home.offset(10,-2,-2),home.offset(10,3,2))) level.setBlock(p,Blocks.AIR.defaultBlockState(),3);
        level.setBlock(far,Blocks.AIR.defaultBlockState(),3);var beyond=home.east(25);level.setBlock(beyond,Blocks.IRON_ORE.defaultBlockState(),3);
        h.assertTrue(!MinerSight.visibleOres(miner,level).contains(beyond),"eyes do not extend past 24 blocks");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void local11CubeStillFindsHiddenOreInAllSixDirections(GameTestHelper h) {
        var home=site(h,1);var level=h.getLevel();var miner=pet(h,PetKind.MINER,home.south(6),0);
        miner.setArea(home.offset(-7,-6,-7),home.offset(28,7,7));
        miner.setPos(home.getX()+.5,home.getY()+.18,home.getZ()+.5);
        for(Direction direction:Direction.values()) {
            var ore=home.relative(direction,5);var obstruction=home.relative(direction,2);
            level.setBlock(ore,Blocks.IRON_ORE.defaultBlockState(),3);level.setBlock(obstruction,Blocks.STONE.defaultBlockState(),3);
            var route=MinerWork.sensedOreRoute(miner,level);
            h.assertTrue(route!=null && route.contains(ore),"existing local sensor retains +/-5 blocks through terrain in direction "+direction);
            level.setBlock(ore,Blocks.AIR.defaultBlockState(),3);level.setBlock(obstruction,Blocks.AIR.defaultBlockState(),3);
        }
        level.setBlock(home.east(6),Blocks.IRON_ORE.defaultBlockState(),3);
        h.assertTrue(MinerWork.sensedOreRoute(miner,level)==null,"local detection bounds remain exactly 11x11x11");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=650)
    public void actualMinerFliesToExposedFarIronWithoutLosingLocalBehaviour(GameTestHelper h) {
        var home=site(h,2);var level=h.getLevel();var chunk=new ChunkPos(home);
        for(int x=-2;x<=2;x++) for(int z=-1;z<=1;z++) {level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        var live=new PetEntity[1];var ore=home.east(20);
        h.onEachTick(()-> {
            if(live[0]!=null || !level.isPositionEntityTicking(ore)) return;
            var miner=pet(h,PetKind.MINER,home.south(6),0);miner.setPos(home.getX()+.5,home.getY()+.18,home.getZ()+.5);miner.setYRot(-90);
            miner.setNoAi(false);miner.satiety(100);level.setBlock(ore,Blocks.IRON_ORE.defaultBlockState(),3);
            level.addFreshEntity(miner);miner.setWorkEnabled(true);PetWorkChunks.track(miner);live[0]=miner;
        });
        h.succeedWhen(()-> {
            var miner=live[0];h.assertTrue(miner!=null,"waiting for entity ticking");
            h.assertTrue(level.getBlockState(ore).isAir() && miner.inventory().countItem(Items.RAW_IRON)+miner.chest().countItem(Items.RAW_IRON)>0,
                "actual movement reaches, breaks and collects forward ore 20 blocks away: "+miner.position()+" "+miner.status());
            miner.setWorkEnabled(false);miner.discard();
            for(int x=-2;x<=2;x++) for(int z=-1;z<=1;z++) level.setChunkForced(chunk.x+x,chunk.z+z,false);h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void woodSpacingAllowsFiveBlocksAndRejectsFour(GameTestHelper h) {
        var home=site(h,3);var level=h.getLevel();var wood=pet(h,PetKind.WOODCUTTER,home.south(6),600);
        level.setBlock(home,Blocks.OAK_SAPLING.defaultBlockState(),3);
        h.assertTrue(!WoodReplanting.spaced(wood,level,home.east(4)),"four-block spacing rejected");
        h.assertTrue(WoodReplanting.spaced(wood,level,home.east(5)),"five-block spacing accepted");
        level.setBlock(home,Blocks.OAK_LOG.defaultBlockState(),3);
        h.assertTrue(!WoodReplanting.spaced(wood,level,home.east(4)),"existing tree trunk also reserves planting space");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void fallenAppleAndSeedStockRespectGroundHeightAndOneStackLimit(GameTestHelper h) {
        var home=site(h,4);var level=h.getLevel();boolean[] ran={false};var live=new PetEntity[1];var excess=new ItemEntity[1];
        h.onEachTick(()-> {
            if(ran[0]) {
                var wood=live[0];PetWork.depositWithAnimation(wood,level,wood.chest());
                if(wood.chest().countItem(Items.OAK_SAPLING)!=64) return;
                h.assertTrue(!WoodStock.collect(wood,level) && excess[0].getItem().getCount()==6,"full species stock never consumes excess ground seeds");
                PetWork.closeChest(wood);h.succeed();return;
            }
            if(!level.areEntitiesLoaded(new ChunkPos(home).toLong())) return;ran[0]=true;
            var wood=pet(h,PetKind.WOODCUTTER,home,600);wood.setArea(home,home.east(10));wood.chest().setItem(0,new ItemStack(Items.OAK_SAPLING,60));
            wood.setPos(home.getX()+3.5,home.getY()+1,home.getZ()+.5);
            var apple=new ItemEntity(level,wood.getX(),home.getY()+1.1,wood.getZ(),new ItemStack(Items.APPLE,3));apple.setNoPickUpDelay();level.addFreshEntity(apple);
            PetWork.tick(wood);h.assertTrue(apple.isRemoved() && wood.inventory().countItem(Items.APPLE)==3,"fallen apples above the selected soil height are collected before planting");
            var seeds=new ItemEntity(level,wood.getX(),home.getY()+1.1,wood.getZ(),new ItemStack(Items.OAK_SAPLING,10));seeds.setNoPickUpDelay();level.addFreshEntity(seeds);
            h.assertTrue(WoodStock.collect(wood,level),"seed stock collected");
            h.assertTrue(wood.inventory().countItem(Items.OAK_SAPLING)==4 && seeds.getItem().getCount()==6,"chest plus carried seeds stop at exactly 64 and excess remains on ground");
            live[0]=wood;excess[0]=seeds;PetWork.depositWithAnimation(wood,level,wood.chest());
        });
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void farmerDiscoversAndPrioritizesAreaPlantsBeforeSpendingBoneMeal(GameTestHelper h) {
        var home=site(h,5);var level=h.getLevel();var farmer=pet(h,PetKind.FARMER,home,0);
        var carrots=home.east(3);var wheat=carrots.south();
        for(var pos:java.util.List.of(carrots,wheat)) level.setBlock(pos.below(),Blocks.FARMLAND.defaultBlockState(),3);
        level.setBlock(carrots,Blocks.CARROTS.defaultBlockState(),3);level.setBlock(wheat,Blocks.WHEAT.defaultBlockState(),3);
        farmer.setArea(carrots,wheat);FarmerSettings.scan(farmer,level);
        h.assertTrue(farmer.discoveries().containsKey("carrots") && farmer.discoveries().containsKey("wheat"),"immature area plants are discovered before harvest");
        PetPackets.apply(farmer,"priority","carrots");
        h.assertTrue(farmer.priority().equals("carrots") && farmer.crop().equals("auto"),"priority chooses a preferred crop while other crops remain available");
        farmer.inventory().setItem(0,new ItemStack(Items.BONE_MEAL,4));farmer.setPos(carrots.getX()+.5,carrots.getY()+.5,carrots.getZ()+.5);farmer.workTarget(wheat);
        PetWork.tick(farmer);
        h.assertTrue(level.getBlockState(carrots).getValue(CropBlock.AGE)>0 && level.getBlockState(wheat).getValue(CropBlock.AGE)==0,"preferred crop gets bone meal before an existing nonpriority target");
        h.assertTrue(farmer.inventory().countItem(Items.BONE_MEAL)==3,"priority fertilization consumes exactly one bone meal");h.succeed();
    }
}

package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.AABB;

public class BalanceGameTests implements FabricGameTest {
    private static BlockPos pos(GameTestHelper h,int x,int y,int z) {return h.absolutePos(new BlockPos(x,y,z));}
    private static PetEntity pet(GameTestHelper h,PetKind kind,BlockPos home) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
        h.assertTrue(WorkChestAccess.mark(level,home,owner.getUUID(),kind==PetKind.ALCHEMIST?ChestRole.ALCHEMIST_OUTPUT:ChestRole.forPet(kind)),"assigned fixture chest");
        var pet=Sinek.PET_TYPES.get(kind).create(level);pet.setTame(true,true);pet.setOwnerUUID(owner.getUUID());pet.setNoAi(true);pet.setFollowing(false);pet.setWorkEnabled(false);
        pet.setChest(home);pet.setArea(pos(h,0,1,0),pos(h,7,5,7));pet.setPos(home.getX()+.5,home.getY()+1,home.getZ()+.5);level.addFreshEntity(pet);return pet;
    }
    private static void xp(PetEntity pet,int amount) {var tag=new CompoundTag();pet.addAdditionalSaveData(tag);tag.getCompound("Experience").putInt("WorkExperience",amount);pet.readAdditionalSaveData(tag);}
    private static ItemEntity drop(GameTestHelper h,BlockPos pos,ItemStack stack) {
        var item=new ItemEntity(h.getLevel(),pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,stack);item.setNoGravity(true);item.setNoPickUpDelay();h.getLevel().addFreshEntity(item);return item;
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void professionThresholdsAndLegacyMigrationPreserveUnlockedTiers(GameTestHelper h) {
        for(var kind:PetKind.values()) {
            var pet=Sinek.PET_TYPES.get(kind).create(h.getLevel());
            for(int legacy:new int[]{0,79,80,249,250,599,600,610}) {
                var data=new CompoundTag();pet.addAdditionalSaveData(data);data.getCompound("Experience").remove("MasteryFormat");data.getCompound("Experience").putInt("WorkExperience",legacy);pet.readAdditionalSaveData(data);
                int expected=legacy>=600?3:legacy>=250?2:legacy>=80?1:0;
                h.assertTrue(pet.workLevel()==expected,"old tier preserved: "+kind+" "+legacy);
                var saved=new CompoundTag();pet.addAdditionalSaveData(saved);pet.readAdditionalSaveData(saved);var again=new CompoundTag();pet.addAdditionalSaveData(again);
                h.assertTrue(saved.getCompound("Experience").getInt("WorkExperience")==again.getCompound("Experience").getInt("WorkExperience"),"migration runs once");
            }
            xp(pet,600);h.assertTrue(pet.workLevel()==(kind==PetKind.MINER || PetMastery.slower(kind)?1:kind==PetKind.ALCHEMIST?2:3),"profession-specific thresholds: "+kind);
            if(PetMastery.slower(kind)) {xp(pet,1799);h.assertTrue(pet.workLevel()==2,"third tier requires full threshold");pet.rewardWork("balance",1);h.assertTrue(pet.workLevel()==3,"earned work unlocks third tier at 1800");}
        }h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void allJobChestTiersGrowAndPersistLastSlotsAndRejectNovices(GameTestHelper h) {
        int index=0;
        for(var kind:PetKind.values()) {
            if(ChestRole.forPet(kind)==null) continue;
            var home=pos(h,1,2,1).east(index++*4);var pet=pet(h,kind,home);var chest=(WorkChestBlockEntity)h.getLevel().getBlockEntity(home);
            chest.setItem(0,new ItemStack(Items.APPLE,7));
            for(int tier=1;tier<=3;tier++) {
                xp(pet,PetMastery.migrateExperience(kind,new int[]{0,80,250,600}[tier]));ChestMastery.sync(pet);
                int expected=kind==PetKind.COPIER?new int[]{27,54,108,162}[tier]:kind==PetKind.COURIER?54*(tier+1):27+9*tier;
                h.assertTrue(chest.getContainerSize()==expected && chest.countItem(Items.APPLE)==7,"tier grows without losing contents: "+kind);
                h.assertTrue(chest.getDisplayName().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents title && title.getKey().startsWith("ui.pet.kademe_") && title.getArgs().length>0 && String.valueOf(title.getArgs()[0]).equals(String.valueOf(tier)),"display title carries tier in every language: "+chest.getDisplayName().getString());
                var visual=new WorkChestBlockEntity(home,chest.getBlockState());visual.loadWithComponents(chest.getUpdatePacket().getTag(),h.getLevel().registryAccess());
                h.assertTrue(visual.tier()==tier && visual.getContainerSize()==expected && visual.countItem(Items.APPLE)==7,"client update carries visual mastery tier and expanded contents: "+kind);
            }
            chest.setItem(chest.getContainerSize()-1,new ItemStack(Items.DIAMOND,13));var saved=chest.saveWithoutMetadata(h.getLevel().registryAccess());chest.clearContent();chest.loadWithComponents(saved,h.getLevel().registryAccess());
            h.assertTrue(chest.tier()==3 && chest.countItem(Items.DIAMOND)==13,"last expanded slot survives native NBT");
            var storage=net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.find(h.getLevel(),home,net.minecraft.core.Direction.DOWN);
            var variant=net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.DIAMOND);
            try(var transaction=net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {h.assertTrue(storage.extract(variant,2,transaction)==2,"automation sees last upgraded slot");}
            h.assertTrue(chest.countItem(Items.DIAMOND)==13,"aborted automation restores upgraded storage");
            if(kind==PetKind.COURIER) {var page=new DepotPageContainer(chest);page.page(3);h.assertTrue(page.pages()==4 && page.getItem(53).getCount()==13,"fourth depot page references real final slot");}
            var novice=Sinek.PET_TYPES.get(kind).create(h.getLevel());novice.setTame(true,true);novice.setOwnerUUID(pet.getOwnerUUID());novice.setChest(home);
            h.assertTrue(novice.chestPos()==null && pet.chestPos().equals(home) && chest.countItem(Items.DIAMOND)==13,"novice cannot rebind higher tier chest or change its items");
            ChestLifecycle.detach(h.getLevel().getServer(),pet.getUUID());pet.applyChestAssignments(null,null);pet.discard();
            h.assertTrue(h.getLevel().getBlockState(home).is(Blocks.CHEST),"role returns to survival chest on detach");
        }h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void minerAndAlchemistNewThresholdsAndVersionTwoSaves(GameTestHelper h) {
        for(var kind:new PetKind[]{PetKind.MINER,PetKind.ALCHEMIST}) {
            var pet=Sinek.PET_TYPES.get(kind).create(h.getLevel());
            int[] thresholds=kind==PetKind.MINER?new int[]{400,1250,3000}:new int[]{160,500,1200};
            for(int tier=0;tier<3;tier++) {
                xp(pet,thresholds[tier]-1);h.assertTrue(pet.workLevel()==tier,"tier stays locked immediately below threshold");
                pet.rewardWork("threshold",1);h.assertTrue(pet.workLevel()==tier+1,"real work reward unlocks new threshold");
            }
            for(int old:new int[]{79,80,249,250,599,600,610}) {
                var tag=new CompoundTag();pet.addAdditionalSaveData(tag);
                tag.getCompound("Experience").putInt("MasteryFormat",2);tag.getCompound("Experience").putInt("WorkExperience",old);
                pet.readAdditionalSaveData(tag);
                h.assertTrue(pet.workLevel()==(old>=600?3:old>=250?2:old>=80?1:0),"1.17.7 earned mastery preserved");
                var saved=new CompoundTag();pet.addAdditionalSaveData(saved);pet.readAdditionalSaveData(saved);
                h.assertTrue(saved.getCompound("Experience").getInt("MasteryFormat")==3 && pet.workExperience()==old*PetMastery.experienceMultiplier(kind),"scaled saved XP is migrated only once");
            }
        }h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=160)
    public void tierThreeDoubleBreakRestoresSurvivorAndConservesOverflow(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();BlockPos left=pos(h,2,2,2).east(14000),right=left.east();level.getChunk(left);level.getChunk(right);
        boolean[] ran={false};h.onEachTick(()-> {
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new net.minecraft.world.level.ChunkPos(left),3,owner.getId());
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.POST_TELEPORT,new net.minecraft.world.level.ChunkPos(right),3,owner.getId());
        if(ran[0] || !level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(left).toLong()) || !level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(right).toLong())) return;
        ran[0]=true;
        var facing=net.minecraft.core.Direction.NORTH;
        level.setBlock(left,Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING,facing).setValue(net.minecraft.world.level.block.ChestBlock.TYPE,net.minecraft.world.level.block.state.properties.ChestType.LEFT),2);
        level.setBlock(right,Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING,facing).setValue(net.minecraft.world.level.block.ChestBlock.TYPE,net.minecraft.world.level.block.state.properties.ChestType.RIGHT),2);
        h.assertTrue(WorkChestAccess.mark(level,left,owner.getUUID(),ChestRole.WOODCUTTER),"double role assigned");
        var wood=Sinek.PET_TYPES.get(PetKind.WOODCUTTER).create(level);wood.setTame(true,true);wood.setOwnerUUID(owner.getUUID());wood.setNoAi(true);wood.setWorkEnabled(false);xp(wood,600);wood.setChest(left);wood.setPos(left.getX(),left.getY()+2,left.getZ());level.addFreshEntity(wood);ChestMastery.sync(wood);
        var first=(WorkChestBlockEntity)level.getBlockEntity(left);var other=(WorkChestBlockEntity)level.getBlockEntity(right);
        h.assertTrue(first.getContainerSize()==54 && other.getContainerSize()==54,"both halves upgrade");first.setItem(53,new ItemStack(Items.GOLD_INGOT,3));other.setItem(53,new ItemStack(Items.DIAMOND,5));other.setItem(0,new ItemStack(Items.APPLE,7));
        level.destroyBlock(left,true);h.assertTrue(wood.chestPos()==null && level.getBlockState(right).is(Blocks.CHEST),"breaking either half detaches pet and restores survivor");
        var drops=level.getEntitiesOfClass(ItemEntity.class,new AABB(left).inflate(5));
        h.assertTrue(drops.stream().filter(e->e.getItem().is(Items.CHEST)).mapToInt(e->e.getItem().getCount()).sum()==1,"one normal chest item drops");
        h.assertTrue(drops.stream().filter(e->e.getItem().is(Items.DIAMOND)).mapToInt(e->e.getItem().getCount()).sum()==5 && drops.stream().filter(e->e.getItem().is(Items.GOLD_INGOT)).mapToInt(e->e.getItem().getCount()).sum()==3,"both halves expanded overflow conserved once");
        h.assertTrue(((net.minecraft.world.Container)level.getBlockEntity(right)).countItem(Items.APPLE)==7,"surviving ordinary slots preserved");h.succeed();
        });
        h.runAfterDelay(150,()->{if(!ran[0]) h.fail("fixture not entity loaded: left="+level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(left).toLong())+" right="+level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(right).toLong())+" ticking="+level.isPositionEntityTicking(left));});
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=120)
    public void hungryPetKeepsEatingToFullAndHealingWithoutDoubleMeals(GameTestHelper h) {
        var pet=pet(h,PetKind.FARMER,pos(h,5,2,5));pet.satiety(20);pet.setHealth(5);pet.foodInventory().setItem(0,new ItemStack(Items.APPLE,8));
        h.assertTrue(PetHunger.eat(pet) && pet.satiety()==36 && pet.getHealth()==6,"first food heals one health point");
        h.assertTrue(!PetHunger.eat(pet) && pet.foodInventory().countItem(Items.APPLE)==7,"second call same tick cannot eat twice");
        var saved=new CompoundTag();pet.addAdditionalSaveData(saved);pet.eatingToFull(false);pet.readAdditionalSaveData(saved);h.assertTrue(pet.eatingToFull(),"active full feeding cycle survives reload");pet.nextMealTick(h.getLevel().getGameTime()+20);
        h.onEachTick(()->PetHunger.eat(pet));
        h.runAfterDelay(85,()->{h.assertTrue(pet.satiety()==100 && !pet.eatingToFull() && pet.foodInventory().countItem(Items.APPLE)==3,"five apples reach 100 instead of stopping after first meal");h.assertTrue(pet.getHealth()==10,"every consumed food heals once");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void noviceAvoidsThornsMasterResistsPlantsButNotOtherDamage(GameTestHelper h) {
        var farmer=pet(h,PetKind.FARMER,pos(h,5,2,5));var crop=pos(h,2,2,2);var level=h.getLevel();level.setBlock(crop.below(),Blocks.DIRT.defaultBlockState(),3);
        level.setBlock(crop,Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE,3),3);farmer.setPos(crop.getX()+.5,crop.getY(),crop.getZ()+.5);farmer.workTarget(crop);PetWork.tick(farmer);
        h.assertTrue(farmer.inventory().isEmpty() && level.getBlockState(crop).getValue(net.minecraft.world.level.block.SweetBerryBushBlock.AGE)==3,"novice does not work harmful plant");
        xp(farmer,200);float before=farmer.getHealth();h.assertTrue(!farmer.hurt(level.damageSources().sweetBerryBush(),2) && farmer.getHealth()==before,"tier one thorn damage immune");
        h.assertTrue(!farmer.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON,100),null),"contact poison rejected only beside harmful plant");
        var cause=net.minecraft.world.entity.EntityType.ZOMBIE.create(level);h.assertTrue(farmer.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON,100),cause),"mob poison stays effective");
        h.assertTrue(farmer.hurt(level.damageSources().generic(),2),"ordinary attacks still hurt");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void masterFarmerFertilizesThreeDistinctPlantsInOneRound(GameTestHelper h) {
        var farmer=pet(h,PetKind.FARMER,pos(h,5,2,5));xp(farmer,1800);var first=pos(h,2,2,2);var targets=java.util.List.of(first,first.east(),first.south());
        for(var target:targets) {h.getLevel().setBlock(target.below(),Blocks.FARMLAND.defaultBlockState(),3);h.getLevel().setBlock(target,Blocks.WHEAT.defaultBlockState(),3);}
        farmer.setPos(first.getX()+.5,first.getY()+.5,first.getZ()+.5);farmer.inventory().setItem(0,new ItemStack(Items.BONE_MEAL,6));farmer.workTarget(first);PetWork.tick(farmer);
        for(var target:targets) h.assertTrue(h.getLevel().getBlockState(target).getValue(CropBlock.AGE)>0,"distinct plant grew: "+target);
        h.assertTrue(farmer.inventory().countItem(Items.BONE_MEAL)==3,"exactly three meals used, one per distinct block");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void woodPerSpeciesPlantingAndRosterTogglesPersist(GameTestHelper h) {
        var wood=pet(h,PetKind.WOODCUTTER,pos(h,5,2,5));xp(wood,80);wood.discover("minecraft:oak_log");wood.discover("minecraft:birch_log");var site=pos(h,2,2,2);h.getLevel().setBlock(site.below(),Blocks.DIRT.defaultBlockState(),3);wood.woodPlantingSites().add(site.asLong());wood.setPos(site.getX()+.5,site.getY()+.5,site.getZ()+.5);
        wood.knownSaplings().add("minecraft:oak_sapling");PetPackets.apply(wood,"sapling_type","minecraft:oak_sapling");wood.inventory().setItem(0,new ItemStack(Items.OAK_SAPLING));
        h.assertTrue(!WoodReplanting.tick(wood,h.getLevel()) && h.getLevel().getBlockState(site).isAir(),"disabled species not planted");
        var requester=h.getLevel().players().stream().filter(p->p.getUUID().equals(wood.getOwnerUUID())).findFirst().orElseThrow();var roster=PetRosterData.get(h.getLevel().getServer());roster.track(wood);
        h.assertTrue(roster.setWoodSetting(requester,wood.getUUID(),"sapling_type","minecraft:oak_sapling"),"P uses same per species setting");h.assertTrue(WoodReplanting.tick(wood,h.getLevel()) && h.getLevel().getBlockState(site).is(Blocks.OAK_SAPLING),"P enable applies to actual planting");
        h.assertTrue(roster.setWoodSetting(requester,wood.getUUID(),"saplings","") && !wood.plantSaplings(),"P global toggle synchronizes actual pet");
        var saved=new CompoundTag();wood.addAdditionalSaveData(saved);wood.plantSaplings(true);wood.readAdditionalSaveData(saved);h.assertTrue(!wood.plantSaplings(),"global choice survives save");
        var stranger=h.makeMockServerPlayerInLevel();h.assertTrue(!roster.setWoodSetting(stranger,wood.getUUID(),"saplings",""),"other player cannot change settings");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=60)
    public void woodCutTimingUsesElapsedTicksAcrossAllFourTiers(GameTestHelper h) {
        var pets=new java.util.ArrayList<PetEntity>();var targets=new java.util.ArrayList<BlockPos>();
        for(int tier=0;tier<=3;tier++) {var wood=Sinek.PET_TYPES.get(PetKind.WOODCUTTER).create(h.getLevel());xp(wood,new int[]{0,80,250,600}[tier]);var target=pos(h,2,2,2).east(12000+tier*4);h.getLevel().getChunk(target);h.getLevel().setBlock(target,Blocks.OAK_LOG.defaultBlockState(),3);pets.add(wood);targets.add(target);h.assertTrue(!PetWork.woodCutProgress(wood,h.getLevel(),target),"cut starts incomplete");}
        long start=h.getLevel().getGameTime();boolean[] finished=new boolean[4];
        h.onEachTick(()-> {long elapsed=h.getLevel().getGameTime()-start;for(int tier=0;tier<=3;tier++) {if(finished[tier])continue;boolean done=PetWork.woodCutProgress(pets.get(tier),h.getLevel(),targets.get(tier));h.assertTrue(done==(elapsed>=new int[]{10,8,4,2}[tier]),"actual cut duration tier="+tier+" elapsed="+elapsed);finished[tier]=done;}if(elapsed>=10)h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=60)
    public void masterWoodcutterCollectsTaggedFruitAndOptionalNativeLeaves(GameTestHelper h) {
        var wood=pet(h,PetKind.WOODCUTTER,pos(h,5,2,5));var site=pos(h,2,2,2);wood.setPos(site.getX()+.5,site.getY()+.5,site.getZ()+.5);var fruit=drop(h,site,new ItemStack(CompatibilityFixtures.MOD_FRUIT,3));
        h.assertTrue(!WoodMastery.tick(wood,h.getLevel()) && !fruit.isRemoved(),"lower tier leaves fallen fruit alone");xp(wood,600);h.assertTrue(WoodMastery.tick(wood,h.getLevel()) && fruit.isRemoved() && wood.inventory().countItem(CompatibilityFixtures.MOD_FRUIT)==3,"tagged mod fruit collected once");
        var leaf=site.east();var placed=site.south();h.getLevel().setBlock(placed,Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true),2);wood.woodLeaves().add(placed.asLong());h.getLevel().setBlock(leaf,Blocks.OAK_LEAVES.defaultBlockState(),2);wood.woodLeaves().add(leaf.asLong());h.assertTrue(!WoodMastery.tick(wood,h.getLevel()),"optional leaf gathering starts disabled");PetPackets.apply(wood,"leaves","");
        h.onEachTick(()->WoodMastery.tick(wood,h.getLevel()));h.succeedWhen(()->{h.assertTrue(h.getLevel().getBlockState(leaf).isAir() && wood.inventory().countItem(Items.OAK_LEAVES)==1,"native shears produce one leaf block");h.assertTrue(h.getLevel().getBlockState(placed).is(Blocks.OAK_LEAVES),"player placed leaves protected");});
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void caretakerEggToggleRespectsTierAreaAndItemCount(GameTestHelper h) {
        // Wait for this isolated chunk's entity index; neighbouring barns must not affect pickup rays.
        var origin=pos(h,0,0,0).east(24000);var site=origin.offset(2,2,2);
        var chunk=new net.minecraft.world.level.ChunkPos(origin);for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){h.getLevel().getChunk(chunk.x+x,chunk.z+z);h.getLevel().setChunkForced(chunk.x+x,chunk.z+z,true);}
        h.runAfterDelay(45,()-> {
        var care=pet(h,PetKind.CARETAKER,origin.offset(5,2,5));care.setArea(origin.offset(0,1,0),origin.offset(7,5,7));care.setPos(site.getX()+.5,site.getY()+.5,site.getZ()+.5);
        var egg=drop(h,site,new ItemStack(Items.EGG,4));var outside=drop(h,origin.offset(15,2,2),new ItemStack(Items.EGG,3));
        xp(care,80);PetPackets.apply(care,"eggs","");h.assertTrue(!care.collectEggs(),"tier one cannot enable eggs");xp(care,250);NewPetWork.tick(care,h.getLevel());h.assertTrue(!egg.isRemoved(),"tier two option off preserves eggs");PetPackets.apply(care,"eggs","");NewPetWork.tick(care,h.getLevel());
        h.assertTrue(egg.isRemoved() && care.inventory().countItem(Items.EGG)==4 && !outside.isRemoved(),"selected area eggs picked once, outside ignored");var saved=new CompoundTag();care.addAdditionalSaveData(saved);care.collectEggs(false);care.readAdditionalSaveData(saved);h.assertTrue(care.collectEggs(),"egg toggle persists");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1000)
    public void naturalistAnimalsCoexistWithPetSpawnCooldown(GameTestHelper h) {
        var level=h.getLevel();var site=pos(h,2,2,2).east(8192);level.getChunk(site);level.setChunkForced(site.getX()>>4,site.getZ()>>4,true);
        var animals=new java.util.ArrayList<net.minecraft.world.entity.Entity>();boolean[] ready={false},started={false};long[] born={0};
        h.runAfterDelay(680,()->h.assertTrue(started[0],"actual spawn should succeed before cooldown observation: biome="+level.getBiome(site).unwrapKey()+" light="+level.getRawBrightness(site,0)+" indexed="+level.areEntitiesLoaded(new net.minecraft.world.level.ChunkPos(site).toLong())+" cooldown="+PetSpawning.cooldownAllows(level,site)+" population="+PetSpawning.populationAllows(level,site)+" floor="+level.getBlockState(site.below())+" body="+level.getBlockState(site)));
        h.onEachTick(()->{
            if(!ready[0]) return;
            if(!started[0]) {
                if(!PetSpawning.trySpawnAt(level,site,net.minecraft.util.RandomSource.create(42))) return;
                started[0]=true;born[0]=level.getGameTime();
                h.assertTrue(!PetSpawning.trySpawnAt(level,site.east(),net.minecraft.util.RandomSource.create(43)) && !PetSpawning.cooldownAllows(level,site),"consecutive burst blocked");
                h.assertTrue(PetSpawning.cooldownAllows(level,site.east(257)),"independent region not suppressed");
            }
            if(level.getGameTime()-born[0]>=601) {
                h.assertTrue(PetSpawning.cooldownAllows(level,site),"cooldown expires after real world ticks");h.assertTrue(animals.stream().allMatch(net.minecraft.world.entity.Entity::isAlive),"Naturalist animals remain alive");
                level.setChunkForced(site.getX()>>4,site.getZ()>>4,false);h.succeed();
            }
        });
        h.runAfterDelay(40,()->{
            level.setBlock(site.below(),Blocks.STONE.defaultBlockState(),3);level.setBlock(site,Blocks.AIR.defaultBlockState(),3);level.setBlock(site.above(),Blocks.AIR.defaultBlockState(),3);
            if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("naturalist")) {
                var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("naturalist","deer"));
                h.assertTrue(type!=net.minecraft.world.entity.EntityType.PIG,"actual Naturalist deer registered");
                for(int i=0;i<12;i++) {var animal=(net.minecraft.world.entity.Mob)type.create(level);animal.setNoAi(true);animal.setPersistenceRequired();animal.setPos(site.getX()+4,site.getY(),site.getZ()+4);level.addFreshEntity(animal);animals.add(animal);}
            }
            ready[0]=true;
        });
    }
}

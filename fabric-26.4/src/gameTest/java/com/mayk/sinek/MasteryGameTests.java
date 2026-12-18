package com.mayk.sinek;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

public class MasteryGameTests {
    @GameTest(skyAccess=true,maxTicks=100)
    public void seedsAlwaysWorthLessThanTheirHarvestAcrossAllTiers(GameTestHelper h) {
        var pairs=java.util.List.of(new net.minecraft.world.item.Item[]{Items.WHEAT_SEEDS,Items.WHEAT},
            new net.minecraft.world.item.Item[]{Items.BEETROOT_SEEDS,Items.BEETROOT},
            new net.minecraft.world.item.Item[]{Items.PUMPKIN_SEEDS,Items.PUMPKIN},
            new net.minecraft.world.item.Item[]{Items.MELON_SEEDS,Items.MELON},
            new net.minecraft.world.item.Item[]{Items.TORCHFLOWER_SEEDS,Items.TORCHFLOWER},
            new net.minecraft.world.item.Item[]{Items.PITCHER_POD,Items.PITCHER_PLANT});
        int[] seed={2,3,4,5},produce={3,5,8,10};
        for(var pair:pairs) for(int tier=0;tier<4;tier++) {
            h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(pair[0]),tier)==seed[tier],"lower seed reward: "+pair[0]);
            h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(pair[1]),tier)==produce[tier],"higher harvest reward: "+pair[1]);
        }
        for(var item:java.util.List.of(Items.CARROT,Items.POTATO,Items.SWEET_BERRIES,Items.GLOW_BERRIES,Items.COCOA_BEANS,Items.SUGAR_CANE,Items.NETHER_WART))
            for(int tier=0;tier<4;tier++) h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(item),tier)==produce[tier],"self-planting product is not demoted to seed: "+item);
        h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void realModSeedProducePairsUseTheSameAlchemyBalance(GameTestHelper h) {
        var pairs=new java.util.ArrayList<String[]>();
        if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("farmersdelight")) {
            pairs.add(new String[]{"farmersdelight:cabbage_seeds","farmersdelight:cabbage"});
            pairs.add(new String[]{"farmersdelight:tomato_seeds","farmersdelight:tomato"});
            var rice=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse("farmersdelight:rice"));
            h.assertTrue(rice!=Items.AIR,"real rice exists");
            int[] values={3,5,8,10};
            for(int tier=0;tier<4;tier++) h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(rice),tier)==values[tier],"rice is a harvest even though also tagged as seeds");
        }
        if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vinery")) {
            pairs.add(new String[]{"vinery:red_grape_seeds","vinery:red_grape"});pairs.add(new String[]{"vinery:white_grape_seeds","vinery:white_grape"});
            for(String biome:new String[]{"taiga","savanna","jungle"}) for(String color:new String[]{"red","white"})
                pairs.add(new String[]{"vinery:"+biome+"_grape_seeds_"+color,"vinery:"+biome+"_grapes_"+color});
        }
        int[] seedValues={2,3,4,5},produceValues={3,5,8,10};
        for(var pair:pairs) {
            var seed=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(pair[0]));
            var produce=net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(pair[1]));
            h.assertTrue(seed!=Items.AIR && produce!=Items.AIR,"real seed/product pair exists: "+java.util.Arrays.toString(pair));
            for(int tier=0;tier<4;tier++) {
                h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(seed),tier)==seedValues[tier],"real mod seed lower: "+pair[0]);
                h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(produce),tier)==produceValues[tier],"real mod product higher: "+pair[1]);
            }
        }
        h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void alchemyItemGroupsMatchPromisedPointsAcrossMasteryTiers(GameTestHelper h) {
        int[][] common={{2,3,4,5},{3,5,8,10},{5,10,15,20}};
        for(int tier=0;tier<4;tier++) {
            for(var item:java.util.List.of(Items.DIRT,Items.STONE,Items.OAK_PLANKS,Items.COAL,Items.COPPER_INGOT,Items.LAPIS_LAZULI,Items.REDSTONE,Items.QUARTZ))
                h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(item),tier)==common[0][tier],"default group retains mastery reward: "+item+" tier="+tier);
            for(var item:java.util.List.of(Items.CARROT,Items.APPLE,Items.WHEAT,Items.PUMPKIN,Items.MELON))
                h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(item),tier)==common[1][tier],"harvested produce/food reward: "+item);
            for(var item:java.util.List.of(Items.WHEAT_SEEDS,Items.BEETROOT_SEEDS,Items.PUMPKIN_SEEDS,Items.MELON_SEEDS,Items.TORCHFLOWER_SEEDS,Items.PITCHER_POD))
                h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(item),tier)==common[0][tier],"sowing seeds use lower reward: "+item);
            for(var item:java.util.List.of(Items.OAK_LOG,Items.OAK_WOOD))
                h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(item),tier)==common[2][tier],"log/wood retains mastery reward: "+item);
            h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(Items.DIAMOND),tier)==160,"diamond gives 80 points");
            h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(Items.NETHERITE_INGOT),tier)==640,"netherite ingot gives 320 points at every mastery tier");
            h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(Items.NETHERITE_SCRAP),tier)==60,"netherite scrap gives 30 points at every mastery tier");
            for(var item:java.util.List.of(Items.GOLD_INGOT,Items.GOLDEN_APPLE,Items.GOLDEN_CARROT)) h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(item),tier)==60,"existing gold classification gives 30 points");
            for(var item:java.util.List.of(Items.IRON_INGOT,Items.EMERALD)) h.assertTrue(NewPetWork.ingredientHalfUnits(new ItemStack(item),tier)==40,"iron/emerald gives 20 points");
        }
        h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=400)
    public void alchemyMixedBatchProducesSixBottlesAndPreservesAllRemainders(GameTestHelper h) {
        var pet=pet(h,PetKind.ALCHEMIST,pos(h,3,2,3));
        var ingredients=java.util.List.of(Items.DIAMOND,Items.IRON_INGOT,Items.EMERALD,Items.GOLD_INGOT,Items.DIRT,Items.OAK_LOG,Items.WHEAT_SEEDS,Items.COPPER_INGOT,Items.NETHERITE_INGOT);
        int[] quantities={2,8,8,6,1,1,1,1,1};
        for(int i=0;i<ingredients.size();i++) pet.inventory().setItem(i,new ItemStack(ingredients.get(i),quantities[i]));
        h.onEachTick(()->NewPetWork.tick(pet,h.getLevel()));
        h.succeedWhen(()-> {
            h.assertTrue(pet.inventory().isEmpty() && pet.chest().countItem(Items.EXPERIENCE_BOTTLE)==6,"mixed materials are processed once and all six bottles reach chest");
            h.assertTrue(pet.alchemyPoints()==25 && pet.alchemyHalfRemainder()==1,"985.5 total points = 6 * 160 + 25.5, including fractional common rewards");
            NewPetWork.cancel(pet);h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=180)
    public void oneNetheriteIngotProducesExactlyTwoBottles(GameTestHelper h) {
        var pet=pet(h,PetKind.ALCHEMIST,pos(h,3,2,3));pet.inventory().setItem(0,new ItemStack(Items.NETHERITE_INGOT));
        h.onEachTick(()->NewPetWork.tick(pet,h.getLevel()));
        h.succeedWhen(()-> {
            h.assertTrue(pet.chest().countItem(Items.EXPERIENCE_BOTTLE)==2 && pet.inventory().isEmpty(),"one netherite ingot is consumed once and exactly two bottles are deposited");
            h.assertTrue(pet.alchemyPoints()==0 && pet.alchemyHalfRemainder()==0,"320 points spent exactly on two 160-point bottles");
            NewPetWork.cancel(pet);h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=120)
    public void halvedAlchemyFractionsPersistAndOnly160PointsProduceBottle(GameTestHelper h) {
        var pet=pet(h,PetKind.ALCHEMIST,pos(h,3,2,3));
        pet.addAlchemyHalfUnits(PetMastery.alchemyHalfUnits(1,3));
        h.assertTrue(pet.alchemyPoints()==2 && pet.alchemyHalfRemainder()==1,"master dirt is exactly 2.5 points, not rounded away");
        var saved=new CompoundTag();GT.saveAdditional(pet, saved);GT.readAdditional(pet, saved);
        h.assertTrue(pet.alchemyPoints()==2 && pet.alchemyHalfRemainder()==1,"half point survives save/load");
        pet.addAlchemyHalfUnits(PetMastery.alchemyHalfUnits(1,3));h.assertTrue(pet.alchemyPoints()==5 && pet.alchemyHalfRemainder()==0,"two dirt rewards combine to five points");
        pet.alchemyPoints(159);pet.addAlchemyHalfUnits(1);
        NewPetWork.tick(pet,h.getLevel());h.assertTrue(pet.inventory().countItem(Items.EXPERIENCE_BOTTLE)==0,"159.5 cannot produce a bottle");
        pet.inventory().setItem(0,new ItemStack(Items.DIRT));
        h.onEachTick(()->NewPetWork.tick(pet,h.getLevel()));
        h.succeedWhen(()-> {
            h.assertTrue(pet.chest().countItem(Items.EXPERIENCE_BOTTLE)==1,"160-point bottle actually produced and deposited");
            h.assertTrue(pet.inventory().isEmpty() && pet.alchemyPoints()==0 && pet.alchemyHalfRemainder()==1,"bottling keeps unspent half point and consumes ingredient once");
            NewPetWork.cancel(pet);h.succeed();
        });
    }
    private static BlockPos pos(GameTestHelper h,int x,int y,int z) {return h.absolutePos(new BlockPos(x,y,z));}
    private static void experience(PetEntity pet,int xp) {
        CompoundTag data=new CompoundTag();GT.saveAdditional(pet, data);
        data.getCompoundOrEmpty("Experience").putInt("WorkExperience",PetMastery.migrateExperience(pet.kind(),xp));GT.readAdditional(pet, data);
    }
    private static PetEntity pet(GameTestHelper h,PetKind kind,BlockPos chest) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
        boolean assigned=kind==PetKind.ALCHEMIST?WorkChestAccess.reserveOutput(level,chest,owner.getUUID()):
            WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.forPet(kind));
        h.assertTrue(assigned,"test chest assigned before linking pet");
        var pet=Sinek.PET_TYPES.get(kind).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.setTame(true,true);pet.setOwnerUUID(owner.getUUID());
        pet.setFollowing(false);pet.setWorkEnabled(false);pet.setNoAi(true);pet.setChest(chest);
        pet.setArea(pos(h,0,1,0),pos(h,6,4,6));
        pet.setPos(chest.getX()+.5,chest.getY()+1,chest.getZ()+.5);level.addFreshEntity(pet);return pet;
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void minerUsesNativeFortuneWithoutDuplicatingBlockDrops(GameTestHelper h) {
        var miner=pet(h,PetKind.MINER,pos(h,1,2,1));experience(miner,600);
        var ore=pos(h,3,2,3);var state=Blocks.DIAMOND_ORE.defaultBlockState();
        for(int sample=0;sample<32;sample++) {
            h.getLevel().setBlock(ore,state,3);MinerWork.dig(miner,h.getLevel(),ore,state);
            h.assertTrue(h.getLevel().getBlockState(ore).isAir(),"each ore is removed once");
        }
        int diamonds=miner.inventory().countItem(Items.DIAMOND);
        h.assertTrue(diamonds>32 && diamonds<=128,"native Fortune III increases diamond yield within vanilla bounds");
        h.assertTrue(miner.miningMaterials().values().stream().mapToInt(Integer::intValue).sum()==diamonds,"statistics match actual carried loot");
        h.getLevel().setBlock(ore,Blocks.ANCIENT_DEBRIS.defaultBlockState(),3);
        MinerWork.dig(miner,h.getLevel(),ore,Blocks.ANCIENT_DEBRIS.defaultBlockState());
        h.assertTrue(miner.inventory().countItem(Items.ANCIENT_DEBRIS)==1,"native Fortune does not multiply unaffected debris");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=160)
    public void alchemistLearnsMorePointsFromSameCheapIngredients(GameTestHelper h) {
        var novice=pet(h,PetKind.ALCHEMIST,pos(h,1,2,1));var master=pet(h,PetKind.ALCHEMIST,pos(h,5,2,5));
        experience(master,600);novice.inventory().setItem(0,new ItemStack(Items.DIRT,16));master.inventory().setItem(0,new ItemStack(Items.DIRT,16));
        h.onEachTick(()->{NewPetWork.tick(novice,h.getLevel());NewPetWork.tick(master,h.getLevel());});
        h.runAfterDelay(100,()->{
            h.assertTrue(novice.alchemyPoints()==16 && novice.inventory().countItem(Items.DIRT)==0,"novice receives exactly half the previous points while consuming sixteen inputs once");
            h.assertTrue(master.chest().countItem(Items.EXPERIENCE_BOTTLE)==0 && master.alchemyPoints()==40,"master gets 40 points, with no premature bottle below the new 160 cost");
            h.assertTrue(master.inventory().isEmpty() && master.alchemyHalfRemainder()==0,"sixteen half-point rewards conserved");NewPetWork.cancel(novice);NewPetWork.cancel(master);h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void farmerMasteryHandlesOneTwoOrThreeNearbyRealTasks(GameTestHelper h) {
        var farmer=pet(h,PetKind.FARMER,pos(h,5,2,5));var level=h.getLevel();
        BlockPos first=pos(h,2,2,2),second=first.east(),plant=first.south();
        int[] current={0};boolean[] prepared={false};
        h.onEachTick(()->{
            int tier=current[0];if(tier>=3) return;
            if(!prepared[0]) {
            experience(farmer,new int[]{0,80,600}[tier]);farmer.inventory().clearContent();farmer.chest().clearContent();
            farmer.chest().setItem(0,new ItemStack(Items.WHEAT_SEEDS));
            level.setBlock(first.below(),Blocks.FARMLAND.defaultBlockState(),3);level.setBlock(second.below(),Blocks.FARMLAND.defaultBlockState(),3);
            var ripe=Blocks.CARROTS.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE,7);
            level.setBlock(first,ripe,3);level.setBlock(second,ripe,3);level.setBlock(plant.below(),Blocks.FARMLAND.defaultBlockState(),3);level.setBlock(plant,Blocks.AIR.defaultBlockState(),3);
            farmer.farmerReplants().put(plant.asLong(),Blocks.WHEAT.defaultBlockState());
            farmer.setPos(first.getX()+.5,first.getY()+.5,first.getZ()+.5);farmer.workTarget(first);prepared[0]=true;
            }
            PetWork.tick(farmer);
            if(level.getBlockState(first).getValue(net.minecraft.world.level.block.CropBlock.AGE)==7) return;
            h.assertTrue(level.getBlockState(first).getValue(net.minecraft.world.level.block.CropBlock.AGE)<7,"first crop harvested and replanted");
            h.assertTrue((level.getBlockState(second).getValue(net.minecraft.world.level.block.CropBlock.AGE)<7)==(tier>=1),"second nearby task unlocks at mastery one");
            h.assertTrue(level.getBlockState(plant).is(Blocks.WHEAT)==(tier==2),"third task tier="+tier+" actual="+level.getBlockState(plant)+" status="+farmer.status()+" carried="+farmer.inventory()+" chest="+farmer.chest());
            prepared[0]=false;current[0]++;if(current[0]>=3) h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void learnedWoodcutterUsesOwnChestOrFallenSeedAndSavesToggle(GameTestHelper h) {
        var wood=pet(h,PetKind.WOODCUTTER,pos(h,5,2,5));var level=h.getLevel();var site=pos(h,2,2,2);
        level.setBlock(site.below(),Blocks.DIRT.defaultBlockState(),3);level.setBlock(site,Blocks.AIR.defaultBlockState(),3);
        wood.setPos(site.getX()+.5,site.getY()+.5,site.getZ()+.5);wood.woodPlantingSites().add(site.asLong());
        wood.chest().setItem(0,new ItemStack(Items.OAK_SAPLING,12));
        h.assertTrue(!WoodReplanting.tick(wood,level),"novice cannot plant");experience(wood,80);
        wood.setPos(wood.chestPos().getX()+.5,wood.chestPos().getY()+1,wood.chestPos().getZ()+.5);
        h.assertTrue(WoodReplanting.tick(wood,level) && wood.chest().countItem(Items.OAK_SAPLING)==11 && wood.inventory().countItem(Items.OAK_SAPLING)==1,"learned planting extracts exactly one allowed seed from its own assigned chest");
        wood.setPos(site.getX()+.5,site.getY()+.5,site.getZ()+.5);
        h.assertTrue(WoodReplanting.tick(wood,level) && level.getBlockState(site).is(Blocks.OAK_SAPLING),"chest seed is planted and consumed once");
        wood.chest().clearContent();level.setBlock(site,Blocks.AIR.defaultBlockState(),3);wood.woodPlantingSites().add(site.asLong());
        var fallen=new ItemEntity(level,wood.getX(),site.getY()+.1,wood.getZ(),new ItemStack(Items.OAK_SAPLING));fallen.setNoPickUpDelay();level.addFreshEntity(fallen);
        h.assertTrue(WoodReplanting.tick(wood,level) && fallen.isRemoved(),"fallen sapling is picked up once");
        h.assertTrue(WoodReplanting.tick(wood,level) && level.getBlockState(site).is(Blocks.OAK_SAPLING),"carried seed planted at remembered cut location");
        h.assertTrue(wood.inventory().isEmpty() && wood.chest().countItem(Items.OAK_SAPLING)==0,"fallen seed is consumed once without inventing chest supply");
        PetPackets.apply(wood,"saplings","");wood.inventory().setItem(0,new ItemStack(Items.OAK_SAPLING));
        CompoundTag data=new CompoundTag();GT.saveAdditional(wood, data);wood.plantSaplings(true);GT.readAdditional(wood, data);
        level.setBlock(site,Blocks.AIR.defaultBlockState(),3);wood.woodPlantingSites().add(site.asLong());
        h.assertTrue(!wood.plantSaplings() && !WoodReplanting.tick(wood,level),"player's disabled planting choice survives reload");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void caretakerProtectsBreedersAndBabiesDeliversCookedNativeLoot(GameTestHelper h) {
        var care=pet(h,PetKind.CARETAKER,pos(h,2,2,2));var level=h.getLevel();experience(care,600);care.animalLimit("cow",2);
        for(int i=0;i<4;i++) {
            var cow=net.minecraft.world.entity.EntityTypes.COW.create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);cow.setNoAi(true);cow.setPos(care.getX()+.3,care.getY(),care.getZ()+.3);
            if(i==3) cow.setBaby(true);level.addFreshEntity(cow);
        }
        NewPetWork.tick(care,level);
        AABB area=GT.box(care.cornerOne(),care.cornerTwo()).inflate(1);
        h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,area,c->c.isAlive()).size()==4,"slaughter starts disabled even for masters");
        PetPackets.apply(care,"slaughter","");PetPackets.apply(care,"cook_meat","");NewPetWork.tick(care,level);
        var remaining=level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,area,c->c.isAlive());
        h.assertTrue(remaining.size()==3 && remaining.stream().filter(c->!c.isBaby()).count()==2,"two adult breeders and the baby survive");
        h.assertTrue(care.inventory().countItem(Items.COOKED_BEEF)>0 && care.inventory().countItem(Items.BEEF)==0,"native burning death gives cooked meat");
        for(int tick=0;tick<3;tick++) NewPetWork.tick(care,level);
        h.assertTrue(care.chest().countItem(Items.COOKED_BEEF)>0 && care.inventory().isEmpty(),"products reach the actual caretaker chest");
        var tool=PetMastery.caretakerTool(care.workLevel(),care.cookMeat(),care.useLooting(),care.level());
        h.assertTrue(net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT).getOrThrow(net.minecraft.world.item.enchantment.Enchantments.LOOTING),tool)==3,"master's actual killing tool carries Looting III");
        CompoundTag saved=new CompoundTag();GT.saveAdditional(care, saved);care.slaughter(false);care.cookMeat(false);GT.readAdditional(care, saved);
        h.assertTrue(care.slaughter() && care.cookMeat() && care.useLooting(),"all choices persist across save and pouch transport");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=150)
    public void caretakerAtTargetBreedsTwoExtraThenBalancesWithoutKillingBabies(GameTestHelper h) {
        var care=pet(h,PetKind.CARETAKER,pos(h,2,2,2));var level=h.getLevel();experience(care,80);care.animalLimit("cow",10);
        for(int i=0;i<10;i++) {var cow=net.minecraft.world.entity.EntityTypes.COW.create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);cow.setNoAi(true);cow.setPos(care.getX()+.3,care.getY(),care.getZ()+.3);level.addFreshEntity(cow);}
        care.inventory().setItem(0,new ItemStack(Items.WHEAT,64));
        AABB area=GT.box(care.cornerOne(),care.cornerTwo()).inflate(1);
        NewPetWork.tick(care,level);
        h.assertTrue(level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,area,a->a.isAlive()).size()==10 && care.inventory().countItem(Items.WHEAT)==64,"cutting off preserves the strict target and does not consume breeding food");
        care.slaughter(true);NewPetWork.tick(care,level);NewPetWork.tick(care,level);
        var cows=level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,area,a->a.isAlive());
        h.assertTrue(cows.size()==12 && cows.stream().filter(a->a.isBaby()).count()==2 && care.inventory().countItem(Items.WHEAT)==60,"cutting enabled breeds exactly two extra babies at a full target");
        for(var cow:cows) cow.setNoAi(true);
        // Stop another breeding round so this assertion observes the complete first cycle.
        for(var cow:cows) if(!cow.isBaby()) cow.setAge(6000);
        h.onEachTick(()->NewPetWork.tick(care,level));
        h.succeedWhen(()-> {
            var live=level.getEntitiesOfClass(net.minecraft.world.entity.animal.cow.Cow.class,area,a->a.isAlive());
            h.assertTrue(live.size()==10 && live.stream().filter(a->a.isBaby()).count()==2 && live.stream().filter(a->!a.isBaby()).count()==8,"two excess adults removed, both babies and breeders kept");
            h.assertTrue(care.chest().countItem(Items.BEEF)>0 && care.chest().countItem(Items.LEATHER)>0,"real animal products delivered to the work chest");NewPetWork.cancel(care);
        });
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void courierTiersLimitRealShipmentsAndRespectSmallStacks(GameTestHelper h) {
        var courier=pet(h,PetKind.COURIER,pos(h,1,2,1));var level=h.getLevel();var source=pos(h,4,2,4);
        level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);
        // Mock test players are not in the server list; use the UUID-linked local player.
        var requester=level.players().stream().filter(p->p.getUUID().equals(courier.getOwnerUUID())).findFirst().orElseThrow();
        var roster=PetRosterData.get(level.getServer());roster.track(courier);
        h.assertTrue(roster.selectCourierChest(requester,courier.getUUID(),source).success(),"explicit source selected");
        var stock=(net.minecraft.world.Container)level.getBlockEntity(source);
        for(int tier=0;tier<3;tier++) {
            NewPetWork.cancel(courier);courier.inventory().clearContent();experience(courier,new int[]{0,250,600}[tier]);
            stock.clearContent();for(int slot=0;slot<5;slot++) stock.setItem(slot,new ItemStack(Items.DIAMOND,64));
            courier.setPos(source.getX()+.5,source.getY()+1,source.getZ()+.5);
            for(int tick=0;tick<2;tick++) NewPetWork.tick(courier,level);
            int expected=(tier+1)*64;
            h.assertTrue(courier.inventory().countItem(Items.DIAMOND)==expected && stock.countItem(Items.DIAMOND)==320-expected,"tier shipment takes one/two/three stacks exactly");
        }
        NewPetWork.cancel(courier);courier.inventory().clearContent();experience(courier,0);
        stock.clearContent();for(int i=0;i<5;i++) stock.setItem(i,new ItemStack(Items.ENDER_PEARL,16));
        for(int tick=0;tick<2;tick++) NewPetWork.tick(courier,level);
        h.assertTrue(courier.inventory().countItem(Items.ENDER_PEARL)==16,"novice carries one sixteen-item stack, never four stacks disguised as sixty-four items");
        NewPetWork.cancel(courier);h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void modStructureLootAddsEggsButBlockLootNeverDoes(GameTestHelper h) {
        var level=h.getLevel();var params=new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,net.minecraft.world.phys.Vec3.atCenterOf(pos(h,1,2,1)))
            .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        var table=level.getServer().reloadableRegistries().getLootTable(GT.loot(net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test","structures/ruins_supply")));
        int eggs=0;var kinds=java.util.EnumSet.noneOf(PetKind.class);
        for(int sample=1;sample<=512;sample++) {
            var drops=table.getRandomItems(params,sample*341873128712L);int count=0;
            h.assertTrue(drops.stream().anyMatch(s->s.is(Items.GOLD_INGOT)),"structure's original loot retained");
            for(var stack:drops) for(var entry:Sinek.PET_EGGS.entrySet()) if(stack.is(entry.getValue())) {count+=stack.getCount();kinds.add(entry.getKey());}
            h.assertTrue(count<=1,"one optional egg maximum per mod chest");eggs+=count;
        }
        h.assertTrue(eggs>0 && eggs<100 && kinds.size()==java.util.Arrays.stream(PetKind.values()).filter(kind->kind!=PetKind.ENERGY || EnergySystem.isAe2Loaded()).count(),"all professions occur rarely in a mod's nonstandard chest table directory: "+kinds);
        var block=level.getServer().reloadableRegistries().getLootTable(GT.loot(net.minecraft.resources.Identifier.fromNamespaceAndPath("sinek_test","blocks/ruins_brick")));
        h.assertTrue(GT.poolCount(block)==1,"mod block loot has no chest egg pool");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void assignmentRejectsTrappedAndModStorageWithoutChangingEither(GameTestHelper h) {
        var level=h.getLevel();UUID owner=UUID.randomUUID();BlockPos trapped=pos(h,1,2,1),mod=pos(h,3,2,3);
        level.setBlock(trapped,Blocks.TRAPPED_CHEST.defaultBlockState(),3);level.setBlock(mod,CompatibilityFixtures.BLOCK.defaultBlockState(),3);
        var stock=(net.minecraft.world.Container)level.getBlockEntity(trapped);stock.setItem(0,new ItemStack(Items.DIAMOND,7));
        for(ChestRole role:java.util.List.of(ChestRole.FARMER,ChestRole.WOODCUTTER,ChestRole.MINER,ChestRole.CARETAKER,ChestRole.ALCHEMIST,ChestRole.COURIER)) {
            h.assertTrue(!WorkChestAccess.mark(level,trapped,owner,role),"trapped chest rejected for every job");
            h.assertTrue(!WorkChestAccess.mark(level,mod,owner,role),"mod storage rejected for every job");
        }
        h.assertTrue(!WorkChestAccess.reserveOutput(level,trapped,owner) && !WorkChestAccess.reserveOutput(level,mod,owner),"alchemist output obeys the same rule");
        h.assertTrue(level.getBlockState(trapped).is(Blocks.TRAPPED_CHEST) && stock.countItem(Items.DIAMOND)==7,"failed assignment preserves trapped chest and inventory");
        h.assertTrue(ChestRegistry.get(level.getServer()).at(level,trapped)==null && ChestRegistry.get(level.getServer()).at(level,mod)==null,"rejection does not leave a partial ownership record");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void minerCommitsStepWhenNewOreAppearsBehindIt(GameTestHelper h) {
        var miner=pet(h,PetKind.MINER,pos(h,5,2,5));var level=h.getLevel();var start=pos(h,2,2,2);
        miner.setPos(start.getX()+.5,start.getY()+.18,start.getZ()+.5);
        level.setBlock(start.east(3),Blocks.IRON_ORE.defaultBlockState(),3);MinerWork.tick(miner,level,miner.chest());
        BlockPos committed=MinerWork.chunkTarget(miner);h.assertTrue(committed!=null,"route to first ore chosen");
        level.setBlock(start.west(),Blocks.DIAMOND_ORE.defaultBlockState(),3);
        h.runAfterDelay(25,()->{
            MinerWork.tick(miner,level,miner.chest());
            h.assertTrue(committed.equals(MinerWork.chunkTarget(miner)),"rescan cannot reverse an unfinished movement step and reset stall tracking");
            MinerWork.clear(miner);h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=400)
    public void minerNavigatesCornerLedgeWithRealMovementWithoutManualBlockBreaking(GameTestHelper h) {
        var miner=pet(h,PetKind.MINER,pos(h,5,2,5));var level=h.getLevel();BlockPos start=pos(h,2,2,2),goal=start.offset(1,0,1),ledge=start.east();
        for(BlockPos floor:BlockPos.betweenClosed(start.offset(-1,-1,-1),start.offset(2,-1,2))) level.setBlock(floor,Blocks.STONE.defaultBlockState(),3);
        level.setBlock(ledge,Blocks.STONE.defaultBlockState(),3);
        miner.setPos(start.getX()+.75,start.getY()+.18,start.getZ()+.75);miner.setNoAi(false);miner.setWorkEnabled(true);
        miner.miningTrail().add(start);miner.miningTrail().add(goal);miner.miningTripMode(2);miner.miningTripCursor(1);
        h.succeedWhen(()->{
            h.assertTrue(miner.distanceToSqr(goal.getX()+.5,goal.getY()+.18,goal.getZ()+.5)<.25*.25,"miner reaches the goal without teleporting or player intervention");
            miner.setWorkEnabled(false);h.succeed();
        });
    }

    private static PetEntity remoteMiner(GameTestHelper h,BlockPos start,BlockPos chest) {
        var level=h.getLevel();level.getChunk(start);level.getChunk(chest);
        for(BlockPos air:BlockPos.betweenClosed(start.offset(-1,0,-1),start.offset(12,8,8))) level.setBlock(air,Blocks.AIR.defaultBlockState(),2);
        for(BlockPos floor:BlockPos.betweenClosed(start.offset(-1,-1,-1),start.offset(12,-1,8))) level.setBlock(floor,Blocks.STONE.defaultBlockState(),2);
        var owner=h.makeMockServerPlayerInLevel();level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
        h.assertTrue(WorkChestAccess.mark(level,chest,owner.getUUID(),ChestRole.MINER),"remote miner chest assigned");
        var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);miner.tame(owner);miner.setFollowing(false);
        miner.setChest(chest);miner.setArea(start,start.offset(12,8,8));miner.setPos(start.getX()+.5,start.getY()+.18,start.getZ()+.5);
        level.addFreshEntity(miner);miner.setWorkEnabled(true);PetWorkChunks.track(miner);return miner;
    }
    @GameTest(skyAccess=true,maxTicks=500)
    public void minerWithLostTrailBuildsNewHomeRouteAndDepositsCargo(GameTestHelper h) {
        BlockPos start=pos(h,1,2,1).east(4096),chest=start.east(10).south(2);var miner=remoteMiner(h,start,chest);var level=h.getLevel();
        // The original route is genuinely gone, and a bedrock wall blocks the direct ray.
        for(int z=-1;z<=1;z++)for(int y=0;y<=2;y++)level.setBlock(start.offset(4,y,z),Blocks.BEDROCK.defaultBlockState(),3);
        miner.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));miner.miningTrail().clear();miner.miningTripMode(1);miner.miningTripCursor(-1);
        h.succeedWhen(()->{
            var live=(PetEntity)level.getEntity(miner.getUUID());h.assertTrue(live!=null,"remote miner reloaded under its saved identity");
            h.assertTrue(live.chest().countItem(Items.DIAMOND)==7,"lost route delivery start="+start+" chest="+chest+" current="+live.position()+" removed="+live.isRemoved()+" goal="+MinerWork.chunkTarget(miner)+" "+live.status());
            h.assertTrue(live.inventory().countItem(Items.DIAMOND)==0 && live.distanceToSqr(chest.getX()+.5,chest.getY()+1,chest.getZ()+.5)<=PetFlightPath.depositRangeSquared(live),"actual flight reaches assigned chest (shipped deposit reach) without teleporting or duplicating cargo: "+live.position());
            h.assertTrue(level.getBlockState(start.east(4)).is(Blocks.BEDROCK),"recovery preserves unbreakable wall");live.setWorkEnabled(false);live.discard();h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=500)
    public void minerRisesAboveBedrockBeforeExploringAnotherHorizontalLayer(GameTestHelper h) {
        BlockPos start=pos(h,1,2,1).west(4096),chest=start.east(10).south(2);var miner=remoteMiner(h,start,chest);var level=h.getLevel();
        for(BlockPos floor:BlockPos.betweenClosed(start.offset(-1,-1,-1),start.offset(2,-1,2))) level.setBlock(floor,Blocks.BEDROCK.defaultBlockState(),3);
        level.setBlock(start.below(2),Blocks.DIAMOND_ORE.defaultBlockState(),3);
        h.succeedWhen(()->{
            var live=(PetEntity)level.getEntity(miner.getUUID());h.assertTrue(live!=null,"remote miner reloaded under its saved identity");
            h.assertTrue(live.miningFloor()>=start.getY()+4,"bedrock floor="+live.miningFloor()+" start="+start+" pos="+live.position()+" removed="+live.isRemoved()+" status="+live.status());
            h.assertTrue(live.getY()>=live.miningFloor()-.2,"real miner rises above floor rather than trying below bedrock: "+live.position()+" "+live.status());
            h.assertTrue(level.getBlockState(start.below()).is(Blocks.BEDROCK) && level.getBlockState(start.below(2)).is(Blocks.DIAMOND_ORE),"unbreakable bottom and ore underneath remain untouched");
            h.assertTrue(MinerWork.surveyTarget(live).getY()>=live.miningFloor(),"subsequent survey rows stay above learned floor");
            CompoundTag data=new CompoundTag();GT.saveAdditional(live, data);var reload=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);GT.readAdditional(reload, data);
            h.assertTrue(reload.miningFloor()==live.miningFloor(),"learned floor survives world reload");live.setWorkEnabled(false);live.discard();h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void minerAlsoRecognizesUnbreakableCustomStyleFloors(GameTestHelper h) {
        var miner=pet(h,PetKind.MINER,pos(h,5,2,5));BlockPos start=pos(h,2,2,2);
        miner.setArea(pos(h,0,1,0),pos(h,6,8,6));miner.setPos(start.getX()+.5,start.getY()+.18,start.getZ()+.5);
        h.getLevel().setBlock(start.below(),Blocks.BARRIER.defaultBlockState(),3);MinerWork.tick(miner,h.getLevel(),miner.chest());
        h.assertTrue(miner.miningFloor()>=start.getY()+4 && h.getLevel().getBlockState(start.below()).is(Blocks.BARRIER),"hardness-negative mod-style floor recognized and preserved");h.succeed();
    }
}

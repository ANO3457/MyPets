package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class AssignmentBarnGameTests {
    @GameTest(skyAccess=true,maxTicks=100)
    public void wheatTamesEveryPetInsteadOfEnteringVanillaBreeding(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();
        for(var kind:PetKind.values()) {
            var pet=Sinek.PET_TYPES.get(kind).create(h.getLevel(),net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.getRandom().setSeed(123);
            owner.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT,64));
            for(int attempt=0;attempt<32 && !pet.isTame();attempt++) {
                pet.mobInteract(owner,InteractionHand.MAIN_HAND);
                h.assertTrue(!pet.isInLove(),"wheat must not enter breeding: "+kind);
            }
            h.assertTrue(pet.ownedBy(owner),"wheat must reach real taming logic: "+kind);
            pet.discard();
        }
        h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void boundWandReplacesFarmerAreaOnInteractiveBlocksAtEveryMastery(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        var one=h.absolutePos(new BlockPos(2,2,2));var two=one.east(4);
        level.setBlock(one.below(),Blocks.DIRT.defaultBlockState(),3);
        level.setBlock(one,Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,3),3);
        level.setBlock(two,Blocks.CHEST.defaultBlockState(),3);
        for(int tier=0;tier<=3;tier++) {
            var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setNoAi(true);
            var nbt=new net.minecraft.nbt.CompoundTag();GT.saveAdditional(pet,nbt);
            nbt.getCompoundOrEmpty("Experience").putInt("WorkExperience",new int[]{0,200,700,1800}[tier]);GT.readAdditional(pet,nbt);
            h.assertTrue(pet.workLevel()==tier,"test uses actual mastery tier "+tier);
            pet.setArea(one.west(12),one.west(8));/* 26.x has no spawn chunks: an unpositioned pet at 0,0 would never load */pet.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));level.addFreshEntity(pet);
            var wand=new ItemStack(Sinek.PET_WAND);owner.setItemInHand(InteractionHand.MAIN_HAND,wand);PetWandItem.bind(pet,owner,wand);
            click(owner,wand,one);click(owner,wand,two);
            h.assertTrue(one.equals(pet.cornerOne()) && two.equals(pet.cornerTwo()),"interactive blocks must replace existing area at tier "+tier+": c1="+pet.cornerOne()+" c2="+pet.cornerTwo()+" one="+one+" two="+two+" tag="+GT.tag(wand)+" inLevel="+(level.getEntity(pet.getUUID())!=null)+" owned="+pet.ownedBy(owner));
            h.assertTrue(level.getBlockState(one).getValue(SweetBerryBushBlock.AGE)==3,"wand does not harvest selected berry corner");
            h.assertTrue(owner.containerMenu==owner.inventoryMenu,"wand does not open selected chest corner");
            h.assertTrue(!GT.tag(wand).contains("FirstCorner"),"successful selection consumes both corners");pet.discard();
        }
        h.succeed();
    }

    static void click(net.minecraft.server.level.ServerPlayer owner,ItemStack item,BlockPos pos) {
        owner.gameMode.useItemOn(owner,owner.level(),item,InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void floorSelectionCountsAnimalsInsideRoofedBarnAndExcludesOutside(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var floor=h.absolutePos(new BlockPos(2,2,2));
        var pet=Sinek.PET_TYPES.get(PetKind.CARETAKER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setArea(floor,floor.offset(8,0,8));
        for(int i=0;i<4;i++) {
            var type=switch(i) {case 0->net.minecraft.world.entity.EntityTypes.COW;case 1->net.minecraft.world.entity.EntityTypes.SHEEP;case 2->net.minecraft.world.entity.EntityTypes.PIG;default->net.minecraft.world.entity.EntityTypes.CHICKEN;};
            var animal=type.create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);animal.setNoAi(true);animal.setPos(floor.getX()+2+i,floor.getY()+1,floor.getZ()+3);level.addFreshEntity(animal);
        }
        var outside=net.minecraft.world.entity.EntityTypes.COW.create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);outside.setPos(floor.getX()+12,floor.getY()+1,floor.getZ()+3);outside.setNoAi(true);level.addFreshEntity(outside);
        for(var pos:BlockPos.betweenClosed(floor.above(4),floor.offset(8,4,8))) level.setBlock(pos,Blocks.OAK_PLANKS.defaultBlockState(),2);
        var data=CaretakerSettings.snapshot(pet);
        for(String species:CaretakerSettings.SPECIES) h.assertTrue(data.getIntOr("Count_"+species, 0)==1,"floor-selected roofed barn detects "+species);
        h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void bothResetActionsPreserveGoodsMasteryAndFoodForEveryProfession(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var other=h.makeMockServerPlayerInLevel();var roster=PetRosterData.get(level.getServer());
        int index=0;
        for(var kind:PetKind.values()) {
            var home=h.absolutePos(new BlockPos(2+index++*4,2,2));level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
            if(kind==PetKind.ALCHEMIST) WorkChestAccess.reserveOutput(level,home,owner.getUUID());
            else if(ChestRole.forPet(kind)!=null) WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.forPet(kind));
            var pet=Sinek.PET_TYPES.get(kind).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setNoAi(true);pet.setChest(home);
            pet.setArea(home,home.offset(2,3,2));pet.setFoodBasket(home.south(8));pet.inventory().setItem(0,new ItemStack(Items.DIAMOND,3));
            pet.foodInventory().setItem(0,new ItemStack(Items.APPLE,7));pet.rewardWork("test",40);/* 26.x has no spawn chunks: an unpositioned pet at 0,0 would never load */pet.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));level.addFreshEntity(pet);roster.track(pet);
            int xp=pet.workExperience();var food=pet.foodBasketPos();
            if(kind==PetKind.LOADER) {pet.keeper().tier=2;pet.keeper().select(pet,home);}
            if(kind==PetKind.ALCHEMIST) {
                var input=home.south(2);level.setBlock(input,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,input,owner.getUUID(),ChestRole.ALCHEMIST);pet.setIngredientChest(input);
            }
            var denied=roster.resetAssignment(other,pet.getUUID(),true);
            h.assertTrue(!denied.success() && !denied.queued() && pet.cornerOne()!=null,"foreign player cannot reset "+kind);
            if(kind.requiresWorkArea() || kind==PetKind.LOADER) {
                PetPackets.apply(pet,"reset_area","");
                h.assertTrue(pet.cornerOne()==null && pet.cornerTwo()==null && (kind==PetKind.LOADER || home.equals(pet.chestPos())) && pet.workEnabled(),"right-click area reset keeps job chest and work toggle: "+kind);
                if(kind==PetKind.LOADER) h.assertTrue(pet.keeper().chunks.isEmpty() && pet.keeper().tier==2 && pet.keeper().capacity()==4,"keeper clears chunks but preserves paid upgrade");
                pet.setArea(home,home.offset(2,3,2));
            } else h.assertTrue(!roster.resetAssignment(owner,pet.getUUID(),false).success(),"area-less profession rejects area reset");
            var resetResult=roster.resetAssignment(owner,pet.getUUID(),true);h.assertTrue(resetResult.success(),"P job reset accepts owned loaded "+kind+": "+resetResult+" loaded="+(PetRosterData.class.getDeclaredMethods().length)+" alive="+pet.isAlive()+" inLevel="+(h.getLevel().getEntity(pet.getUUID())!=null));
            h.assertTrue(pet.cornerOne()==null && pet.chestPos()==null && pet.ingredientPos()==null && !pet.workEnabled() && !pet.hasWorkLocation(),"whole job detached: "+kind);
            h.assertTrue(pet.workExperience()==xp && pet.inventory().countItem(Items.DIAMOND)==3 && pet.foodInventory().countItem(Items.APPLE)==7 && food.equals(pet.foodBasketPos()) && pet.ownedBy(owner),"cargo, food, mastery, owner preserved: "+kind);
            ChestLifecycle.sync(pet);h.assertTrue(pet.chestPos()==null,"chest lifecycle must not restore removed assignment: "+kind);
            h.assertTrue(!PetFlightPath.active(pet),"reset cancels flight: "+kind);pet.discard();
        }
        h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=100)
    public void unloadedResetPersistsAndDiscardedFirstCornerCannotReturn(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var roster=PetRosterData.get(level.getServer());
        var home=h.absolutePos(new BlockPos(2,2,2));var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setNoAi(true);
        pet.setChest(home);pet.setArea(home,home.east(4));pet.setFoodBasket(home.south(6));roster.track(pet);
        h.assertTrue(roster.resetAssignment(owner,pet.getUUID(),true).queued(),"unloaded job reset queued");
        var restored=PetRosterData.load(roster.save(new net.minecraft.nbt.CompoundTag(),GT.access()));
        h.assertTrue(restored.applyPending(pet) && !pet.workEnabled() && pet.chestPos()==null && pet.cornerOne()==null && pet.foodBasketPos()!=null,"persistent reset preserves basket");
        h.assertTrue(!restored.applyPending(pet),"reset applies once");
        level.setBlock(home,Blocks.STONE.defaultBlockState(),3);level.setBlock(home.east(10),Blocks.STONE.defaultBlockState(),3);
        /* 26.x has no spawn chunks: an unpositioned pet at 0,0 would never load */pet.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(1,3,1))));level.addFreshEntity(pet);var wand=new ItemStack(Sinek.PET_WAND);owner.setItemInHand(InteractionHand.MAIN_HAND,wand);PetWandItem.bind(pet,owner,wand);
        click(owner,wand,home);PetPackets.apply(pet,"reset_area","");click(owner,wand,home.east(10));
        h.assertTrue(pet.cornerOne()==null && PetPositions.read(GT.tag(wand).getCompoundOrEmpty("FirstCorner")).equals(home.east(10)),"reset invalidates stale half-selected area: c1="+pet.cornerOne()+" c2="+pet.cornerTwo()+" tag="+GT.tag(wand)+" rev="+pet.areaRevision()+" home="+home);
        pet.discard();h.succeed();
    }

    @GameTest(skyAccess=true,maxTicks=6500)
    public void caretakerServesFourRoofedPensThroughOnlyBentEntranceAndReturnsEggs(GameTestHelper h) {
        var level=h.getLevel();var site=new BlockPos(196608,60,196608);var owner=h.makeMockServerPlayerInLevel();
        var chunks=PetCompat.chunk(site);
        for(int x=-1;x<=2;x++)for(int z=-1;z<=2;z++) {level.getChunk(chunks.x()+x,chunks.z()+z);level.setChunkForced(chunks.x()+x,chunks.z()+z,true);}
        for(var p:BlockPos.betweenClosed(site.offset(-2,-1,-2),site.offset(27,4,27))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        // The only entry bends away from the animals, around a solid interior wall.
        carve(level,site.offset(0,0,1),site.offset(10,2,1));carve(level,site.offset(10,0,1),site.offset(10,2,24));
        carve(level,site.offset(10,0,24),site.offset(15,2,24));carve(level,site.offset(15,0,1),site.offset(15,2,24));
        int[] centers={3,8,13,18};
        for(int z:centers) {
            carve(level,site.offset(15,0,z),site.offset(24,2,z));carve(level,site.offset(20,0,z-1),site.offset(24,2,z+1));
            for(int zz=z-1;zz<=z+1;zz++) level.setBlock(site.offset(20,0,zz),Blocks.OAK_FENCE.defaultBlockState(),3);
            level.setBlock(site.offset(20,0,z),Blocks.OAK_FENCE_GATE.defaultBlockState(),3);
            level.setBlock(site.offset(17,2,z),Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING,true),3);
        }
        level.setBlock(site.offset(10,1,10),Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.WEST,true),3);
        for(int y=0;y<=2;y++) level.setBlock(site.offset(10,y,12),Blocks.STONE.defaultBlockState(),2);
        var home=site.offset(1,0,1);level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.CARETAKER);
        PetEntity[] live={null};int[] ticks={0};boolean[] crossed={false};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site.offset(24,0,18))) {
                    level.getChunkSource().addTicketWithRadius(PetTickets.POST_TELEPORT,PetCompat.chunk(site.offset(12,0,12)),3);return;
                }
                var pet=Sinek.PET_TYPES.get(PetKind.CARETAKER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);pet.setChest(home);
                pet.setArea(site.offset(0,-1,0),site.offset(25,-1,25));pet.slaughter(false);pet.collectEggs(true);
                var nbt=new net.minecraft.nbt.CompoundTag();GT.saveAdditional(pet,nbt);nbt.getCompoundOrEmpty("Experience").putInt("WorkExperience",1000);GT.readAdditional(pet,nbt);
                pet.foodInventory().setItem(0,new ItemStack(Items.APPLE,64));
                for(int i=0;i<4;i++) {
                    String species=CaretakerSettings.SPECIES.get(i);pet.animalLimit(species,3);
                    var type=switch(i) {case 0->net.minecraft.world.entity.EntityTypes.COW;case 1->net.minecraft.world.entity.EntityTypes.SHEEP;case 2->net.minecraft.world.entity.EntityTypes.PIG;default->net.minecraft.world.entity.EntityTypes.CHICKEN;};
                    for(int j=0;j<2;j++) {
                        var animal=type.create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);animal.setNoAi(true);animal.setAge(0);animal.setPos(site.getX()+22.3+j*.9,site.getY(),site.getZ()+centers[i]+.5);level.addFreshEntity(animal);
                    }
                }
                /* eggs stack to 16, so 17 eggs lie as a full stack plus one, as vanilla item merging leaves them */for(int count:new int[]{16,1}) {var egg=new net.minecraft.world.entity.item.ItemEntity(level,site.getX()+23.5,site.getY()+.1,site.getZ()+18.5,new ItemStack(Items.EGG,count));egg.setNoPickUpDelay();level.addFreshEntity(egg);}
                pet.chest().setItem(0,new ItemStack(Items.WHEAT,16));pet.chest().setItem(1,new ItemStack(Items.CARROT,8));pet.chest().setItem(2,new ItemStack(Items.WHEAT_SEEDS,8));
                pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
                return;
            }
            var pet=live[0];ticks[0]++;crossed[0]|=pet.getZ()>site.getZ()+23;
            if(ticks[0]<100) h.assertTrue(pet.getX()<site.getX()+16 && pet.chest().countItem(Items.EGG)==0,"blocked only entrance never permits travel through solid walls");
            if(ticks[0]==100) carve(level,site.offset(10,0,12),site.offset(10,2,12));
            if(ticks[0]%200==0) PetRosterData.get(level.getServer()).track(pet);
            h.assertTrue(pet.isAlive() && pet.getHealth()>0,"roofed barn caretaker survives: ticks="+ticks[0]+" health="+pet.getHealth()+" removed="+pet.getRemovalReason()+" at="+pet.position()+" damage="+pet.getLastDamageSource());
            var data=CaretakerSettings.snapshot(pet);
            boolean complete=true;for(String species:CaretakerSettings.SPECIES) complete&=data.getIntOr("Count_"+species, 0)>=3;
            if(ticks[0]==6350) h.assertTrue(complete && pet.chest().countItem(Items.EGG)==17,"barn stalled: "+pet.position()+" "+pet.status()+" "+data+" "+PetFlightPath.debug(pet)+" chestEggs="+pet.chest().countItem(Items.EGG)+" petEggs="+pet.inventory().countItem(Items.EGG)+" groundEggs="+level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(site).inflate(40),e->e.getItem().is(Items.EGG)).stream().map(e->e.getItem().getCount()+"@"+e.blockPosition().subtract(site).toShortString()).toList()+" chickens="+level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,new net.minecraft.world.phys.AABB(site).inflate(40),e->e.getType()==net.minecraft.world.entity.EntityTypes.CHICKEN).size());
            if(!complete || pet.chest().countItem(Items.EGG)!=17) return;
            h.assertTrue(crossed[0],"used sole bent entry instead of crossing solid walls");
            for(int z:centers) {
                var gate=level.getBlockState(site.offset(20,0,z));h.assertTrue(gate.is(Blocks.OAK_FENCE_GATE) && !gate.getValue(net.minecraft.world.level.block.FenceGateBlock.OPEN),"gate preserved");
                h.assertTrue(level.getBlockState(site.offset(17,2,z)).is(Blocks.LANTERN),"hanging lantern preserved");
            }
            h.assertTrue(WorkerRoutes.cacheHits(pet)>0,"reuses learned outbound/return route");
            pet.setWorkEnabled(false);pet.discard();level.getChunkSource().removeTicketWithRadius(PetTickets.POST_TELEPORT,PetCompat.chunk(site.offset(12,0,12)),3);
            for(int x=-1;x<=2;x++)for(int z=-1;z<=2;z++) level.setChunkForced(chunks.x()+x,chunks.z()+z,false);
            h.succeed();
        });
    }

    static void carve(net.minecraft.server.level.ServerLevel level,BlockPos one,BlockPos two) {
        for(var p:BlockPos.betweenClosed(one,two)) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
    }
}

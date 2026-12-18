package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class CaretakerBatchGameTests {
    @GameTest(template="empty")
    public void slaughterVisitCollectsEveryNearbyEggAndDepositsTheWholeBatch(GameTestHelper h) {
        var home=site(h,20);whenLoaded(h,home,()-> {
            var pet=care(h,home);pet.slaughter(true);pet.collectEggs(true);pet.animalLimit("chicken",4);
            var pen=home.east(8);animals(h,pen,6,false,EntityType.CHICKEN);move(pet,pen);
            int total=0;
            for(int i=0;i<6;i++) {
                var item=new net.minecraft.world.entity.item.ItemEntity(h.getLevel(),pen.getX()+.5+(i%3)*.3,pen.getY()+.3,pen.getZ()+.5+(i/3)*.3,new ItemStack(Items.EGG,i+1));
                item.setNoPickUpDelay();item.setNoGravity(true);h.getLevel().addFreshEntity(item);total+=i+1;
            }
            NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(pet.inventory().countItem(Items.EGG)==total,"slaughter visit gathers all six reachable egg piles, not one");
            h.assertTrue(count(h,pet,net.minecraft.world.entity.animal.Chicken.class)==5,"eggs do not interrupt the same visit's scheduled chicken slaughter");
            h.assertTrue(h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(pen).inflate(3),e->e.getItem().is(Items.EGG)).isEmpty(),"no reachable eggs remain on pen floor");
            // Finish any scheduled slaughter and return its products together.
            pet.slaughter(false);move(pet,home);
            for(int i=0;i<5;i++) NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(pet.chest().countItem(Items.EGG)==21,"whole egg batch reaches chest exactly once");
            NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty")
    public void eggSettingClosedAndNoviceLeaveEggsAloneAndFullCargoDoesNotDeleteThem(GameTestHelper h) {
        var home=site(h,21);whenLoaded(h,home,()-> {
            var pet=care(h,home);var pen=home.east(3);move(pet,pen);
            var item=new net.minecraft.world.entity.item.ItemEntity(h.getLevel(),pen.getX()+.5,pen.getY()+.3,pen.getZ()+.5,new ItemStack(Items.EGG,12));
            item.setNoPickUpDelay();h.getLevel().addFreshEntity(item);
            pet.collectEggs(false);h.assertTrue(CaretakerEggs.nearby(pet,h.getLevel())==0 && item.isAlive(),"off switch prevents collection");
            pet.collectEggs(true);for(int i=0;i<pet.inventory().getContainerSize();i++) pet.inventory().setItem(i,new ItemStack(Items.DIRT,64));
            h.assertTrue(CaretakerEggs.nearby(pet,h.getLevel())==0 && item.getItem().getCount()==12,"full cargo preserves all ground eggs");
            pet.inventory().clearContent();var saved=new CompoundTag();pet.addAdditionalSaveData(saved);saved.getCompound("Experience").putInt("WorkExperience",0);pet.readAdditionalSaveData(saved);
            h.assertTrue(CaretakerEggs.nearby(pet,h.getLevel())==0 && item.isAlive(),"novice cannot bypass tier-two unlock");
            disconnectOwner(h,pet);pet.discard();item.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=120)
    public void workingCaretakerEscapesStalledHerdWithoutLosingItsTaskOrCargo(GameTestHelper h) {
        var home=site(h,22);PetEntity[] live={null};net.minecraft.world.phys.Vec3[] start={null};int[] ticks={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!h.getLevel().areEntitiesLoaded(new ChunkPos(home).toLong())) return;
                var pet=care(h,home);move(pet,home.east(8));animals(h,home.east(8),4,false);pet.inventory().setItem(0,new ItemStack(Items.EGG,9));
                pet.setWorkEnabled(true);start[0]=pet.position();
                var data=new CompoundTag();pet.addAdditionalSaveData(data);
                var isolated=Sinek.PET_TYPES.get(PetKind.CARETAKER).create(h.getLevel());isolated.readAdditionalSaveData(data);
                isolated.setPos(pet.getX(),pet.getY(),pet.getZ());live[0]=isolated;pet.discard();
            }
            var pet=live[0];ticks[0]++;
            PetFlightPath.to(pet,h.getLevel(),home.east(18).above(),1);
            if(PetCrowdRecovery.tick(pet,h.getLevel())) {
                h.assertTrue(pet.getY()>start[0].y+.9 && pet.position().distanceToSqr(start[0])<=25,"escape stays local and chooses clear air above herd");
                h.assertTrue(pet.inventory().countItem(Items.EGG)==9 && pet.chestPos().equals(home),"cargo and chest assignment survive recovery");
                NewPetWork.cancel(pet);disconnectOwner(h,pet);h.succeed();
            }
            if(ticks[0]==100) h.fail("crowded travelling caretaker never recovered");
        });
    }
    private static void whenLoaded(GameTestHelper h,BlockPos pos,Runnable assertions) {
        boolean[] ran={false};
        h.onEachTick(()-> {
            if(ran[0] || !h.getLevel().areEntitiesLoaded(new ChunkPos(pos).toLong())) return;
            ran[0]=true;assertions.run();
        });
    }
    private static BlockPos site(GameTestHelper h,int zone) {
        var pos=h.absolutePos(new BlockPos(2,16,2)).offset(32768+zone*512,0,32768);
        var c=new ChunkPos(pos);
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            h.getLevel().getChunk(c.x+dx,c.z+dz);
            h.getLevel().setChunkForced(c.x+dx,c.z+dz,true);
        }
        for(var p:BlockPos.betweenClosed(pos.offset(-2,0,-4),pos.offset(20,7,4)))
            h.getLevel().setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(pos.offset(-2,-1,-4),pos.offset(20,-1,4)))
            h.getLevel().setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
        return pos;
    }
    private static void disconnectOwner(GameTestHelper h,PetEntity pet) {
        if(pet==null || pet.getOwnerUUID()==null) return;
        PortTestPlayer.disconnect(h.getLevel().getServer().getPlayerList().getPlayer(pet.getOwnerUUID()));
    }
    private static net.minecraft.world.phys.AABB fullBox(BlockPos a,BlockPos b) {
        return new net.minecraft.world.phys.AABB(
            Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ()),
            Math.max(a.getX(),b.getX())+1,Math.max(a.getY(),b.getY())+1,Math.max(a.getZ(),b.getZ())+1);
    }
    private static PetEntity care(GameTestHelper h,BlockPos home) {
        var level=h.getLevel();var owner=PortTestPlayer.online(h);
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
        WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.CARETAKER);
        var pet=Sinek.PET_TYPES.get(PetKind.CARETAKER).create(level);pet.tame(owner);
        pet.setNoAi(true);pet.setWorkEnabled(false);pet.setFollowing(false);pet.setChest(home);
        pet.setArea(home.offset(-2,0,-4),home.offset(20,6,4));move(pet,home);
        var saved=new CompoundTag();pet.addAdditionalSaveData(saved);saved.getCompound("Experience").putInt("WorkExperience",600);pet.readAdditionalSaveData(saved);
        level.addFreshEntity(pet);return pet;
    }
    private static void move(PetEntity pet,BlockPos pos) {pet.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);}
    private static List<Animal> animals(GameTestHelper h,BlockPos pos,int count,boolean breeding) {
        return animals(h,pos,count,breeding,EntityType.SHEEP);
    }
    private static List<Animal> animals(GameTestHelper h,BlockPos pos,int count,boolean breeding,EntityType<? extends Animal> type) {
        var result=new ArrayList<Animal>();
        for(int i=0;i<count;i++) {
            var animal=type.create(h.getLevel());animal.setNoAi(true);animal.setPersistenceRequired();
            animal.setAge(breeding?0:6000);animal.setPos(pos.getX()+.5+(i%2)*.1,pos.getY()+1,pos.getZ()+.5+(i/2)*.05);
            h.getLevel().addFreshEntity(animal);result.add(animal);
        }
        return result;
    }
    @GameTest(template="empty")
    public void underfilledFarSheepReceiveSharedWheatBeforeMorePopulatedNearbyCows(GameTestHelper h) {
        var home=site(h,5);whenLoaded(h,home,()-> {
            var pet=care(h,home);pet.slaughter(false);pet.animalLimit("cow",20);pet.animalLimit("sheep",20);
            animals(h,home.east(3),12,true,EntityType.COW);animals(h,home.east(18),4,true);
            pet.chest().setItem(0,new ItemStack(Items.WHEAT,64));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());move(pet,home.east(18));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(count(h,pet,net.minecraft.world.entity.animal.Sheep.class)==6 && count(h,pet,net.minecraft.world.entity.animal.Cow.class)==12,
                "shared wheat follows the lower population/target, not fixed species order or distance: "+pet.status());
            h.assertTrue(pet.chest().countItem(Items.WHEAT)==60 && pet.inventory().isEmpty(),"four wheat feed two pairs exactly");
            NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty")
    public void equalStartingPensDoNotRefeedOneSpeciesBeforeTheOtherHasCaughtUp(GameTestHelper h) {
        var home=site(h,6);whenLoaded(h,home,()-> {
            var pet=care(h,home);pet.slaughter(false);pet.animalLimit("cow",20);pet.animalLimit("sheep",20);
            var cows=animals(h,home.east(18),4,true,EntityType.COW);animals(h,home.east(3),4,true);
            pet.chest().setItem(0,new ItemStack(Items.WHEAT,64));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());move(pet,home.east(18));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(count(h,pet,net.minecraft.world.entity.animal.Cow.class)==6,"first cow batch completed");
            // Simulate the next available breeding cycle without waiting five minutes.
            cows.forEach(a->{a.setAge(0);a.resetLove();});move(pet,home);
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());move(pet,home.east(3));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(count(h,pet,net.minecraft.world.entity.animal.Cow.class)==6 && count(h,pet,net.minecraft.world.entity.animal.Sheep.class)==6,
                "nearby sheep catch up before already serviced cows consume shared wheat again");
            h.assertTrue(pet.chest().countItem(Items.WHEAT)==56 && pet.inventory().isEmpty(),"two species consume eight wheat for four babies");
            NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    private static long count(GameTestHelper h,PetEntity pet,Class<? extends Animal> type) {
        return h.getLevel().getEntitiesOfClass(type,fullBox(pet.cornerOne(),pet.cornerTwo()).inflate(1),Animal::isAlive).size();
    }
    @GameTest(template="empty")
    public void screenshotPopulationFiveFarCowsThirteenNearbySheepPrioritizesCows(GameTestHelper h) {
        var home=site(h,9);whenLoaded(h,home,()-> {
            var pet=care(h,home);pet.slaughter(false);pet.animalLimit("cow",20);pet.animalLimit("sheep",20);
            animals(h,home.east(18),5,true,EntityType.COW);animals(h,home.east(3),13,true);
            pet.chest().setItem(0,new ItemStack(Items.WHEAT,4));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());move(pet,home.east(18));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(count(h,pet,net.minecraft.world.entity.animal.Cow.class)==7 && count(h,pet,net.minecraft.world.entity.animal.Sheep.class)==13,
                "the screenshot's 5/20 far cows take priority over 13/20 nearby sheep when adults are ready");
            h.assertTrue(pet.chest().countItem(Items.WHEAT)==0 && pet.inventory().isEmpty(),"limited shared stock goes to the selected two cow pairs exactly");
            NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty")
    public void breedingPriorityUsesEachSpeciesOwnTargetAndSkipsUnavailablePairs(GameTestHelper h) {
        var home=site(h,7);whenLoaded(h,home,()-> {
            var pet=care(h,home);pet.slaughter(false);pet.animalLimit("cow",64);pet.animalLimit("sheep",8);pet.animalLimit("pig",10);
            var cows=animals(h,home.east(3),12,true,EntityType.COW);animals(h,home.east(18),4,true);
            pet.chest().setItem(0,new ItemStack(Items.WHEAT,4));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());move(pet,home.east(3));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(count(h,pet,net.minecraft.world.entity.animal.Cow.class)==14 && count(h,pet,net.minecraft.world.entity.animal.Sheep.class)==4,
                "12/64 cows have priority over 4/8 sheep; absolute counts alone are not comparable");
            // No wheat and no ready cow pair must leave carrot-fed pigs eligible.
            cows.forEach(a->a.setAge(6000));animals(h,home.east(10),4,true,EntityType.PIG);
            pet.chest().setItem(1,new ItemStack(Items.CARROT,4));move(pet,home);
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());move(pet,home.east(10));
            NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
            h.assertTrue(count(h,pet,net.minecraft.world.entity.animal.Pig.class)==6 && pet.chest().countItem(Items.CARROT)==0,
                "species without usable food/ready adults cannot block another species");
            NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=2000)
    public void fourNearbySheepAndFourFarCowsBothBreedThroughNativeFencedFlight(GameTestHelper h) {
        var home=site(h,8);var level=h.getLevel();var chunk=new ChunkPos(home);
        for(int x=-2;x<=3;x++)for(int z=-1;z<=1;z++) {level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        var live=new PetEntity[1];var ticks=new int[1];
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(home.east(34))) return;
                for(var p:BlockPos.betweenClosed(home.offset(-2,0,-4),home.offset(40,7,4))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(home.offset(-2,-1,-4),home.offset(40,-1,4))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
                for(int[] pen:new int[][]{{3,8},{32,37}}) for(int x=pen[0];x<=pen[1];x++)for(int z=-2;z<=2;z++)
                    if(x==pen[0] || x==pen[1] || z==-2 || z==2) level.setBlock(home.offset(x,0,z),Blocks.OAK_FENCE.defaultBlockState(),3);
                var pet=care(h,home);pet.setArea(home.offset(-2,0,-4),home.offset(40,6,4));
                pet.slaughter(false);pet.animalLimit("cow",20);pet.animalLimit("sheep",20);pet.satiety(100);
                animals(h,home.east(5),4,true);animals(h,home.east(34),4,true,EntityType.COW);
                pet.chest().setItem(0,new ItemStack(Items.WHEAT,64));pet.setNoAi(false);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;
                return;
            }
            ticks[0]++;h.assertTrue(live[0].isAlive(),"caretaker remains alive while serving both fenced pens");
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null,"waiting for ticking pens");
            long cows=count(h,pet,net.minecraft.world.entity.animal.Cow.class),sheep=count(h,pet,net.minecraft.world.entity.animal.Sheep.class);
            h.assertTrue(cows==6 && sheep==6,"both species use shared wheat despite pen distance: cows="+cows+" sheep="+sheep+" "+pet.position()+" "+pet.status()+" "+PetFlightPath.debug(pet));
            h.assertTrue(pet.chest().countItem(Items.WHEAT)==56 && pet.inventory().countItem(Items.WHEAT)==0,"eight wheat consumed exactly for four babies");
            var owner=level.getServer().getPlayerList().getPlayer(pet.getOwnerUUID());
            h.assertTrue(owner!=null && pet.distanceToSqr(owner)>512*512,"owner genuinely far from both pens");
            Sinek.LOGGER.info("Caretaker shared-wheat native test: 4 sheep/4 cows became 6/6 in {} entity ticks",ticks[0]);
            pet.setWorkEnabled(false);disconnectOwner(h,pet);pet.discard();
            for(int x=-2;x<=3;x++)for(int z=-1;z<=1;z++) level.setChunkForced(chunk.x+x,chunk.z+z,false);
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=250)
    public void fourCutsShareOneReturnTripThenAllLootIsDeposited(GameTestHelper h) {
        var home=site(h,0);
        var chunk=new ChunkPos(home);
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {h.getLevel().getChunk(chunk.x+x,chunk.z+z);h.getLevel().setChunkForced(chunk.x+x,chunk.z+z,true);}
        var live=new PetEntity[1];var group=new ArrayList<Animal>();
        boolean[] returned={false};int[] cargo={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!h.getLevel().isPositionEntityTicking(home)) return;
                var created=care(h,home);created.slaughter(true);created.animalLimit("sheep",2);
                group.addAll(animals(h,home.east(12),10,false));move(created,home.east(12));live[0]=created;
            }
            var pet=live[0];
            NewPetWork.tick(pet,h.getLevel());int dead=(int)group.stream().filter(a->!a.isAlive()).count();
            h.assertTrue(dead<=4,"never a fifth kill before depositing this trip's products: dead="+dead+" removed="+group.stream().filter(a->a.isRemoved() && a.getHealth()>0).count()+" cargo="+pet.inventory()+" status="+pet.status());
            if(!returned[0]) {
                h.assertTrue(pet.chest().countItem(Items.MUTTON)==0 && pet.chest().countItem(Items.COOKED_MUTTON)==0,"no per-animal deposit detour");
                if(dead==4) {
                    cargo[0]=pet.inventory().countItem(Items.MUTTON);h.assertTrue(cargo[0]>0,"four real deaths produce native loot in carried inventory");
                    returned[0]=true;move(pet,home);
                }
            } else if(pet.inventory().isEmpty()) {
                h.assertTrue(pet.chest().countItem(Items.MUTTON)==cargo[0],"all accumulated meat deposited once without loss or duplication");
                h.assertTrue(group.stream().filter(Animal::isAlive).count()==6,"four animals maximum per trip even when eight are excess");
                NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
                for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) h.getLevel().setChunkForced(chunk.x+x,chunk.z+z,false);
            }
        });
    }
    @GameTest(template="empty")
    public void fourBreedersTakeFourFoodsOnceAndProduceTwoBabies(GameTestHelper h) {
        var home=site(h,1);whenLoaded(h,home,()-> {
        var pet=care(h,home);pet.animalLimit("sheep",6);
        animals(h,home.east(12),4,true);pet.chest().setItem(0,new ItemStack(Items.WHEAT,64));
        NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
        h.assertTrue(pet.chest().countItem(Items.WHEAT)==60 && pet.inventory().countItem(Items.WHEAT)==4,
            "one chest visit loads food for all four selected adults: chest="+pet.chest().countItem(Items.WHEAT)+" carried="+pet.inventory().countItem(Items.WHEAT)+" status="+pet.status());
        move(pet,home.east(12));NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
        var group=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class,
            fullBox(pet.cornerOne(),pet.cornerTwo()).inflate(1),Animal::isAlive);
        h.assertTrue(group.size()==6 && group.stream().filter(Animal::isBaby).count()==2,"four fed sheep form two distinct pairs and two babies");
        h.assertTrue(pet.inventory().isEmpty() && pet.chest().countItem(Items.WHEAT)==60,"exactly four foods consumed, no second chest refill");
        NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty")
    public void breedingBatchShrinksToAvailableFoodAndRemainingPopulationSpace(GameTestHelper h) {
        var home=site(h,2);whenLoaded(h,home,()-> {
        var pet=care(h,home);pet.animalLimit("sheep",5);
        animals(h,home.east(12),4,true);pet.chest().setItem(0,new ItemStack(Items.WHEAT,64));
        NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
        h.assertTrue(pet.chest().countItem(Items.WHEAT)==62 && pet.inventory().countItem(Items.WHEAT)==2,"one free population slot loads only two foods: chest="+pet.chest().countItem(Items.WHEAT)+" carried="+pet.inventory().countItem(Items.WHEAT)+" status="+pet.status());
        move(pet,home.east(12));NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
        var group=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Sheep.class,
            fullBox(pet.cornerOne(),pet.cornerTwo()).inflate(1),Animal::isAlive);
        h.assertTrue(group.size()==5 && pet.chest().countItem(Items.WHEAT)==62,"batch cannot breed past the strict target");
        NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty")
    public void batchRechecksSpeciesToggleAndKeepsTwoAdultsAndAllBabies(GameTestHelper h) {
        var home=site(h,3);whenLoaded(h,home,()-> {
        var pet=care(h,home);pet.slaughter(true);pet.animalLimit("sheep",2);
        var group=animals(h,home.east(12),8,false);group.get(7).setBaby(true);move(pet,home.east(12));
        NewPetWork.tick(pet,h.getLevel());h.assertTrue(group.stream().filter(a->!a.isAlive()).count()==1,"first batch cut occurs");
        pet.speciesSlaughter("sheep",false);NewPetWork.tick(pet,h.getLevel());move(pet,home);
        NewPetWork.tick(pet,h.getLevel());NewPetWork.tick(pet,h.getLevel());
        h.assertTrue(group.stream().filter(a->!a.isAlive()).count()==1 && group.get(7).isAlive(),"turning off species cutting cancels remaining victims immediately");
        h.assertTrue(pet.chest().countItem(Items.MUTTON)>0,"already collected products still reach chest after toggle");
        NewPetWork.cancel(pet);disconnectOwner(h,pet);pet.discard();h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=650)
    public void caretakerReturnsOverCarpetOnFenceWhileOwnerIsFarAway(GameTestHelper h) {
        var home=site(h,4);var level=h.getLevel();var chunk=new ChunkPos(home);
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);}
        var pet=new PetEntity[1];
        h.onEachTick(()-> {
            if(pet[0]!=null || !level.isPositionEntityTicking(home)) return;
            for(var p:BlockPos.betweenClosed(home.offset(-2,-1,-4),home.offset(20,-1,4))) level.setBlock(p,Blocks.BEDROCK.defaultBlockState(),2);
            for(int x=5;x<=10;x++) for(int z=-2;z<=2;z++) if(x==5 || x==10 || z==-2 || z==2) {
                var fence=home.offset(x,0,z);level.setBlock(fence,Blocks.OAK_FENCE.defaultBlockState(),3);level.setBlock(fence.above(),Blocks.WHITE_CARPET.defaultBlockState(),3);
            }
            var care=care(h,home);care.setNoAi(false);care.setPos(home.getX()+7.5,home.getY()+.18,home.getZ()+.5);
            care.inventory().setItem(0,new ItemStack(Items.LEATHER,7));care.satiety(100);care.setWorkEnabled(true);PetWorkChunks.track(care);pet[0]=care;
        });
        h.succeedWhen(()-> {
            var care=pet[0];h.assertTrue(care!=null,"waiting for native entity ticking");
            h.assertTrue(care.chest().countItem(Items.LEATHER)==7,"actual flight crosses fence/carpet and deposits without pushing: home="+home+" "+care.position()+" "+care.status()+" "+PetFlightPath.debug(care));
            var owner=level.getServer().getPlayerList().getPlayer(care.getOwnerUUID());
            h.assertTrue(owner!=null && care.distanceToSqr(owner)>512*512,"owner is genuinely far away during native job ticks");
            h.assertTrue(care.isAlive() && care.inventory().countItem(Items.LEATHER)==0,"return delivers all products and does not suffocate");
            care.setWorkEnabled(false);disconnectOwner(h,care);care.discard();
            for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) level.setChunkForced(chunk.x+x,chunk.z+z,false);
            h.succeed();
        });
    }
}

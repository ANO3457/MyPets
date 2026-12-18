package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class FoodBasketCountGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE)
    public void sharedFoodStockLeavesAReserveForOtherPetsAndConservesItems(GameTestHelper h) {
        var a=basket(h,8);var owner=h.makeMockServerPlayerInLevel();WorkChestAccess.mark(h.getLevel(),a,owner.getUUID(),ChestRole.FOOD);var stock=WorkChestAccess.at(h.getLevel(),a);
        var first=pet(h,PetKind.LOADER,owner,a);var second=pet(h,PetKind.LOADER,owner,a);var third=pet(h,PetKind.COURIER,owner,a);
        first.setFoodBasket(a);second.setFoodBasket(a);third.setFoodBasket(a);stock.setItem(0,new ItemStack(Items.APPLE,64));
        for(var p:new PetEntity[]{first,second,third}) {FoodSupply.tick(p,h.getLevel());FoodSupply.tick(p,h.getLevel());}
        h.assertTrue(first.foodInventory().countItem(Items.APPLE)==22 && second.foodInventory().countItem(Items.APPLE)==22 && third.foodInventory().countItem(Items.APPLE)==20,"first visitor cannot take all shared food; each pet gets enough to eat: "+first.foodInventory().countItem(Items.APPLE)+"/"+second.foodInventory().countItem(Items.APPLE)+"/"+third.foodInventory().countItem(Items.APPLE)+" stock="+stock.countItem(Items.APPLE)+" sat="+first.satiety()+"/"+second.satiety()+"/"+third.satiety()+" role="+ChestRegistry.get(h.getLevel().getServer()).at(h.getLevel(),a)+" dist="+first.distanceToSqr(a.getX()+.5,a.getY()+1,a.getZ()+.5)+" complete="+PetFlightPath.completeRoutes(first)+" reach="+PetFlightPath.chestReachableAt(first,h.getLevel(),first.position(),a,12)+" allowance="+PetRosterData.get(h.getLevel().getServer()).foodAllowance(first,h.getLevel(),a,stock)+" basketPos="+first.foodBasketPos()+" pos="+first.position()+" bb="+first.getBbHeight()+" state="+h.getLevel().getBlockState(a)+" hit="+((java.util.function.Supplier<String>)()->{var eye=first.position().add(0,first.getBbHeight()*.5,0);var r=h.getLevel().clip(new net.minecraft.world.level.ClipContext(eye,net.minecraft.world.phys.Vec3.atCenterOf(a),net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,first));return r.getType()+"@"+r.getBlockPos()+" "+h.getLevel().getBlockState(r.getBlockPos());}).get());
        h.assertTrue(stock.isEmpty(),"64 apples conserved across all three packs");
        stock.setItem(0,new ItemStack(Items.APPLE,32));FoodSupply.tick(first,h.getLevel());FoodSupply.tick(first,h.getLevel());
        h.assertTrue(first.foodInventory().countItem(Items.APPLE)==32 && stock.countItem(Items.APPLE)==22,"refill includes food already held by peers rather than draining their share again");
        first.discard();second.discard();third.discard();h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void singlePetKeepsFullFoodPackAndRemovingOtherFeedersReleasesReserve(GameTestHelper h) {
        var a=basket(h,11);var owner=h.makeMockServerPlayerInLevel();WorkChestAccess.mark(h.getLevel(),a,owner.getUUID(),ChestRole.FOOD);var stock=WorkChestAccess.at(h.getLevel(),a);
        var first=pet(h,PetKind.MINER,owner,a);var other=pet(h,PetKind.LOADER,owner,a);first.setFoodBasket(a);other.setFoodBasket(a);
        for(int i=0;i<3;i++)stock.setItem(i,new ItemStack(Items.APPLE,64));
        FoodSupply.tick(first,h.getLevel());FoodSupply.tick(first,h.getLevel());
        h.assertTrue(first.foodInventory().countItem(Items.APPLE)==96 && stock.countItem(Items.APPLE)==96,"shared stock splits among two linked feeders");
        other.discard();FoodSupply.tick(first,h.getLevel());FoodSupply.tick(first,h.getLevel());
        h.assertTrue(first.foodInventory().countItem(Items.APPLE)==192 && stock.isEmpty(),"one remaining feeder can fill its original three-slot pack completely");
        first.discard();h.succeed();
    }
    private static BlockPos basket(GameTestHelper h,int x) {
        var pos=h.absolutePos(new BlockPos(x,2,2));h.getLevel().setBlock(pos,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);/* newer empty test structures have a barrier ceiling here; the pet stands in this cell */h.getLevel().setBlock(pos.above(),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);return pos;
    }
    private static PetEntity pet(GameTestHelper h,PetKind kind,ServerPlayer owner,BlockPos pos) {
        var pet=Sinek.PET_TYPES.get(kind).create(h.getLevel());pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);pet.setWorkEnabled(false);
        pet.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);h.getLevel().addFreshEntity(pet);return pet;
    }
    private static int users(GameTestHelper h,BlockPos pos) {return PetRosterData.get(h.getLevel().getServer()).foodUsers(h.getLevel(),pos);}
    @GameTest(template=EMPTY_STRUCTURE)
    public void sharedBasketCountsEachProfessionOnceAndMovesAndDeathsReduceIt(GameTestHelper h) {
        var a=basket(h,2);var b=basket(h,5);var first=h.makeMockServerPlayerInLevel();var second=h.makeMockServerPlayerInLevel();
        var pets=new java.util.ArrayList<PetEntity>();int number=0;
        for(var kind:PetKind.values()) {
            var pet=pet(h,kind,number++%2==0?first:second,a);pets.add(pet);pet.setFoodBasket(a);pet.setFoodBasket(a);PetRosterData.get(h.getLevel().getServer()).track(pet);
            h.assertTrue(users(h,a)==number,"same connection/track is idempotent across both owners and every profession");
        }
        var moved=pets.get(0);moved.setFoodBasket(b);
        h.assertTrue(users(h,a)==pets.size()-1 && users(h,b)==1,"reassignment immediately decrements old and increments new basket");
        var dead=pets.get(1);dead.setHealth(0);dead.die(dead.damageSources().generic());
        h.assertTrue(users(h,a)==pets.size()-2 && users(h,b)==1,"real pet death immediately removes its feeding connection");
        moved.satiety(100);moved.setWorkEnabled(false);h.assertTrue(users(h,b)==1,"full hunger and paused work still retain feeding membership");
        for(var pet:pets)pet.discard();h.assertTrue(users(h,a)==0 && users(h,b)==0,"discarded pets cannot remain as stale feeders");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=60)
    public void unloadedConnectionsPersistAcrossRosterSaveWithoutDimensionCollisions(GameTestHelper h) {
        var a=basket(h,2);var owner=h.makeMockServerPlayerInLevel();var pet=pet(h,PetKind.MINER,owner,a);pet.setFoodBasket(a);
        var savedPet=new CompoundTag();h.assertTrue(pet.save(savedPet),"pet saved before chunk unload");
        var roster=PetRosterData.get(h.getLevel().getServer());var savedRoster=roster.save(new net.minecraft.nbt.CompoundTag(),h.getLevel().registryAccess());
        var restoredRoster=PetRosterData.load(savedRoster);
        h.assertTrue(restoredRoster.foodUsers(h.getLevel(),a)==1,"saved connection contributes even when its pet is unloaded");
        h.assertTrue(restoredRoster.foodUsers(h.getLevel().getServer().getLevel(Level.NETHER),a)==0,"same coordinates in Nether do not share a basket count");
        pet.remove(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
        h.assertTrue(users(h,a)==1,"chunk unload preserves feeding membership");
        h.runAfterDelay(3,()-> {
            var reloaded=Sinek.PET_TYPES.get(PetKind.MINER).create(h.getLevel());reloaded.load(savedPet);h.assertTrue(h.getLevel().addFreshEntity(reloaded),"native entity reload accepted");
            roster.track(reloaded);h.assertTrue(users(h,a)==1,"reloading the same UUID does not double count");reloaded.discard();h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void pouchCaptureRemovesFeederAndNearbyReleaseRestoresIt(GameTestHelper h) {
        var a=basket(h,2);var owner=h.makeMockServerPlayerInLevel();owner.setPos(a.getX()+.5,a.getY()+1,a.getZ()+.5);
        var pet=pet(h,PetKind.FARMER,owner,a);pet.setFoodBasket(a);var id=pet.getUUID();var bag=new ItemStack(Sinek.PET_POUCH);
        PetPouchItem.capture(pet,owner,bag);h.assertTrue(pet.isRemoved() && users(h,a)==0,"captured pet is excluded while inside pouch");
        PetRosterData.get(h.getLevel().getServer()).track(pet);h.assertTrue(users(h,a)==0,"stale removed instance cannot restore its connection");
        h.assertTrue(PetPouchItem.release(owner,bag,id,a.east(2).above()),"pet released in nearby safe air");
        h.assertTrue(users(h,a)==1,"release restores existing feeding assignment exactly once");
        var live=PetRosterData.findLoaded(owner.server,id);live.discard();h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void actualSharedMenuSynchronizesLiveCountAndKeepsStorageSortingAndShiftClick(GameTestHelper h) {
        var a=basket(h,2);var b=basket(h,5);var owner=h.makeMockServerPlayerInLevel();var visitor=h.makeMockServerPlayerInLevel();
        visitor.setPos(a.getX()+.5,a.getY()+1,a.getZ()+.5);
        var block=Sinek.WORK_CHESTS.get(ChestRole.FOOD);block.useWithoutItem(h.getLevel().getBlockState(a),h.getLevel(),a,visitor,new BlockHitResult(Vec3.atCenterOf(a),net.minecraft.core.Direction.UP,a,false));
        h.assertTrue(visitor.containerMenu instanceof FoodBasketMenu,"real basket opens its counter menu for another player");
        var menu=(FoodBasketMenu)visitor.containerMenu;h.assertTrue(menu.linkedPets()==0 && menu.getContainer().getContainerSize()==36 && menu.getRowCount()==4,"counter menu preserves all four storage rows");
        var pet=pet(h,PetKind.WOODCUTTER,owner,a);pet.setFoodBasket(a);menu.broadcastChanges();h.assertTrue(menu.linkedPets()==1,"open menu updates after binding without reopening");
        pet.setFoodBasket(b);menu.broadcastChanges();h.assertTrue(menu.linkedPets()==0,"open menu updates after moving feeder");
        pet.setFoodBasket(a);pet.setHealth(0);pet.die(pet.damageSources().generic());menu.broadcastChanges();h.assertTrue(menu.linkedPets()==0,"open menu updates after death");
        menu.getContainer().setItem(0,new ItemStack(Items.APPLE,5));menu.getContainer().setItem(1,new ItemStack(Items.COAL,3));
        h.assertTrue(!menu.quickMoveStack(visitor,0).isEmpty() && visitor.getInventory().countItem(Items.APPLE)==5,"standard quick move still transfers food to player");
        h.assertTrue(ChestSortPackets.sortOpen(visitor,menu.containerId) && menu.getContainer().countItem(Items.COAL)==3,"existing sort action remains compatible and preserves inventory");
        var client=new FoodBasketMenu(menu.containerId,visitor.getInventory());client.setData(0,-1);client.setData(1,1);h.assertTrue(client.linkedPets()==131071,"two synchronized short slots preserve full count without signed overflow");
        visitor.closeContainer();pet.discard();h.succeed();
    }
}

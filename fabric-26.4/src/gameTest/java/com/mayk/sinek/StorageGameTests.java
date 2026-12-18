package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.block.Blocks;

public class StorageGameTests {
    private static java.util.Map<String,Integer> contents(net.minecraft.world.Container storage) {
        var result=new java.util.HashMap<String,Integer>();
        for(int i=0;i<storage.getContainerSize();i++) {var stack=storage.getItem(i);if(!stack.isEmpty())
            result.merge(PetCompat.saveStack(GT.access(),stack.copyWithCount(1)).toString(),stack.getCount(),Integer::sum);}
        return result;
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void sortingGroupsWoodAndCropsAndConservesDistinctNbtAndStackLimits(GameTestHelper h) {
        var storage=new SimpleContainer(54);
        storage.setItem(10,new ItemStack(Items.OAK_LOG,31));storage.setItem(20,new ItemStack(Items.OAK_LOG,40));
        storage.setItem(3,new ItemStack(Items.BIRCH_LOG,4));storage.setItem(41,new ItemStack(Items.OAK_PLANKS,12));
        storage.setItem(8,new ItemStack(Items.WHEAT_SEEDS,15));storage.setItem(0,new ItemStack(Items.CARROT,11));
        storage.setItem(14,new ItemStack(CompatibilityFixtures.MOD_FRUIT,7));storage.setItem(45,new ItemStack(Items.OAK_SAPLING,3));
        storage.setItem(4,new ItemStack(Items.ENDER_PEARL,9));storage.setItem(9,new ItemStack(Items.ENDER_PEARL,10));
        var named=new ItemStack(Items.DIAMOND,3);GT.named(named, Component.literal("A"));storage.setItem(29,named);
        var other=new ItemStack(Items.DIAMOND,2);GT.named(other, Component.literal("B"));storage.setItem(30,other);
        var sword=new ItemStack(Items.IRON_SWORD);sword.setDamageValue(10);storage.setItem(38,sword);
        var second=new ItemStack(Items.IRON_SWORD);second.setDamageValue(11);storage.setItem(39,second);
        var before=contents(storage);h.assertTrue(ChestSorting.sort(storage),"sort succeeds");
        h.assertTrue(contents(storage).equals(before),"counts, custom names, damage and mod item conserved");
        h.assertTrue(storage.getItem(0).is(Items.BIRCH_LOG) && storage.getItem(1).is(Items.OAK_LOG)
            && storage.getItem(1).getCount()==64 && storage.getItem(2).getCount()==7 && storage.getItem(3).is(Items.OAK_PLANKS),"wood families grouped and stacks merged");
        boolean empty=false;
        for(int i=0;i<storage.getContainerSize();i++) {var stack=storage.getItem(i);
            if(stack.isEmpty()) empty=true;else h.assertTrue(!empty && stack.getCount()<=stack.getMaxStackSize(),"compact slots and native stack limits");}
        var once=contents(storage).toString()+java.util.stream.IntStream.range(0,storage.getContainerSize()).mapToObj(i->storage.getItem(i).toString()).toList();ChestSorting.sort(storage);
        h.assertTrue(once.equals(contents(storage).toString()+java.util.stream.IntStream.range(0,storage.getContainerSize()).mapToObj(i->storage.getItem(i).toString()).toList()),"second sort is stable");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void openDepotSortsEveryPageAndKeepsCurrentPageAndPlayerInventory(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();var storage=new SimpleContainer(216);
        storage.setItem(0,new ItemStack(Items.OAK_LOG,20));storage.setItem(215,new ItemStack(Items.OAK_LOG,30));
        storage.setItem(160,new ItemStack(Items.CARROT,12));storage.setItem(70,new ItemStack(Items.DIAMOND,6));
        owner.getInventory().setItem(0,new ItemStack(Items.APPLE,17));var before=contents(storage);var playerBefore=contents(owner.getInventory());
        var menu=new DepotMenu(19,owner.getInventory(),storage);owner.containerMenu=menu;
        menu.clickMenuButton(owner,1);menu.clickMenuButton(owner,1);
        h.assertTrue(ChestSortPackets.sortOpen(owner,19),"authorized open menu sorts server storage");
        h.assertTrue(menu.page()==2 && storage.getItem(0).is(Items.OAK_LOG) && storage.getItem(0).getCount()==50,"all pages merge without changing selected page");
        h.assertTrue(contents(storage).equals(before) && contents(owner.getInventory()).equals(playerBefore),"full depot and player inventory conserved");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void sortingRejectsStaleMenuCursorAndOutOfReachChest(GameTestHelper h) {
        var owner=h.makeMockServerPlayerInLevel();var pos=h.absolutePos(new BlockPos(2,2,2));var level=h.getLevel();
        level.setBlock(pos,Blocks.CHEST.defaultBlockState(),3);var storage=WorkChestAccess.at(level,pos);storage.setItem(10,new ItemStack(Items.CARROT,9));
        owner.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        var menu=ChestMenu.threeRows(20,owner.getInventory(),storage);owner.containerMenu=menu;var before=contents(storage);
        h.assertTrue(!ChestSortPackets.sortOpen(owner,21),"stale menu cannot sort another open container");
        menu.setCarried(new ItemStack(Items.DIAMOND));h.assertTrue(!ChestSortPackets.sortOpen(owner,20),"carried cursor blocks sort");menu.setCarried(ItemStack.EMPTY);
        owner.setPos(pos.getX()+100,pos.getY(),pos.getZ());h.assertTrue(!ChestSortPackets.sortOpen(owner,20),"out of reach chest rejected");
        h.assertTrue(contents(storage).equals(before),"rejected requests leave inventory untouched");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=100)
    public void twoPlayersBindAndFeedTheirOwnPetsFromOneSharedBasket(GameTestHelper h) {
        var level=h.getLevel();var first=h.makeMockServerPlayerInLevel();var second=h.makeMockServerPlayerInLevel();
        var pos=h.absolutePos(new BlockPos(2,2,2));level.setBlock(pos,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);
        var registry=ChestRegistry.get(level.getServer());registry.put(level,pos,first.getUUID(),ChestRole.FOOD);
        var basket=WorkChestAccess.at(level,pos);for(int i=0;i<8;i++) basket.setItem(i,new ItemStack(Items.CARROT,64));
        for(var owner:new net.minecraft.server.level.ServerPlayer[]{first,second}) {
            var pet=Sinek.PET_TYPES.get(PetKind.ALCHEMIST).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setPos(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);pet.satiety(15);level.addFreshEntity(pet);
            var wand=new ItemStack(Sinek.FOOD_WAND);owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,wand);FoodWandItem.bind(pet,owner,wand);
            Sinek.FOOD_WAND.useOn(new net.minecraft.world.item.context.UseOnContext(owner,net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),net.minecraft.core.Direction.UP,pos,false)));
            h.assertTrue(pos.equals(pet.foodBasketPos()) && pet.foodBasketAvailable(level),"each player binds their own pet to the same shared basket");
            FoodSupply.tick(pet,level);FoodSupply.tick(pet,level);
            h.assertTrue(pet.foodInventory().countItem(Items.CARROT)==192,"each pet receives actual food without ownership barrier");pet.discard();
        }
        h.assertTrue(basket.countItem(Items.CARROT)==128 && registry.at(level,pos).owner().equals(first.getUUID()),"no duplicate food or ownership overwrite");h.succeed();
    }
    @GameTest(skyAccess=true,maxTicks=180)
    public void courierListsSelectsAndStocksOtherPlayersBasket(GameTestHelper h) {
        var level=h.getLevel();var creator=h.makeMockServerPlayerInLevel();var owner=h.makeMockServerPlayerInLevel();
        var home=h.absolutePos(new BlockPos(1,2,1));var basket=home.east(2);
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.COURIER);
        level.setBlock(basket,Sinek.WORK_CHESTS.get(ChestRole.FOOD).defaultBlockState(),3);ChestRegistry.get(level.getServer()).put(level,basket,creator.getUUID(),ChestRole.FOOD);
        var pet=Sinek.PET_TYPES.get(PetKind.COURIER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setNoAi(true);pet.setFollowing(false);pet.setChest(home);
        pet.setPos(home.getX()+.5,home.getY()+1,home.getZ()+.5);level.addFreshEntity(pet);var roster=PetRosterData.get(level.getServer());roster.track(pet);
        h.assertTrue(roster.basketRows(pet.getUUID(),level).stream().anyMatch(row->((net.minecraft.nbt.CompoundTag)row).getLongOr("Key", 0L)==basket.asLong()),"shared basket appears in both courier menu data");
        h.assertTrue(roster.toggleCourierBasket(owner,pet.getUUID(),basket.asLong()),"owner selects another player's basket");
        h.assertTrue(!roster.toggleCourierBasket(creator,pet.getUUID(),basket.asLong()),"shared food does not grant control of another player's pet");
        pet.chest().setItem(0,new ItemStack(Items.CARROT,12));h.onEachTick(()->NewPetWork.tick(pet,level));
        h.succeedWhen(()-> {
            h.assertTrue(WorkChestAccess.at(level,basket).countItem(Items.CARROT)==12 && pet.chest().countItem(Items.CARROT)==0 && pet.inventory().isEmpty(),"selected shared basket stocked once");
            NewPetWork.cancel(pet);pet.discard();h.succeed();
        });
    }
}

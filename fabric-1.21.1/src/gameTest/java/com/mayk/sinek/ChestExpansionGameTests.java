package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.ChestType;

public class ChestExpansionGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE)
    public void bothOpenMenusCloseBeforeInventoryIsJoined(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var visitor=h.makeMockServerPlayerInLevel();var home=h.absolutePos(new BlockPos(2,2,20));
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.MINER);var original=(WorkChestBlockEntity)level.getBlockEntity(home);
        original.setItem(0,new ItemStack(Items.APPLE,7));level.setBlock(home.east(),Blocks.CHEST.defaultBlockState(),3);
        var normal=(net.minecraft.world.level.block.entity.ChestBlockEntity)level.getBlockEntity(home.east());normal.setItem(0,new ItemStack(Items.DIAMOND,11));
        owner.openMenu(original);visitor.openMenu(normal);h.assertTrue(owner.containerMenu!=owner.inventoryMenu && visitor.containerMenu!=visitor.inventoryMenu,"both old menus really open");
        ChestExpansion.tick(level,home);h.assertTrue(owner.containerMenu==owner.inventoryMenu && visitor.containerMenu==visitor.inventoryMenu,"both stale menus closed");
        h.assertTrue(WorkChestAccess.at(level,home).countItem(Items.APPLE)==7 && WorkChestAccess.at(level,home).countItem(Items.DIAMOND)==11,"closing menus conserves both inventories");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void appendedNormalChestInheritsEveryJobOwnerTierAndPreservesContents(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();int zone=0;
        for(var role:new ChestRole[]{ChestRole.MINER,ChestRole.FARMER,ChestRole.WOODCUTTER,ChestRole.CARETAKER,ChestRole.COURIER,ChestRole.ALCHEMIST,ChestRole.ALCHEMIST_OUTPUT}) {
            var home=h.absolutePos(new BlockPos(2+zone++*4,2,2));level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),role);
            var original=(WorkChestBlockEntity)level.getBlockEntity(home);original.upgradeTier(3);original.setItem(0,new ItemStack(Items.APPLE,7));
            var normal=home.east();level.setBlock(normal,Blocks.CHEST.defaultBlockState(),3);var before=(net.minecraft.world.Container)level.getBlockEntity(normal);
            var named=new ItemStack(Items.DIAMOND,11);GT.named(named,net.minecraft.network.chat.Component.literal("Kept name"));before.setItem(5,named);
            ChestExpansion.tick(level,home);var joined=WorkChestAccess.at(level,home);
            h.assertTrue(normal.equals(WorkChestAccess.partner(level,home)) && joined.getContainerSize()==ChestMastery.size(role,3)*2,"normal chest joins "+role);
            h.assertTrue(joined.countItem(Items.APPLE)==7 && joined.countItem(Items.DIAMOND)==11 && ((WorkChestBlockEntity)level.getBlockEntity(normal)).tier()==3,"contents and tier retained "+role);
            var entry=ChestRegistry.get(level.getServer()).at(level,normal);h.assertTrue(entry.owner().equals(owner.getUUID()) && entry.role()==role && !ChestMastery.canAssign(level,normal,1),"ownership and mastery floor retained");
            h.assertTrue(((net.minecraft.world.Container)level.getBlockEntity(normal)).getItem(5).getHoverName().getString().equals("Kept name"),"NBT retained");
        }h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void trappedWrongFacingFoodAndAmbiguousTriplesStaySeparate(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();
        for(int zone=0;zone<4;zone++) {
            var home=h.absolutePos(new BlockPos(2+zone*5,2,8));var role=zone==2?ChestRole.FOOD:ChestRole.MINER;
            level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),role);
            var candidate=zone==0?Blocks.TRAPPED_CHEST.defaultBlockState():Blocks.CHEST.defaultBlockState();
            if(zone==1)candidate=candidate.setValue(WorkChestBlock.FACING,net.minecraft.core.Direction.SOUTH);
            level.setBlock(home.east(),candidate,3);if(zone==3)level.setBlock(home.west(),Blocks.CHEST.defaultBlockState(),3);
            ChestExpansion.tick(level,home);h.assertTrue(WorkChestAccess.partner(level,home)==null && level.getBlockState(home.east()).is(zone==0?Blocks.TRAPPED_CHEST:Blocks.CHEST),"unsafe/ambiguous expansion blocked "+zone);
        }h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=120)
    public void lateChestPlacementJoinsThroughNativeBlockTick(GameTestHelper h) {
        var level=h.getLevel();var owner=h.makeMockServerPlayerInLevel();var home=h.absolutePos(new BlockPos(2,2,14));
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.FARMER);
        h.runAfterDelay(25,()->{level.setBlock(home.east(),Blocks.CHEST.defaultBlockState(),3);((net.minecraft.world.Container)level.getBlockEntity(home.east())).setItem(0,new ItemStack(Items.CARROT,19));});
        h.succeedWhen(()->{h.assertTrue(home.east().equals(WorkChestAccess.partner(level,home)) && WorkChestAccess.at(level,home).countItem(Items.CARROT)==19,"normal chest placed later joins itself with inventory intact: home="+level.getBlockState(home)+" east="+level.getBlockState(home.east())+" partner="+WorkChestAccess.partner(level,home)+" reg="+ChestRegistry.get(level.getServer()).at(level,home)+" regEast="+ChestRegistry.get(level.getServer()).at(level,home.east())+" be="+level.getBlockEntity(home)+" carrots="+(WorkChestAccess.at(level,home)==null?-1:WorkChestAccess.at(level,home).countItem(Items.CARROT)));h.succeed();});
    }
}

package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public class FridgeGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE)
    public void compactTraysKeepExactQuantitiesBoundModelsAndStayInsideShelves(GameTestHelper h) {
        for(boolean block:new boolean[]{false,true})for(var part:FridgeBlock.Part.values())for(int index=0;index<6;index++)for(int count:new int[]{1,2,16,64,65,128,3456}) {
            var counts=new java.util.ArrayList<Integer>();int remaining=count;
            while(remaining>0){int n=Math.min(64,remaining);counts.add(n);remaining-=n;}
            var group=new FridgeShelves.Group(new ItemStack(block?Items.IRON_BLOCK:Items.CARROT),counts);
            var tray=FridgeShelfDisplay.tray(group,index,part,block);
            h.assertTrue(tray.count()==count && tray.layers().size()<=(block?9:24),"exact label and bounded geometry even for 54 full stacks");
            if(count==1)h.assertTrue(tray.layers().size()==1,"one stored item shows one model");
            float floor=index<3?.46875F:(part==FridgeBlock.Part.UPPER?.03125F:.05F),ceiling=index<3?.95F:.4375F;
            for(var layer:tray.layers()) {
                if(block)h.assertTrue(layer.depth()==layer.scale() && layer.pitch()==0,"block items keep real cube proportions");
                double a=Math.toRadians(layer.pitch()),s=Math.toRadians(layer.spin());
                for(int x:new int[]{-1,1})for(int y:new int[]{-1,1})for(int z:new int[]{-1,1}) {
                    double X=x*.5*layer.scale(),Y=y*.5*layer.scale(),Z=z*(block?.5:.03125)*layer.depth();
                    double xx=X*Math.cos(s)-Y*Math.sin(s),yy=X*Math.sin(s)+Y*Math.cos(s);
                    double py=layer.y()+yy*Math.cos(a)-Z*Math.sin(a),pz=layer.z()+yy*Math.sin(a)+Z*Math.cos(a);
                    h.assertTrue(Math.abs(layer.x()+xx)<.40625 && pz>-.46875 && pz<.3125 && py>=floor+.009-1e-5 && py<ceiling,"item sample fits walls and both shelf levels");
                }
            }
        }
        var preview=new com.google.gson.JsonArray();var demoItems=java.util.List.of(Items.CARROT,Items.APPLE,Items.POTATO,Items.BREAD,Items.MELON_SLICE,Items.WHEAT);
        int[] totals={1,2,16,64,65,128};var gson=new com.google.gson.GsonBuilder().setPrettyPrinting().create();
        for(int i=0;i<6;i++) {
            var counts=new java.util.ArrayList<Integer>();int left=totals[i];while(left>0){int n=Math.min(64,left);counts.add(n);left-=n;}
            var row=new com.google.gson.JsonObject();row.addProperty("item",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(demoItems.get(i)).toString());
            row.add("tray",gson.toJsonTree(FridgeShelfDisplay.tray(new FridgeShelves.Group(new ItemStack(demoItems.get(i)),counts),i,FridgeBlock.Part.SINGLE,false)));preview.add(row);
        }
        try {java.nio.file.Files.writeString(java.nio.file.Path.of("../fridge-shelf-display.json"),gson.toJson(preview),java.nio.charset.StandardCharsets.UTF_8);}
        catch(java.io.IOException failure){throw new RuntimeException(failure);}h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void shelfPilesTrackIndividualCountsAndStartAnotherStack(GameTestHelper h) {
        var storage=new net.minecraft.world.SimpleContainer(8);
        for(int count:new int[]{1,2,63,64,65,128,129}) {
            storage.clearContent();int remaining=count;
            for(int slot=0;remaining>0;slot++) {int n=Math.min(64,remaining);storage.setItem(slot,new ItemStack(Items.CARROT,n));remaining-=n;}
            var piles=FridgeShelves.piles(FridgeShelves.groups(storage).get(0));
            h.assertTrue(piles.stream().mapToInt(Integer::intValue).sum()==count && piles.size()==(count+63)/64,"exact individual layers and stack count: "+count);
            h.assertTrue(piles.get(piles.size()-1)==(count%64==0?64:count%64),"last pile starts at one and grows independently");
        }
        storage.clearContent();storage.setItem(0,new ItemStack(Items.EGG,16));storage.setItem(1,new ItemStack(Items.EGG,1));
        h.assertTrue(FridgeShelves.piles(FridgeShelves.groups(storage).get(0)).equals(java.util.List.of(16,1)),"actual 16-item stack limit is respected");
        storage.clearContent();storage.setItem(0,new ItemStack(Items.APPLE,3));storage.setItem(1,new ItemStack(Items.APPLE,5));
        h.assertTrue(FridgeShelves.piles(FridgeShelves.groups(storage).get(0)).equals(java.util.List.of(8)) && storage.countItem(Items.APPLE)==8,"fragmented stacks display one pile without modifying inventory");h.succeed();
    }
    private static BlockPos pos(GameTestHelper h,int x,int y,int z) {return h.absolutePos(new BlockPos(x,y,z));}
    private static void place(GameTestHelper h,BlockPos pos) {
        var player=h.makeMockServerPlayerInLevel();player.setYRot(180);
        var stack=new ItemStack(Sinek.FRIDGE_ITEM);
        var context=new BlockPlaceContext(player,InteractionHand.MAIN_HAND,stack,
            new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0,.5,0),Direction.UP,pos.below(),false));
        h.assertTrue(Sinek.FRIDGE_ITEM.useOn(context).consumesAction(),"real block item places fridge");
        h.assertTrue(h.getLevel().getBlockState(pos).is(Sinek.FRIDGE),"fridge placed at intended supported block position");
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void verticalPairWorksInBothPlacementOrdersAndThirdStaysSeparate(GameTestHelper h) {
        var level=h.getLevel();var lower=pos(h,1,2,1);
        level.setBlock(lower.below(),Blocks.STONE.defaultBlockState(),3);place(h,lower);
        h.assertTrue(FridgeBlock.inventory(level,lower).getContainerSize()==27,"single fridge holds 27 slots");
        place(h,lower.above());
        h.assertTrue(level.getBlockState(lower).getValue(FridgeBlock.PART)==FridgeBlock.Part.LOWER
            && level.getBlockState(lower.above()).getValue(FridgeBlock.PART)==FridgeBlock.Part.UPPER,"real item placement forms vertical pair");
        var bottom=(FridgeBlockEntity)level.getBlockEntity(lower);var top=(FridgeBlockEntity)level.getBlockEntity(lower.above());
        bottom.setItem(0,new ItemStack(Items.CARROT,11));top.setItem(0,new ItemStack(Items.APPLE,7));
        var first=FridgeBlock.inventory(level,lower);var second=FridgeBlock.inventory(level,lower.above());
        h.assertTrue(first.getContainerSize()==54 && second.getContainerSize()==54
            && first.getItem(0).is(Items.APPLE) && second.getItem(27).is(Items.CARROT),"either door exposes the same top-first 54-slot inventory");
        place(h,lower.above(2));h.assertTrue(FridgeBlock.inventory(level,lower.above(2)).getContainerSize()==27,"third unit cannot join existing pair");
        var reverse=pos(h,4,2,1);level.setBlock(reverse.below(),Blocks.STONE.defaultBlockState(),3);
        level.setBlock(reverse,Sinek.FRIDGE.defaultBlockState(),3);place(h,reverse.above());
        level.destroyBlock(reverse,false);place(h,reverse);
        h.assertTrue(FridgeBlock.inventory(level,reverse).getContainerSize()==54,"placing bottom below single top also pairs");
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void breakingEitherHalfDropsOnlyItsItemsAndKeepsSurvivor(GameTestHelper h) {
        var level=h.getLevel();
        for(int i=0;i<2;i++) {
            var bottom=pos(h,1+i*3,2,1);level.setBlock(bottom.below(),Blocks.STONE.defaultBlockState(),3);
            place(h,bottom);place(h,bottom.above());
            var broken=i==0?bottom:bottom.above();var kept=i==0?bottom.above():bottom;
            ((FridgeBlockEntity)level.getBlockEntity(broken)).setItem(0,new ItemStack(Items.DIAMOND,13));
            ((FridgeBlockEntity)level.getBlockEntity(kept)).setItem(0,new ItemStack(Items.EMERALD,17));
            level.destroyBlock(broken,true);
            var survivor=FridgeBlock.inventory(level,kept);
            h.assertTrue(level.getBlockState(kept).getValue(FridgeBlock.PART)==FridgeBlock.Part.SINGLE && survivor.getContainerSize()==27
                && survivor.countItem(Items.EMERALD)==17,"surviving half returns to single and keeps all items");
            var drops=level.getEntitiesOfClass(ItemEntity.class,new AABB(broken).inflate(1.2));
            h.assertTrue(drops.stream().filter(e->e.getItem().is(Items.DIAMOND)).mapToInt(e->e.getItem().getCount()).sum()==13,"broken half drops contents exactly once");
            h.assertTrue(drops.stream().filter(e->e.getItem().is(Sinek.FRIDGE_ITEM)).mapToInt(e->e.getItem().getCount()).sum()==1,"one fridge block is recoverable");
            h.assertTrue(drops.stream().noneMatch(e->e.getItem().is(Items.EMERALD)),"survivor contents never spill");
            for(var drop:drops) drop.discard();
        }
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void inventorySurvivesNbtAndBothPlayersControlOpenState(GameTestHelper h) {
        var level=h.getLevel();var bottom=pos(h,2,2,2);level.setBlock(bottom.below(),Blocks.STONE.defaultBlockState(),3);
        place(h,bottom);place(h,bottom.above());var storage=FridgeBlock.inventory(level,bottom);
        var tagged=new ItemStack(Items.CARROT,9);tagged.setHoverName(net.minecraft.network.chat.Component.literal("Özel havuç"));
        storage.setItem(26,tagged);
        var top=(FridgeBlockEntity)level.getBlockEntity(bottom.above());var saved=top.saveWithFullMetadata();
        top.clearContent();top.load(saved);h.assertTrue(ItemStack.matches(storage.getItem(26),tagged),"upper half last slot, count and custom NBT survive reload");
        var p1=h.makeMockServerPlayerInLevel();var p2=h.makeMockServerPlayerInLevel();
        storage.startOpen(p1);storage.startOpen(p2);
        storage.stopOpen(p1);h.assertTrue(level.getBlockState(bottom).getValue(FridgeBlock.OPEN)
            && level.getBlockState(bottom.above()).getValue(FridgeBlock.OPEN),"both doors stay open while another player uses fridge");
        storage.stopOpen(p2);h.assertTrue(!level.getBlockState(bottom).getValue(FridgeBlock.OPEN)
            && !level.getBlockState(bottom.above()).getValue(FridgeBlock.OPEN),"last viewer closes both doors");
        var hit=new BlockHitResult(Vec3.atCenterOf(bottom),Direction.NORTH,bottom,false);
        Sinek.FRIDGE.use(level.getBlockState(bottom),level,bottom,p1,InteractionHand.MAIN_HAND,hit);
        h.assertTrue(p1.containerMenu.slots.size()==90,"real double fridge menu has 54 storage and 36 player slots");
        level.destroyBlock(bottom,true);h.assertTrue(p1.containerMenu==p1.inventoryMenu,"breaking an open half closes stale combined menu");
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=100)
    public void hoppersAndFabricStorageReachBothHalves(GameTestHelper h) {
        var level=h.getLevel();var bottom=pos(h,2,3,2);level.setBlock(bottom.below(2),Blocks.STONE.defaultBlockState(),3);
        var hopper=bottom.below();level.setBlock(hopper,Blocks.HOPPER.defaultBlockState(),3);
        place(h,bottom);place(h,bottom.above());
        var top=(FridgeBlockEntity)level.getBlockEntity(bottom.above());top.setItem(0,new ItemStack(Items.APPLE,4));
        var storage=net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.find(level,bottom,Direction.NORTH);
        h.assertTrue(storage!=null,"Fabric/Create-compatible storage exposes fridge");
        try(var tx=net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
            long n=storage.insert(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.CARROT),8,tx);
            h.assertTrue(n==8,"automation can insert via bottom door");tx.commit();
        }
        var topAccess=net.fabricmc.fabric.api.transfer.v1.item.ItemStorage.SIDED.find(level,bottom.above(),Direction.NORTH);
        try(var tx=net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()) {
            h.assertTrue(topAccess.extract(net.fabricmc.fabric.api.transfer.v1.item.ItemVariant.of(Items.CARROT),8,tx)==8,"top automation reaches same lower slots");tx.commit();
        }
        h.succeedWhen(()->h.assertTrue(((net.minecraft.world.Container)level.getBlockEntity(hopper)).countItem(Items.APPLE)==4
            && FridgeBlock.inventory(level,bottom).isEmpty(),"real bottom hopper extracts upper-half items exactly once"));
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void pickaxeIsFasterAndPetChestAssignmentStaysRestricted(GameTestHelper h) {
        var level=h.getLevel();var p=pos(h,2,2,2);level.setBlock(p,Sinek.FRIDGE.defaultBlockState(),3);
        var player=h.makeMockServerPlayerInLevel();player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        float hand=level.getBlockState(p).getDestroyProgress(player,level,p);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(level.getBlockState(p).getDestroyProgress(player,level,p)>hand*3,"pickaxe materially speeds up breaking");
        h.assertTrue(!WorkChestAccess.mark(level,p,player.getUUID(),ChestRole.FARMER),"fridge remains ordinary storage, not a pet work chest");
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void shelfPreviewGroupsMatchingStacksAndTracksAutomationChanges(GameTestHelper h) {
        var p=pos(h,2,2,2);h.getLevel().setBlock(p,Sinek.FRIDGE.defaultBlockState(),3);
        var fridge=(FridgeBlockEntity)h.getLevel().getBlockEntity(p);
        for(int i=0;i<7;i++) fridge.setItem(i*3,new ItemStack(i%2==0?Items.CARROT:Items.APPLE,i+1));
        var clientCopy=new FridgeBlockEntity(p,Sinek.FRIDGE.defaultBlockState());clientCopy.load(fridge.getUpdateTag());
        h.assertTrue(clientCopy.shelfGroups().size()==2 && clientCopy.shelfGroups().get(0).counts().equals(java.util.List.of(1,3,5,7))
            && clientCopy.shelfGroups().get(1).counts().equals(java.util.List.of(2,4,6)),"matching stacks form two piles; every occupied slot keeps its exact count");
        fridge.setItem(0,ItemStack.EMPTY);clientCopy.load(fridge.getUpdateTag());
        h.assertTrue(clientCopy.shelfGroups().get(0).item().is(Items.APPLE) && clientCopy.shelfGroups().get(1).counts().equals(java.util.List.of(3,5,7)),"taking a stack removes exactly one visible layer and updates pile order");
        h.assertTrue(fridge.countItem(Items.APPLE)==12 && fridge.countItem(Items.CARROT)==15,"render preview never consumes or duplicates stored items");
        h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void doubleFridgeCombinesSameItemsAcrossHalvesWithoutMixingCustomTags(GameTestHelper h) {
        var level=h.getLevel();var bottom=pos(h,2,2,2);level.setBlock(bottom.below(),Blocks.STONE.defaultBlockState(),3);place(h,bottom);place(h,bottom.above());
        var lower=(FridgeBlockEntity)level.getBlockEntity(bottom);var upper=(FridgeBlockEntity)level.getBlockEntity(bottom.above());
        lower.setItem(0,new ItemStack(Items.CARROT,64));upper.setItem(0,new ItemStack(Items.CARROT,64));
        var named=new ItemStack(Items.CARROT,17);named.setHoverName(net.minecraft.network.chat.Component.literal("Özel"));upper.setItem(1,named);
        var copy=new FridgeBlockEntity(bottom.above(),upper.getBlockState());copy.load(upper.getUpdateTag());
        h.assertTrue(copy.shelfGroups().size()==2 && copy.shelfGroups().get(0).counts().equals(java.util.List.of(64,64)),"two real stacks in different halves display as two layers in one pile");
        h.assertTrue(copy.shelfGroups().get(1).counts().equals(java.util.List.of(17)) && copy.shelfGroups().get(1).item().hasCustomHoverName(),"NBT-distinct stack stays in its own pile");
        h.assertTrue(lower.shelfGroups().isEmpty(),"combined pile is not drawn again in lower half");
        upper.setItem(0,ItemStack.EMPTY);copy.load(upper.getUpdateTag());
        h.assertTrue(copy.shelfGroups().stream().anyMatch(group->!group.item().hasCustomHoverName() && group.counts().equals(java.util.List.of(64))),"upper-half extraction immediately changes shared upper pile");
        h.assertTrue(FridgeBlock.inventory(level,bottom).countItem(Items.CARROT)==81,"display grouping never changes stored quantities");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void xpFruitUsesTheTopShelfAndItsUpdateTag(GameTestHelper h) {
        var level=h.getLevel();var bottom=pos(h,2,2,2);
        level.setBlock(bottom.below(),Blocks.STONE.defaultBlockState(),3);
        place(h,bottom);place(h,bottom.above());
        var topPos=bottom.above();
        var top=(FridgeBlockEntity)level.getBlockEntity(topPos);
        var lower=(FridgeBlockEntity)level.getBlockEntity(bottom);
        var storage=FridgeBlock.inventory(level,bottom);
        var fruit=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(Sinek.id("yogun_xp_sisesi"));
        storage.setItem(0,new ItemStack(fruit,3));
        h.assertTrue(top.getItem(0).is(fruit) && lower.isEmpty(),"first combined slot is physically in the upper fridge");
        var clientCopy=new FridgeBlockEntity(topPos,top.getBlockState());
        clientCopy.load(top.getUpdateTag());
        var group=clientCopy.shelfGroups().get(0);
        h.assertTrue(group.item().is(fruit) && group.counts().equals(java.util.List.of(3)),"fruit and count reach the upper display");
        var tray=FridgeShelfDisplay.tray(group,0,FridgeBlock.Part.UPPER,false);
        h.assertTrue(tray.y()>.46875F && tray.layers().size()==3,"fruit appears on the highest shelf");
        h.succeed();
    }

    @GameTest(template=EMPTY_STRUCTURE)
    public void doorMovesGraduallyInterpolatesAndReversesWithoutSnapping(GameTestHelper h) {
        var state=Sinek.FRIDGE.defaultBlockState();var entity=new FridgeBlockEntity(BlockPos.ZERO,state);
        var open=state.setValue(FridgeBlock.OPEN,true);
        FridgeBlockEntity.clientTick(h.getLevel(),BlockPos.ZERO,open,entity);
        h.assertTrue(entity.doorAngle(1)>0 && entity.doorAngle(1)<1,"first animation tick does not jump open");
        for(int i=1;i<12;i++) FridgeBlockEntity.clientTick(h.getLevel(),BlockPos.ZERO,open,entity);
        float before=entity.doorAngle(1);h.assertTrue(before>35 && before<55,"door still halfway open after about 0.6 seconds");
        FridgeBlockEntity.clientTick(h.getLevel(),BlockPos.ZERO,state,entity);
        h.assertTrue(Math.abs(entity.doorAngle(0)-before)<.001 && entity.doorAngle(1)<before,"closing reverses continuously from current angle");
        h.assertTrue(entity.doorAngle(.5F)>entity.doorAngle(1) && entity.doorAngle(.5F)<before,"partial frame is interpolated");
        for(int i=0;i<30;i++) FridgeBlockEntity.clientTick(h.getLevel(),BlockPos.ZERO,state,entity);
        h.assertTrue(entity.doorAngle(1)==0,"door finishes completely closed");
        for(int i=0;i<30;i++) FridgeBlockEntity.clientTick(h.getLevel(),BlockPos.ZERO,open,entity);
        h.assertTrue(Math.abs(entity.doorAngle(1)-90)<.001,"door finishes at 90 degrees after gradual opening");h.succeed();
    }
}

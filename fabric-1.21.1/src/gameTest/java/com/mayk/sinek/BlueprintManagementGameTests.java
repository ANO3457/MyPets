package com.mayk.sinek;

import java.util.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

public class BlueprintManagementGameTests implements FabricGameTest {
    @GameTest(template=EMPTY_STRUCTURE) public void successfulPlacementsBroadcastTheirOwnBlockSoundExactlyOnce(GameTestHelper h){
        var f=CopierGameTests.fixture(h);f.owner().setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(f.chest().east(2)));var sounds=new ArrayList<net.minecraft.network.protocol.game.ClientboundSoundPacket>();
        f.owner().connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),f.owner(),net.minecraft.server.network.CommonListenerCookie.createInitial(f.owner().getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){if(packet instanceof net.minecraft.network.protocol.game.ClientboundSoundPacket sound)sounds.add(sound);}
        };
        var players=h.getLevel().getServer().getPlayerList().getPlayers();boolean listed=players.contains(f.owner());if(!listed)players.add(f.owner());
        try{int x=4;for(var block:new Block[]{Blocks.STONE,Blocks.OAK_PLANKS,Blocks.GLASS}){
            sounds.clear();var bp=CopierGameTests.single(block.defaultBlockState());var p=f.chest().east(x++);f.pet().inventory().setItem(0,new ItemStack(block));
            h.assertTrue(CopierWork.place(f.pet(),h.getLevel(),bp.units.get(0),List.of(bp.transform(bp.cells.get(0),p,0))),"placement succeeds");
            h.assertTrue(sounds.size()==1 && sounds.get(0).getSound().value()==block.defaultBlockState().getSoundType().getPlaceSound(),"actual broadcast sound matches "+block);
            sounds.clear();h.assertTrue(!CopierWork.place(f.pet(),h.getLevel(),bp.units.get(0),List.of(bp.transform(bp.cells.get(0),p.east(5),0))) && sounds.isEmpty(),"missing material does not emit placement sound");
        }}finally{if(!listed)players.remove(f.owner());}h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void creativeClonedIdsAreSeparatedBeforeInventoryChoice(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var a=sheet(null);var b=a.copy();f.owner().getInventory().setItem(3,a);f.owner().getInventory().setItem(4,b);wand(f);var p=f.chest().east(4);h.getLevel().setBlock(p,Blocks.BRICKS.defaultBlockState(),3);
        whenLoaded(h,f,()->{var c=select(f,p);h.assertTrue(!CopySelection.sheetId(a).equals(CopySelection.sheetId(b)),"creative clones cannot share choice identity");CopySelection.choose(f.owner(),c.token,CopySelection.sheetId(b),false);h.assertTrue(!GT.tag(a).contains("Blueprint") && GT.tag(b).contains("Blueprint"),"only selected physical clone changes");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void sheetReplacementWithFullInventoryDropsOldSheetOnce(GameTestHelper h){
        var f=CopierGameTests.fixture(h);f.owner().setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(f.chest().east(2)));f.owner().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);var first=sheet(Blocks.BRICKS);f.pet().copier().attach(f.pet(),f.owner(),first);
        for(int i=0;i<36;i++)f.owner().getInventory().setItem(i,new ItemStack(Items.STONE,64));var next=sheet(Blocks.OAK_PLANKS);f.pet().copier().attach(f.pet(),f.owner(),next);
        // Items dropped this tick join the entity sections on the next tick, so look for them then.
        h.succeedWhen(()->{var drops=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,f.owner().getBoundingBox().inflate(5));
        h.assertTrue(next.isEmpty() && drops.stream().filter(e->e.getItem().is(Sinek.BLUEPRINT)).mapToInt(e->e.getItem().getCount()).sum()==1 && f.pet().copier().blueprint.cells.get(0).state().is(Blocks.OAK_PLANKS),"full inventory drops exactly the old physical sheet and keeps the new installation"+": nextEmpty="+next.isEmpty()+" droppedSheets="+drops.stream().filter(e->e.getItem().is(Sinek.BLUEPRINT)).mapToInt(e->e.getItem().getCount()).sum()+" drops="+drops.size()+" invSheets="+f.owner().getInventory().countItem(Sinek.BLUEPRINT)+" mode="+f.owner().gameMode.getGameModeForPlayer()+" owner="+f.owner().position()+" instabuild="+f.owner().getAbilities().instabuild+" infinite="+f.owner().hasInfiniteMaterials()+" creative="+f.owner().isCreative()+" allItems="+h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(f.chest()).inflate(60)).stream().map(e->e.getItem()+"@"+e.blockPosition()).toList());});
    }
    /** A freshly added pet joins the level's entity lookup only once its entity section loads; wait for that, at least 3 ticks. */
    static void whenLoaded(GameTestHelper h,CopierGameTests.Fixture f,Runnable body){
        int[] ticks={0};boolean[] ran={false};
        h.onEachTick(()->{if(!ran[0] && ++ticks[0]>=3 && PetRosterData.findLoaded(h.getLevel().getServer(),f.pet().getUUID())!=null){ran[0]=true;body.run();}});
    }
    static ItemStack sheet(Block block){var s=new ItemStack(Sinek.BLUEPRINT);if(block!=null)PetItemData.edit(s,t->t.put("Blueprint",CopierGameTests.single(block.defaultBlockState()).save()));CopySelection.sheetId(s);return s;}
    static ItemStack wand(CopierGameTests.Fixture f){var w=new ItemStack(Sinek.COPY_WAND);f.owner().setItemInHand(InteractionHand.MAIN_HAND,w);CopyWandItem.bind(f.pet(),f.owner(),w);return w;}
    static void click(CopierGameTests.Fixture f,BlockPos p){f.owner().getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(f.owner(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(p),Direction.UP,p,false)));}
    static CopySelection.Capture select(CopierGameTests.Fixture f,BlockPos p){boolean began=CopySelection.begin(f.owner(),f.pet(),true);click(f,p);click(f,p);var c=CopySelection.capture(f.owner());if(c==null)throw new IllegalStateException("select failed: began="+began+" loaded="+(PetRosterData.findLoaded(f.owner().server,f.pet().getUUID())!=null)+" petAlive="+f.pet().isAlive()+" dist="+Math.sqrt(f.owner().distanceToSqr(p.getX(),p.getY(),p.getZ()))+" mayBuild="+f.owner().mayBuild()+" hasChunk="+f.owner().serverLevel().hasChunkAt(p)+" main="+f.owner().getMainHandItem());return c;}
    @GameTest(template=EMPTY_STRUCTURE) public void explicitSelectionChoosesOnlyRequestedInventoryPaper(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var a=sheet(null);var b=sheet(null);f.owner().getInventory().setItem(3,a);f.owner().getInventory().setItem(4,b);var w=wand(f);var p=f.chest().east(4);h.getLevel().setBlock(p,Blocks.BRICKS.defaultBlockState(),3);
        whenLoaded(h,f,()->{click(f,p);h.assertTrue(CopySelection.capture(f.owner())==null && !GT.tag(a).contains("Blueprint"),"normal block click only opens menu");
            var c=select(f,p);h.assertTrue(c!=null && !GT.tag(a).contains("Blueprint") && !GT.tag(b).contains("Blueprint"),"two corners only stage the capture");
            CopySelection.choose(f.owner(),c.token,CopySelection.sheetId(b),false);
            h.assertTrue(!GT.tag(a).contains("Blueprint") && BlueprintData.load(GT.tag(b).getCompound("Blueprint")).cells.get(0).state().is(Blocks.BRICKS),"explicit inventory choice receives the structure, without offhand requirement");
            h.assertTrue(!CopySelection.active(f.owner(),w) && GT.tag(w).getUUID("CopyPet").equals(f.pet().getUUID()),"capture ends but permanent pet binding survives");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void overwriteRequiresChallengeAndDeclineAllowsAnotherPaper(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var full=sheet(Blocks.STONE);var blank=sheet(null);f.owner().getInventory().setItem(3,full);f.owner().getInventory().setItem(4,blank);wand(f);var p=f.chest().east(4);h.getLevel().setBlock(p,Blocks.BRICKS.defaultBlockState(),3);
        whenLoaded(h,f,()->{var c=select(f,p);var old=full.copy();var id=CopySelection.sheetId(full);
            CopySelection.choose(f.owner(),c.token,id,true);h.assertTrue(ItemStack.matches(full,old),"unsolicited yes cannot overwrite");
            CopySelection.choose(f.owner(),c.token,id,false);h.assertTrue(ItemStack.matches(full,old),"choosing filled paper requests confirmation without mutation");
            CopySelection.decline(f.owner(),c.token);CopySelection.choose(f.owner(),c.token,CopySelection.sheetId(blank),false);
            h.assertTrue(ItemStack.matches(full,old) && GT.tag(blank).contains("Blueprint"),"decline preserves first paper and permits another choice");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void confirmedOverwriteAndCancellationAreTransactional(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var full=sheet(Blocks.STONE);f.owner().getInventory().setItem(3,full);wand(f);var p=f.chest().east(4);h.getLevel().setBlock(p,Blocks.BRICKS.defaultBlockState(),3);
        whenLoaded(h,f,()->{var c=select(f,p);var id=CopySelection.sheetId(full);CopySelection.choose(f.owner(),c.token,id,false);CopySelection.choose(f.owner(),c.token,id,true);
            h.assertTrue(BlueprintData.load(GT.tag(full).getCompound("Blueprint")).cells.get(0).state().is(Blocks.BRICKS) && !CopySelection.sheetId(full).equals(id),"confirmed replacement records new structure and rotates paper identity");
            var saved=full.copy();var next=select(f,p);CopySelection.discard(f.owner(),next.token);CopySelection.choose(f.owner(),next.token,CopySelection.sheetId(full),true);
            h.assertTrue(ItemStack.matches(full,saved) && CopySelection.capture(f.owner())==null,"cancel discards selection and replay cannot write it");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void changedPaperAndDifferentPlayerCannotCompleteOverwrite(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var full=sheet(Blocks.STONE);f.owner().getInventory().setItem(3,full);wand(f);var p=f.chest().east(4);h.getLevel().setBlock(p,Blocks.BRICKS.defaultBlockState(),3);
        whenLoaded(h,f,()->{var c=select(f,p);var id=CopySelection.sheetId(full);CopySelection.choose(f.owner(),c.token,id,false);GT.named(full,net.minecraft.network.chat.Component.literal("Değişti"));
            var changed=full.copy();CopySelection.choose(f.owner(),c.token,id,true);h.assertTrue(ItemStack.matches(full,changed),"stale confirmation cannot erase renamed or replaced paper");
            var other=h.makeMockServerPlayerInLevel();CopySelection.choose(other,c.token,id,true);h.assertTrue(ItemStack.matches(full,changed),"transactions belong to one player");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void oneShotPlacementOrdinaryClicksAndWandBindingsStayIndependent(GameTestHelper h){
        var f=CopierGameTests.fixture(h);CopierGameTests.install(f,CopierGameTests.single(Blocks.BRICKS.defaultBlockState()),f.chest().east(5));var w=wand(f);
        whenLoaded(h,f,()->{h.assertTrue(CopySelection.begin(f.owner(),f.pet(),false),"placement can be armed");click(f,f.chest().east(6).below());var origin=f.pet().copier().origin;
            click(f,f.chest().east(9));w.getItem().use(h.getLevel(),f.owner(),InteractionHand.MAIN_HAND);h.assertTrue(f.pet().copier().origin.equals(origin),"subsequent block and air clicks open menu without moving ghost");
            CopierPackets.apply(f.owner(),f.pet().getUUID(),"move","x,1");click(f,f.chest().east(10));h.assertTrue(f.pet().copier().origin.equals(origin.east()),"XYZ movement persists across menu reopening");
            var other=Sinek.PET_TYPES.get(PetKind.COPIER).create(h.getLevel());other.tame(f.owner());h.getLevel().addFreshEntity(other);CopyWandItem.bind(other,f.owner(),w);
            h.assertTrue(GT.tag(w).getUUID("CopyPet").equals(other.getUUID()) && !CopySelection.begin(f.owner(),f.pet(),true),"last explicitly selected copier owns this wand, menu cannot silently rebind it");h.succeed();});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void missingSheetsAreRejectedAndCancelClearsGhostButKeepsSheet(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var w=wand(f);h.assertTrue(!CopySelection.begin(f.owner(),f.pet(),true),"no inventory sheet means no source selection");
        CopierGameTests.install(f,CopierGameTests.single(Blocks.BRICKS.defaultBlockState()),f.chest().east(5));f.pet().copier().cancel(f.pet(),f.owner());
        h.assertTrue(f.pet().copier().origin==null && f.pet().copier().blueprint!=null && !f.pet().workEnabled() && !CopySelection.active(f.owner(),w),"cancel hides ghost, disarms modes, keeps installed physical schema");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void replacingInstalledSheetReturnsOriginalAndKeepsTransform(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var first=sheet(Blocks.BRICKS);GT.named(first,net.minecraft.network.chat.Component.literal("Bir"));f.pet().copier().attach(f.pet(),f.owner(),first);
        h.assertTrue(f.pet().copier().origin==null,"install does not invent preview location");var origin=f.chest().east(5);f.pet().copier().origin=origin;f.pet().copier().turns=3;
        var second=sheet(Blocks.OAK_PLANKS);f.pet().copier().attach(f.pet(),f.owner(),second);
        h.assertTrue(second.isEmpty() && f.owner().getInventory().countItem(Sinek.BLUEPRINT)==1 && f.pet().copier().origin.equals(origin) && f.pet().copier().turns==3 && f.pet().copier().blueprint.cells.get(0).state().is(Blocks.OAK_PLANKS),"swap preserves origin/rotation and returns exactly one old sheet");
        f.pet().copier().detach(f.pet(),f.owner());f.pet().copier().detach(f.pet(),f.owner());h.assertTrue(f.owner().getInventory().countItem(Sinek.BLUEPRINT)==2,"detach is idempotent");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=700) public void completedJobAcceptsNextPlacementWithoutPause(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var origin=f.chest().east(5);CopierGameTests.install(f,CopierGameTests.single(Blocks.BRICKS.defaultBlockState()),origin);f.pet().chest().setItem(0,new ItemStack(Items.BRICKS,2));f.pet().copier().confirm(f.pet(),f.owner());var next=origin.south(2);var moved=new boolean[1];
        h.succeedWhen(()->{if(!moved[0]){h.assertTrue(f.pet().builder().done,"first build finishes");h.assertTrue(f.pet().copier().finished && !f.pet().copier().confirmed,"finished job unlocks automatically");f.pet().copier().locate(f.pet(),f.owner(),next);h.assertTrue(!f.pet().copier().finished && f.pet().copier().completed.isEmpty(),"new location resets completion");f.pet().copier().confirm(f.pet(),f.owner());moved[0]=true;}
            h.assertTrue(f.pet().builder().done && h.getLevel().getBlockState(origin).is(Blocks.BRICKS) && h.getLevel().getBlockState(next).is(Blocks.BRICKS),"second structure built without manually pausing");});
    }
    @GameTest(template=EMPTY_STRUCTURE) public void duplicateConsumesOnlyBlankAndPreservesOriginalWithIndependentIdentity(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var menu=new BlueprintCopyMenu(1,f.owner().getInventory(),f.pet());var source=sheet(Blocks.BRICKS);GT.named(source,net.minecraft.network.chat.Component.literal("Ev"));var saved=source.copy();menu.papers.setItem(0,source);menu.papers.setItem(1,sheet(null));
        h.assertTrue(menu.clickMenuButton(f.owner(),0) && !menu.clickMenuButton(f.owner(),0),"only one copy per blank and empty output");var copy=menu.papers.getItem(2);
        h.assertTrue(ItemStack.matches(source,saved) && menu.papers.getItem(1).isEmpty() && GT.tag(copy).getCompound("Blueprint").equals(GT.tag(source).getCompound("Blueprint")) && copy.getHoverName().equals(source.getHoverName()) && !CopySelection.sheetId(copy).equals(CopySelection.sheetId(source)),"original retained, design/name copied, identities independent");
        menu.quickMoveStack(f.owner(),2);menu.quickMoveStack(f.owner(),0);h.assertTrue(f.owner().getInventory().countItem(Sinek.BLUEPRINT)==2 && menu.papers.isEmpty(),"shift-click retrieves both physical sheets without duplication");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void duplicationRejectsInvalidInputsAndReturnsContentsOnClose(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var menu=new BlueprintCopyMenu(1,f.owner().getInventory(),f.pet());menu.papers.setItem(0,sheet(Blocks.STONE));
        h.assertTrue(!menu.clickMenuButton(f.owner(),0),"no blank means no copy");menu.papers.setItem(1,sheet(Blocks.BRICKS));h.assertTrue(!menu.clickMenuButton(f.owner(),0),"filled second sheet is never destroyed");
        menu.papers.setItem(1,sheet(null));h.assertTrue(!menu.clickMenuButton(h.makeMockServerPlayerInLevel(),0),"foreign player cannot copy in owner menu");menu.removed(f.owner());
        int dropped=h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,f.owner().getBoundingBox().inflate(5)).stream().filter(e->e.getItem().is(Sinek.BLUEPRINT)).mapToInt(e->e.getItem().getCount()).sum();
        h.assertTrue(menu.papers.isEmpty() && f.owner().getInventory().countItem(Sinek.BLUEPRINT)+dropped==2,"closing returns or drops both inputs without loss");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void resetRequiresSecondConfirmationAndDoesNotAffectOtherCopies(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var paper=sheet(Blocks.BRICKS);var untouched=sheet(Blocks.BRICKS);f.owner().setItemInHand(InteractionHand.MAIN_HAND,paper);f.owner().getInventory().setItem(4,untouched);
        h.assertTrue(!BlueprintReset.finish(f.owner(),UUID.randomUUID(),true),"no request means no reset");var token=BlueprintReset.request(f.owner(),InteractionHand.MAIN_HAND,CopySelection.sheetId(paper));
        h.assertTrue(!BlueprintReset.finish(f.owner(),token,false) && GT.tag(paper).contains("Blueprint"),"cancel preserves contents");token=BlueprintReset.request(f.owner(),InteractionHand.MAIN_HAND,CopySelection.sheetId(paper));
        h.assertTrue(BlueprintReset.finish(f.owner(),token,true) && !BlueprintReset.finish(f.owner(),token,true) && !GT.tag(paper).contains("Blueprint") && GT.tag(untouched).contains("Blueprint"),"confirmed reset clears one paper; replay and other copies unaffected");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void resetRefusesChangedOrMovedPaper(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var paper=sheet(Blocks.STONE);f.owner().setItemInHand(InteractionHand.OFF_HAND,paper);var token=BlueprintReset.request(f.owner(),InteractionHand.OFF_HAND,CopySelection.sheetId(paper));
        var replacement=sheet(Blocks.BRICKS);f.owner().setItemInHand(InteractionHand.OFF_HAND,replacement);h.assertTrue(!BlueprintReset.finish(f.owner(),token,true) && GT.tag(replacement).contains("Blueprint") && GT.tag(paper).contains("Blueprint"),"stale dialog cannot reset swapped held sheet");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void transformedGroundUsesRealDirtAndRetainsBlockForm(GameTestHelper h){
        var f=CopierGameTests.fixture(h);int offset=4;for(var block:new Block[]{Blocks.FARMLAND,Blocks.DIRT_PATH}){var bp=CopierGameTests.single(block.defaultBlockState());var p=f.chest().east(offset++);h.assertTrue(bp.materials.size()==1 && bp.materials.get(Items.DIRT)==1,"tilled/path ground uses one obtainable dirt");
            f.pet().inventory().setItem(0,new ItemStack(Items.DIRT));h.assertTrue(CopierWork.place(f.pet(),h.getLevel(),bp.units.get(0),List.of(bp.transform(bp.cells.get(0),p,0))) && h.getLevel().getBlockState(p).is(block) && f.pet().inventory().isEmpty(),"dirt is consumed and exact ground form placed");}h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE) public void expandedCopierChestPersistsLastSlotAndSupportsThreePages(GameTestHelper h){
        var f=CopierGameTests.fixture(h);var chest=(WorkChestBlockEntity)h.getLevel().getBlockEntity(f.chest());
        int[] sizes={27,54,108,162};for(int tier=0;tier<4;tier++){chest.upgradeTier(tier);h.assertTrue(chest.getContainerSize()==sizes[tier],"mastery capacity "+tier);}
        chest.setItem(161,new ItemStack(Items.DIAMOND,7));var saved=chest.saveWithoutMetadata(h.getLevel().registryAccess());var restored=new WorkChestBlockEntity(f.chest(),chest.getBlockState());restored.loadWithComponents(saved,h.getLevel().registryAccess());
        h.assertTrue(restored.getContainerSize()==162 && restored.getItem(161).getCount()==7,"last slot above byte 127 survives world save");var page=new DepotPageContainer(restored);page.page(2);h.assertTrue(page.pages()==3 && page.getItem(53).getCount()==7,"third 54-slot page accesses final storage slot");h.succeed();
    }
}

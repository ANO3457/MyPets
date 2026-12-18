package com.mayk.sinek;

import java.util.ArrayList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Live entity flights; no simulated waypoint movement or forced teleport through traffic. */
@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class WorkerTrafficGameTests {
    @GameTest(template="empty",timeoutTicks=3000)
    public void keeperStillUsesDistantDoorDuringRegularPatrol(GameTestHelper h) {new WorkerObstacleGameTests().keeperPatrolFindsDistantDoorThroughClosedWall(h);}
    @GameTest(template="empty",timeoutTicks=3000)
    public void keeperStillCrossesFenceAndReplacesClosedDoorDuringPatrol(GameTestHelper h) {new WorkerObstacleGameTests().keeperClearsFenceCarpetAndReplansAfterDoorCloses(h);}
    @GameTest(template="empty",timeoutTicks=2400)
    public void keeperFindsOnlyLowBentPassageForFoodAndReturnsToAssignedChunk(GameTestHelper h) {keepers(h,0,1);}
    @GameTest(template="empty",timeoutTicks=3200)
    public void threeKeepersShareOneLowPassageAndOneFoodBasket(GameTestHelper h) {keepers(h,1,3);}
    @GameTest(template="empty",timeoutTicks=2400)
    public void twoOpposingCouriersPassOneBlockHoleAndDeliverBothLoads(GameTestHelper h) {couriers(h,2,2);}
    @GameTest(template="empty",timeoutTicks=3200)
    public void fourOpposingCouriersPassSameLowCorridorWithoutCargoLoss(GameTestHelper h) {couriers(h,3,4);}

    private static BlockPos site(int zone) {return new BlockPos(395264+zone*2048,-40,395264);}
    private static void load(GameTestHelper h,BlockPos site,boolean forced) {
        var c=new ChunkPos(site);
        for(int x=-1;x<=2;x++)for(int z=-1;z<=2;z++) {if(forced)h.getLevel().getChunk(c.x+x,c.z+z);h.getLevel().setChunkForced(c.x+x,c.z+z,forced);}
    }
    private static void carve(GameTestHelper h,BlockPos one,BlockPos two) {
        for(var p:BlockPos.betweenClosed(one,two))h.getLevel().setBlock(p,Blocks.AIR.defaultBlockState(),2);
    }
    private static void maze(GameTestHelper h,BlockPos site) {
        var level=h.getLevel();
        for(var p:BlockPos.betweenClosed(site.offset(-1,-1,-1),site.offset(26,2,22)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        // Two underground rooms, a one-block-high / one-block-wide U passage.
        carve(h,site,site.offset(7,0,6));carve(h,site.offset(20,0,0),site.offset(25,0,6));
        carve(h,site.offset(7,0,1),site.offset(10,0,1));carve(h,site.offset(10,0,1),site.offset(10,0,20));
        carve(h,site.offset(10,0,20),site.offset(15,0,20));carve(h,site.offset(15,0,1),site.offset(15,0,20));
        carve(h,site.offset(15,0,1),site.offset(20,0,1));
    }
    private static PetEntity pet(GameTestHelper h,net.minecraft.server.level.ServerPlayer owner,PetKind kind,BlockPos at) {
        var pet=Sinek.PET_TYPES.get(kind).create(h.getLevel());pet.tame(owner);pet.setFollowing(false);pet.satiety(100);
        pet.setPos(at.getX()+.5,at.getY()+.18,at.getZ()+.5);h.getLevel().addFreshEntity(pet);return pet;
    }
    private static void keepers(GameTestHelper h,int zone,int count) {
        var level=h.getLevel();var site=site(zone);load(h,site,true);maze(h,site);
        var meal=site.offset(23,0,1);var owner=PortTestPlayer.owner(h);
        level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,owner.getUUID(),ChestRole.FOOD);
        WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,64));
        var live=new ArrayList<PetEntity>();boolean[] fed=new boolean[count],crossed=new boolean[count],returned=new boolean[count];int[] age={0};
        h.onEachTick(()-> {
            if(live.isEmpty()) {
                if(!level.isPositionEntityTicking(meal))return;
                for(int i=0;i<count;i++) {
                    var pet=pet(h,owner,PetKind.LOADER,site.offset(4+i,0,1));pet.satiety(0);pet.setFoodBasket(meal);
                    h.assertTrue(pet.keeper().select(pet,site)==null,"one paid/free assigned chunk selected");
                    PetWorkChunks.track(pet);live.add(pet);
                }
                return;
            }
            age[0]++;
            for(int i=0;i<count;i++) {
                var pet=live.get(i);h.assertTrue(pet.isAlive() && pet.getHealth()>0,"keeper survives low food passage");
                crossed[i]|=pet.getZ()>site.getZ()+19;fed[i]|=pet.satiety()>=99;
                returned[i]|=fed[i] && pet.getX()<site.getX()+10;
                h.assertTrue(pet.keeper().chunks.size()==1 && pet.chestPos()==null,"meal preserves keeper assignment without job chest");
            }
            boolean done=true;for(int i=0;i<count;i++)done&=fed[i] && crossed[i] && returned[i];
            if(age[0]==(count==1?2250:3050))h.assertTrue(done,"keepers failed food trip: "+live.stream().map(p->p.position()+" hunger="+p.satiety()+" food="+p.foodInventory().countItem(Items.APPLE)+" "+p.status()+" "+PetFlightPath.debug(p)).toList());
            if(!done)return;
            for(var pet:live){pet.setWorkEnabled(false);pet.discard();}load(h,site,false);h.succeed();
        });
    }
    private static void couriers(GameTestHelper h,int zone,int count) {
        var level=h.getLevel();var site=site(zone);load(h,site,true);maze(h,site);var owner=PortTestPlayer.owner(h);
        var live=new ArrayList<PetEntity>();var sources=new ArrayList<net.minecraft.world.Container>();var targets=new ArrayList<net.minecraft.world.Container>();
        var items=new ArrayList<net.minecraft.world.item.Item>();boolean[] crossed=new boolean[count];boolean[] encounter={false};int[] age={0};
        h.onEachTick(()-> {
            if(live.isEmpty()) {
                if(!level.isPositionEntityTicking(site.offset(23,0,3)))return;
                for(int i=0;i<count;i++) {
                    boolean left=(i%2)==0;int z=3+2*(i/2);var home=site.offset(left?1:23,0,z);var source=site.offset(left?21:3,0,z);
                    level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.COURIER);
                    level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);var input=(net.minecraft.world.Container)level.getBlockEntity(source);
                    var item=left?Items.GOLD_INGOT:Items.IRON_INGOT;input.setItem(0,new ItemStack(item,64));items.add(item);sources.add(input);
                    var pet=pet(h,owner,PetKind.COURIER,site.offset(left?6-i/2:20+i/2,0,1));pet.setChest(home);
                    var roster=PetRosterData.get(level.getServer());roster.track(pet);
                    h.assertTrue(roster.selectCourierChest(owner,pet.getUUID(),source).success(),"separate opposite source explicitly selected");
                    targets.add(pet.chest());PetWorkChunks.track(pet);live.add(pet);
                }
                return;
            }
            age[0]++;
            for(int i=0;i<count;i++) {
                var pet=live.get(i);h.assertTrue(pet.isAlive(),"courier survives shared corridor");crossed[i]|=pet.getZ()>site.getZ()+19;
                for(int j=0;j<i;j++)if(i%2!=j%2 && pet.distanceToSqr(live.get(j))<1 && pet.getZ()>site.getZ()+6)encounter[0]=true;
            }
            boolean done=true;for(int i=0;i<count;i++)done&=targets.get(i).countItem(items.get(i))==64 && live.get(i).inventory().isEmpty();
            if(age[0]==(count==2?2250:3050))h.assertTrue(done,"opposing couriers stalled: "+live.stream().map(p->p.position()+" "+p.status()+" "+PetFlightPath.debug(p)).toList());
            if(!done)return;
            h.assertTrue(encounter[0],"opposing live pets really meet inside low corridor");
            for(int i=0;i<count;i++) {
                h.assertTrue(crossed[i] && sources.get(i).isEmpty() && targets.get(i).countItem(items.get(i))==64,"each complete load conserved through sole passage");
                live.get(i).setWorkEnabled(false);live.get(i).discard();
            }
            load(h,site,false);h.succeed();
        });
    }
}

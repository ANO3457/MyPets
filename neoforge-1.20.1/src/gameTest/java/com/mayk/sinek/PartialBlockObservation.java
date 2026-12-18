package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

@GameTestHolder("pet")
@PrefixGameTestTemplate(false)
public class PartialBlockObservation {


    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void raisedFence(GameTestHelper h) { run(h,11,Blocks.OAK_FENCE.defaultBlockState(),false,false); }
    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void raisedWall(GameTestHelper h) { run(h,12,Blocks.COBBLESTONE_WALL.defaultBlockState(),false,false); }
    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void floorLantern(GameTestHelper h) { run(h,13,Blocks.LANTERN.defaultBlockState(),false,false); }
    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void upperSlab(GameTestHelper h) { run(h,14,Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP),true,false); }

    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void soleLowFence(GameTestHelper h) { run(h,6,Blocks.OAK_FENCE.defaultBlockState(),false,false); }
    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void soleLowWall(GameTestHelper h) { run(h,8,Blocks.COBBLESTONE_WALL.defaultBlockState(),false,false); }
    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void solePane(GameTestHelper h) { run(h,7,Blocks.GLASS_PANE.defaultBlockState(),false,false); }
    @GameTest(template="empty",timeoutTicks=1000,batch="partialBlocks")
    public void blockedThenOpened(GameTestHelper h) { run(h,5,Blocks.OAK_FENCE.defaultBlockState(),false,true); }

    private static final int BARRIER = 7;
    private static final int OPEN_AT = 160;
    private static final int OBSERVE_UNTIL = 620;
    private static final class Lane {
        final PetEntity pet;
        final BlockPos origin, obstacle, goal;
        final boolean mining;
        Vec3 last;
        String crossing = "none";
        String waiting = "-";
        int stagnant, maxStagnant, end = -1;
        boolean passedWhileClosed, damaged;
        Lane(PetEntity pet, BlockPos origin, BlockPos obstacle, BlockPos goal, boolean mining) {
            this.pet=pet;
            this.origin=origin;
            this.obstacle=obstacle;
            this.goal=goal;
            this.mining=mining;
            this.last=pet.position();
        }
    }

    private static void run(GameTestHelper h, int scenario, BlockState obstacle, boolean hanging, boolean blocked) {
        ServerLevel level=h.getLevel();
        BlockPos site=new BlockPos(640000+scenario*512,48,640000);
        var forced=new ArrayList<ChunkPos>();
        for(int x=-1;x<=1;x++) for(int z=-1;z<=6;z++) {
            var c=new ChunkPos(site.offset(x*16,0,z*16));
            level.getChunk(c.x,c.z);
            level.setChunkForced(c.x,c.z,true);
            forced.add(c);
        }
        var live=new ArrayList<Lane>();
        var age=new int[1];
        h.onEachTick(()->{
            if(live.isEmpty()) {
                if(!level.isPositionEntityTicking(site) || !level.isPositionEntityTicking(site.south(80))) return;
                ServerPlayer owner=new net.minecraftforge.common.util.FakePlayer(level,
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "obstacle-test"));
                var kinds=PetKind.values();
                for(int i=0;i<=kinds.length;i++) {
                    boolean mining=i==kinds.length;
                    live.add(spawn(level,owner,site.south(i*8),mining?PetKind.MINER:kinds[i],mining,obstacle,hanging,blocked,scenario>=6,scenario==11 || scenario==12));
                }
                return;
            }
            int tick=++age[0];
            for(Lane row:live) {
                if(row.end>=0) continue;
                PetEntity pet=row.pet;
                Vec3 now=pet.position();
                row.stagnant=now.distanceToSqr(row.last)<.0001?row.stagnant+1:0;
                row.maxStagnant=Math.max(row.maxStagnant,row.stagnant);
                row.damaged |= !pet.isAlive() || pet.getHealth()<pet.getMaxHealth();
                boolean crossing=now.x>=row.origin.getX()+BARRIER+.5;
                if(crossing && row.crossing.equals("none")) {
                    row.crossing=(now.z-row.origin.getZ()>3.5?"side":"direct")
                        +"@y="+String.format(java.util.Locale.ROOT,"%.2f",now.y-row.origin.getY())
                        +"/z="+String.format(java.util.Locale.ROOT,"%.2f",now.z-row.origin.getZ());
                    row.passedWhileClosed=blocked && tick<=OPEN_AT;
                }
                if(blocked && tick==OPEN_AT) {
                    row.waiting=pet.status()+" "+(row.mining?String.valueOf(MinerWork.chunkTarget(pet)):PetFlightPath.debug(pet));
                    level.setBlock(row.origin.offset(BARRIER,0,5),Blocks.AIR.defaultBlockState(),3);
                    level.setBlock(row.origin.offset(BARRIER,1,5),Blocks.AIR.defaultBlockState(),3);
                }
                boolean arrived=row.mining?pet.chest().countItem(Items.DIAMOND)==7:pet.satiety()>0;
                if(arrived) row.end=tick;
                row.last=now;
            }
            if(tick<OBSERVE_UNTIL && live.stream().anyMatch(row->row.end<0)) return;
            for(Lane row:live) {
                boolean preserved=level.getBlockState(row.obstacle).is(obstacle.getBlock());
                String kind=row.pet.kind().name()+(row.mining?"/delivery":"/food");
                Sinek.LOGGER.info("SHAPE_PROBE shape={} kind={} result={} crossing={} maxStill={} premature={} intact={} hurt={} pos={} status={} waiting={}",
                    "scenario"+scenario+":"+obstacle.getBlock(),kind,row.end,row.crossing,row.maxStagnant,
                    row.passedWhileClosed,preserved,row.damaged,row.last,row.pet.status(),row.waiting);
                h.assertTrue(!row.passedWhileClosed,"pet passed the completely closed passage: "+kind);
                h.assertTrue(preserved,"partial obstacle was damaged: "+kind);
                boolean mustPass = scenario!=6 && scenario!=8 || row.pet.kind()==PetKind.MINER;
                h.assertTrue((row.end>=0)==mustPass && !row.damaged,
                    "blocked or unsafe flight: scene="+scenario+" role="+kind+" status="+row.pet.status()+" "+PetFlightPath.debug(row.pet));
                row.pet.setWorkEnabled(false);
                row.pet.discard();
            }
            for(var c:forced) level.setChunkForced(c.x,c.z,false);
            h.succeed();
        });
    }

    private static Lane spawn(ServerLevel level, ServerPlayer owner, BlockPos origin, PetKind kind,
                              boolean mining, BlockState obstacle, boolean hanging, boolean blocked, boolean single, boolean raised) {
        for(BlockPos p:BlockPos.betweenClosed(origin.offset(-1,-1,-1),origin.offset(16,3,6))) {
            int x=p.getX()-origin.getX(),y=p.getY()-origin.getY(),z=p.getZ()-origin.getZ();
            boolean raisedCeiling=raised && x>=BARRIER-1 && x<=BARRIER+1 && z==2;
            boolean sealed=y==-1 || y==3 || y==2 && !raisedCeiling || x==-1 || x==16 || z==-1 || z==6;
            boolean divider=x==BARRIER && z!=2 && (z!=5 || blocked || single);
            level.setBlock(p,sealed || divider?Blocks.BEDROCK.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        }
        BlockPos barrier=origin.offset(BARRIER,hanging?1:0,2);
        level.setBlock(barrier,obstacle,3);
        if(blocked) level.setBlock(barrier.above(),Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP),2);
        BlockPos goal=origin.offset(13,0,2);
        BlockPos home=mining?goal:origin.offset(1,0,1);
        PetEntity pet=Sinek.PET_TYPES.get(kind).create(level);
        pet.tame(owner);
        pet.setFollowing(false);
        pet.setArea(origin,origin.offset(15,1,5));
        if(kind==PetKind.ENERGY) {
            level.setBlock(home,EnergySystem.STATION.defaultBlockState(),3);
            var station=(EnergyStationBlockEntity)level.getBlockEntity(home);
            station.petId=pet.getUUID();
            pet.energy().station=home;
            pet.energy().dimension=level.dimension().location().toString();
        } else if(kind==PetKind.LOADER) {
            pet.keeper().chunks.add(new ChunkPos(origin).toLong());
        } else {
            level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);
            ChestRole role=ChestRole.forPet(kind);
            if(kind==PetKind.ALCHEMIST) WorkChestAccess.reserveOutput(level,home,owner.getUUID());
            else WorkChestAccess.mark(level,home,owner.getUUID(),role);
            pet.setChest(home);
        }
        if(mining) {
            pet.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));
            for(int x=13;x>=1;x--) pet.miningTrail().add(origin.offset(x,0,2));
            pet.miningTripMode(1);
            pet.miningTripCursor(pet.miningTrail().size()-1);
            pet.satiety(100);
        } else {
            level.setBlock(goal,Blocks.CHEST.defaultBlockState(),3);
            WorkChestAccess.mark(level,goal,owner.getUUID(),ChestRole.FOOD);
            WorkChestAccess.at(level,goal).setItem(0,new ItemStack(Items.APPLE,64));
            pet.setFoodBasket(goal);
            pet.satiety(0);
        }
        BlockPos start=origin.offset(1,0,2);
        pet.setPos(start.getX()+.5,start.getY()+.18,start.getZ()+.5);
        level.addFreshEntity(pet);
        pet.setWorkEnabled(true);
        PetWorkChunks.track(pet);
        return new Lane(pet,origin,barrier,goal,mining);
    }
}

package com.mayk.sinek;

import net.minecraftforge.gametest.GameTestHolder;

import static com.mayk.sinek.PortTestPlayer.owner;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;

@GameTestHolder("pet")
public class WoodOverlapGameTests {
    @GameTest(template="pet:empty",timeoutTicks=3200)
    public void interleavedOakAndBirchUnderSharedDenseCanopyAreBothFinished(GameTestHelper h) { run(h,0,false); }
    @GameTest(template="pet:empty",timeoutTicks=3200)
    public void fourTouchingTrunksAndEnclosedBranchesAreCompletelyCut(GameTestHelper h) { run(h,1,true); }
    @GameTest(template="pet:empty",timeoutTicks=3200)
    public void overlappingTreesBehindFenceCarpetAndStoneBarrierAreReached(GameTestHelper h) { run(h,2,true); }
    @GameTest(template="pet:empty",timeoutTicks=3200)
    public void fourCherryTreesWithInterleavedBranchesAreFinished(GameTestHelper h) { run(h,3,true); }
    @GameTest(template="pet:empty",timeoutTicks=3200)
    public void fourModdedAspenAndCypressTreesAreFinished(GameTestHelper h) {
        if(!net.minecraftforge.fml.ModList.get().isLoaded("biomeswevegone")) {h.succeed();return;}
        run(h,4,true);
    }

    private static void run(GameTestHelper h,int zone,boolean thick) {
        var level=h.getLevel();var site=new BlockPos(122880+zone*1024,80,122880);var chunk=new ChunkPos(site);
        for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) {
            level.getChunk(chunk.x+x,chunk.z+z);level.setChunkForced(chunk.x+x,chunk.z+z,true);
        }
        var logs=new java.util.ArrayList<BlockPos>();PetEntity[] live={null};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site)) return;
                for(var p:BlockPos.betweenClosed(site.offset(-4,0,-4),site.offset(18,18,10))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(-4,-1,-4),site.offset(18,-1,10))) level.setBlock(p,Blocks.GRASS_BLOCK.defaultBlockState(),2);
                var home=site.west(3);level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);var owner=owner(h);
                WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.WOODCUTTER);
                for(int x=8;x<(zone>=3?11:10);x+=zone>=3?2:1) for(int z=0;z<(zone>=3?3:thick?2:1);z+=zone>=3?2:1) for(int y=0;y<10;y++) {
                    var block=zone==3?Blocks.CHERRY_LOG:zone==4?net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("biomeswevegone",x==8?"aspen_log":"cypress_log"))
                        :thick || x==8?Blocks.OAK_LOG:Blocks.BIRCH_LOG;
                    h.assertTrue(block!=Blocks.AIR,"real tree type exists");
                    var p=site.offset(x,y,z);logs.add(p);level.setBlock(p,block.defaultBlockState(),2);
                }
                if(zone==3) for(var p:BlockPos.betweenClosed(site.offset(8,7,0),site.offset(10,8,2))) {
                    if(!logs.contains(p)) {logs.add(p.immutable());level.setBlock(p,Blocks.CHERRY_LOG.defaultBlockState(),2);}
                }
                for(int y=6;y<=11;y++) for(int x=6;x<=11;x++) for(int z=-2;z<=3;z++) {
                    var p=site.offset(x,y,z);if(!logs.contains(p)) level.setBlock(p,(zone==3?Blocks.CHERRY_LEAVES:Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT,true),2);
                }
                if(zone==2) {
                    for(int x=1;x<=4;x++) for(int z=-3;z<=4;z++) for(int y=0;y<=5;y++)
                        level.setBlock(site.offset(x,y,z),Blocks.STONE.defaultBlockState(),2);
                    for(int z=-3;z<=4;z++) {
                        level.setBlock(site.offset(4,6,z),Blocks.OAK_FENCE.defaultBlockState(),2);
                        level.setBlock(site.offset(4,7,z),Blocks.WHITE_CARPET.defaultBlockState(),2);
                    }
                }
                var pet=Sinek.PET_TYPES.get(PetKind.WOODCUTTER).create(level);pet.tame(owner);pet.setFollowing(false);
                var tag=new net.minecraft.nbt.CompoundTag();pet.addAdditionalSaveData(tag);tag.getCompound("Experience").putInt("WorkExperience",600);pet.readAdditionalSaveData(tag);
                pet.setChest(home);pet.setArea(site.offset(5,0,-2),site.offset(12,0,3));
                pet.plantSaplings(false);pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;
            boolean remaining=logs.stream().anyMatch(p->WoodCompatibility.log(level.getBlockState(p)));
            if(age[0]==3190) h.assertTrue(!remaining,"overlapping tree stalled: "+pet.status()+" pos="+pet.position()+" remaining="+logs.stream().filter(p->WoodCompatibility.log(level.getBlockState(p))).toList());
            if(remaining) return;
            int carried=0,stored=0;
            var types=new java.util.HashSet<net.minecraft.world.item.Item>(java.util.List.of(Items.OAK_LOG,Items.BIRCH_LOG,Items.CHERRY_LOG));
            if(zone==4) for(String id:new String[]{"aspen_log","cypress_log"}) types.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("biomeswevegone",id)));
            for(var item:types) {carried+=pet.inventory().countItem(item);stored+=pet.chest().countItem(item);}
            h.assertTrue(carried+stored==logs.size(),"all connected and adjacent species conserved as real drops");
            pet.setWorkEnabled(false);pet.discard();
            for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) level.setChunkForced(chunk.x+x,chunk.z+z,false);
            h.succeed();
        });
    }
}

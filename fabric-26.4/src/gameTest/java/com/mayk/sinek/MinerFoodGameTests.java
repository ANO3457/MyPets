package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

public class MinerFoodGameTests {
    @GameTest(skyAccess=true,maxTicks=1800)
    public void foodTripBeyondOld192BlockSearchRadiusStillReachesBasket(GameTestHelper h) {
        var level=h.getLevel();var site=new BlockPos(270336,80,270336);var chunk=PetCompat.chunk(site);var basket=site.east(260);
        for(int x=-1;x<=17;x++)for(int z=-1;z<=1;z++){level.getChunk(chunk.x()+x,chunk.z()+z);level.setChunkForced(chunk.x()+x,chunk.z()+z,true);}
        PetEntity[] live={null};int[] age={0};double[] farthestX={site.getX()};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site))return;
                for(var p:BlockPos.betweenClosed(site.offset(-2,-1,-2),basket.offset(3,4,2)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var owner=h.makeMockServerPlayerInLevel();level.setBlock(site,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,site,owner.getUUID(),ChestRole.MINER);
                level.setBlock(basket,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,basket,owner.getUUID(),ChestRole.FOOD);WorkChestAccess.at(level,basket).setItem(0,new ItemStack(Items.APPLE,64));
                var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);miner.tame(owner);miner.setFollowing(false);miner.setChest(site);miner.setArea(site.offset(-2,-1,-2),site.offset(2,2,2));miner.setFoodBasket(basket);
                miner.setPos(site.getX()+.5,site.getY()+1.18,site.getZ()+.5);miner.satiety(0);miner.foodDetour(true);level.addFreshEntity(miner);miner.setWorkEnabled(true);PetWorkChunks.track(miner);live[0]=miner;return;
            }
            var miner=live[0];age[0]++;farthestX[0]=Math.max(farthestX[0],miner.getX());
            if(age[0]>=1750)h.fail("260-block food trip stalled: "+miner.position()+" "+PetFlightPath.debug(miner));
            if(miner.satiety()!=100)return;
            h.assertTrue(miner.isAlive() && miner.foodBasketPos().equals(basket) && farthestX[0]>=basket.getX()-3,"real miner reached assigned 260-block basket before carrying food back: farthest="+farthestX[0]);
            h.assertTrue(miner.foodInventory().countItem(Items.APPLE)+WorkChestAccess.at(level,basket).countItem(Items.APPLE)==57,"seven real apples fill hunger; remaining stock is conserved");miner.setWorkEnabled(false);miner.discard();
            for(int x=-1;x<=17;x++)for(int z=-1;z<=1;z++)level.setChunkForced(chunk.x()+x,chunk.z()+z,false);h.succeed();
        });
    }
    @GameTest(skyAccess=true,maxTicks=1800)
    public void starvingMinerReturnsCargoThenReachesFarBasketThroughSingleEntrance(GameTestHelper h) { run(h,0,false); }
    @GameTest(skyAccess=true,maxTicks=1800)
    public void emptyRemoteBasketWaitsAtHomeThenResumesWhenFoodIsAdded(GameTestHelper h) { run(h,1,true); }
    private static void run(GameTestHelper h,int zone,boolean initiallyEmpty) {
        var level=h.getLevel();var site=new BlockPos(262144+zone*2048,80,262144);var chunk=PetCompat.chunk(site);
        for(int x=-1;x<=7;x++)for(int z=-1;z<=1;z++){level.getChunk(chunk.x()+x,chunk.z()+z);level.setChunkForced(chunk.x()+x,chunk.z()+z,true);}
        PetEntity[] live={null};int[] age={0};boolean[] crossed={false},waited={false};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site))return;
                // Closed room separates a 90-block food trip; the only entrance is off to the side.
                for(var p:BlockPos.betweenClosed(site.offset(-3,0,-4),site.offset(96,26,12)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(site.offset(54,0,-4),site.offset(96,26,12))) {
                    int x=p.getX()-site.getX(),y=p.getY()-site.getY(),z=p.getZ()-site.getZ();
                    if(x==54 || x==96 || y==0 || y==26 || z==-4 || z==12)level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
                }
                for(int y=2;y<=3;y++)level.setBlock(site.offset(54,y,8),Blocks.AIR.defaultBlockState(),2);
                var home=site.offset(18,14,0);var basket=site.offset(90,22,0);var owner=h.makeMockServerPlayerInLevel();
                level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.MINER);
                level.setBlock(basket,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,basket,owner.getUUID(),ChestRole.FOOD);
                if(!initiallyEmpty)WorkChestAccess.at(level,basket).setItem(0,new ItemStack(Items.CARROT,64));
                var miner=Sinek.PET_TYPES.get(PetKind.MINER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);miner.tame(owner);miner.setFollowing(false);miner.setChest(home);miner.setArea(site.offset(-2,0,-2),site.offset(20,16,3));
                miner.setFoodBasket(basket);miner.setPos(site.getX()+.5,site.getY()+2.18,site.getZ()+.5);miner.satiety(0);miner.inventory().setItem(0,new ItemStack(Items.DIAMOND,7));
                miner.miningTrail().add(home.above());miner.miningTrail().add(site.above(2));miner.miningTripMode(0);level.addFreshEntity(miner);miner.setWorkEnabled(true);PetWorkChunks.track(miner);live[0]=miner;return;
            }
            var miner=live[0];age[0]++;
            h.assertTrue(miner.isAlive() && miner.getHealth()==miner.getMaxHealth(),"food trip never suffocates or starves to death");
            if(miner.getX()>site.getX()+54 && miner.getX()<site.getX()+56) {
                crossed[0]=true;h.assertTrue(miner.getZ()>site.getZ()+7.7 && miner.getZ()<site.getZ()+9.3 && miner.getY()<site.getY()+4,"food trip uses actual single entrance instead of crossing wall");
            }
            if(initiallyEmpty && age[0]==240) {
                h.assertTrue(miner.chest().countItem(Items.DIAMOND)==7 && miner.satiety()==0
                    && PetFlightPath.depositReachableAt(miner,level,miner.position(),miner.chestPos(),PetFlightPath.depositRangeSquared(miner)),
                    "empty basket waits safely within current home delivery range after depositing cargo: "+miner.position()+" stored="+miner.chest().countItem(Items.DIAMOND)+" satiety="+miner.satiety());
                waited[0]=true;WorkChestAccess.at(level,miner.foodBasketPos()).setItem(0,new ItemStack(Items.CARROT,64));
            }
            if(age[0]>=1750)h.fail("distant food route stalled: "+miner.position()+" satiety="+miner.satiety()+" "+miner.status()+" "+PetFlightPath.debug(miner));
            if(miner.satiety()!=100)return;
            h.assertTrue(crossed[0] && (!initiallyEmpty || waited[0]),"real food trip completes after correct entrance/refill");
            h.assertTrue(miner.chest().countItem(Items.DIAMOND)==7 && miner.inventory().countItem(Items.DIAMOND)==0,"all mining cargo is deposited before food detour");
            h.assertTrue(miner.miningTrail().get(miner.miningTrail().size()-1).equals(site.above(2)),"mine endpoint survives the long food trip");
            int foods=miner.foodInventory().countItem(Items.CARROT)+WorkChestAccess.at(level,miner.foodBasketPos()).countItem(Items.CARROT);
            h.assertTrue(foods==55,"nine actual carrots fill zero to 100 without duplication");miner.setWorkEnabled(false);miner.discard();
            for(int x=-1;x<=7;x++)for(int z=-1;z<=1;z++)level.setChunkForced(chunk.x()+x,chunk.z()+z,false);h.succeed();
        });
    }
}

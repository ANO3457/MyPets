package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

/** Body fits between half blocks, but neither old whole-block standing height fits. */
public class PartialClearanceGameTests implements FabricGameTest {
    private static BlockPos site(int zone) {return new BlockPos(688128+zone*512,-40,688128);}
    private static void force(GameTestHelper h,int zone,boolean on) {
        var c=new ChunkPos(site(zone));for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
            if(on)h.getLevel().getChunk(c.x+x,c.z+z);h.getLevel().setChunkForced(c.x+x,c.z+z,on);
        }
    }
    private static void corridor(GameTestHelper h,int zone,boolean sealed) {
        var level=h.getLevel();var base=site(zone);
        for(var p:BlockPos.betweenClosed(base.offset(-1,-1,-1),base.offset(18,3,1)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(base,base.offset(17,2,0)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        for(int x=0;x<=10;x++) {
            level.setBlock(base.east(x),Blocks.STONE_SLAB.defaultBlockState(),3);
            level.setBlock(base.east(x).above(),Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,
                sealed && x>=4?SlabType.BOTTOM:SlabType.TOP),3);
            level.setBlock(base.east(x).above(2),Blocks.STONE.defaultBlockState(),3);
        }
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2000)
    public void farmerHarvestsBeyondHalfBlockTunnelAndBringsCropsBack(GameTestHelper h) {run(h,0,PetKind.FARMER,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2000)
    public void courierCollectsAndReturnsThroughHalfBlockTunnel(GameTestHelper h) {run(h,1,PetKind.COURIER,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500)
    public void keeperReachesFoodThroughHalfBlockTunnel(GameTestHelper h) {run(h,2,PetKind.LOADER,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=2200)
    public void trulyTooLowTunnelStaysBlockedThenRecoversAfterCeilingIsRaised(GameTestHelper h) {run(h,3,PetKind.COURIER,true);}
    private static void run(GameTestHelper h,int zone,PetKind kind,boolean sealed) {
        force(h,zone,true);var level=h.getLevel();var base=site(zone);var far=base.east(16);var live=new PetEntity[1];int[] age={0};Vec3[] previous={null};boolean[] crossed={false};
        boolean[] cropsPlaced={false};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;corridor(h,zone,sealed);var owner=h.makeMockServerPlayerInLevel();
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);
                if(kind!=PetKind.LOADER)WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.forPet(kind));
                var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);pet.setChest(base);
                pet.setArea(base.offset(13,1,0),base.offset(15,2,0));pet.setPos(base.getX()+1.5,base.getY()+.68,base.getZ()+.5);pet.satiety(kind==PetKind.LOADER?0:100);
                h.assertTrue(level.noCollision(pet,pet.getBoundingBox()),"start is physically free, so collision teleport recovery does not apply");
                if(kind==PetKind.FARMER)for(int x=13;x<=15;x++) {
                    level.setBlock(base.east(x).above(3),Blocks.GLOWSTONE.defaultBlockState(),3);
                    level.setBlock(base.east(x),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7),3);
                }
                else {
                    level.setBlock(far,Blocks.CHEST.defaultBlockState(),3);
                    if(kind==PetKind.LOADER) {
                        pet.keeper().chunks.add(new ChunkPos(base).toLong());WorkChestAccess.mark(level,far,owner.getUUID(),ChestRole.FOOD);
                        WorkChestAccess.at(level,far).setItem(0,new ItemStack(Items.APPLE,64));pet.setFoodBasket(far);
                    } else ((net.minecraft.world.Container)level.getBlockEntity(far)).setItem(0,new ItemStack(Items.RAW_IRON,17));
                }
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);
                if(kind==PetKind.COURIER) {var roster=PetRosterData.get(level.getServer());roster.track(pet);h.assertTrue(roster.selectCourierChest(owner,pet.getUUID(),far).success(),"source selected");}
                live[0]=pet;previous[0]=pet.position();return;
            }
            var pet=live[0];age[0]++;h.assertTrue(pet.isAlive() && level.noCollision(pet,pet.getBoundingBox()),"actual body never clips slab floor, low roof or wall");
            if(kind==PetKind.FARMER && !cropsPlaced[0] && age[0]>=40) {
                boolean lit=true;for(int x=13;x<=15;x++)lit &= level.getRawBrightness(base.east(x).above(),0)>=9;
                if(lit) {
                    for(int x=13;x<=15;x++)level.setBlock(base.east(x).above(),Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,7),2);
                    cropsPlaced[0]=true;
                }
            }
            h.assertTrue(pet.position().distanceToSqr(previous[0])<.9*.9,"passage uses actual flight, no emergency teleport");previous[0]=pet.position();
            crossed[0]|=pet.getX()>base.getX()+11;
            if(kind==PetKind.FARMER)for(int x=13;x<=15;x++)h.assertTrue(level.getBlockState(base.east(x)).is(Blocks.FARMLAND),"farmland preserved");
            if(sealed && age[0]<=180)h.assertTrue(!crossed[0] && pet.inventory().countItem(Items.RAW_IRON)==0,"physically impassable ceiling never bypassed");
            if(sealed && age[0]==180)for(int x=4;x<=10;x++)level.setBlock(base.east(x).above(),Blocks.STONE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE,SlabType.TOP),3);
        });
        h.succeedWhen(()-> {
            var pet=live[0];boolean done=pet!=null && crossed[0] && (kind==PetKind.LOADER?pet.satiety()==100:
                pet.chest().countItem(kind==PetKind.FARMER?Items.WHEAT:Items.RAW_IRON)>=(kind==PetKind.FARMER?3:17));
            h.assertTrue(done,"half-block passage and job complete "+kind+" "+(pet==null?"loading":pet.position()+" "+pet.status()+" stored="+(pet.chest()==null?-1:pet.chest().countItem(kind==PetKind.FARMER?Items.WHEAT:Items.RAW_IRON))+" carried="+pet.inventory().countItem(Items.WHEAT)+" crops="+level.getBlockState(base.east(13).above())+","+level.getBlockState(base.east(14).above())+","+level.getBlockState(base.east(15).above())+" "+PetFlightPath.debug(pet)));
            if(kind==PetKind.COURIER)h.assertTrue(pet.inventory().isEmpty() && ((net.minecraft.world.Container)level.getBlockEntity(far)).isEmpty(),"all cargo delivered exactly once");
            pet.setWorkEnabled(false);pet.discard();force(h,zone,false);h.succeed();
        });
    }
}

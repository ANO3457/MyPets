package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Real Create funnel shapes in sealed low passages; no forced pet movement. */
public class CreateObstacleGameTests implements FabricGameTest {
    private static BlockPos site(int zone) {return new BlockPos(655360+zone*512,-40,655360);}
    private static BlockState funnel(Direction facing) {
        var id=ResourceLocation.parse("create:brass_funnel");
        if(!BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalStateException("Real Create missing");
        return BuiltInRegistries.BLOCK.get(id).defaultBlockState().setValue(BlockStateProperties.FACING,facing);
    }
    private static void force(GameTestHelper h,int zone,boolean on) {
        var c=new ChunkPos(site(zone));for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {
            if(on)h.getLevel().getChunk(c.x+x,c.z+z);h.getLevel().setChunkForced(c.x+x,c.z+z,on);
        }
    }
    private static PetEntity setup(GameTestHelper h,int zone,PetKind kind,boolean narrow) {
        var level=h.getLevel();var site=site(zone);var owner=h.makeMockServerPlayerInLevel();
        for(var p:BlockPos.betweenClosed(site.offset(-1,-1,-1),site.offset(15,narrow?1:3,1))) level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site,site.offset(14,narrow?0:2,0))) level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
        level.setBlock(site,Blocks.CHEST.defaultBlockState(),3);
        if(kind==PetKind.ALCHEMIST) WorkChestAccess.reserveOutput(level,site,owner.getUUID());
        else if(kind!=PetKind.LOADER) WorkChestAccess.mark(level,site,owner.getUUID(),ChestRole.forPet(kind));
        var pet=Sinek.PET_TYPES.get(kind).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);pet.setChest(site);
        pet.setArea(site,site.offset(14,2,0));pet.setPos(site.getX()+2.5,site.getY()+.18,site.getZ()+.5);
        if(kind==PetKind.LOADER)pet.keeper().chunks.add(new ChunkPos(site).toLong());
        level.setBlock(site.east(6),funnel(Direction.SOUTH),3);
        if(!narrow)level.setBlock(site.east(6).above(),funnel(Direction.SOUTH),3);
        return pet;
    }
    @GameTest(template=EMPTY_STRUCTURE)
    public void realFunnelCollisionIsCheckedWithPetBody(GameTestHelper h) {
        var level=h.getLevel();var pet=setup(h,7,PetKind.FARMER,true);var pos=site(7).east(6);
        var shape=level.getBlockState(pos).getCollisionShape(level,pos,CollisionContext.of(pet));
        System.out.println("REAL_BRASS_FUNNEL shape="+shape.toAabbs()+" pet="+pet.getBbWidth()+"x"+pet.getBbHeight());
        boolean canFit=false;
        for(double z:new double[]{.5,.34,.66,.4,.6}) {
            var feet=new Vec3(pos.getX()+.5,pos.getY()+.18,pos.getZ()+z);var body=pet.getBoundingBox().move(feet.subtract(pet.position()));
            if(level.noCollision(pet,body))canFit=true;
        }
        h.assertTrue(!canFit && !PetFlightPath.free(pet,level,pos),"sealed one-block-high funnel slot is genuinely too small and must stay blocked");h.succeed();
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500) public void farmerFoodPassesLowBrassFunnel(GameTestHelper h) {food(h,0,PetKind.FARMER,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500) public void woodcutterFoodPassesLowBrassFunnel(GameTestHelper h) {food(h,1,PetKind.WOODCUTTER,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500) public void minerFoodPassesLowBrassFunnel(GameTestHelper h) {food(h,2,PetKind.MINER,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500) public void caretakerFoodPassesLowBrassFunnel(GameTestHelper h) {food(h,3,PetKind.CARETAKER,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500) public void courierFoodPassesLowBrassFunnel(GameTestHelper h) {food(h,4,PetKind.COURIER,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500) public void alchemistFoodPassesLowBrassFunnel(GameTestHelper h) {food(h,5,PetKind.ALCHEMIST,true);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1500) public void keeperFoodPassesLowBrassFunnel(GameTestHelper h) {food(h,6,PetKind.LOADER,true);}
    private static void food(GameTestHelper h,int zone,PetKind kind,boolean narrow) {
        force(h,zone,true);var level=h.getLevel();var live=new PetEntity[1];var site=site(zone);var meal=site.east(14);boolean[] crossed={false};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(site))return;var pet=setup(h,zone,kind,false);
                level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,pet.getOwnerUUID(),ChestRole.FOOD);
                WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,64));pet.setFoodBasket(meal);pet.satiety(0);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];h.assertTrue(pet.isAlive() && pet.getHealth()==pet.getMaxHealth(),"pet survives funnel passage "+kind);
            h.assertTrue(level.noCollision(pet,pet.getBoundingBox()),"real moving body never overlaps Create funnel or corridor "+kind);
            crossed[0]|=pet.getX()>site.getX()+7;
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && crossed[0] && pet.satiety()==100,"real pet reaches food beyond funnel "+kind+" "+(pet==null?"loading":pet.position()+" "+PetFlightPath.debug(pet)));
            h.assertTrue(level.getBlockState(site.east(6)).is(BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:brass_funnel"))),"funnel preserved");
            pet.setWorkEnabled(false);pet.discard();force(h,zone,false);h.succeed();
        });
    }

    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void courierReachesRecessedChestBelowHopperBehindFunnel(GameTestHelper h) {recess(h,8,false,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void farmerDepositsIntoRecessedChestBelowHopperBehindFunnel(GameTestHelper h) {recess(h,9,true,false);}
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1800)
    public void opaqueWallBlocksTransferUntilFunnelPassageIsOpened(GameTestHelper h) {recess(h,10,false,true);}
    private static void recess(GameTestHelper h,int zone,boolean farmer,boolean initiallySealed) {
        force(h,zone,true);var level=h.getLevel();var base=site(zone);var source=base.east(10);var home=base.east(1);
        var live=new PetEntity[1];int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-1,0,-1),base.offset(12,2,1)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
                for(var p:BlockPos.betweenClosed(base.above(),base.offset(9,1,0)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                level.setBlock(base.offset(9,1,0),initiallySealed?Blocks.STONE.defaultBlockState():funnel(Direction.SOUTH),3);
                level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);level.setBlock(source.above(),Blocks.HOPPER.defaultBlockState(),3);
                level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();
                WorkChestAccess.mark(level,farmer?source:home,owner.getUUID(),farmer?ChestRole.FARMER:ChestRole.COURIER);
                var pet=Sinek.PET_TYPES.get(farmer?PetKind.FARMER:PetKind.COURIER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setWorkEnabled(false);
                pet.setChest(farmer?source:home);pet.setArea(base.above(),base.offset(9,1,0));pet.satiety(100);pet.setPos(base.getX()+2.5,base.getY()+1.18,base.getZ()+.5);
                if(farmer)pet.inventory().setItem(0,new ItemStack(Items.WHEAT,64));
                else ((net.minecraft.world.Container)level.getBlockEntity(source)).setItem(0,new ItemStack(Items.RAW_IRON,17));
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);
                if(!farmer) {var roster=PetRosterData.get(level.getServer());roster.track(pet);h.assertTrue(roster.selectCourierChest(owner,pet.getUUID(),source).success(),"recessed source selected");}
                live[0]=pet;return;
            }
            var pet=live[0];age[0]++;h.assertTrue(pet.isAlive() && level.noCollision(pet,pet.getBoundingBox()),"recess approach keeps whole body outside walls and funnel");
            if(initiallySealed && age[0]<=180)h.assertTrue(pet.chest().countItem(Items.RAW_IRON)==0 && pet.inventory().countItem(Items.RAW_IRON)==0,"no pickup through full opaque wall");
            if(initiallySealed && age[0]==180)level.setBlock(base.offset(9,1,0),funnel(Direction.SOUTH),3);
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && (!initiallySealed || age[0]>180)
                && pet.chest().countItem(farmer?Items.WHEAT:Items.RAW_IRON)==(farmer?64:17) && pet.inventory().isEmpty(),"recessed chest works without entering funnel cell "+(pet==null?"loading":pet.position()+" "+PetFlightPath.debug(pet)));
            pet.setWorkEnabled(false);pet.discard();force(h,zone,false);h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1400)
    public void twoFarmersEmbeddedBesideBrassFunnelRecoverAndDeliverBothLoads(GameTestHelper h) {
        int zone=11;force(h,zone,true);var level=h.getLevel();var base=site(zone);var live=new PetEntity[2];int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-2,-1,-3),base.offset(14,4,3)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                level.setBlock(base,Blocks.CHEST.defaultBlockState(),3);var owner=h.makeMockServerPlayerInLevel();WorkChestAccess.mark(level,base,owner.getUUID(),ChestRole.FARMER);
                var stuck=base.east(6);level.setBlock(stuck,funnel(Direction.SOUTH),3);level.setBlock(stuck.north(),Blocks.STONE.defaultBlockState(),3);level.setBlock(stuck.above(),Blocks.STONE.defaultBlockState(),3);
                for(int i=0;i<2;i++) {
                    var pet=Sinek.PET_TYPES.get(PetKind.FARMER).create(level);pet.tame(owner);pet.setFollowing(false);pet.setChest(base);pet.setArea(base.offset(-1,0,-2),base.offset(13,2,2));pet.satiety(100);
                    pet.inventory().setItem(0,new ItemStack(Items.WHEAT,64));pet.setPos(stuck.getX()+.5+i*.12,stuck.getY()+.18,stuck.getZ()+.4+i*.05);
                    h.assertTrue(!level.noCollision(pet,pet.getBoundingBox()),"initial farmer body really intersects funnel");level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[i]=pet;
                }return;
            }
            age[0]++;int count=WorkChestAccess.at(level,base).countItem(Items.WHEAT);
            for(var pet:live) {
                count+=pet.inventory().countItem(Items.WHEAT);h.assertTrue(pet.isAlive(),"both farmers survive");
                if(age[0]>30)h.assertTrue(level.noCollision(pet,pet.getBoundingBox()),"embedded farmer has escaped real shape");
            }
            h.assertTrue(count==128,"both cargo loads conserved every tick");
        });
        h.succeedWhen(()-> {
            h.assertTrue(live[0]!=null && age[0]>30 && WorkChestAccess.at(level,base).countItem(Items.WHEAT)==128,"both farmers escape and deliver without reassignment");
            for(var pet:live){pet.setWorkEnabled(false);pet.discard();}force(h,zone,false);h.succeed();
        });
    }
    @GameTest(template=EMPTY_STRUCTURE,timeoutTicks=1400)
    public void keeperEmbeddedUnderWoodenStairEscapesAndEatsWithoutLosingChunks(GameTestHelper h) {
        int zone=12;force(h,zone,true);var level=h.getLevel();var base=site(zone);var live=new PetEntity[1];int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(base))return;
                for(var p:BlockPos.betweenClosed(base.offset(-2,-1,-3),base.offset(14,4,3)))level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
                var stuck=base.east(6);level.setBlock(stuck,Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(BlockStateProperties.HALF,net.minecraft.world.level.block.state.properties.Half.TOP),3);
                level.setBlock(stuck.above(),Blocks.SPRUCE_PLANKS.defaultBlockState(),3);level.setBlock(stuck.east(),Blocks.SPRUCE_PLANKS.defaultBlockState(),3);
                var owner=h.makeMockServerPlayerInLevel();var pet=Sinek.PET_TYPES.get(PetKind.LOADER).create(level);pet.tame(owner);pet.setFollowing(false);pet.keeper().chunks.add(new ChunkPos(base).toLong());pet.satiety(0);
                pet.inventory().setItem(0,new ItemStack(Items.DIAMOND,3));pet.setPos(stuck.getX()+.5,stuck.getY()+.18,stuck.getZ()+.5);
                h.assertTrue(!level.noCollision(pet,pet.getBoundingBox()),"keeper starts embedded in low staircase");
                var meal=base.east(13);level.setBlock(meal,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,meal,owner.getUUID(),ChestRole.FOOD);WorkChestAccess.at(level,meal).setItem(0,new ItemStack(Items.APPLE,64));pet.setFoodBasket(meal);
                level.addFreshEntity(pet);pet.setWorkEnabled(true);PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;h.assertTrue(pet.isAlive() && pet.inventory().countItem(Items.DIAMOND)==3 && pet.keeper().chunks.contains(new ChunkPos(base).toLong()),"keeper preserves chunk selection and cargo");
            if(age[0]>30)h.assertTrue(level.noCollision(pet,pet.getBoundingBox()),"keeper leaves stair collision");
        });
        h.succeedWhen(()-> {
            var pet=live[0];h.assertTrue(pet!=null && age[0]>30 && pet.satiety()==100,"keeper escapes and reaches food");pet.setWorkEnabled(false);pet.discard();force(h,zone,false);h.succeed();
        });
    }
}

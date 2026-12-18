package com.mayk.sinek;

import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.LanternBlock;

/** Real Farmer's Delight cargo, underground depot, sole narrow entrance and open surface. */
public class CourierCaveGameTests {
    @GameTest(skyAccess=true,maxTicks=6500)
    public void cabbageReturnsFromOpenSurfaceToMineThroughOnlyNarrowShaft(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("farmersdelight")){h.succeed();return;}trip(h,0);}
    @GameTest(skyAccess=true,maxTicks=6500)
    public void lostRouteIsRebuiltFromSurfaceThroughOnlyMineEntrance(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("farmersdelight")){h.succeed();return;}trip(h,1);}
    @GameTest(skyAccess=true,maxTicks=6500)
    public void modFoodsPreserveStackLimitsAndNbtThroughTrapdoorsAndLanterns(GameTestHelper h) {if(!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("farmersdelight")){h.succeed();return;}trip(h,2);}

    private static java.util.Map<String,Integer> contents(Container storage) {
        var result=new HashMap<String,Integer>();
        for(int i=0;i<storage.getContainerSize();i++) {var s=storage.getItem(i);if(!s.isEmpty())
            result.merge(ItemStack.CODEC.encodeStart(GT.STATIC.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),s.copyWithCount(1)).getOrThrow().toString(),s.getCount(),Integer::sum);}
        return result;
    }
    private static void air(GameTestHelper h,BlockPos a,BlockPos b) {
        for(var p:BlockPos.betweenClosed(a,b))h.getLevel().setBlock(p,Blocks.AIR.defaultBlockState(),2);
    }
    private static void trip(GameTestHelper h,int zone) {
        var level=h.getLevel();var site=new BlockPos(430080+zone*2048,-40,430080);var c=PetCompat.chunk(site);
        for(int x=-4;x<=5;x++)for(int z=-4;z<=5;z++){level.getChunk(c.x()+x,c.z()+z);level.setChunkForced(c.x()+x,c.z()+z,true);}
        // A closed cave beneath an open plain. Entrance lies away from both chests.
        for(var p:BlockPos.betweenClosed(site.offset(-1,-1,-1),site.offset(26,48,22)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        for(var p:BlockPos.betweenClosed(site.offset(-60,48,-60),site.offset(80,48,80)))level.setBlock(p,Blocks.STONE.defaultBlockState(),2);
        air(h,site,site.offset(7,2,6));
        air(h,site.offset(7,0,1),site.offset(10,1,1));air(h,site.offset(10,0,1),site.offset(10,1,20));
        air(h,site.offset(10,0,20),site.offset(23,1,20));air(h,site.offset(23,0,20),site.offset(23,50,20));
        if(zone==2) {
            // Upright open trapdoor leaves sufficient clearance; hanging lantern must be avoided.
            level.setBlock(site.offset(10,0,10),Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN,true).setValue(TrapDoorBlock.FACING,Direction.EAST),3);
            level.setBlock(site.offset(10,1,15),Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true),3);
        }
        var home=site.offset(2,0,3);var source=site.offset(2,49,3);var owner=h.makeMockServerPlayerInLevel();
        level.setBlock(home,Blocks.CHEST.defaultBlockState(),3);WorkChestAccess.mark(level,home,owner.getUUID(),ChestRole.COURIER);
        level.setBlock(source,Blocks.CHEST.defaultBlockState(),3);var input=(Container)level.getBlockEntity(source);
        String[] ids=zone==2?new String[]{"cabbage","cabbage_leaf","vegetable_soup"}:new String[]{"cabbage","cabbage"};
        for(int i=0;i<ids.length;i++) {
            var id=Identifier.fromNamespaceAndPath("farmersdelight",ids[i]);h.assertTrue(BuiltInRegistries.ITEM.containsKey(id),"real Farmer's Delight item loaded: "+id);
            var stack=new ItemStack(BuiltInRegistries.ITEM.getValue(id),i==2?16:64);
            if(zone==2 && i==1)GT.named(stack,net.minecraft.network.chat.Component.literal("Ozel lahana yapragi"));input.setItem(i,stack);
        }
        var expected=contents(input);PetEntity[] live={null};boolean[] picked={false},out={false},back={false},cleared={false};int[] age={0};
        h.onEachTick(()-> {
            if(live[0]==null) {
                if(!level.isPositionEntityTicking(home))return;
                var pet=Sinek.PET_TYPES.get(PetKind.COURIER).create(level,net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);pet.tame(owner);pet.setFollowing(false);pet.setChest(home);pet.satiety(100);
                pet.setPos(home.getX()+.5,home.getY()+1.18,home.getZ()+.5);level.addFreshEntity(pet);
                var roster=PetRosterData.get(level.getServer());roster.track(pet);h.assertTrue(roster.selectCourierChest(owner,pet.getUUID(),source).success(),"surface source explicitly selected");
                PetWorkChunks.track(pet);live[0]=pet;return;
            }
            var pet=live[0];age[0]++;h.assertTrue(pet.isAlive(),"courier survives mine trip");
            boolean shaft=pet.getX()>site.getX()+22 && pet.getZ()>site.getZ()+19;
            out[0]|=shaft && pet.getY()>site.getY()+40 && !picked[0];
            picked[0]|=!pet.inventory().isEmpty();back[0]|=picked[0] && shaft && pet.getY()<site.getY()+40;
            if(zone==1 && picked[0] && !cleared[0]) {WorkerRoutes.invalidate(pet);PetFlightPath.clear(pet);cleared[0]=true;}
            if(age[0]==6250)h.assertTrue(contents(pet.chest()).equals(expected),"mine return stalled: "+pet.position()+" cargo="+contents(pet.inventory())+" status="+pet.status()+" "+PetFlightPath.debug(pet)+" "+WorkerRoutes.debug(pet));
            if(!contents(pet.chest()).equals(expected))return;
            h.assertTrue(input.isEmpty() && pet.inventory().isEmpty() && out[0] && back[0],"all actual mod stacks and NBT delivered through sole shaft, outward="+out[0]+" return="+back[0]);
            pet.setWorkEnabled(false);pet.discard();for(int x=-4;x<=5;x++)for(int z=-4;z<=5;z++)level.setChunkForced(c.x()+x,c.z()+z,false);h.succeed();
        });
    }
}

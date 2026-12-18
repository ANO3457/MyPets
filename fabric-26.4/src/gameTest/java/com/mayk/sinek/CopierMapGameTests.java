package com.mayk.sinek;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.*;

/** The downloaded original is pasted into a real world, captured, then rebuilt by the actual companion. */
public class CopierMapGameTests {
    private void importHangingEntities(GameTestHelper h,CompoundTag raw,BlockPos origin) {
        // This fixture was exported by 1.21.1: item 'count' is lower-case and
        // hanging TileXYZ remain absolute in its entity NBT. Re-anchor from the
        // template's local blockPos, retaining the original furnishing and facing.
        var entries=raw.getListOrEmpty("entities");var level=h.getLevel();
        for(int i=0;i<entries.size();i++){var entry=entries.getCompoundOrEmpty(i);var xyz=entry.getListOrEmpty("blockPos");var pos=origin.offset(xyz.getIntOr(0, 0),xyz.getIntOr(1, 0),xyz.getIntOr(2, 0));var n=entry.getCompoundOrEmpty("nbt");String id=n.getStringOr("id", "");
            if(id.equals("minecraft:item_frame")){var frame=new net.minecraft.world.entity.decoration.ItemFrame(level,pos,Direction.from3DDataValue(n.getByteOr("Facing", (byte)0)));var item=n.getCompoundOrEmpty("Item");if(item.contains("id"))frame.setItem(new net.minecraft.world.item.ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item.getStringOr("id", "")))),false);frame.setRotation(n.getByteOr("ItemRotation", (byte)0));h.assertTrue(frame.survives(),"imported frame has its original wall support: pos="+pos+" local="+xyz+" facing="+frame.getDirection()+" support="+level.getBlockState(pos.relative(frame.getDirection().getOpposite()))+" here="+level.getBlockState(pos)+" box="+frame.getBoundingBox()+" entityPos="+entry.getListOrEmpty("pos")+" tile="+n.getIntOr("TileX",0)+","+n.getIntOr("TileY",0)+","+n.getIntOr("TileZ",0)+" nbtKeys="+n.keySet()+" rawSupport="+((java.util.function.Supplier<String>)()->{var blocks=raw.getListOrEmpty("blocks");var pal=raw.getListOrEmpty("palette");var want=new int[]{xyz.getIntOr(0,0)-1,xyz.getIntOr(1,0),xyz.getIntOr(2,0)};var sb=new StringBuilder();for(int b=0;b<blocks.size();b++){var bl=blocks.getCompoundOrEmpty(b);var bp=bl.getListOrEmpty("pos");if(Math.abs(bp.getIntOr(0,0)-xyz.getIntOr(0,0))<=1 && bp.getIntOr(1,0)==want[1] && bp.getIntOr(2,0)==want[2])sb.append(bp).append("=").append(pal.getCompoundOrEmpty(bl.getIntOr("state",0))).append(";");}return sb.toString();}).get()+" worldRow="+level.getBlockState(origin.offset(0,2,3))+"/"+level.getBlockState(origin.offset(1,2,3))+"/"+level.getBlockState(origin.offset(2,2,3))+" origin="+origin+" hits="+level.getEntities(frame,frame.getBoundingBox(),e->e instanceof net.minecraft.world.entity.decoration.HangingEntity).size());level.addFreshEntity(frame);}
            else if(id.equals("minecraft:painting")){var variant=level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.PAINTING_VARIANT).getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.PAINTING_VARIANT,Identifier.parse(n.getStringOr("variant", ""))));var painting=new net.minecraft.world.entity.decoration.painting.Painting(level,pos,Direction.from2DDataValue(n.getByteOr("facing", (byte)0)),variant);h.assertTrue(painting.survives(),"imported painting has its original wall support");level.addFreshEntity(painting);}
            else h.assertTrue(false,"unexpected furnishing type in external fixture: "+id);
        }
    }
    private void downloadedHouse(GameTestHelper h,int turns) {
        var f=CopierGameTests.fixture(h);CopierDetailGameTests.elite(f);var level=h.getLevel();var source=f.chest().north(22);var target=f.chest().east(22);
        for(var center:new BlockPos[]{source,target}){var c=PetCompat.chunk(center);for(int x=-1;x<=2;x++)for(int z=-1;z<=2;z++){level.getChunk(c.x()+x,c.z()+z);level.setChunkForced(c.x()+x,c.z()+z,true);}}
        CompoundTag raw;
        try(var stream=CopierMapGameTests.class.getResourceAsStream("/external/starter_house1.nbt")){if(stream==null)throw new IllegalStateException("external fixture missing");raw=NbtIo.readCompressed(stream,net.minecraft.nbt.NbtAccounter.unlimitedHeap());}catch(java.io.IOException e){throw new IllegalStateException(e);}
        var palette=raw.getListOrEmpty("palette");for(int i=0;i<palette.size();i++){var id=Identifier.parse(palette.getCompoundOrEmpty(i).getStringOr("Name", ""));h.assertTrue(BuiltInRegistries.BLOCK.containsKey(id),"external house palette must not silently substitute unsupported newer blocks: "+id);}
        /* the fixture was saved by 1.21.1; load it the way the game does, through the structure data fixer */var template=StructureTemplate.load(BuiltInRegistries.BLOCK,net.minecraft.util.datafix.DataFixTypes.STRUCTURE.updateToCurrentVersion(level.getServer().getFixerUpper(),raw.copy(),NbtUtils.getDataVersion(raw,500)));var size=template.getSize();
        for(var origin:new BlockPos[]{source,target})for(var p:BlockPos.betweenClosed(origin.offset(-3,-1,-3),origin.offset(size.getX()+3,size.getY()+3,size.getZ()+3)))level.setBlock(p,p.getY()<origin.getY()?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        h.assertTrue(template.placeInWorld(level,source,source,new StructurePlaceSettings().setIgnoreEntities(true),level.getRandom(),2),"downloaded house is actually imported into the isolated test world");
        importHangingEntities(h,raw,source);
        BlueprintData[] blueprint={null};int[] elapsed={0};
        h.runAfterDelay(45,()->{blueprint[0]=BlueprintData.capture(level,source,source.offset(size.getX()-1,size.getY()-1,size.getZ()-1));h.assertTrue(blueprint[0].cells.size()>100 && blueprint[0].materials.containsKey(net.minecraft.world.item.Items.LANTERN) && blueprint[0].materials.containsKey(net.minecraft.world.item.Items.SPRUCE_STAIRS),"external furnished house, not a generated test wall, is being copied");CopierGameTests.install(f,blueprint[0],target);f.pet().copier().turns=turns;CopierDetailGameTests.stock(f,blueprint[0]);f.pet().copier().confirm(f.pet(),f.owner());});
        h.onEachTick(()->{if(blueprint[0]!=null)elapsed[0]++;});
        h.succeedWhen(()-> {
            h.assertTrue(blueprint[0]!=null && f.pet().builder().done,"downloaded house finishes: tick="+elapsed[0]+" placed="+f.pet().copier().placed+" done="+f.pet().copier().completed.cardinality()+"/"+(blueprint[0]==null?0:blueprint[0].units.size())+" "+f.pet().status()+" "+PetFlightPath.debug(f.pet()));
            for(var c:blueprint[0].cells){var expected=blueprint[0].transform(c,target,turns);h.assertTrue(level.getBlockState(expected.offset()).equals(expected.state()),"external-map block state mismatch at "+expected.offset()+": expected="+expected.state()+" actual="+level.getBlockState(expected.offset()));}
            for(var decoration:blueprint[0].decorations)h.assertTrue(decoration.transform(blueprint[0],target,turns).exists(level),"external-map paintings, displayed frame items and rotations match");
            h.assertTrue(f.pet().isAlive() && level.noCollision(f.pet(),f.pet().getBoundingBox()) && f.pet().workLevel()==3,"master copier finishes without suffocating in its own building");
            System.out.println("COPIER EXTERNAL HOUSE: turns="+turns+" size="+size+" blocks="+blueprint[0].cells.size()+" decorations="+blueprint[0].decorations.size()+" ticks="+elapsed[0]);
        });

    }
    @GameTest(skyAccess=true,maxTicks=4000) public void downloadedFurnishedHouseBuildsWithoutRotation(GameTestHelper h){downloadedHouse(h,0);}
    @GameTest(skyAccess=true,maxTicks=4000) public void downloadedFurnishedHouseBuildsWithQuarterTurn(GameTestHelper h){downloadedHouse(h,1);}
}

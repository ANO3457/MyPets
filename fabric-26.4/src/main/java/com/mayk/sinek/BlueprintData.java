package com.mayk.sinek;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/** Item-contained palette: real block states and material counts, never source inventory/entity NBT. */
final class BlueprintData {
    static final int MAX_EDGE=32,MAX_VOLUME=8192,MAX_PALETTE=512;
    record Cell(BlockPos offset,BlockState state) { }
    record Unit(List<Cell> cells,Item item,int cost,Map<Item,Integer> extra,BlueprintDecoration decoration) {
        Unit(List<Cell> cells,Item item,int cost){this(cells,item,cost,Map.of(),null);}
        Map<Item,Integer> ingredients(){var bill=new LinkedHashMap<Item,Integer>();bill.put(item,cost);extra.forEach((i,n)->bill.merge(i,n,Integer::sum));return bill;}
    }
    final int width,height,depth;
    final List<Cell> cells;
    final List<Unit> units;
    final Map<Item,Integer> materials;
    final List<BlueprintDecoration> decorations;
    final Map<BlockPos,Cell> blockLookup;
    BlueprintData(int width,int height,int depth,List<Cell> cells) {
        this(width,height,depth,cells,List.of());
    }
    BlueprintData(int width,int height,int depth,List<Cell> cells,List<BlueprintDecoration> decorations) {
        if(width<1 || height<1 || depth<1 || width>MAX_EDGE || height>MAX_EDGE || depth>MAX_EDGE || (long)width*height*depth>MAX_VOLUME || cells.size()>MAX_VOLUME)throw new IllegalArgumentException("Şema en fazla 32 blok kenarlı ve 8.192 hücrelik olabilir");
        this.width=width;this.height=height;this.depth=depth;this.cells=List.copyOf(cells);
        if(decorations.size()>128)throw new IllegalArgumentException("Şema en fazla 128 tablo / çerçeve içerebilir");this.decorations=List.copyOf(decorations);
        var index=new HashMap<BlockPos,Cell>();
        for(var cell:cells) {
            var p=cell.offset();
            if(p.getX()<0 || p.getY()<0 || p.getZ()<0 || p.getX()>=width || p.getY()>=height || p.getZ()>=depth || index.put(p,cell)!=null)throw new IllegalArgumentException("Geçersiz şema koordinatı");
            if(!supported(cell.state()))throw new IllegalArgumentException("Bu blok şemaya aktarılamıyor: "+cell.state().getBlock().getName().getString());
        }
        blockLookup=Map.copyOf(index);
        var work=new ArrayList<Unit>();var used=new HashSet<BlockPos>();var bill=new LinkedHashMap<Item,Integer>();
        for(var cell:cells) {
            if(used.contains(cell.offset()))continue;
            var s=cell.state();var block=s.getBlock();var group=new ArrayList<Cell>();group.add(cell);
            if(block instanceof DoorBlock || block instanceof DoublePlantBlock) {
                boolean upper=s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)==DoubleBlockHalf.UPPER;
                var lower=upper?index.get(cell.offset().below()):cell;
                var top=upper?cell:index.get(cell.offset().above());
                if(lower==null || top==null || !lower.state().is(block) || !top.state().is(block)
                    || lower.state().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)!=DoubleBlockHalf.LOWER || top.state().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)!=DoubleBlockHalf.UPPER)throw new IllegalArgumentException("Kapının / uzun bitkinin iki yarısını da seç");
                group.clear();group.add(lower);group.add(top);
            } else if(block instanceof BedBlock) {
                var foot=s.getValue(BedBlock.PART)==BedPart.FOOT?cell:index.get(cell.offset().relative(s.getValue(BedBlock.FACING).getOpposite()));
                var head=foot==null?null:index.get(foot.offset().relative(foot.state().getValue(BedBlock.FACING)));
                if(foot==null || head==null || !foot.state().is(block) || !head.state().is(block) || foot.state().getValue(BedBlock.PART)!=BedPart.FOOT || head.state().getValue(BedBlock.PART)!=BedPart.HEAD)throw new IllegalArgumentException("Yatağın iki yarısını da seç");
                group.clear();group.add(foot);group.add(head);
            }
            for(var member:group)if(!used.add(member.offset()))throw new IllegalArgumentException("Çakışan çok parçalı blok");
            Item item=block.asItem();int cost=block instanceof SlabBlock && s.getValue(SlabBlock.TYPE)==SlabType.DOUBLE?2:1;
            if(block instanceof FarmlandBlock || block instanceof PathBlock)item=Items.DIRT;
            if(block instanceof SnowLayerBlock || block instanceof CandleBlock || block instanceof SeaPickleBlock || block instanceof TurtleEggBlock || block instanceof FlowerBedBlock)
                for(var property:s.getProperties())if(java.util.Set.of("layers","candles","pickles","eggs","flower_amount").contains(property.getName()) && s.getValue(property) instanceof Integer amount)cost=amount;
            Map<Item,Integer> extra=Map.of();
            if(block instanceof FlowerPotBlock pot && pot.getPotted()!=Blocks.AIR){item=Items.FLOWER_POT;extra=Map.of(pot.getPotted().asItem(),1);}
            var unit=new Unit(List.copyOf(group),item,cost,extra,null);work.add(unit);unit.ingredients().forEach((i,n)->bill.merge(i,n,Integer::sum));
        }
        for(var decoration:decorations){var p=decoration.offset();if(p.getX()<0 || p.getY()<0 || p.getZ()<0 || p.getX()>=width || p.getY()>=height || p.getZ()>=depth)throw new IllegalArgumentException("Tablo / çerçeve seçili alanın dışında");
            var unit=new Unit(List.of(new Cell(p,Blocks.AIR.defaultBlockState())),decoration.item(),1,decoration.display()==Items.AIR?Map.of():Map.of(decoration.display(),1),decoration);work.add(unit);unit.ingredients().forEach((i,n)->bill.merge(i,n,Integer::sum));}
        // Foundations first; thin attachments after the solid structure. Retrying
        // unsupported cells later also handles stairs/rails and neighboring supports.
        work.sort(Comparator.<Unit>comparingInt(u->u.cells().get(0).state().getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,BlockPos.ZERO).isEmpty()?1:0)
            .thenComparingInt(u->u.cells().get(0).offset().getY())
            .thenComparingInt(u->u.cells().get(0).offset().getZ()).thenComparingInt(u->{var p=u.cells().get(0).offset();return ((p.getY()*depth+p.getZ())&1)==0?p.getX():-p.getX();}));
        units=List.copyOf(work);materials=Collections.unmodifiableMap(bill);
    }
    static BlockState snapshot(BlockState state) {
        // A layout records construction, never free stored resources or an occupant.
        if(state.getBlock() instanceof LayeredCauldronBlock || state.getBlock() instanceof LavaCauldronBlock)return Blocks.CAULDRON.defaultBlockState();
        for(var property:java.util.List.of(BeehiveBlock.HONEY_LEVEL,BlockStateProperties.LEVEL_COMPOSTER,RespawnAnchorBlock.CHARGE))if(state.hasProperty(property))state=state.setValue(property,0);
        if(state.hasProperty(BlockStateProperties.OCCUPIED))state=state.setValue(BlockStateProperties.OCCUPIED,false);
        return state;
    }
    static boolean supported(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty() && (state.getBlock().asItem() instanceof BlockItem || state.getBlock() instanceof FarmlandBlock || state.getBlock() instanceof PathBlock || state.getBlock() instanceof FlowerPotBlock pot && pot.getPotted().asItem()!=Items.AIR)
            && !(state.getBlock() instanceof PistonHeadBlock)
            && !(state.getBlock() instanceof MovingPistonBlock);
    }
    static BlueprintData capture(ServerLevel level,BlockPos first,BlockPos second) {
        var min=new BlockPos(Math.min(first.getX(),second.getX()),Math.min(first.getY(),second.getY()),Math.min(first.getZ(),second.getZ()));
        long lx=Math.abs((long)first.getX()-second.getX())+1,ly=Math.abs((long)first.getY()-second.getY())+1,lz=Math.abs((long)first.getZ()-second.getZ())+1;
        if(lx>MAX_EDGE || ly>MAX_EDGE || lz>MAX_EDGE || lx*ly*lz>MAX_VOLUME)throw new IllegalArgumentException("Şema sınırı: kenar 32, toplam 8.192 hücre");
        int sx=(int)lx,sy=(int)ly,sz=(int)lz;
        var cells=new ArrayList<Cell>();
        for(var pos:BlockPos.betweenClosed(min,min.offset(sx-1,sy-1,sz-1))) {
            if(!level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || level.isOutsideBuildHeight(pos))throw new IllegalArgumentException("Kaynak alan yüklü ve dünya sınırları içinde olmalı");
            var state=snapshot(level.getBlockState(pos));if(state.isAir())continue;
            cells.add(new Cell(pos.subtract(min),state));
        }
        if(cells.isEmpty())throw new IllegalArgumentException("Seçili alanda yapı yok");
        var decorations=new ArrayList<BlueprintDecoration>();
        for(var entity:level.getEntitiesOfClass(net.minecraft.world.entity.decoration.HangingEntity.class,new net.minecraft.world.phys.AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(min), net.minecraft.world.phys.Vec3.atLowerCornerOf(min.offset(sx,sy,sz)))))
            if(entity instanceof net.minecraft.world.entity.decoration.ItemFrame || entity instanceof net.minecraft.world.entity.decoration.painting.Painting)decorations.add(BlueprintDecoration.capture(entity,min));
        return new BlueprintData(sx,sy,sz,cells,decorations);
    }
    BlockPos rotatedSize(int turns) {return (turns&1)==0?new BlockPos(width,height,depth):new BlockPos(depth,height,width);}
    BlockPos rotate(BlockPos p,int turns) {
        return switch(Math.floorMod(turns,4)) {
            case 1 -> new BlockPos(depth-1-p.getZ(),p.getY(),p.getX());
            case 2 -> new BlockPos(width-1-p.getX(),p.getY(),depth-1-p.getZ());
            case 3 -> new BlockPos(p.getZ(),p.getY(),width-1-p.getX());
            default -> p;
        };
    }
    Cell transform(Cell cell,BlockPos origin,int turns) {
        var rotation=Rotation.values()[Math.floorMod(turns,4)];
        return new Cell(origin.offset(rotate(cell.offset(),turns)),cell.state().rotate(rotation));
    }
    CompoundTag save() {
        var tag=new CompoundTag();tag.putInt("Format",1);tag.putInt("Width",width);tag.putInt("Height",height);tag.putInt("Depth",depth);
        var palette=new LinkedHashMap<BlockState,Integer>();var entries=new int[cells.size()*4];int i=0;
        for(var cell:cells) {
            int id=palette.computeIfAbsent(cell.state(),key->palette.size());
            entries[i++]=cell.offset().getX();entries[i++]=cell.offset().getY();entries[i++]=cell.offset().getZ();entries[i++]=id;
        }
        if(palette.size()>MAX_PALETTE)throw new IllegalArgumentException("Şemada en fazla 512 farklı blok durumu olabilir");
        var states=new ListTag();palette.keySet().forEach(state->states.add(NbtUtils.writeBlockState(state)));tag.put("Palette",states);tag.putIntArray("Blocks",entries);
        var bill=new ListTag();materials.forEach((item,count)->{var row=new CompoundTag();row.putString("Item",BuiltInRegistries.ITEM.getKey(item).toString());row.putInt("Count",count);bill.add(row);});tag.put("Materials",bill);
        var hangings=new ListTag();decorations.forEach(d->hangings.add(d.save()));tag.put("Decorations",hangings);
        return tag;
    }
    static BlueprintData load(CompoundTag tag) {
        if(tag.getIntOr("Format", 0)!=1)throw new IllegalArgumentException("Şema boş veya sürümü tanınmıyor");
        var raw=tag.getListOrEmpty("Palette");var entries=tag.getIntArray("Blocks").orElseGet(() -> new int[0]);
        if(raw.isEmpty() || raw.size()>MAX_PALETTE || entries.length==0 || entries.length%4!=0 || entries.length>MAX_VOLUME*4)throw new IllegalArgumentException("Geçersiz şema boyutu");
        var palette=new ArrayList<BlockState>();for(int i=0;i<raw.size();i++)palette.add(snapshot(NbtUtils.readBlockState(BuiltInRegistries.BLOCK,raw.getCompoundOrEmpty(i))));
        var cells=new ArrayList<Cell>();for(int i=0;i<entries.length;i+=4) {int id=entries[i+3];if(id<0 || id>=palette.size())throw new IllegalArgumentException("Geçersiz şema paleti");cells.add(new Cell(new BlockPos(entries[i],entries[i+1],entries[i+2]),palette.get(id)));}
        var hangings=tag.getListOrEmpty("Decorations");if(hangings.size()>128)throw new IllegalArgumentException("Şema en fazla 128 tablo / çerçeve içerebilir");var decorations=new ArrayList<BlueprintDecoration>();for(int i=0;i<hangings.size();i++)decorations.add(BlueprintDecoration.load(hangings.getCompoundOrEmpty(i)));
        return new BlueprintData(tag.getIntOr("Width", 0),tag.getIntOr("Height", 0),tag.getIntOr("Depth", 0),cells,decorations);
    }
}

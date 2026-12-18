package com.mayk.sinek;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Place only recorded solids with real materials; air and source inventories never erase/copy anything. */
final class CopierWork {
    static boolean material(ItemStack stack,net.minecraft.world.item.Item item) {return stack.is(item) && ItemStack.isSameItemSameComponents(stack, new ItemStack(item));}
    static int count(net.minecraft.world.Container container,net.minecraft.world.item.Item item) {int n=0;for(int i=0;i<container.getContainerSize();i++)if(material(container.getItem(i),item))n+=container.getItem(i).getCount();return n;}
    private static boolean supplied(net.minecraft.world.Container container,BlueprintData.Unit unit) {return unit.ingredients().entrySet().stream().allMatch(e->count(container,e.getKey())>=e.getValue());}
    private static void consume(PetEntity pet,BlueprintData.Unit unit) {unit.ingredients().forEach((item,amount)->{int left=amount;for(int i=0;i<pet.inventory().getContainerSize() && left>0;i++){var stack=pet.inventory().getItem(i);if(material(stack,item)){int n=Math.min(left,stack.getCount());pet.inventory().removeItem(i,n);left-=n;}}});}
    private static int transfer(PetEntity pet,net.minecraft.world.Container chest,net.minecraft.world.item.Item item,int amount) {
        int moved=0;for(int i=0;i<chest.getContainerSize() && moved<amount;i++){var stack=chest.getItem(i);if(!material(stack,item))continue;int n=Math.min(amount-moved,stack.getCount());var rest=BuilderWork.insert(pet.inventory(),stack.copyWithCount(n));int take=n-rest.getCount();if(take>0){chest.removeItem(i,take);moved+=take;}}return moved;
    }
    static void fetch(PetEntity pet,net.minecraft.world.Container chest,BlueprintData.Unit unit) {
        pet.copier().lastStockCheck=pet.level().getGameTime();
        var needed=unit.ingredients();
        var pending=new LinkedHashMap<net.minecraft.world.item.Item,Integer>();var job=pet.copier();
        for(int i=0;i<job.blueprint.units.size();i++)if(!job.completed.get(i))job.blueprint.units.get(i).ingredients().forEach((item,n)->pending.merge(item,n,Integer::sum));
        // Keep only the outstanding bill. Return surplus and unrelated/NBT-bearing
        // cargo without discarding anything when the chest cannot accept it.
        var keep=new HashMap<>(pending);
        for(int i=0;i<pet.inventory().getContainerSize();i++){
            var stack=pet.inventory().getItem(i);if(stack.isEmpty())continue;
            int retained=material(stack,stack.getItem())?Math.min(stack.getCount(),keep.getOrDefault(stack.getItem(),0)):0;
            keep.computeIfPresent(stack.getItem(),(item,n)->Math.max(0,n-retained));
            int excess=stack.getCount()-retained;
            if(excess>0){var rest=BuilderWork.insert(chest,stack.copyWithCount(excess));pet.inventory().removeItem(i,excess-rest.getCount());}
        }
        // Guarantee this unit's components before filling the other slots. A full
        // mixed load may need to return a future material to make room for them.
        int slotsNeeded=0;
        for(var e:needed.entrySet())if(count(pet.inventory(),e.getKey())<e.getValue()){
            int gap=e.getValue()-count(pet.inventory(),e.getKey());
            for(int i=0;i<pet.inventory().getContainerSize();i++){var stack=pet.inventory().getItem(i);if(material(stack,e.getKey()))gap-=stack.getMaxStackSize()-stack.getCount();}
            if(gap>0)slotsNeeded+=(gap+new ItemStack(e.getKey()).getMaxStackSize()-1)/new ItemStack(e.getKey()).getMaxStackSize();
        }
        for(int i=pet.inventory().getContainerSize()-1;i>=0 && slotsNeeded>0;i--){
            var stack=pet.inventory().getItem(i);if(stack.isEmpty() || needed.containsKey(stack.getItem()))continue;
            int empty=0;for(int j=0;j<pet.inventory().getContainerSize();j++)if(pet.inventory().getItem(j).isEmpty())empty++;
            if(empty>=slotsNeeded)break;
            var rest=BuilderWork.insert(chest,stack.copy());pet.inventory().setItem(i,rest);
        }
        for(var e:needed.entrySet())transfer(pet,chest,e.getKey(),Math.max(0,e.getValue()-count(pet.inventory(),e.getKey())));
        // All 18 existing slots are available at every mastery. Respect each
        // item's stack size and the exact remaining requirement, never a small quota.
        for(var e:pending.entrySet())transfer(pet,chest,e.getKey(),Math.max(0,e.getValue()-count(pet.inventory(),e.getKey())));
    }
    static void tick(PetEntity pet,ServerLevel level) {
        var job=pet.copier();var s=pet.builder();
        if(job.blueprint==null || (!job.confirmed && !job.finished) || job.origin==null) {pet.status("Şema tak; gölgeyi konumlandırıp onayla");return;}
        var chest=pet.chest();if(chest==null) {pet.status("Kopyacıya alan asasıyla malzeme sandığı ata");return;}
        if(job.evacuating) {
            if(!PetFlightPath.readyToDeposit(pet,level,pet.chestPos())) {PetFlightPath.approachDeposit(pet,level,pet.chestPos());pet.status("Son çıkışı kapatmadan önce sandık tarafına çıkıyor");return;}
            job.evacuating=false;BuilderEscape.clear(pet);
        }
        if(job.completed.cardinality()==job.blueprint.units.size()) {
            job.finished=true;job.confirmed=false;
            if(!pet.inventory().isEmpty()) {
                if(!PetFlightPath.readyToDeposit(pet,level,pet.chestPos())) {PetFlightPath.approachDeposit(pet,level,pet.chestPos());pet.status("Artan malzemeleri sandığa götürüyor");return;}
                for(int i=0;i<pet.inventory().getContainerSize();i++) {var rest=BuilderWork.insert(chest,pet.inventory().getItem(i).copy());pet.inventory().setItem(i,rest);if(!rest.isEmpty()){pet.status("Sandık dolu; artan malzeme üzerinde");return;}}
            }
            s.done=true;BuilderWork.park(pet,level);return;
        }
        if(level.getGameTime()<job.retry) {BuilderWork.park(pet,level);return;}
        if(!job.siteCleared) {
            // Check the full selected volume, including the future house's empty
            // rooms, before fetching or spending any material. Stay at home meanwhile.
            int volume=pet.areaVolume();
            for(int checked=0;checked<256 && job.siteCursor<volume;checked++) {
                var cell=BuilderWork.cell(pet,job.siteCursor);
                if(!level.hasChunkAt(cell)) {pet.workTarget(cell);pet.status("Yapım alanının yüklenmesini sandıkta bekliyor");BuilderWork.park(pet,level);return;}
                if(!BuilderWork.replaceable(level,cell)) {
                    job.siteCursor=0;job.retry=level.getGameTime()+60;pet.workTarget(null);
                    BuilderWork.notify(pet,level,"copy_site","Yapım alanı dolu: "+cell.toShortString()+"; sandığın üstünde temizlenmesini bekliyor");BuilderWork.park(pet,level);return;
                }
                job.siteCursor++;
            }
            if(job.siteCursor<volume) {pet.status("Yapım alanının tamamını kontrol ediyor");BuilderWork.park(pet,level);return;}
            job.siteCleared=true;pet.workTarget(null);s.notice="";
        }
        int size=job.blueprint.units.size();
        for(int inspected=0;inspected<32;inspected++) {
            if(job.cursor>=size) {job.cursor=0;job.retry=level.getGameTime()+(pet.workLevel()>=3?10:60);pet.workTarget(null);return;}
            int index=job.cursor;
            if(job.completed.get(index)) {job.cursor++;continue;}
            var unit=job.blueprint.units.get(index);var cells=unit.cells().stream().map(c->job.blueprint.transform(c,job.origin,job.turns)).toList();var pos=cells.get(0).offset();pet.workTarget(pos);
            // Do not cover an unfinished floor with a bed, workstation or upper
            // structure. Its surface could become unreachable after furnishing.
            boolean foundationMissing=false;
            for(var local:unit.cells()){var below=job.blueprint.blockLookup.get(local.offset().below());if(below!=null && below.state().isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE,below.offset())){var expected=job.blueprint.transform(below,job.origin,job.turns);if(!level.getBlockState(expected.offset()).equals(expected.state())){foundationMissing=true;break;}}}
            if(foundationMissing){skip(pet);continue;}
            // Keep actual doorways open until interior fixtures are finished.
            // Hanging lights can then be installed after their roof supports exist.
            if(unit.cells().get(0).state().getBlock() instanceof net.minecraft.world.level.block.DoorBlock || unit.cells().get(0).state().getBlock() instanceof net.minecraft.world.level.block.FenceGateBlock) {
                boolean unfinished=false;
                for(int i=0;i<size;i++)if(!job.completed.get(i)){var block=job.blueprint.units.get(i).cells().get(0).state().getBlock();if(!(block instanceof net.minecraft.world.level.block.DoorBlock) && !(block instanceof net.minecraft.world.level.block.FenceGateBlock)){unfinished=true;break;}}
                if(unfinished){skip(pet);continue;}
            }
            if(cells.stream().anyMatch(c->!level.hasChunkAt(c.offset()))) {PetFlightPath.to(pet,level,pos,BuilderWork.PLACE_RANGE_SQUARED);return;}
            if(unit.decoration()!=null?unit.decoration().transform(job.blueprint,job.origin,job.turns).exists(level):cells.stream().allMatch(c->level.getBlockState(c.offset()).equals(c.state()))) {job.completed.set(index);job.cursor++;continue;}
            if(cells.stream().anyMatch(c->!level.getBlockState(c.offset()).equals(c.state()) && !BuilderWork.replaceable(level,c.offset()))) {
                BuilderWork.notify(pet,level,"copy_conflict","Yapıda engel var: "+pos.toShortString()+"; mevcut blok korunuyor");skip(pet);continue;
            }
            if(level.getGameTime()-job.lastStockCheck>=20 && PetFlightPath.chestReachableAt(pet,level,pet.position(),pet.chestPos(),9))fetch(pet,chest,unit);
            if(!supplied(pet.inventory(),unit)) {
                var missing=unit.ingredients().entrySet().stream().filter(e->count(chest,e.getKey())+count(pet.inventory(),e.getKey())<e.getValue()).findFirst();
                if(missing.isPresent()) {
                    BuilderWork.notify(pet,level,"copy_missing","Malzeme bitti: "+net.minecraft.network.chat.Component.translatable(missing.get().getKey().getDescriptionId()).getString());skip(pet);continue;
                }
                if(!PetFlightPath.chestReachableAt(pet,level,pet.position(),pet.chestPos(),9)) {PetFlightPath.approach(pet,level,pet.chestPos());pet.status("Şema malzemesi almaya gidiyor");return;}
                fetch(pet,chest,unit);
                if(!supplied(pet.inventory(),unit)) {pet.status("Malzeme taşımak için sandıkta / envanterde yer bekliyor");skip(pet);continue;}
            }
            AABB obstacle=new AABB(pos);for(var c:cells)obstacle=obstacle.minmax(new AABB(c.offset()));
            if(!BuilderWork.safeWorkingPosition(pet,level,pos) || obstacle.inflate(.35).intersects(pet.getBoundingBox())) {
                var stand=BuilderWork.workingStand(pet,level,pos,obstacle);
                if(stand!=null)PetFlightPath.to(pet,level,stand,.04);else PetFlightPath.to(pet,level,pos,BuilderWork.PLACE_RANGE_SQUARED);
                pet.status("Kopyayı yerleştirmek için güvenli konuma gidiyor");if(PetFlightPath.failed(pet))skip(pet);return;
            }
            if(level.getGameTime()<job.nextPlace)return;
            int escape=unit.decoration()==null?BuilderEscape.ready(pet,level,pos,obstacle):1;if(escape==0){pet.status("Yapım sonrası dönüş yolunu kontrol ediyor");return;}if(escape<0){job.evacuating=true;BuilderEscape.clear(pet);PetFlightPath.clear(pet);pet.status("Son çıkışı kapatmadan önce dışarı çıkacak");return;}
            PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
            if(place(pet,level,unit,cells)) {
                job.completed.set(index);job.placed+=cells.size();job.cursor++;s.placed=job.placed;s.remaining=size-job.completed.cardinality();
                BuilderWork.animatePlacement(pet,level,pos);pet.rewardWork("copy:"+unit.item(),cells.size());job.nextPlace=level.getGameTime()+s.interval(pet);s.notice="";pet.status("Şemayı inşa ediyor");
                // Learned legs are collision-checked while travelling. A new
                // building block must not erase every safe chest/food route.
                BuilderEscape.clear(pet);pet.workTarget(null);return;
            }
            pet.status("Destek / boşluk bekleyen yapı bloğu: "+pos.toShortString());skip(pet);
        }
    }
    private static void skip(PetEntity pet) {pet.copier().cursor++;pet.workTarget(null);BuilderEscape.clear(pet);PetFlightPath.clear(pet);}
    static boolean place(PetEntity pet,ServerLevel level,BlueprintData.Unit unit,List<BlueprintData.Cell> cells) {
        if(!supplied(pet.inventory(),unit))return false;
        if(unit.decoration()!=null){var job=pet.copier();if(job.blueprint==null || job.origin==null || !unit.decoration().transform(job.blueprint,job.origin,job.turns).place(level))return false;consume(pet,unit);return true;}
        for(var c:cells) {
            if(!level.getWorldBorder().isWithinBounds(c.offset()) || level.isOutsideBuildHeight(c.offset()) || !BlueprintData.supported(c.state())
                || !level.getBlockState(c.offset()).equals(c.state()) && !BuilderWork.replaceable(level,c.offset())
                || !level.isUnobstructed(c.state(),c.offset(),net.minecraft.world.phys.shapes.CollisionContext.empty())
                || c.state().getCollisionShape(level,c.offset()).toAabbs().stream().anyMatch(b->b.move(c.offset()).intersects(pet.getBoundingBox().inflate(.08))))return false;
        }
        var previous=new ArrayList<BlockState>();for(var c:cells)previous.add(level.getBlockState(c.offset()));
        // All halves are installed before support checks or neighbor notification.
        boolean okay=true;for(var c:cells)if(!level.getBlockState(c.offset()).equals(c.state()) && !level.setBlock(c.offset(),c.state(),2|16))okay=false;
        for(var c:cells)if(!c.state().canSurvive(level,c.offset()))okay=false;
        if(!okay) {for(int i=0;i<cells.size();i++)level.setBlock(cells.get(i).offset(),previous.get(i),2|16);return false;}
        consume(pet,unit);
        for(var c:cells)level.updateNeighborsAt(c.offset(),c.state().getBlock());
        var sound=cells.get(0).state().getSounds(level);
        var placeSound=sound.placeSound();
        if(placeSound.isPresent())
            level.playSound(null,cells.get(0).offset(),placeSound.get(),net.minecraft.sounds.SoundSource.BLOCKS,(sound.volume()+1F)/2F,sound.pitch()*.8F);
        return true;
    }
}

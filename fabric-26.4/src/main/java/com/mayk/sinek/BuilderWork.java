package com.mayk.sinek;

import com.mojang.authlib.GameProfile;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Bounded bottom-to-top construction. Native item placement owns survival, state and consumption. */
final class BuilderWork {
    static final double PLACE_RANGE_SQUARED=16;
    static double rangeSquared(PetEntity pet) {double range=pet.kind()==PetKind.COPIER?new double[]{4,4.5,5,6}[pet.workLevel()]:4;return range*range;}
    private static final WeakHashMap<PetEntity,ServerPlayer> HANDS=new WeakHashMap<>();
    static boolean replaceable(net.minecraft.world.level.Level level,BlockPos pos) {
        var state=level.getBlockState(pos);
        return level.getBlockEntity(pos)==null && state.getFluidState().isEmpty()
            && (state.isAir() || state.canBeReplaced() || state.is(net.minecraft.world.level.block.Blocks.SNOW)
                || state.is(net.minecraft.tags.BlockTags.FLOWERS) || state.is(net.minecraft.tags.BlockTags.SAPLINGS));
    }
    static boolean material(ItemStack item) {
        return item.getItem() instanceof BlockItem && !(item.getItem() instanceof net.minecraft.world.item.DoubleHighBlockItem)
            && !(((BlockItem) item.getItem()).getBlock() instanceof net.minecraft.world.level.block.BedBlock);
    }
    static InteractionResult select(PetEntity pet,net.minecraft.world.entity.player.Player player,ItemStack held) {
        if(!material(held)) {
            if(player instanceof ServerPlayer owner) WorkFeedback.error(owner,(held.getItem() instanceof BlockItem ? PetText.message("feedback.pet.kapi_yatak_ve_cok_parcali_bitkileri_elle") : PetText.message("feedback.pet.bu_esya_yerlestirilemez_bir_blok_sec")));
        } else if(player instanceof ServerPlayer owner) {
            var s=pet.builder();s.sample=held.copyWithCount(1);s.yaw=player.getYRot();s.selecting=false;s.started=s.done=false;s.cursor=s.placed=s.pending=0;
            s.notice="";pet.workTarget(null);PetFlightPath.clear(pet);pet.status("Blok seçildi; menüden inşaatı başlat");
            WorkFeedback.success(owner,PetText.message("feedback.pet.secilen_blok_ornek_tuketilmedi_malzemeleri_petin_sandigina", held.getHoverName()));
        }
        return InteractionResult.SUCCESS;
    }
    static boolean start(PetEntity pet) {
        var s=pet.builder();
        if(pet.areaVolume()==0 || pet.chestPos()==null || !material(s.sample) || s.selecting) {pet.status("Alan asasıyla sandık, inşaatçı asasıyla alan ata; bir blok seç");return false;}
        s.started=true;s.done=false;s.cursor=0;s.placed=0;s.pending=0;s.remaining=0;
        for(int i=0;i<pet.areaVolume();i++){var pos=cell(pet,i);if(!pet.level().hasChunkAt(pos) || replaceable(pet.level(),pos))s.remaining++;}
        s.retryAt=s.nextPlace=0;s.notice="";pet.workTarget(null);BuilderEscape.clear(pet);PetFlightPath.clear(pet);pet.setFollowing(false);pet.setWorkEnabled(true);return true;
    }
    static void change(PetEntity pet) {var s=pet.builder();s.selecting=true;s.started=false;s.done=false;pet.workTarget(null);PetFlightPath.clear(pet);pet.status("Elindeki blokla pete tıkla; örnek tüketilmez");}
    static void toggleFollow(PetEntity pet) {
        pet.setFollowing(!pet.follows());
        if(pet.follows())pet.setWorkEnabled(false);
        PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
        pet.status(pet.follows()?"Sahibini takip ediyor; inşaat duraklatıldı":"Takip kapalı; inşaat için Devam et");
    }
    static void notify(PetEntity pet,ServerLevel level,String key,String text) {
        pet.status(text);var s=pet.builder();if(s.notice.equals(key)) return;
        var owner=level.getServer().getPlayerList().getPlayer(pet.getOwnerUUID());
        if(owner!=null) {WorkFeedback.pending(owner,net.minecraft.network.chat.Component.literal(pet.getName().getString()+": ").append(PetText.text(text)));s.notice=key;}
    }
    static BlockPos cell(PetEntity pet,int index) {
        var a=pet.cornerOne();var b=pet.cornerTwo();int sx=Math.abs(a.getX()-b.getX())+1,sz=Math.abs(a.getZ()-b.getZ())+1;
        int layer=index/(sx*sz),row=index/sx%sz,x=index%sx;
        // Adjacent rows and layers meet at their ends instead of flying back across the whole area.
        if(((layer*sz+row)&1)!=0)x=sx-1-x;
        if((layer&1)!=0)row=sz-1-row;
        return new BlockPos(Math.min(a.getX(),b.getX())+x,Math.min(a.getY(),b.getY())+layer,Math.min(a.getZ(),b.getZ())+row);
    }
    static int carried(PetEntity pet) {int count=0;for(int i=0;i<pet.inventory().getContainerSize();i++) if(ItemStack.isSameItemSameComponents(pet.inventory().getItem(i),pet.builder().sample)) count+=pet.inventory().getItem(i).getCount();return count;}
    static boolean foreignCargo(PetEntity pet) {for(int i=0;i<pet.inventory().getContainerSize();i++) {var item=pet.inventory().getItem(i);if(!item.isEmpty() && !ItemStack.isSameItemSameComponents(item,pet.builder().sample)) return true;}return false;}
    static void tick(PetEntity pet,ServerLevel level) {
        var s=pet.builder();
        if(pet.chestPos()==null || pet.areaVolume()==0) {pet.status("Alan asasıyla sandık; inşaatçı asasıyla iki köşe seç");return;}
        if(s.selecting || s.sample.isEmpty()) {pet.status("Yerleştirilecek blokla pete sağ tıkla");return;}
        if(!s.started) {pet.status("Hazır; menüden inşaatı başlat");return;}
        var chest=pet.chest();if(chest==null) {pet.status("Malzeme sandığı yüklü değil");return;}
        if(foreignCargo(pet) || s.done && !pet.inventory().isEmpty()) {
            if(!PetFlightPath.readyToDeposit(pet,level,pet.chestPos())) {PetFlightPath.approachDeposit(pet,level,pet.chestPos());pet.status("Artan malzemeyi sandığa götürüyor");return;}
            for(int i=0;i<pet.inventory().getContainerSize();i++) {
                var item=pet.inventory().getItem(i);if(item.isEmpty() || !s.done && ItemStack.isSameItemSameComponents(item,s.sample))continue;
                var rest=insert(chest,item.copy());pet.inventory().setItem(i,rest);
                if(!rest.isEmpty()) {notify(pet,level,"chest_full","Malzeme sandığı dolu; artan malzeme üzerinde tutuluyor");return;}
            }
        }
        if(s.done) {park(pet,level);return;}
        if(level.getGameTime()<s.retryAt) {park(pet,level);return;}
        // Find work before fetching materials, so an already completed area needs none.
        if(pet.workTarget()==null) {
            int inspected=0,volume=pet.areaVolume();
            while(s.cursor<volume && inspected++<64) {
                var pos=cell(pet,s.cursor++);
                if(!level.hasChunkAt(pos)) {s.cursor--;pet.workTarget(pos);s.targetSince=level.getGameTime();return;}
                if(replaceable(level,pos)) {pet.workTarget(pos);s.targetSince=level.getGameTime();break;}
            }
            if(pet.workTarget()==null && s.cursor>=volume) {
                if(s.pending>0) {notify(pet,level,"blocked","Bazı hücrelere ulaşılamıyor / blok yerleştirilemiyor; yeniden deneyecek");s.cursor=s.pending=0;s.retryAt=level.getGameTime()+100;park(pet,level);return;}
                s.done=true;s.remaining=0;notify(pet,level,"done","İnşaat tamamlandı; kendi sandığının üstüne dönüyor");return;
            }
            if(pet.workTarget()==null)return;
        }
        if(carried(pet)==0) {
            if(!PetFlightPath.chestReachableAt(pet,level,pet.position(),pet.chestPos(),9)) {pet.status("Malzeme almaya gidiyor");PetFlightPath.approach(pet,level,pet.chestPos());return;}
            int room=s.capacity(pet);
            for(int i=0;i<chest.getContainerSize() && room>0;i++) {
                var source=chest.getItem(i);if(!ItemStack.isSameItemSameComponents(source,s.sample))continue;
                int n=Math.min(source.getCount(),room);var rest=insert(pet.inventory(),source.copyWithCount(n));int moved=n-rest.getCount();
                if(moved>0) {chest.removeItem(i,moved);room-=moved;}
            }
            if(carried(pet)==0) {notify(pet,level,"empty","Malzeme bitti: "+s.sample.getHoverName().getString());park(pet,level);return;}
            s.notice="";s.targetSince=level.getGameTime();
        }
        var pos=pet.workTarget();
        if(!level.hasChunkAt(pos)) {PetFlightPath.to(pet,level,pos,PLACE_RANGE_SQUARED);return;}
        if(!replaceable(level,pos)) {s.remaining=Math.max(0,s.remaining-1);pet.workTarget(null);return;}
        if(!safeWorkingPosition(pet,level,pos)) {
            var stand=workingStand(pet,level,pos);
            pet.status("İnşaat için güvenli uçuş konumuna gidiyor");
            if(stand!=null)PetFlightPath.to(pet,level,stand,.04);
            else PetFlightPath.to(pet,level,pos,PLACE_RANGE_SQUARED);
            if(level.getGameTime()-s.targetSince>600 && PetFlightPath.failed(pet)) defer(pet);
            return;
        }
        if(level.getGameTime()<s.nextPlace)return;
        PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
        int escape=BuilderEscape.ready(pet,level,pos);
        if(escape==0) {pet.status("Yerleştirme sonrası sandık / yemek yolunu kontrol ediyor");return;}
        if(escape<0) {defer(pet);return;}
        if(place(pet,level,pos)) {animatePlacement(pet,level,pos);s.placed++;s.remaining=Math.max(0,s.remaining-1);pet.rewardWork("build:"+net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.sample.getItem()),1);s.notice="";s.nextPlace=level.getGameTime()+s.interval(pet);pet.workTarget(null);BuilderEscape.clear(pet);WorkerRoutes.invalidate(pet);PetFlightPath.clear(pet);pet.status("İnşa ediyor");}
        else defer(pet);
    }
    private static void defer(PetEntity pet) {pet.builder().pending++;pet.workTarget(null);BuilderEscape.clear(pet);PetFlightPath.clear(pet);}
    static boolean safeWorkingPosition(PetEntity pet,ServerLevel level,BlockPos block) {
        return !new net.minecraft.world.phys.AABB(block).inflate(.35).intersects(pet.getBoundingBox())
            && pet.position().distanceToSqr(Vec3.atCenterOf(block))>=2.25
            && PetFlightPath.targetReachableAt(pet,level,pet.position(),block,rangeSquared(pet));
    }
    static BlockPos workingStand(PetEntity pet,ServerLevel level,BlockPos block) {
        return workingStand(pet,level,block,new net.minecraft.world.phys.AABB(block));
    }
    static BlockPos workingStand(PetEntity pet,ServerLevel level,BlockPos block,net.minecraft.world.phys.AABB obstacle) {
        BlockPos best=null;double score=Double.POSITIVE_INFINITY;
        for(var candidate:BlockPos.betweenClosed(block.offset(-3,-1,-3),block.offset(3,3,3))) {
            var feet=PetFlightPath.anchor(pet,level,candidate);
            // Flight stops within 0.2 blocks of its goal. Reserve clearance for
            // that tolerance so arrival cannot be too close to place the block.
            if(feet==null || feet.distanceToSqr(Vec3.atCenterOf(block))<3.61
                || obstacle.inflate(.6).intersects(pet.getBoundingBox().move(feet.subtract(pet.position())))
                || !PetFlightPath.targetReachableAt(pet,level,feet,block,rangeSquared(pet)*.8))continue;
            double cost=pet.position().distanceToSqr(feet)+(pet.inArea(candidate)?4:0)+(feet.y<block.getY()+1?2:0);
            if(pet.kind()==PetKind.COPIER && !PetFlightPath.clearBetween(pet,level,pet.position(),feet))cost+=256;
            if(cost<score) {best=candidate.immutable();score=cost;}
        }
        return best;
    }
    static void animatePlacement(PetEntity pet,ServerLevel level,BlockPos block) {
        var direction=Vec3.atCenterOf(block).subtract(pet.position());
        float yaw=(float)(net.minecraft.util.Mth.atan2(direction.z,direction.x)*180/Math.PI)-90;
        pet.setYRot(yaw);pet.yBodyRot=yaw;pet.setYHeadRot(yaw);
        pet.getLookControl().setLookAt(block.getX()+.5,block.getY()+.5,block.getZ()+.5);
        pet.swing(InteractionHand.MAIN_HAND);
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK,level.getBlockState(block)),
            block.getX()+.5,block.getY()+1.03,block.getZ()+.5,4,.18,.05,.18,.025);
    }
    static boolean place(PetEntity pet,ServerLevel level,BlockPos pos) {
        var s=pet.builder();if(!replaceable(level,pos) || !material(s.sample))return false;
        int slot=-1;for(int i=0;i<pet.inventory().getContainerSize();i++) if(ItemStack.isSameItemSameComponents(pet.inventory().getItem(i),s.sample)) {slot=i;break;}
        if(slot<0)return false;
        var hand=HANDS.computeIfAbsent(pet,p->{
            var actor=new ServerPlayer(level.getServer(),level,new GameProfile(java.util.UUID.nameUUIDFromBytes(("sinek-builder:"+p.getUUID()).getBytes(java.nio.charset.StandardCharsets.UTF_8)),"SinekBuilder"), net.minecraft.server.level.ClientInformation.createDefault());
            actor.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND),actor, net.minecraft.server.network.CommonListenerCookie.createInitial(actor.getGameProfile(), false));
            return actor;
        });
        hand.snapTo(pet.getX(),pet.getY(),pet.getZ(),s.yaw,0);hand.setItemInHand(InteractionHand.MAIN_HAND,pet.inventory().getItem(slot).copyWithCount(1));
        var hit=new BlockHitResult(Vec3.atCenterOf(pos).add(0,-.49,0),Direction.UP,pos,false);
        // Keep the requested cell even for thick snow, whose vanilla click rule
        // otherwise shifts placement above it. Native BlockItem still owns placement.
        var context=new BlockPlaceContext(hand,InteractionHand.MAIN_HAND,hand.getMainHandItem(),hit) {
            @Override public BlockPos getClickedPos() {return pos;}
            @Override public boolean replacingClickedOnBlock() {return true;}
            @Override public boolean canPlace() {return replaceable(level,pos);}
        };
        var block=(BlockItem)s.sample.getItem();var state=block.getBlock().getStateForPlacement(context);
        if(state==null || !state.canSurvive(level,pos) || !level.isUnobstructed(state,pos,net.minecraft.world.phys.shapes.CollisionContext.empty()))return false;
        // Keep the air cell containing the worker and every occupied entity clear.
        if(state.getCollisionShape(level,pos).toAabbs().stream().anyMatch(a->a.move(pos).intersects(pet.getBoundingBox().inflate(.08))))return false;
        var result=block.place(context);
        if(!result.consumesAction() || level.getBlockState(pos).isAir())return false;
        pet.inventory().removeItem(slot,1);
        var remainder=hand.getMainHandItem();if(!remainder.isEmpty() && !ItemStack.isSameItemSameComponents(remainder,s.sample)) {var rest=insert(pet.inventory(),remainder.copy());if(!rest.isEmpty())pet.spawnAtLocation(rest);}
        hand.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);return true;
    }
    static ItemStack insert(Container container,ItemStack item) {
        for(int pass=0;pass<2;pass++) for(int i=0;i<container.getContainerSize() && !item.isEmpty();i++) {
            if(!container.canPlaceItem(i,item))continue;var target=container.getItem(i);
            if(pass==0 && !target.isEmpty() && ItemStack.isSameItemSameComponents(target,item)) {int n=Math.min(item.getCount(),Math.min(target.getMaxStackSize(),container.getMaxStackSize())-target.getCount());if(n>0){target.grow(n);item.shrink(n);container.setChanged();}}
            if(pass==1 && target.isEmpty()) {int n=Math.min(item.getCount(),Math.min(item.getMaxStackSize(),container.getMaxStackSize()));container.setItem(i,item.copyWithCount(n));item.shrink(n);}
        }return item;
    }
    static void park(PetEntity pet,ServerLevel level) {
        var chest=pet.chestPos();if(chest==null)return;
        BlockPos goal=chest.above();
        if(!PetFlightPath.free(pet,level,goal)) {
            goal=null;for(var offset:new BlockPos[]{chest.above(2),chest.above().east(),chest.above().west(),chest.above().north(),chest.above().south()}) if(PetFlightPath.free(pet,level,offset)){goal=offset;break;}
        }
        if(goal==null) {pet.status("Sandığın üstü kapalı; güvenli bekleme yeri aç");return;}
        var feet=PetFlightPath.anchor(pet,level,goal);
        if(feet!=null && pet.position().distanceToSqr(feet)>.04) PetFlightPath.to(pet,level,goal,.04);
        else {PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(Vec3.ZERO);pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);if(pet.builder().done)pet.status("İnşaat tamam; kendi sandığının üstünde bekliyor");}
    }
}

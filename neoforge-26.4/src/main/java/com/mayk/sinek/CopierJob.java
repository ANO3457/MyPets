package com.mayk.sinek;

import java.util.BitSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;

/** One installed physical sheet, one persistent construction job. Transform is locked on confirmation. */
final class CopierJob {
    ItemStack sheet=ItemStack.EMPTY;
    BlueprintData blueprint;
    BlockPos origin;
    int turns,cursor,placed;
    boolean confirmed,siteCleared,finished;
    int siteCursor;
    boolean evacuating;
    BitSet completed=new BitSet();
    long nextPlace,retry,lastStockCheck=-20;
    InteractionResult attach(PetEntity pet,Player player,ItemStack held) {
        if(player instanceof ServerPlayer owner) {
            try {
                var data=BlueprintData.load(PetItemData.read(held).getCompoundOrEmpty("Blueprint"));
                boolean replaced=!sheet.isEmpty();var old=sheet.copy();
                blueprint=data;sheet=held.copyWithCount(1);held.shrink(1);
                edit(pet);CopySelection.cancel(owner);pet.setFollowing(false);
                if(!old.isEmpty() && !owner.getInventory().add(old))owner.drop(old,false,net.minecraft.util.Prediction.SERVER_ONLY);
                WorkFeedback.success(owner,(replaced ? PetText.message("feedback.pet.sema_degistirildi_eski_sema_iade_edildi_konum") : PetText.message("feedback.pet.sema_takildi_menuden_yapiyi_yerlestir_dugmesini_kullan")));
                PetPackets.open(owner,pet);
            } catch(IllegalArgumentException e) {WorkFeedback.error(owner,e.getMessage());}
        }
        return InteractionResult.SUCCESS;
    }
    boolean confirm(PetEntity pet,ServerPlayer owner) {
        if(confirmed)return true;
        if(finished){WorkFeedback.error(owner,PetText.message("feedback.pet.yeni_yapim_icin_once_yeni_konum_sec"));return false;}
        if(blueprint==null || origin==null || pet.chestPos()==null) {WorkFeedback.error(owner,PetText.message("feedback.pet.sema_baslangic_konumu_ve_malzeme_sandigi_gerekli"));return false;}
        var size=blueprint.rotatedSize(turns);var end=origin.offset(size.getX()-1,size.getY()-1,size.getZ()-1);var level=owner.level();
        if(owner.distanceToSqr(origin.getX()+.5,origin.getY()+.5,origin.getZ()+.5)>256*256 || !level.getWorldBorder().isWithinBounds(origin) || !level.getWorldBorder().isWithinBounds(end) || level.isOutsideBuildHeight(origin) || level.isOutsideBuildHeight(end)) {WorkFeedback.error(owner,PetText.message("feedback.pet.yapi_dunya_sinirlari_icinde_ve_sana_256"));return false;}
        pet.setArea(origin,end);pet.builder().started=true;pet.builder().done=false;confirmed=true;siteCleared=false;siteCursor=cursor=0;nextPlace=retry=0;
        pet.workTarget(null);pet.setFollowing(false);pet.setWorkEnabled(true);pet.status("Şema onaylandı; malzemelerle inşa ediyor");return true;
    }
    void locate(PetEntity pet,ServerPlayer owner,BlockPos pos) {
        if(confirmed) {WorkFeedback.error(owner,PetText.message("feedback.pet.konumu_degistirmek_icin_once_yerlesimi_duzenle_dugmesini"));return;}
        if(blueprint==null || owner.level().isOutsideBuildHeight(pos) || !owner.level().getWorldBorder().isWithinBounds(pos))return;
        if(finished)edit(pet);
        origin=pos.immutable();PetPackets.open(owner,pet);
    }
    void edit(PetEntity pet) {
        pet.setWorkEnabled(false);confirmed=siteCleared=evacuating=finished=false;siteCursor=cursor=placed=0;retry=nextPlace=0;lastStockCheck=-20;completed.clear();
        pet.builder().started=pet.builder().done=false;pet.workTarget(null);PetFlightPath.clear(pet);BuilderEscape.clear(pet);
    }
    void cancel(PetEntity pet,ServerPlayer owner){edit(pet);origin=null;CopySelection.cancel(owner);pet.status("Yeni iş için hazır");}
    void rename(String name) {if(!sheet.isEmpty())sheet.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, (name.strip().isEmpty()?PetText.message("label.pet.yapi_semasi"):Component.literal(name.strip().substring(0,Math.min(40,name.strip().length())))));}
    void detach(PetEntity pet,ServerPlayer owner) {
        if(sheet.isEmpty())return;
        pet.setWorkEnabled(false);pet.workTarget(null);PetFlightPath.clear(pet);BuilderEscape.clear(pet);
        var returned=sheet.copy();if(!owner.getInventory().add(returned))owner.drop(returned,false,net.minecraft.util.Prediction.SERVER_ONLY);
        sheet=ItemStack.EMPTY;blueprint=null;cancel(pet,owner);pet.builder().resetArea();
    }
    CompoundTag save(net.minecraft.core.HolderLookup.Provider registries) {
        var tag=new CompoundTag();tag.put("Sheet",PetCompat.saveStack(registries,sheet));if(origin!=null)tag.put("Origin",PetPositions.write(origin));
        tag.putInt("Turns",turns);tag.putBoolean("Confirmed",confirmed);tag.putBoolean("Finished",finished);tag.putBoolean("SiteCleared",siteCleared);tag.putLongArray("Completed",completed.toLongArray());tag.putInt("Placed",placed);return tag;
    }
    void load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        sheet=PetCompat.parseStack(registries, tag.getCompoundOrEmpty("Sheet"));blueprint=null;origin=tag.contains("Origin")?PetPositions.read(tag.getCompoundOrEmpty("Origin")):null;
        try {if(!sheet.isEmpty())blueprint=BlueprintData.load(PetItemData.read(sheet).getCompoundOrEmpty("Blueprint"));}catch(IllegalArgumentException ignored) { }
        turns=Math.floorMod(tag.getIntOr("Turns", 0),4);confirmed=blueprint!=null && origin!=null && tag.getBooleanOr("Confirmed", false);
        completed=BitSet.valueOf(tag.getLongArray("Completed").orElseGet(() -> new long[0]));if(blueprint!=null && completed.length()>blueprint.units.size())completed.clear(blueprint.units.size(),completed.length());
        finished=blueprint!=null && completed.cardinality()==blueprint.units.size() && (confirmed || tag.getBooleanOr("Finished", false));if(finished)confirmed=false;
        siteCleared=confirmed && tag.getBooleanOr("SiteCleared", false);evacuating=false;siteCursor=0;placed=Math.max(0,tag.getIntOr("Placed", 0));cursor=0;nextPlace=retry=0;
    }
    void screen(PetEntity pet,CompoundTag tag,boolean full) {
        tag.putString("BlueprintName",sheet.isEmpty()?"Şema takılmadı":sheet.getHoverName().getString());tag.putBoolean("CopyConfirmed",confirmed);tag.putInt("CopyTurns",turns);
        tag.putBoolean("CopyFinished",finished);
        tag.putInt("CopyPlaced",placed);tag.putInt("CopyDone",completed.cardinality());tag.putInt("CopyUnits",blueprint==null?0:blueprint.units.size());
        if(origin!=null)tag.put("CopyOrigin",PetPositions.write(origin));
        if(blueprint!=null) {
            if(full)tag.put("CopyBlueprint",blueprint.save());
            var pending=new java.util.HashMap<net.minecraft.world.item.Item,Integer>();
            for(int i=0;i<blueprint.units.size();i++)if(!completed.get(i))blueprint.units.get(i).ingredients().forEach((item,n)->pending.merge(item,n,Integer::sum));
            var bill=new ListTag();
            blueprint.materials.forEach((item,total)-> {
                int need=pending.getOrDefault(item,0);
                var row=new CompoundTag();row.putString("Item",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString());row.putString("Name",net.minecraft.network.chat.Component.translatable(item.getDescriptionId()).getString());row.putInt("Total",total);row.putInt("Need",need);row.putInt("Carried",CopierWork.count(pet.inventory(),item));row.putInt("Chest",pet.chest()==null?0:CopierWork.count(pet.chest(),item));bill.add(row);
            });tag.put("CopyMaterials",bill);
        }
    }
}

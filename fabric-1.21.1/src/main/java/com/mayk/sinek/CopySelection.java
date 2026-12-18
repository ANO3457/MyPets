package com.mayk.sinek;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Per-player server transactions: capture never writes an arbitrary inventory paper. */
final class CopySelection {
    private record Mode(UUID pet,UUID wand,String dimension,boolean source,BlockPos first) { }
    private static final Map<UUID,Mode> modes=new HashMap<>();
    static final class Capture {
        final UUID token=UUID.randomUUID();final BlueprintData blueprint;
        final Map<UUID,ItemStack> offered=new HashMap<>();UUID overwrite;ItemStack before=ItemStack.EMPTY;
        Capture(BlueprintData data){blueprint=data;}
    }
    private static final Map<UUID,Capture> captures=new HashMap<>();
    static UUID sheetId(ItemStack sheet){var tag=PetItemData.read(sheet);if(!tag.hasUUID("SheetId")){tag.putUUID("SheetId",UUID.randomUUID());PetItemData.write(sheet,tag);}return tag.getUUID("SheetId");}
    static void cancel(ServerPlayer owner){modes.remove(owner.getUUID());captures.remove(owner.getUUID());}
    static Capture capture(ServerPlayer owner){return captures.get(owner.getUUID());}
    static ItemStack heldWand(ServerPlayer owner,UUID pet) {
        for(var wand:new ItemStack[]{owner.getMainHandItem(),owner.getOffhandItem()})if(wand.is(Sinek.COPY_WAND) && PetItemData.read(wand).hasUUID("CopyPet") && PetItemData.nullable(wand).getUUID("CopyPet").equals(pet))return wand;
        return ItemStack.EMPTY;
    }
    static boolean begin(ServerPlayer owner,PetEntity pet,boolean source) {
        var wand=heldWand(owner,pet.getUUID());
        if(wand.isEmpty()){WorkFeedback.error(owner,PetText.message("feedback.pet.bu_kopyaciya_bagli_asayi_elinde_tut"));return false;}
        if(!source && (pet.copier().blueprint==null || pet.copier().confirmed)){WorkFeedback.error(owner,PetText.message("feedback.pet.once_sema_tak_suren_yapimi_degistirmek_icin"));return false;}
        if(source && sheets(owner).isEmpty()){WorkFeedback.error(owner,PetText.message("feedback.pet.envanterinde_yapi_semasi_yok"));return false;}
        cancel(owner);modes.put(owner.getUUID(),new Mode(pet.getUUID(),sheetId(wand),owner.level().dimension().location().toString(),source,null));
        WorkFeedback.success(owner,(source ? PetText.message("feedback.pet.asayla_kaynak_yapinin_iki_kosesini_sec") : PetText.message("feedback.pet.bir_bloga_dokun_yalniz_sonraki_tiklama_golgeyi")));return true;
    }
    static boolean active(ServerPlayer owner,ItemStack wand) {
        var m=modes.get(owner.getUUID());return m!=null && PetItemData.has(wand) && PetItemData.nullable(wand).hasUUID("SheetId") && m.wand.equals(PetItemData.nullable(wand).getUUID("SheetId"));
    }
    static boolean click(ServerPlayer owner,ItemStack wand,BlockPos pos,Direction face) {
        if(!active(owner,wand))return false;
        var m=modes.get(owner.getUUID());var pet=PetRosterData.findLoaded(owner.server,m.pet);
        if(!m.dimension.equals(owner.level().dimension().location().toString()) || pet==null || !pet.ownedBy(owner) || pet.level()!=owner.level() || !PetItemData.read(wand).hasUUID("CopyPet") || !PetItemData.nullable(wand).getUUID("CopyPet").equals(m.pet)){cancel(owner);WorkFeedback.error(owner,PetText.message("feedback.pet.secim_gecersiz_pet_menusunden_yeniden_baslat"));return true;}
        if(owner.distanceToSqr(pos.getX(),pos.getY(),pos.getZ())>256*256 || !owner.serverLevel().hasChunkAt(pos)){WorkFeedback.error(owner,PetText.message("feedback.pet.secilen_blok_yuklu_ve_yakin_olmali"));return true;}
        if(!m.source){modes.remove(owner.getUUID());pet.copier().locate(pet,owner,pos.relative(face));return true;}
        if(m.first==null){modes.put(owner.getUUID(),new Mode(m.pet,m.wand,m.dimension,true,pos.immutable()));WorkFeedback.success(owner,PetText.message("feedback.pet.i_lk_kose_secildi_ikinci_koseye_dokun"));return true;}
        try {var capture=new Capture(BlueprintData.capture(owner.serverLevel(),m.first,pos));modes.remove(owner.getUUID());captures.put(owner.getUUID(),capture);show(owner,capture);}
        catch(IllegalArgumentException ex){WorkFeedback.error(owner,ex.getMessage());}
        return true;
    }
    private static List<ItemStack> sheets(ServerPlayer owner) {
        var out=new ArrayList<ItemStack>();for(int i=0;i<owner.getInventory().getContainerSize();i++){var s=owner.getInventory().getItem(i);if(s.is(Sinek.BLUEPRINT))out.add(s);}return out;
    }
    static ItemStack find(ServerPlayer owner,UUID id){for(var s:sheets(owner))if(PetItemData.has(s) && PetItemData.nullable(s).hasUUID("SheetId") && PetItemData.nullable(s).getUUID("SheetId").equals(id))return s;return ItemStack.EMPTY;}
    static void show(ServerPlayer owner,Capture c) {
        c.offered.clear();var data=new CompoundTag();data.putUUID("Token",c.token);var rows=new ListTag();
        for(var sheet:sheets(owner)){var id=sheetId(sheet);if(c.offered.containsKey(id)){var replacement=UUID.randomUUID();PetItemData.edit(sheet, tagData -> tagData.putUUID("SheetId",replacement));id=replacement;}c.offered.put(id,sheet.copy());var row=new CompoundTag();row.putUUID("Id",id);row.putString("Name",sheet.getHoverName().getString());row.putBoolean("Filled",PetItemData.nullable(sheet).contains("Blueprint"));rows.add(row);}
        data.put("Sheets",rows);CopierPackets.send(owner,CopierPackets.CHOOSE,data);
    }
    static void choose(ServerPlayer owner,UUID token,UUID id,boolean confirmed) {
        var c=captures.get(owner.getUUID());if(c==null || !c.token.equals(token))return;
        var paper=find(owner,id);var offered=c.offered.get(id);
        if(paper.isEmpty() || offered==null || !ItemStack.matches(paper,offered)){c.overwrite=null;WorkFeedback.error(owner,PetText.message("feedback.pet.sema_degisti_veya_envanterden_cikti_yeniden_sec"));show(owner,c);return;}
        if(PetItemData.read(paper).contains("Blueprint")) {
            if(!confirmed){c.overwrite=id;c.before=paper.copy();var data=new CompoundTag();data.putUUID("Token",token);data.putUUID("Id",id);data.putString("Name",paper.getHoverName().getString());CopierPackets.send(owner,CopierPackets.OVERWRITE,data);return;}
            if(!id.equals(c.overwrite) || !ItemStack.matches(paper,c.before))return;
        }else if(confirmed)return;
        PetItemData.edit(paper, tagData -> tagData.put("Blueprint",c.blueprint.save()));PetItemData.edit(paper, tagData -> tagData.putUUID("SheetId",UUID.randomUUID()));
        if(!paper.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME))paper.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, PetText.message("text.pet.yeni_yapi_semasi"));
        captures.remove(owner.getUUID());WorkFeedback.success(owner,PetText.message("feedback.pet.yapi_sectigin_semaya_kaydedildi"));CopierPackets.send(owner,CopierPackets.SAVED,new CompoundTag());
    }
    static void decline(ServerPlayer owner,UUID token){var c=captures.get(owner.getUUID());if(c!=null && c.token.equals(token)){c.overwrite=null;show(owner,c);}}
    static void discard(ServerPlayer owner,UUID token){var c=captures.get(owner.getUUID());if(c!=null && c.token.equals(token))captures.remove(owner.getUUID());}
}

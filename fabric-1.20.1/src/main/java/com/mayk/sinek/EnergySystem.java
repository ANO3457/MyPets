package com.mayk.sinek;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.item.v1.FabricItemSettings;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import team.reborn.energy.api.EnergyStorage;

final class EnergySystem {
    static boolean isAe2Loaded() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("ae2");
    }

    static final EnergyStationBlock STATION=Registry.register(BuiltInRegistries.BLOCK,Sinek.id("jenerator_istasyonu"),new EnergyStationBlock(BlockBehaviour.Properties.copy(Blocks.IRON_BLOCK).strength(3F).noOcclusion().lightLevel(state->state.getValue(EnergyStationBlock.ACTIVE)?8:0)));
    static final Item STATION_ITEM=Registry.register(BuiltInRegistries.ITEM,Sinek.id("jenerator_istasyonu"),new BlockItem(STATION,new FabricItemSettings()));
    static final EnergyCableBlock CABLE=Registry.register(BuiltInRegistries.BLOCK,Sinek.id("pet_enerji_kablosu"),new EnergyCableBlock(BlockBehaviour.Properties.copy(Blocks.COPPER_BLOCK).strength(1F).noOcclusion()));
    static final Item CABLE_ITEM=Registry.register(BuiltInRegistries.ITEM,Sinek.id("pet_enerji_kablosu"),new BlockItem(CABLE,new FabricItemSettings()));
    static final BlockEntityType<EnergyStationBlockEntity> STATION_ENTITY=Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,Sinek.id("jenerator_istasyonu"),BlockEntityType.Builder.of(EnergyStationBlockEntity::new,STATION).build(null));
    static final MenuType<EnergyStationMenu> STATION_MENU=Registry.register(BuiltInRegistries.MENU,Sinek.id("enerji_istasyonu_menu"),new MenuType<>(EnergyStationMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    static final MenuType<EnergyUpgradeMenu> UPGRADE_MENU=Registry.register(BuiltInRegistries.MENU,Sinek.id("enerji_gelistirme_menu"),new MenuType<>(EnergyUpgradeMenu::new,net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
    private record Selection(UUID pet,String dimension,long expires) { }
    private static final Map<UUID,Selection> SELECTED=new HashMap<>();
    static void register() {
        EnergyParticles.register();
        EnergyStorage.SIDED.registerForBlockEntity((station,side)->station.source,STATION_ENTITY);
        EnergyStorage.SIDED.registerForBlocks((world,pos,state,entity,side)->EnergyCableNetwork.storage(world,pos),CABLE);
        ItemStorage.SIDED.registerForBlockEntity((station,side)->InventoryStorage.of(station,side),STATION_ENTITY);
        UseBlockCallback.EVENT.register((player,world,hand,hit)-> {
            if(hand!=InteractionHand.MAIN_HAND || !SELECTED.containsKey(player.getUUID())) return InteractionResult.PASS;
            if(!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
            Selection selection=SELECTED.remove(player.getUUID());
            if(selection.expires()<server.serverLevel().getGameTime() || !selection.dimension().equals(world.dimension().location().toString())) {WorkFeedback.error(server,PetText.message("feedback.pet.i_stasyon_seciminin_suresi_doldu_p_menusunden"));return InteractionResult.FAIL;}
            PetEntity pet=PetRosterData.findLoaded(server.server,selection.pet());
            BlockPos pos=hit.getBlockPos();
            if(pet==null || !pet.ownedBy(player) || pet.level()!=world || !world.hasChunkAt(pos)
                || player.distanceToSqr(pos.getCenter())>64 || pet.distanceToSqr(pos.getCenter())>256D*256
                || !(world.getBlockEntity(pos) instanceof EnergyStationBlockEntity station)) {WorkFeedback.error(server,PetText.message("feedback.pet.yakindaki_kendi_enerji_petin_icin_bir_jenerator"));return InteractionResult.FAIL;}
            if(bind(pet,station,server)) WorkFeedback.success(server,PetText.message("feedback.pet.i_stasyon_atandi_pet_calismaya_gidiyor"));
            else WorkFeedback.error(server,PetText.message("feedback.pet.i_stasyon_baska_bir_oyuncuya_veya_pete"));
            return InteractionResult.SUCCESS;
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->SELECTED.remove(handler.player.getUUID()));
    }
    static boolean bind(PetEntity pet,EnergyStationBlockEntity station,ServerPlayer owner) {
        if(pet.kind()!=PetKind.ENERGY || !pet.ownedBy(owner) || station.getLevel()!=pet.level() || !station.canBind(owner,pet)) return false;
        unbind(pet);station.owner=owner.getUUID();station.petId=pet.getUUID();station.petName=pet.getName().getString();
        pet.energy().station=station.getBlockPos().immutable();pet.energy().dimension=pet.level().dimension().location().toString();
        pet.setWorkEnabled(true);pet.getNavigation().stop();PetFlightPath.clear(pet);station.setChanged();PetWorkChunks.track(pet);return true;
    }
    static void unbind(PetEntity pet) {
        var state=pet.energy();
        if(state.here(pet) && pet.level().hasChunkAt(state.station) && pet.level().getBlockEntity(state.station) instanceof EnergyStationBlockEntity old && pet.getUUID().equals(old.petId)) {old.petId=null;old.petName="";old.setChanged();}
        state.station=null;state.dimension="";PetFlightPath.clear(pet);pet.getNavigation().stop();PetWorkChunks.forget(pet);
        pet.generatingEnergy(false);
    }
    static boolean action(ServerPlayer owner,UUID id,String action) {
        PetEntity pet=PetRosterData.findLoaded(owner.server,id);
        if(pet==null || !pet.ownedBy(owner) || pet.kind()!=PetKind.ENERGY || pet.level()!=owner.level()) {WorkFeedback.error(owner,PetText.message("feedback.pet.enerji_peti_ayni_boyutta_yuklu_olmali"));return false;}
        if(action.equals("assign")) {
            SELECTED.put(owner.getUUID(),new Selection(id,owner.level().dimension().location().toString(),owner.level().getGameTime()+1200));
            WorkFeedback.success(owner,PetText.message("feedback.pet.60_saniye_icinde_jenerator_istasyonuna_sag_tikla"));
        } else if(action.equals("unbind")) {unbind(pet);pet.status("İstasyon ataması kaldırıldı");}
        else if(action.equals("upgrades")) {
            if(owner.distanceToSqr(pet)>64D*64) {WorkFeedback.error(owner,PetText.message("feedback.pet.gelistirmek_icin_petin_64_blok_yakinina_gel"));return false;}
            owner.openMenu(new SimpleMenuProvider((menu,inventory,player)->new EnergyUpgradeMenu(menu,inventory,pet),PetText.message("text.pet.gelistirmeler", pet.getName())));
        } else return false;
        PetRosterData.get(owner.server).track(pet);return true;
    }
    static void tick(PetEntity pet,ServerLevel level) {
        if(!pet.energy().here(pet)) {pet.status("P menüsünden istasyon ata");return;}
        BlockPos pos=pet.energy().station;
        if(!level.hasChunkAt(pos)) {pet.status("İstasyon bölgesine gidiyor");PetFlightPath.approach(pet,level,pos);return;}
        if(!(level.getBlockEntity(pos) instanceof EnergyStationBlockEntity station) || !pet.getUUID().equals(station.petId)) {unbind(pet);pet.status("İstasyon kaldırılmış; yeniden ata");return;}
        if(pet.distanceToSqr(pos.getCenter())>6.25) {pet.status("İstasyona gidiyor");PetFlightPath.approach(pet,level,pos);}
        else {PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);pet.status(station.statusText());pet.getLookControl().setLookAt(pos.getX()+.5,pos.getY()+.8,pos.getZ()+.5,360,180);
            double dx=pos.getX()+.5-pet.getX(),dz=pos.getZ()+.5-pet.getZ();float yaw=(float)(Math.toDegrees(Math.atan2(dz,dx))-90);pet.setYRot(yaw);pet.setYBodyRot(yaw);pet.setYHeadRot(yaw);}
    }
}

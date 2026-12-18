package com.mayk.sinek;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.phys.BlockHitResult;

final class EnergySystem {
    static boolean isAe2Loaded() {
        return net.neoforged.fml.ModList.get().isLoaded("ae2");
    }

    static EnergyStationBlock STATION;
    static Item STATION_ITEM;
    static EnergyCableBlock CABLE;
    static Item CABLE_ITEM;
    static BlockEntityType<EnergyStationBlockEntity> STATION_ENTITY;
    static BlockEntityType<EnergyCableBlockEntity> CABLE_ENTITY;
    static MenuType<EnergyStationMenu> STATION_MENU;
    static MenuType<EnergyUpgradeMenu> UPGRADE_MENU;

    private record Selection(UUID pet, String dimension, long expires) { }
    private static final Map<UUID, Selection> SELECTED = new HashMap<>();

    static void register() { }

    static InteractionResult onUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || !SELECTED.containsKey(player.getUUID())) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
        Selection selection = SELECTED.remove(player.getUUID());
        if (selection.expires() < server.level().getGameTime() || !selection.dimension().equals(world.dimension().identifier().toString())) {
            WorkFeedback.error(server, PetText.message("feedback.pet.i_stasyon_seciminin_suresi_doldu_p_menusunden"));
            return InteractionResult.FAIL;
        }
        PetEntity pet = PetRosterData.findLoaded(server.level().getServer(), selection.pet());
        BlockPos pos = hit.getBlockPos();
        if (pet == null || !pet.ownedBy(player) || pet.level() != world || !world.hasChunkAt(pos)
            || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 64 || pet.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 256D * 256
            || !(world.getBlockEntity(pos) instanceof EnergyStationBlockEntity station)) {
            WorkFeedback.error(server, PetText.message("feedback.pet.yakindaki_kendi_enerji_petin_icin_bir_jenerator"));
            return InteractionResult.FAIL;
        }
        if (bind(pet, station, server)) WorkFeedback.success(server, PetText.message("feedback.pet.i_stasyon_atandi_pet_calismaya_gidiyor"));
        else WorkFeedback.error(server, PetText.message("feedback.pet.i_stasyon_baska_bir_oyuncuya_veya_pete"));
        return InteractionResult.SUCCESS;
    }

    static void onDisconnect(UUID playerId) {
        SELECTED.remove(playerId);
    }

    static boolean bind(PetEntity pet, EnergyStationBlockEntity station, ServerPlayer owner) {
        if (pet.kind() != PetKind.ENERGY || !pet.ownedBy(owner) || station.getLevel() != pet.level() || !station.canBind(owner, pet)) return false;
        unbind(pet);
        station.owner = owner.getUUID();
        station.petId = pet.getUUID();
        station.petName = pet.getName().getString();
        pet.energy().station = station.getBlockPos().immutable();
        pet.energy().dimension = pet.level().dimension().identifier().toString();
        pet.setWorkEnabled(true);
        pet.getNavigation().stop();
        PetFlightPath.clear(pet);
        station.setChanged();
        PetWorkChunks.track(pet);
        return true;
    }

    static void unbind(PetEntity pet) {
        var state = pet.energy();
        if (state.here(pet) && pet.level().hasChunkAt(state.station) && pet.level().getBlockEntity(state.station) instanceof EnergyStationBlockEntity old && pet.getUUID().equals(old.petId)) {
            old.petId = null;
            old.petName = "";
            old.setChanged();
        }
        state.station = null;
        state.dimension = "";
        PetFlightPath.clear(pet);
        pet.getNavigation().stop();
        PetWorkChunks.forget(pet);
        pet.generatingEnergy(false);
    }

    static boolean action(ServerPlayer owner, UUID id, String action) {
        PetEntity pet = PetRosterData.findLoaded(owner.level().getServer(), id);
        if (pet == null || !pet.ownedBy(owner) || pet.kind() != PetKind.ENERGY || pet.level() != owner.level()) {
            WorkFeedback.error(owner, PetText.message("feedback.pet.enerji_peti_ayni_boyutta_yuklu_olmali"));
            return false;
        }
        if (action.equals("assign")) {
            SELECTED.put(owner.getUUID(), new Selection(id, owner.level().dimension().identifier().toString(), owner.level().getGameTime() + 1200));
            WorkFeedback.success(owner, PetText.message("feedback.pet.60_saniye_icinde_jenerator_istasyonuna_sag_tikla"));
        } else if (action.equals("unbind")) {
            unbind(pet);
            pet.status("İstasyon ataması kaldırıldı");
        } else if (action.equals("upgrades")) {
            if (owner.distanceToSqr(pet) > 64D * 64) {
                WorkFeedback.error(owner, PetText.message("feedback.pet.gelistirmek_icin_petin_64_blok_yakinina_gel"));
                return false;
            }
            owner.openMenu(new SimpleMenuProvider((menu, inventory, player) -> new EnergyUpgradeMenu(menu, inventory, pet),
                PetText.message("text.pet.gelistirmeler", pet.getName())));
        } else return false;
        PetRosterData.get(owner.level().getServer()).track(pet);
        return true;
    }

    static void tick(PetEntity pet, ServerLevel level) {
        if (!pet.energy().here(pet)) { pet.status("P menüsünden istasyon ata"); return; }
        BlockPos pos = pet.energy().station;
        if (!level.hasChunkAt(pos)) { pet.status("İstasyon bölgesine gidiyor"); PetFlightPath.approach(pet, level, pos); return; }
        if (!(level.getBlockEntity(pos) instanceof EnergyStationBlockEntity station) || !pet.getUUID().equals(station.petId)) {
            unbind(pet);
            pet.status("İstasyon kaldırılmış; yeniden ata");
            return;
        }
        if (pet.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 6.25) {
            pet.status("İstasyona gidiyor");
            PetFlightPath.approach(pet, level, pos);
        } else {
            PetFlightPath.clear(pet);
            pet.getNavigation().stop();
            pet.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            pet.getMoveControl().setWantedPosition(pet.getX(), pet.getY(), pet.getZ(), 0);
            pet.status(station.statusText());
            pet.getLookControl().setLookAt(pos.getX() + .5, pos.getY() + .8, pos.getZ() + .5, 360, 180);
            double dx = pos.getX() + .5 - pet.getX(), dz = pos.getZ() + .5 - pet.getZ();
            float yaw = (float) (Math.toDegrees(Math.atan2(dz, dx)) - 90);
            pet.setYRot(yaw);
            pet.setYBodyRot(yaw);
            pet.setYHeadRot(yaw);
        }
    }
}

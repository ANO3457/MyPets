package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Blocks;

public class PetWandItem extends Item {
    public PetWandItem(Properties properties) { super(properties); }

    // Block use runs before Item.useOn: berries and chests otherwise steal corners.
    static InteractionResult interact(Player player,net.minecraft.world.level.Level level,
        net.minecraft.world.InteractionHand hand,net.minecraft.world.phys.BlockHitResult hit) {
        ItemStack wand=player.getItemInHand(hand);
        if(player.isSpectator() || !wand.is(Sinek.PET_WAND) || PetItemData.nullable(wand)==null || !PetItemData.nullable(wand).hasUUID("Pet")) return InteractionResult.PASS;
        return level.isClientSide?InteractionResult.SUCCESS:wand.useOn(new UseOnContext(player,hand,hit));
    }

    public static InteractionResult bind(PetEntity pet, Player player, ItemStack wand) {
        if (!pet.ownedBy(player)) return InteractionResult.PASS;
        if(pet.kind()==PetKind.ENERGY) {if(player instanceof ServerPlayer owner) WorkFeedback.error(owner,PetText.message("feedback.pet.enerji_petinin_istasyonunu_p_menusunden_ata"));return InteractionResult.sidedSuccess(pet.level().isClientSide);}
        if (pet.kind()==PetKind.LOADER) {
            if(player instanceof ServerPlayer owner) WorkFeedback.error(owner,PetText.message("feedback.pet.bolge_bekcisi_icin_bekci_asasini_kullan_sandik"));
            return InteractionResult.sidedSuccess(pet.level().isClientSide);
        }
        if (!pet.level().isClientSide) {
            CompoundTag tag = PetItemData.read(wand);
            tag.putUUID("Pet", pet.getUUID());
            tag.remove("FirstCorner");PetItemData.write(wand,tag);
            if (player instanceof ServerPlayer serverPlayer)
                WorkFeedback.success(serverPlayer, (pet.kind()==PetKind.COPIER ? PetText.message("feedback.pet.kopyaci_secildi_alan_asasiyla_egilerek_malzeme_sandigina") : (pet.kind()==PetKind.BUILDER ? PetText.message("feedback.pet.i_nsaatci_secildi_alan_asasiyla_egilerek_malzeme") : PetText.message("feedback.pet.alan_araci_petine_baglandi", pet.getName()))));
        }
        return InteractionResult.sidedSuccess(pet.level().isClientSide);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) return InteractionResult.PASS;
        Player player = context.getPlayer();
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.PASS;
        CompoundTag tag = PetItemData.nullable(context.getItemInHand());
        if (tag == null || !tag.hasUUID("Pet")) return InteractionResult.PASS;
        Entity entity = level.getEntity(tag.getUUID("Pet"));
        if (!(entity instanceof PetEntity pet) || !pet.ownedBy(player)) {
            WorkFeedback.error(serverPlayer, PetText.message("feedback.pet.bagli_pet_bu_dunyada_bulunamadi"));
            return InteractionResult.CONSUME;
        }
        if(pet.kind()==PetKind.LOADER) {WorkFeedback.error(serverPlayer,PetText.message("feedback.pet.bolge_bekcisi_icin_bekci_asasini_kullan"));return InteractionResult.CONSUME;}
        boolean builderWand=context.getItemInHand().is(Sinek.BUILDER_WAND);
        if(builderWand && pet.kind()!=PetKind.BUILDER) {WorkFeedback.error(serverPlayer,PetText.message("feedback.pet.i_nsaatciya_ozel_asayi_dogru_pete_bagla"));return InteractionResult.CONSUME;}
        if(pet.kind().constructor() && !builderWand && !player.isShiftKeyDown()) {
            WorkFeedback.error(serverPlayer,(pet.kind()==PetKind.COPIER ? PetText.message("feedback.pet.sandik_icin_alan_asasiyla_egilerek_tikla_yapi") : PetText.message("feedback.pet.sandik_icin_alan_asasiyla_egilerek_tikla_iki")));
            return InteractionResult.CONSUME;
        }
        BlockPos clicked = context.getClickedPos();
        if(pet.kind()==PetKind.ENERGY) {WorkFeedback.error(serverPlayer,PetText.message("feedback.pet.enerji_petinin_istasyonunu_p_menusunden_ata"));return InteractionResult.CONSUME;}
        if (player.isShiftKeyDown() && !builderWand) {
            var chosen=level.getBlockState(clicked);
            if(!ChestMastery.canAssign(level,clicked,pet.workLevel())) {WorkFeedback.error(serverPlayer,PetText.message("feedback.pet.sandigin_ustalik_kademesi_petten_yuksek_daha_usta"));return InteractionResult.CONSUME;}
            if (!chosen.is(Blocks.CHEST) && !(chosen.getBlock() instanceof WorkChestBlock)) {
                WorkFeedback.error(serverPlayer,PetText.message("feedback.pet.gorev_icin_yalniz_normal_minecraft_sandigi_atanabilir"));
                return InteractionResult.CONSUME;
            }
            ChestLifecycle.indexLoaded(level.getServer());
            BlockEntity blockEntity = level.getBlockEntity(clicked);
            if (!(blockEntity instanceof Container)) {
                WorkFeedback.error(serverPlayer, PetText.message("feedback.pet.bir_sandiga_egilerek_sag_tikla"));
                return InteractionResult.CONSUME;
            }
            if (pet.kind() == PetKind.ALCHEMIST && pet.ingredientSelection()) {
                if (ChestLifecycle.sameChest(level, clicked, pet.chestPos()) || !WorkChestAccess.mark(level, clicked,
                    player.getUUID(), ChestRole.ALCHEMIST)) {
                    WorkFeedback.error(serverPlayer, PetText.message("feedback.pet.simya_malzeme_sandigi_atanamadi_sandik_baska_meslege"));
                } else {
                    pet.setIngredientChest(clicked);
                    pet.ingredientSelection(false);
                    WorkFeedback.success(serverPlayer, PetText.message("feedback.pet.simya_malzeme_sandigi_atandi", clicked.toShortString()));
                }
                return InteractionResult.CONSUME;
            }
            if (pet.kind() == PetKind.ALCHEMIST && ChestLifecycle.sameChest(level, clicked, pet.ingredientPos())) {
                WorkFeedback.error(serverPlayer, PetText.message("feedback.pet.malzeme_ve_cikti_sandigi_farkli_olmali"));
                return InteractionResult.CONSUME;
            }
            boolean assigned = pet.kind() == PetKind.ALCHEMIST
                ? WorkChestAccess.reserveOutput(level, clicked, player.getUUID())
                : WorkChestAccess.mark(level, clicked, player.getUUID(), ChestRole.forPet(pet.kind()));
            if (!assigned) {
                WorkFeedback.error(serverPlayer, PetText.message("feedback.pet.sandik_atanamadi_baska_meslege_veya_oyuncuya_ait"));
                return InteractionResult.CONSUME;
            }
            pet.setChest(clicked);
            WorkFeedback.success(serverPlayer, PetText.message("feedback.pet.atandi", ((pet.kind() == PetKind.COURIER ? PetText.message("feedback.pet.ana_depo") : PetText.message("feedback.pet.gorev_sandigi"))), clicked.toShortString()));
            return InteractionResult.CONSUME;
        }
        if (!pet.kind().requiresWorkArea()) {
            tag.remove("FirstCorner");PetItemData.write(context.getItemInHand(), tag);
            WorkFeedback.error(serverPlayer, (pet.kind() == PetKind.COURIER ? PetText.message("feedback.pet.kargocunun_alani_yok_egilerek_ana_depo_sandigini") : PetText.message("feedback.pet.simyaciya_alan_gerekmez_egilerek_malzeme_ve_xp")));
            return InteractionResult.CONSUME;
        }
        if (pet.kind() == PetKind.FARMER && level.getBlockState(clicked).is(Blocks.FARMLAND)) {
            clicked = clicked.above();
        }
        if(tag.contains("FirstCorner") && (tag.getInt("FirstRevision")!=pet.areaRevision()
            || tag.contains("FirstDimension") && !tag.getString("FirstDimension").equals(level.dimension().location().toString()))) tag.remove("FirstCorner");
        // Stone mode: one click on the machine finds its real outputs. Two corners stay as the fallback.
        if (pet.stoneGenerator() && !tag.contains("FirstCorner")) {
            var outputs = StoneGeneratorWork.outputsNear(level, clicked, 3);
            if (!outputs.isEmpty()) {
                int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
                for (BlockPos pos : outputs) {
                    minX = Math.min(minX, pos.getX()); minY = Math.min(minY, pos.getY()); minZ = Math.min(minZ, pos.getZ());
                    maxX = Math.max(maxX, pos.getX()); maxY = Math.max(maxY, pos.getY()); maxZ = Math.max(maxZ, pos.getZ());
                }
                BlockPos low = new BlockPos(minX, minY, minZ), high = new BlockPos(maxX, maxY, maxZ);
                pet.setArea(low, high);
                PetRosterData.get(level.getServer()).track(pet);
                WorkFeedback.success(serverPlayer, PetText.message("feedback.pet.tas_cikisi_bulundu", outputs.size(), low.toShortString(), high.toShortString()));
                return InteractionResult.CONSUME;
            }
            WorkFeedback.pending(serverPlayer, PetText.message("feedback.pet.tas_cikisi_bulunamadi"));
        }
        if (!tag.contains("FirstCorner")) {
            tag.put("FirstCorner", PetPositions.write(clicked));
            tag.putInt("FirstRevision",pet.areaRevision());
            tag.putString("FirstDimension",level.dimension().location().toString());
            PetItemData.write(context.getItemInHand(), tag);
            WorkFeedback.pending(serverPlayer, PetText.message("feedback.pet.i_lk_kose", clicked.toShortString()));
            return InteractionResult.CONSUME;
        }
        BlockPos first = PetPositions.read(tag.getCompound("FirstCorner"));
        int sx = Math.abs(first.getX() - clicked.getX()) + 1;
        int sy = Math.abs(first.getY() - clicked.getY()) + 1;
        int sz = Math.abs(first.getZ() - clicked.getZ()) + 1;
        boolean tooLarge = pet.stoneGenerator()?sx>16 || sy>16 || sz>16 || sx*sy*sz>4096:pet.kind() == PetKind.MINER
            ? !PetJobRules.minerAreaFits(sx, sz)
            : sx > 128 || sy > 128 || sz > 128 || sx * sy * sz > 32768;
        if (tooLarge) {
            String limit = pet.stoneGenerator()?"Taş jeneratörü alanının her kenarı en fazla 16 blok olabilir.":pet.kind() == PetKind.MINER
                ? "Madenci alanının X ve Z kenarları en fazla " + PetJobRules.MINER_AREA_EDGE
                    + " blok olabilir; derinlik otomatik belirlenir."
                : "Kenar en fazla 128, alan hacmi en fazla 32.768 blok olabilir.";
            WorkFeedback.error(serverPlayer, PetText.message("feedback.pet.i_lk_kose_korundu", limit));
            return InteractionResult.CONSUME;
        }
        pet.setArea(first, clicked);
        tag.remove("FirstCorner");PetItemData.write(context.getItemInHand(), tag);
        PetRosterData.get(level.getServer()).track(pet);
        WorkFeedback.success(serverPlayer, PetText.message("feedback.pet.gorev_alani_secildi", pet.cornerOne().toShortString(), pet.cornerTwo().toShortString(), ((pet.kind() == PetKind.MINER
                && Math.min(pet.cornerOne().getY(), pet.cornerTwo().getY())
                    < Math.min(first.getY(), clicked.getY()) ? PetText.message("feedback.pet.derin_maden_katlarina_genisletildi") : net.minecraft.network.chat.Component.literal("")))));
        return InteractionResult.CONSUME;
    }
}

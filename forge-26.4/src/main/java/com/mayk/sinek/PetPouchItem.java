package com.mayk.sinek;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component;

public final class PetPouchItem extends Item {
    public PetPouchItem(Properties properties) {super(properties);}
    
    static UUID bagId(ItemStack stack) {
        CompoundTag tag=PetItemData.read(stack);
        if(!PetCompat.hasUUID(tag, "Bag")) {PetCompat.putUUID(tag, "Bag",UUID.randomUUID());PetItemData.write(stack,tag);}
        return PetCompat.getUUID(tag, "Bag");
    }
    static InteractionResult capture(PetEntity pet, Player player, ItemStack stack) {
        if(!(player instanceof ServerPlayer owner)) return InteractionResult.SUCCESS;
        if(pet.isTame() && !pet.ownedBy(owner)) {WorkFeedback.error(owner,PetText.message("feedback.pet.baska_oyuncunun_petini_keseye_alamazsin"));return InteractionResult.CONSUME;}
        if(!pet.isAlive() || pet.isPassenger() || pet.isVehicle()) {WorkFeedback.error(owner,PetText.message("feedback.pet.pet_su_an_keseye_alinamiyor"));return InteractionResult.CONSUME;}
        var ledger=PetPouchData.get(owner.level().getServer());
        UUID bag=bagId(stack);
        if(ledger.pets(bag).size()>=4) {WorkFeedback.error(owner,"Pet kesesi dolu: 4/4");return InteractionResult.CONSUME;}
        PetWork.cancelAnimations(pet);FoodSupply.cancel(pet);pet.getNavigation().stop();
        var output=net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING,pet.registryAccess());
        if(!pet.save(output)) return InteractionResult.CONSUME;
        CompoundTag entity=output.buildResult();
        entity.remove("Leash");
        CompoundTag row=new CompoundTag();row.put("Entity",entity);
        row.putString("Dimension",pet.level().dimension().identifier().toString());
        long now=pet.level().getGameTime();row.putLong("CapturedAt",now);
        row.putLong("MiningElapsed",pet.miningWorkStarted()<=0 ? 0 : Math.max(0,(pet.miningClockActive() ? now : pet.miningLastWorkTick())-pet.miningWorkStarted()));
        row.putLong("AlchemyDelay",Math.max(0,pet.alchemyNextTick()-now));
        row.putString("Name",PetText.petName(pet));row.putString("Kind",pet.kind().id);
        if(!ledger.add(bag,row)) {WorkFeedback.error(owner,PetText.message("feedback.pet.pet_zaten_kesede_kayitli"));return InteractionResult.CONSUME;}
        if(pet.isLeashed()) pet.dropLeash();
        pet.discard();
        syncSummary(stack,owner.level().getServer());
        WorkFeedback.success(owner,PetText.message("feedback.pet.keseye_alindi_4", PetText.text(row.getStringOr("Name", "")), ledger.pets(bag).size()));
        return InteractionResult.CONSUME;
    }
    static boolean release(ServerPlayer player, ItemStack stack, UUID id, BlockPos target) {
        if(!stack.is(Sinek.PET_POUCH)) return false;
        UUID bag=bagId(stack); var ledger=PetPouchData.get(player.level().getServer());
        CompoundTag row=ledger.pets(bag).stream().filter(p->PetCompat.getUUID(p.getCompoundOrEmpty("Entity"), "UUID").equals(id)).findFirst().orElse(null);
        if(row==null) {WorkFeedback.error(player,PetText.message("feedback.pet.secili_pet_artik_kesede_degil"));return false;}
        CompoundTag saved=row.getCompoundOrEmpty("Entity");
        if(PetCompat.hasUUID(saved, "Owner") && !PetCompat.getUUID(saved, "Owner").equals(player.getUUID())) {WorkFeedback.error(player,PetText.message("feedback.pet.bu_pet_baska_oyuncuya_ait"));return false;}
        if(PetRosterData.findLoaded(player.level().getServer(),id)!=null) {WorkFeedback.error(player,PetText.message("feedback.pet.bu_pet_zaten_dunyada"));return false;}
        ServerLevel level=player.level();
        if(!level.hasChunkAt(target) || player.distanceToSqr(target.getX()+.5,target.getY()+.5,target.getZ()+.5)>64) return false;
        Entity restored=EntityTypeLoader.load(saved,level);
        if(!(restored instanceof PetEntity pet)) {WorkFeedback.error(player,PetText.message("feedback.pet.pet_kaydi_yuklenemedi"));return false;}
        pet.setPos(target.getX()+.5,target.getY()+.15,target.getZ()+.5);pet.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        pet.setPersistenceRequired();
        if(!PetSpawning.safeBody(level,pet.getBoundingBox()) || !level.noCollision(pet,pet.getBoundingBox())) {
            WorkFeedback.error(player,PetText.message("feedback.pet.peti_cikarmak_icin_kuru_guvenli_bir_bosluk"));return false;
        }
        boolean reset=PetTransportRules.distant(saved,row.getStringOr("Dimension", ""),level.dimension().identifier().toString(),target);
        // Add first: a rejected entity insertion cannot consume the only stored copy or its links.
        if(!level.addFreshEntity(pet)) {WorkFeedback.error(player,PetText.message("feedback.pet.pet_bu_konuma_cikarilamadi"));return false;}
        if(reset) pet.clearTransportAssignments();
        else pet.resumeTransportTimers(row.getLongOr("CapturedAt", 0L),row.getLongOr("MiningElapsed", 0L),row.getLongOr("AlchemyDelay", 0L));
        ledger.remove(bag,id);
        if(pet.isTame()) PetRosterData.get(player.level().getServer()).track(pet);
        syncSummary(stack,player.level().getServer());PetItemData.edit(stack, tagData -> tagData.remove("SelectedPet"));
        WorkFeedback.success(player,PetText.message("feedback.pet.cikarildi", PetText.text(row.getStringOr("Name", "")), ((reset ? PetText.message("feedback.pet.uzak_konum_alan_ve_sandiklari_tekrar_ata") : net.minecraft.network.chat.Component.literal("")))));
        return true;
    }
    // Keep entity loading in one place and reject non-pet NBT from old/corrupt records.
    private static final class EntityTypeLoader {
        static Entity load(CompoundTag tag,ServerLevel level) {
            return net.minecraft.world.entity.EntityType.loadEntityRecursive(net.minecraft.world.level.storage.TagValueInput.create(
                net.minecraft.util.ProblemReporter.DISCARDING,level.registryAccess(),tag.copy()),level,net.minecraft.world.entity.EntitySpawnReason.LOAD,entity->entity);
        }
    }
    static void syncSummary(ItemStack stack,net.minecraft.server.MinecraftServer server) {
        var pets=PetPouchData.get(server).pets(bagId(stack));
        PetItemData.edit(stack, tagData -> tagData.putInt("Count",pets.size()));
    }
    @Override public void inventoryTick(ItemStack stack,ServerLevel server,Entity holder,net.minecraft.world.entity.EquipmentSlot slot) {
        if(holder.tickCount%40==0) syncSummary(stack,server.getServer());
    }
    @Override public InteractionResult use(Level level,Player player,InteractionHand hand) {
        if(player instanceof ServerPlayer owner) PetPouchPackets.open(owner,hand);
        return InteractionResult.SUCCESS;
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        if(context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if(context.getPlayer() instanceof ServerPlayer owner) {
            CompoundTag tag=PetItemData.read(context.getItemInHand());
            if(!PetCompat.hasUUID(tag, "SelectedPet")) PetPouchPackets.open(owner,context.getHand());
            else release(owner,context.getItemInHand(),PetCompat.getUUID(tag, "SelectedPet"),context.getClickedPos().relative(context.getClickedFace()));
        }
        return InteractionResult.CONSUME;
    }
    private void legacyTooltip(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(PetText.message("ui.pet.petler_sayac", PetItemData.has(stack)?PetItemData.nullable(stack).getIntOr("Count", 0):0));
        lines.add(PetText.message("text.pet.pete_sag_tik_icine_al_keseye_sag"));
        lines.add(PetText.message("text.pet.sectikten_sonra_bir_bloga_sag_tik_cikar"));
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                          java.util.function.Consumer<Component> builder, TooltipFlag flag) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        legacyTooltip(stack, context, lines, flag);
        lines.forEach(builder);
    }
}

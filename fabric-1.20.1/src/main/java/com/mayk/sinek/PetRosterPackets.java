package com.mayk.sinek;

import java.util.List;
import java.util.Comparator;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

public final class PetRosterPackets {
    public static final ResourceLocation REQUEST = Sinek.id("roster_request");
    public static final ResourceLocation OPEN = Sinek.id("roster_open");
    public static final ResourceLocation ACTION = Sinek.id("roster_action");
    public static final ResourceLocation HIGHLIGHTS = Sinek.id("pet_highlights");
    public static final ResourceLocation KEEPER_REGION = Sinek.id("keeper_region");

    private PetRosterPackets() { }

    static void sendKeeperRegion(ServerPlayer player,PetEntity pet) {
        if(pet.kind()!=PetKind.LOADER || !pet.ownedBy(player)) return;
        var data=new CompoundTag();data.putUUID("Id",pet.getUUID());data.putString("Dimension",pet.level().dimension().location().toString());
        data.putLongArray("KeeperChunks",pet.keeper().chunks.stream().mapToLong(Long::longValue).toArray());
        var buf=PacketByteBufs.create();buf.writeNbt(data);ServerPlayNetworking.send(player,KEEPER_REGION,buf);
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendHighlights(handler.player));
        ServerPlayNetworking.registerGlobalReceiver(REQUEST, (server, player, handler, buf, sender) ->
            server.execute(() -> open(player)));
        ServerPlayNetworking.registerGlobalReceiver(ACTION, (server, player, handler, buf, sender) -> {
            UUID id = buf.readUUID();
            String action = buf.readUtf(256);
            server.execute(() -> {
                PetRosterData roster = PetRosterData.get(server);
                if(action.startsWith("copier:")) {CopierPackets.roster(player,id,action.substring(7));return;}
                if(action.startsWith("stone:")) {
                    var pet=PetRosterData.findLoaded(server,id);
                    if(pet==null || pet.kind()!=PetKind.MINER || !pet.ownedBy(player) || pet.level()!=player.level()) {WorkFeedback.error(player,PetText.message("feedback.pet.madenci_ayni_boyutta_yuklu_olmali"));return;}
                    if(action.equals("stone:toggle") && !pet.generator().toggle(pet))WorkFeedback.error(player,PetText.message("feedback.pet.once_madencine_5_normal_altin_elma_yedir"));
                    if(action.equals("stone:reset_paths"))PetWork.resetMiningMemory(pet);
                    PetPackets.openGenerator(player,pet,action.equals("stone:refresh"));return;
                }
                if(action.equals("builder:call")) {
                    var result=roster.summonBuilder(player,id);
                    if(result.success())WorkFeedback.success(player,result.message());else if(result.queued())WorkFeedback.pending(player,result.message());else WorkFeedback.error(player,result.message());
                    open(player,result.message(),result.success(),result.queued());return;
                }
                if(action.startsWith("builder:")) {
                    var pet=PetRosterData.findLoaded(server,id);
                    if(pet!=null && pet.kind()==PetKind.BUILDER && pet.ownedBy(player) && pet.level()==player.level()) {
                        if(action.equals("builder:refresh")) PetPackets.refreshEnergy(player,pet);
                        else {if(action.equals("builder:start")) BuilderWork.start(pet);if(action.equals("builder:select")) BuilderWork.change(pet);if(action.equals("builder:pause"))pet.setWorkEnabled(false);if(action.equals("builder:resume")){pet.setFollowing(false);pet.setWorkEnabled(true);}if(action.equals("builder:follow"))BuilderWork.toggleFollow(pet);PetPackets.open(player,pet);}
                    } else WorkFeedback.error(player,PetText.message("feedback.pet.i_nsaatci_peti_ayni_boyutta_yuklu_olmali"));
                    return;
                }
                if(action.startsWith("energy:")) {
                    String command=action.substring(7);
                    if(command.equals("screen") || command.equals("screen_refresh")) {
                        var pet=PetRosterData.findLoaded(server,id);
                        if(pet!=null && pet.kind()==PetKind.ENERGY && pet.ownedBy(player) && pet.level()==player.level()) {if(command.equals("screen_refresh")) PetPackets.refreshEnergy(player,pet);else PetPackets.open(player,pet);}
                        else WorkFeedback.error(player,PetText.message("feedback.pet.enerji_peti_ayni_boyutta_yuklu_olmali"));
                    } else {
                        boolean done=EnergySystem.action(player,id,command);
                        if(done && command.equals("unbind")) {var pet=PetRosterData.findLoaded(server,id);if(pet!=null) PetPackets.open(player,pet);}
                    }
                    return;
                }
                if(action.equals("reset_area") || action.equals("reset_job")) {
                    var result=roster.resetAssignment(player,id,action.equals("reset_job"));
                    if(result.success()) WorkFeedback.success(player,result.message());
                    else if(result.queued()) WorkFeedback.pending(player,result.message());
                    else WorkFeedback.error(player,result.message());
                    open(player,result.message(),result.success(),result.queued());return;
                }
                if(action.equals("work_start") || action.equals("work_stop")) {
                    var result=roster.setWorkState(player,id,action.equals("work_start"));
                    if(result.success()) WorkFeedback.success(player,result.message());
                    else if(result.queued()) WorkFeedback.pending(player,result.message());
                    else WorkFeedback.error(player,result.message());
                    open(player,result.message(),result.success(),result.queued());return;
                }
                if (action.startsWith("minutes:")) {
                    PetRosterData.SettingResult result = roster.setMiningMinutes(player, id, action.substring(8));
                    if (result.success()) WorkFeedback.success(player, result.message());
                    else if (result.queued()) WorkFeedback.pending(player, result.message());
                    else WorkFeedback.error(player, result.message());
                    open(player, result.message(), result.success(), result.queued());
                    return;
                }
                if (action.equals("recall")) {
                    MinerRecall.Result result = roster.recall(player, id);
                    if (result.success()) WorkFeedback.success(player, result.message());
                    else if (result.queued()) WorkFeedback.pending(player, result.message());
                    else WorkFeedback.error(player, result.message());
                    open(player, result.message(), result.success(), result.queued());
                    return;
                }
                if (action.equals("highlight")) roster.toggleHighlight(player, id);
                else if(action.startsWith("wood:")) {
                    String[] setting=action.substring(5).split(":",2);roster.setWoodSetting(player,id,setting[0],setting.length==2?setting[1]:"");
                }
                else if(action.startsWith("caretaker:")) {String[] setting=action.substring(10).split(":",2);roster.setCaretakerSetting(player,id,setting[0],setting.length==2?setting[1]:"");}
                else if(action.startsWith("farmer:")) roster.setFarmerPriority(player,id,action.substring(7));
                else if (action.startsWith("material:")) roster.toggleMiningMaterial(player, id, action.substring(9));
                else if (action.startsWith("priority:")) roster.setMiningPriority(player,id,action.substring(9));
                else if (action.startsWith("source:")) {
                    try {
                        roster.toggleCourierSource(player, id, Long.parseLong(action.substring(7)));
                    } catch (NumberFormatException ignored) { }
                } else if (action.startsWith("basket:")) {
                    try { roster.toggleCourierBasket(player, id, Long.parseLong(action.substring(7))); }
                    catch (NumberFormatException ignored) { }
                } else roster.act(player, id, action);
                open(player);
            });
        });
    }

    private static void sendHighlights(ServerPlayer player) {
        PetRosterData roster = PetRosterData.get(player.server);
        CompoundTag data = new CompoundTag();
        ListTag pets = new ListTag();
        for (PetRosterData.Entry entry : roster.ownedBy(player.getUUID())) {
            if (!roster.isHighlighted(entry.id())) continue;
            CompoundTag row = new CompoundTag();
            row.putUUID("Id", entry.id());
            row.putBoolean("Highlighted", true);
            pets.add(row);
        }
        data.put("Pets", pets);
        FriendlyByteBuf packet = PacketByteBufs.create();
        packet.writeNbt(data);
        ServerPlayNetworking.send(player, HIGHLIGHTS, packet);
    }

    public static void open(ServerPlayer player) {
        open(player, "", true, false);
    }

    private static void open(ServerPlayer player, String feedback, boolean success, boolean queued) {
        PetRosterData.refreshLoaded(player.server);
        PetRosterData roster = PetRosterData.get(player.server);
        List<PetRosterData.Entry> pets = roster.ownedBy(player.getUUID());
        CompoundTag data = new CompoundTag();
        data.putString("PlayerDimension", player.serverLevel().dimension().location().toString());
        if (!feedback.isEmpty()) { data.putString("Feedback", feedback); data.putBoolean("FeedbackSuccess", success); }
        data.putBoolean("FeedbackPending", queued);
        ListTag rows = new ListTag();
        for (PetRosterData.Entry entry : pets) {
            CompoundTag row = new CompoundTag();
            row.putUUID("Id", entry.id());
            row.putString("Kind", entry.kind());
            row.putString("Name", entry.name());
            row.putString("Dimension", entry.dimension());
            row.putInt("X", entry.position().getX());
            row.putInt("Y", entry.position().getY());
            row.putInt("Z", entry.position().getZ());
            row.putBoolean("Dead",entry.dead());
            PetEntity loaded = entry.dead()?null:PetRosterData.findLoaded(player.server, entry.id());
            if(loaded!=null && loaded.kind()==PetKind.FARMER && loaded.level() instanceof net.minecraft.server.level.ServerLevel field) FarmerSettings.scan(loaded,field);
            if (loaded != null) roster.track(loaded);
            if(!entry.dead()) row.put("WorkArea",roster.workArea(entry.id()));
            row.putBoolean("Loaded", loaded != null);
            row.putBoolean("WorkEnabled",loaded==null?roster.workEnabled(entry.id()):loaded.workEnabled());
            row.putBoolean("Stored",PetPouchData.get(player.server).stored(entry.id()));
            row.putInt("Satiety",loaded==null ? -1 : loaded.satiety());
            row.putInt("WorkLevel",loaded==null ? -1 : loaded.workLevel());
            if(loaded!=null && loaded.kind()==PetKind.BUILDER) loaded.builder().screen(loaded,row);
            if(loaded!=null && loaded.kind()==PetKind.MINER) loaded.generator().screen(loaded,row);
            if(loaded!=null && loaded.kind()==PetKind.ENERGY) loaded.energy().screen(loaded,row);
            row.putBoolean("Highlighted", roster.isHighlighted(entry.id()));
            if(loaded!=null && loaded.kind()==PetKind.LOADER) {row.putInt("KeeperCapacity",loaded.keeper().capacity());row.putLongArray("KeeperChunks",loaded.keeper().chunks.stream().mapToLong(Long::longValue).toArray());}
            if (!entry.dead() && entry.kind().equals(PetKind.MINER.id)) {
                row.put("Materials", roster.miningMaterials(entry.id()));
                row.putString("Priority",roster.miningPriority(entry.id()));
                row.putInt("TripMinutes", loaded == null ? roster.miningMinutes(entry.id()) : loaded.miningTripMinutes());
                row.putInt("MiningMode", loaded == null ? -1 : loaded.miningTripMode());
                boolean activeClock = loaded != null && loaded.miningClockActive();
                row.putBoolean("ActiveClock", activeClock);
                if (loaded != null) {
                    row.putInt("ReturnSeconds", loaded.remainingMiningSeconds());
                }
            }
            if (entry.kind().equals(PetKind.WOODCUTTER.id)) {
                row.putInt("CarriedLogs", loaded == null ? -1 : carriedLogs(loaded));
                row.put("Wood",roster.woodSettings(entry.id()));
            }
            if (!entry.dead() && entry.kind().equals(PetKind.COURIER.id)) {
                row.put("Sources", roster.sourceRows(entry.id(), player.serverLevel(), loaded));
                row.put("Baskets", roster.basketRows(entry.id(), player.serverLevel()));
            }
            if(!entry.dead() && entry.kind().equals(PetKind.CARETAKER.id)) row.put("Caretaker",roster.caretakerSettings(entry.id()));
            if(!entry.dead() && entry.kind().equals(PetKind.FARMER.id)) row.put("Farmer",roster.farmerSettings(entry.id()));
            rows.add(row);
        }
        data.put("Pets", rows);
        FriendlyByteBuf packet = PacketByteBufs.create();
        packet.writeNbt(data);
        ServerPlayNetworking.send(player, OPEN, packet);
    }

    static int carriedLogs(PetEntity pet) {
        int logs = 0;
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            ItemStack stack = pet.inventory().getItem(i);
            if (stack.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock().defaultBlockState().is(BlockTags.LOGS)) logs += stack.getCount();
        }
        return logs;
    }
}

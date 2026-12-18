package com.mayk.sinek;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public final class PetPackets {
    public static final Identifier OPEN = Sinek.id("pet_open");
    public static final Identifier ACTION = Sinek.id("pet_action");
    public static final Identifier INVENTORY = Sinek.id("pet_inventory");

    private PetPackets() { }

    public static void register() {
        PetPayloads.receive(ACTION, (server, player, buf) -> {
            int entityId = buf.readVarInt();
            String action = buf.readUtf(32);
            String key = buf.readUtf(128);
            server.execute(() -> {
                Entity entity = player.level().getEntity(entityId);
                if (!(entity instanceof PetEntity pet) || !pet.ownedBy(player)
                    || player.distanceToSqr(pet) > 64.0D * 64.0D) return;
                if (action.equals("inventory") || action.equals("inventory_refresh")) {
                    openInventory(player, pet, action.equals("inventory"));
                    return;
                }
                if (action.equals("trip_minutes")) {
                    if (pet.kind() != PetKind.MINER) return;
                    int minutes = PetJobRules.parseMiningMinutes(key);
                    String message;
                    if (minutes < 0) {
                        message = "1–1440 arasında tam dakika gir";
                        WorkFeedback.error(player, message);
                    } else {
                        pet.setMiningTripMinutes(minutes);
                        message = "Çalışma süresi " + minutes + " dk olarak ayarlandı";
                        WorkFeedback.success(player, message);
                    }
                    open(player, pet, message, minutes > 0);
                    return;
                }
                if (action.equals("courier_basket") && pet.kind() == PetKind.COURIER) {
                    var roster = PetRosterData.get(server); roster.track(pet);
                    try { roster.toggleCourierBasket(player, pet.getUUID(), Long.parseLong(key)); } catch (NumberFormatException ignored) { }
                } else apply(pet, action, key);
                open(player, pet);
            });
        });
    }

    static void apply(PetEntity pet, String action, String key) {
        switch (action) {
            case "builder_start" -> {if(pet.kind()==PetKind.BUILDER) BuilderWork.start(pet);}
            case "builder_select" -> {if(pet.kind()==PetKind.BUILDER) BuilderWork.change(pet);}
            case "reset_area", "reset_job" -> pet.resetAssignment(action.equals("reset_job"));
            case "saplings" -> { if (pet.kind() == PetKind.WOODCUTTER && pet.workLevel() >= 1) pet.plantSaplings(!pet.plantSaplings()); }
            case "leaves" -> { if(pet.kind()==PetKind.WOODCUTTER && pet.workLevel()>=3) {pet.collectLeaves(!pet.collectLeaves());PetWork.cancelBreak(pet);} }
            case "eggs" -> CaretakerSettings.toggle(pet,action);
            case "sapling_type" -> {
                if(pet.kind()!=PetKind.WOODCUTTER || pet.workLevel()<1) return;
                WoodSaplings.scan(pet);String seed=WoodSaplings.resolve(key);
                if(seed==null || !pet.knownSaplings().contains(seed)) return;
                if(!pet.disabledSaplings().add(seed)) pet.disabledSaplings().remove(seed);
            }
            case "slaughter", "cook_meat", "looting" -> CaretakerSettings.toggle(pet,action);
            case "follow" -> pet.setFollowing(!pet.follows());
            case "work" -> pet.setWorkEnabled(!pet.workEnabled());
            case "crop" -> {
                if (pet.kind() != PetKind.FARMER) return;
                String[] crops = PetWork.crops();
                int index = 0;
                for (int i = 0; i < crops.length; i++) if (crops[i].equals(pet.crop())) index = i;
                pet.setCrop(crops[(index + 1) % crops.length]);
                PetWork.clearFarmerState(pet);
            }
            case "toggle" -> {
                if (!pet.discoveries().containsKey(key)) return;
                if (!pet.disabled().add(key)) pet.disabled().remove(key);
                if (pet.disabled().contains(key) && pet.priority().equals(key)) pet.setPriority("");
            }
            case "priority" -> {
                if(pet.kind()==PetKind.FARMER) {
                    var settings=FarmerSettings.snapshot(pet);
                    if(FarmerSettings.change(settings,key)) FarmerSettings.applyQueued(pet,settings);
                    return;
                }
                if (!pet.discoveries().containsKey(key)
                    || (pet.kind() != PetKind.MINER && pet.kind() != PetKind.WOODCUTTER)) return;
                pet.setPriority(pet.priority().equals(key) ? "" : key);
                if (!pet.priority().isEmpty()) pet.disabled().remove(key);
            }
            case "reset_paths" -> {
                if (pet.kind() != PetKind.MINER) return;
                PetWork.resetMiningMemory(pet);
            }
            case "source_mode" -> {
                if (pet.kind() == PetKind.ALCHEMIST) pet.ingredientSelection(!pet.ingredientSelection());
            }
            case "animal_limit" -> {
                CaretakerSettings.toggle(pet,action,key);
            }
            case "species_slaughter" -> CaretakerSettings.toggle(pet,action,key);
            case "courier_toggle" -> {
                if (pet.kind() != PetKind.COURIER || !(pet.level() instanceof net.minecraft.server.level.ServerLevel level)
                    || pet.getOwnerUUID() == null) return;
                long position;
                try { position = Long.parseLong(key); } catch (NumberFormatException ignored) { return; }
                if (pet.getOwner() instanceof ServerPlayer owner) {
                    PetRosterData roster = PetRosterData.get(level.getServer());
                    roster.track(pet);
                    roster.toggleCourierSource(owner, pet.getUUID(), position);
                }
            }
            case "courier_reserve" -> {
                if (pet.kind() != PetKind.COURIER || !(pet.level() instanceof net.minecraft.server.level.ServerLevel level)
                    || pet.getOwnerUUID() == null) return;
                long position;
                try { position = Long.parseLong(key); } catch (NumberFormatException ignored) { return; }
                boolean known = PetRosterData.get(level.getServer()).inventorySources(pet.getUUID(), level)
                    .stream().anyMatch(entry -> entry.contains(position));
                if (known) pet.cycleCourierReserve(position);
            }
            default -> { }
        }
    }

    public static void open(ServerPlayer player, PetEntity pet) {
        open(player, pet, "", true);
    }

    static void refreshEnergy(ServerPlayer player,PetEntity pet) {open(player,pet,"",true,true);}

    private static void open(ServerPlayer player, PetEntity pet, String feedback, boolean success) {
        open(player,pet,feedback,success,false);
    }
    private static void open(ServerPlayer player,PetEntity pet,String feedback,boolean success,boolean refresh) {
        open(player,pet,feedback,success,refresh,false);
    }
    static void openGenerator(ServerPlayer player,PetEntity pet,boolean refresh) {open(player,pet,"",true,refresh,true);}
    private static void open(ServerPlayer player,PetEntity pet,String feedback,boolean success,boolean refresh,boolean generatorScreen) {
        CompoundTag data = new CompoundTag();
        data.putBoolean("GeneratorScreen",generatorScreen);
        data.putBoolean("EnergyRefresh",refresh);
        data.putBoolean("BuilderRefresh",refresh);
        data.putString("Feedback", feedback);
        data.putBoolean("FeedbackSuccess", success);
        data.putInt("EntityId", pet.getId());
        PetCompat.putUUID(data, "Id",pet.getUUID());data.putString("Dimension",pet.level().dimension().identifier().toString());
        data.putString("Kind", pet.kind().id);
        data.putString("Name", PetText.petName(pet));
        data.putString("Kind",pet.kind().id);
        data.putString("Status", pet.status());
        data.putBoolean("Follow", pet.follows());
        data.putBoolean("FollowSuspended", pet.follows() && pet.workEnabled() && pet.hasWorkLocation());
        data.putBoolean("WorkEnabled", pet.workEnabled());
        data.putInt("Dopamine", pet.dopamine());
        data.putInt("Urge", pet.workUrge());
        data.putInt("Satiety",pet.satiety());
        data.putInt("WorkExperience", pet.workExperience());
        data.putInt("WorkLevel", pet.workLevel());
        if(pet.kind().constructor()) pet.builder().screen(pet,data);
        if(pet.kind()==PetKind.COPIER) pet.copier().screen(pet,data,!refresh);
        if(pet.kind()==PetKind.MINER) pet.generator().screen(pet,data);
        if(pet.kind()==PetKind.ENERGY) pet.energy().screen(pet,data);
        if(pet.kind()==PetKind.LOADER) {
            pet.keeper().screenData(data);
        }
        data.putBoolean("PlantSaplings", pet.plantSaplings());
        data.putBoolean("CollectLeaves",pet.collectLeaves());
        data.putBoolean("CollectEggs",pet.collectEggs());
        data.putBoolean("Slaughter", pet.slaughter());
        data.putBoolean("CookMeat", pet.cookMeat());
        data.putBoolean("UseLooting", pet.useLooting());
        data.putString("Crop", pet.crop());
        data.putString("Priority", pet.priority());
        data.putInt("BoneMeal", pet.boneMealObservations());
        data.putBoolean("IngredientSelection", pet.ingredientSelection());
        data.putInt("AlchemyPoints", pet.alchemyPoints());
        data.putInt("AlchemyHalfRemainder",pet.alchemyHalfRemainder());
        if (pet.ingredientPos() != null) data.putString("IngredientChest", pet.ingredientPos().toShortString());
        if (pet.foodBasketPos() != null) data.putString("FoodBasket", pet.foodBasketPos().toShortString());
        int foodSlots = 0;
        for (int i = 0; i < pet.foodInventory().getContainerSize(); i++)
            if (!pet.foodInventory().getItem(i).isEmpty()) foodSlots++;
        data.putInt("FoodSlots", foodSlots);
        if (pet.kind() == PetKind.CARETAKER) {
            var animals=CaretakerSettings.snapshot(pet);
            for(String species:CaretakerSettings.SPECIES) data.putInt("Count_"+species,animals.getIntOr("Count_"+species, 0));
            for (String species : List.of("cow", "sheep", "pig", "chicken"))
                data.putInt("Limit_" + species, pet.animalLimit(species));
            for(String species:CaretakerSettings.SPECIES) data.putBoolean("Slaughter_"+species,pet.speciesSlaughter(species));
        }
        if (pet.kind() == PetKind.COURIER && pet.getOwnerUUID() != null) {
            var roster = PetRosterData.get(player.level().getServer()); roster.track(pet);
            data.put("Sources", roster.sourceRows(pet.getUUID(), player.level(), pet));
            data.put("Baskets", roster.basketRows(pet.getUUID(), player.level()));
        }
        if (pet.kind() == PetKind.FARMER) {FarmerSettings.scan(pet,player.level());data.putBoolean("BoneMealAvailable", PetWork.hasBoneMeal(pet));}
        if (pet.cornerOne() != null && pet.cornerTwo() != null) {
            data.putString("Area", pet.cornerOne().toShortString() + " → " + pet.cornerTwo().toShortString());
        }
        if (pet.chestPos() != null) data.putString("Chest", pet.chestPos().toShortString());
        List<String> keys = new ArrayList<>(pet.discoveries().keySet());
        Collections.sort(keys);
        ListTag found = new ListTag();
        for (String key : keys) {
            CompoundTag row = new CompoundTag();
            row.putString("Key", key);
            row.putBoolean("Disabled", pet.disabled().contains(key));
            row.putBoolean("SaplingDisabled",pet.disabledSaplings().contains(key));
            row.putBoolean("CanPlant",WoodCompatibility.sapling(key)!=null);
            found.add(row);
        }
        data.put("Found", found);
        if(pet.kind()==PetKind.WOODCUTTER) {
            var wood=WoodSettings.snapshot(pet);data.put("Found",wood.getListOrEmpty("Found"));data.put("Saplings",wood.getListOrEmpty("Saplings"));
        }
        if (pet.kind() == PetKind.FARMER) data.putLong("Growth", pet.averageGrowth(pet.crop()));
        if (pet.kind() == PetKind.MINER) {
            data.putInt("Visited", pet.miningVisited().size());
            data.putInt("MiningMode", pet.miningTripMode());
            data.putInt("TripMinutes", pet.miningTripMinutes());
            data.putBoolean("ActiveClock", pet.miningClockActive());
            data.putInt("ReturnSeconds", pet.remainingMiningSeconds());
        }
        FriendlyByteBuf packet = FriendlyByteBufs.create();
        packet.writeNbt(data);
        PetPayloads.send(player, OPEN, packet);
    }

    private static void openInventory(ServerPlayer player, PetEntity pet, boolean open) {
        CompoundTag data = new CompoundTag();
        data.putInt("EntityId", pet.getId());
        data.putString("Name", PetText.petName(pet));
        data.putString("Kind",pet.kind().id);
        data.putBoolean("Open", open);
        data.put("Items", inventorySnapshot(pet.inventory(), pet.registryAccess()));
        data.put("FoodItems", inventorySnapshot(pet.foodInventory(), pet.registryAccess()));
        data.putInt("Satiety",pet.satiety());
        FriendlyByteBuf packet = FriendlyByteBufs.create();
        packet.writeNbt(data);
        PetPayloads.send(player, INVENTORY, packet);
    }

    private static ListTag inventorySnapshot(net.minecraft.world.Container inventory, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag items = new ListTag();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            CompoundTag row = PetCompat.saveStack(registries, stack, new CompoundTag());
            row.putInt("Slot", slot);
            items.add(row);
        }
        return items;
    }
}

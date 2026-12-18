package com.mayk.sinek;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;

/** Persistent last known pet locations, including pets in unloaded chunks. */
public final class PetRosterData extends SavedData {
    private static final String FILE_ID = "sinek_pet_roster";
    private final Map<UUID, Entry> entries = new HashMap<>();
    private record FoodLink(String dimension,BlockPos pos) { }
    private final Map<UUID,FoodLink> foodLinks=new HashMap<>();
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Set<UUID> highlighted = new HashSet<>();
    private final Map<UUID, Set<Long>> courierSources = new HashMap<>();
    private final Map<UUID, Map<Long, CourierSource>> extraSources = new HashMap<>();
    private final Map<UUID, Set<Long>> courierBaskets = new HashMap<>();
    private final Map<UUID, CompoundTag> miningSnapshots = new HashMap<>();
    private final Map<UUID, CompoundTag> woodSnapshots = new HashMap<>();
    private final Map<UUID, CompoundTag> caretakerSnapshots = new HashMap<>();
    private final Map<UUID, CompoundTag> farmerSnapshots = new HashMap<>();
    private final Map<UUID, CompoundTag> areaSnapshots = new HashMap<>();
    private boolean loadedIndexed;

    public record Entry(UUID id, UUID owner, String kind, String name,
                        String dimension, BlockPos position, long lastSeen, boolean dead) { }
    private record Pending(UUID owner, String action) { }

    public static PetRosterData get(MinecraftServer server) {
        return PetCompat.savedData(server.overworld(), FILE_ID, PetRosterData::new, PetRosterData::load, (data, registries) -> data.save(new CompoundTag(), registries));
    }

    static PetRosterData load(CompoundTag tag) {
        PetRosterData data = new PetRosterData();
        ListTag pets = tag.getListOrEmpty("Pets");
        for (int i = 0; i < pets.size(); i++) {
            CompoundTag row = pets.getCompoundOrEmpty(i);
            if (!PetCompat.hasUUID(row, "Id") || !PetCompat.hasUUID(row, "Owner") || !row.contains("Position")) continue;
            boolean currentKind = false;
            for (PetKind kind : PetKind.values()) if (kind.id.equals(row.getStringOr("Kind", ""))) currentKind = true;
            if (!currentKind) continue;
            UUID id = PetCompat.getUUID(row, "Id");
            data.entries.put(id, new Entry(id, PetCompat.getUUID(row, "Owner"), row.getStringOr("Kind", ""),
                row.getStringOr("Name", ""), row.getStringOr("Dimension", ""),
                PetPositions.read(row.getCompoundOrEmpty("Position")), row.getLongOr("LastSeen", 0L),row.getBooleanOr("Dead", false)));
        }
        ListTag actions = tag.getListOrEmpty("Pending");
        for (int i = 0; i < actions.size(); i++) {
            CompoundTag row = actions.getCompoundOrEmpty(i);
            if (PetCompat.hasUUID(row, "Id") && PetCompat.hasUUID(row, "Owner")) {
                data.pending.put(PetCompat.getUUID(row, "Id"), new Pending(PetCompat.getUUID(row, "Owner"), row.getStringOr("Action", "")));
            }
        }
        ListTag glow = tag.getListOrEmpty("Highlighted");
        for (int i = 0; i < glow.size(); i++) {
            CompoundTag row = glow.getCompoundOrEmpty(i);
            if (PetCompat.hasUUID(row, "Id")) data.highlighted.add(PetCompat.getUUID(row, "Id"));
        }
        ListTag sources = tag.getListOrEmpty("CourierSources");
        for (int i = 0; i < sources.size(); i++) {
            CompoundTag row = sources.getCompoundOrEmpty(i);
            if (!PetCompat.hasUUID(row, "Id")) continue;
            Set<Long> selected = new HashSet<>();
            for (long position : row.getLongArray("Positions").orElseGet(() -> new long[0])) selected.add(position);
            if (!selected.isEmpty()) data.courierSources.put(PetCompat.getUUID(row, "Id"), selected);
        }
        ListTag extras = tag.getListOrEmpty("CourierInventorySources");
        for (int i = 0; i < extras.size(); i++) {
            CompoundTag row = extras.getCompoundOrEmpty(i);
            if (!PetCompat.hasUUID(row, "Id")) continue;
            Map<Long, CourierSource> sourcesByPos = new HashMap<>();
            ListTag rows = row.getListOrEmpty("Sources");
            for (int j = 0; j < rows.size(); j++) { CourierSource source = CourierSource.load(rows.getCompoundOrEmpty(j)); sourcesByPos.put(source.pos().asLong(), source); }
            data.extraSources.put(PetCompat.getUUID(row, "Id"), sourcesByPos);
        }
        ListTag miners = tag.getListOrEmpty("MiningSnapshots");
        for (int i = 0; i < miners.size(); i++) {
            CompoundTag row = miners.getCompoundOrEmpty(i);
            if (PetCompat.hasUUID(row, "Id") && data.entries.containsKey(PetCompat.getUUID(row, "Id")))
                data.miningSnapshots.put(PetCompat.getUUID(row, "Id"), row.getCompoundOrEmpty("Data").copy());
        }
        ListTag baskets = tag.getListOrEmpty("CourierBaskets");
        ListTag woods=tag.getListOrEmpty("WoodSnapshots");
        for(int i=0;i<woods.size();i++) {CompoundTag row=woods.getCompoundOrEmpty(i);if(PetCompat.hasUUID(row, "Id") && data.entries.containsKey(PetCompat.getUUID(row, "Id"))) data.woodSnapshots.put(PetCompat.getUUID(row, "Id"),row.getCompoundOrEmpty("Data").copy());}
        ListTag caretakers=tag.getListOrEmpty("CaretakerSnapshots");
        ListTag farmers=tag.getListOrEmpty("FarmerSnapshots");
        for(int i=0;i<farmers.size();i++) {var row=farmers.getCompoundOrEmpty(i);Entry entry=PetCompat.hasUUID(row, "Id")?data.entries.get(PetCompat.getUUID(row, "Id")):null;
            if(entry!=null && !entry.dead() && entry.kind().equals(PetKind.FARMER.id)) data.farmerSnapshots.put(entry.id(),row.getCompoundOrEmpty("Data").copy());}
        for(int i=0;i<caretakers.size();i++) {
            CompoundTag row=caretakers.getCompoundOrEmpty(i);
            Entry entry=PetCompat.hasUUID(row, "Id")?data.entries.get(PetCompat.getUUID(row, "Id")):null;
            if(entry!=null && !entry.dead() && entry.kind().equals(PetKind.CARETAKER.id)) data.caretakerSnapshots.put(entry.id(),row.getCompoundOrEmpty("Data").copy());
        }
        for (int i = 0; i < baskets.size(); i++) {
            CompoundTag row = baskets.getCompoundOrEmpty(i);
            if (!PetCompat.hasUUID(row, "Id")) continue;
            Set<Long> selected = new HashSet<>();
            for (long position : row.getLongArray("Positions").orElseGet(() -> new long[0])) selected.add(position);
            if (!selected.isEmpty()) data.courierBaskets.put(PetCompat.getUUID(row, "Id"), selected);
        }
        var areas=tag.getListOrEmpty("AreaSnapshots");
        for(int i=0;i<areas.size();i++) {var row=areas.getCompoundOrEmpty(i);if(PetCompat.hasUUID(row, "Id") && data.entries.containsKey(PetCompat.getUUID(row, "Id"))) data.areaSnapshots.put(PetCompat.getUUID(row, "Id"),row.getCompoundOrEmpty("Data").copy());}
        var food=tag.getListOrEmpty("FoodLinks");
        for(int i=0;i<food.size();i++) {
            var row=food.getCompoundOrEmpty(i);Entry entry=PetCompat.hasUUID(row, "Id")?data.entries.get(PetCompat.getUUID(row, "Id")):null;
            if(entry!=null && !entry.dead() && row.contains("Position")) data.foodLinks.put(entry.id(),new FoodLink(row.getStringOr("Dimension", ""),PetPositions.read(row.getCompoundOrEmpty("Position"))));
        }
        return data;
    }

    
    public CompoundTag save(net.minecraft.core.HolderLookup.Provider registries)
    { return save(new CompoundTag(), registries); }
    CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag pets = new ListTag();
        for (Entry entry : entries.values()) {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Id", entry.id());
            PetCompat.putUUID(row, "Owner", entry.owner());
            row.putString("Kind", entry.kind());
            row.putString("Name", entry.name());
            row.putString("Dimension", entry.dimension());
            row.put("Position", PetPositions.write(entry.position()));
            row.putLong("LastSeen", entry.lastSeen());
            row.putBoolean("Dead",entry.dead());
            pets.add(row);
        }
        tag.put("Pets", pets);
        ListTag actions = new ListTag();
        for (Map.Entry<UUID, Pending> entry : pending.entrySet()) {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Id", entry.getKey());
            PetCompat.putUUID(row, "Owner", entry.getValue().owner());
            row.putString("Action", entry.getValue().action());
            actions.add(row);
        }
        tag.put("Pending", actions);
        ListTag glow = new ListTag();
        for (UUID id : highlighted) {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Id", id);
            glow.add(row);
        }
        tag.put("Highlighted", glow);
        ListTag sources = new ListTag();
        courierSources.forEach((id, selected) -> {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Id", id);
            row.putLongArray("Positions", selected.stream().mapToLong(Long::longValue).toArray());
            sources.add(row);
        });
        tag.put("CourierSources", sources);
        ListTag extras = new ListTag();
        extraSources.forEach((id, selected) -> {
            CompoundTag row = new CompoundTag(); PetCompat.putUUID(row, "Id", id);
            ListTag list = new ListTag(); selected.values().forEach(source -> list.add(source.save()));
            row.put("Sources", list); extras.add(row);
        });
        tag.put("CourierInventorySources", extras);
        ListTag baskets = new ListTag();
        courierBaskets.forEach((id, selected) -> {
            CompoundTag row = new CompoundTag(); PetCompat.putUUID(row, "Id", id);
            row.putLongArray("Positions", selected.stream().mapToLong(Long::longValue).toArray()); baskets.add(row);
        });
        tag.put("CourierBaskets", baskets);
        var food=new ListTag();foodLinks.forEach((id,link)-> {
            var row=new CompoundTag();PetCompat.putUUID(row, "Id",id);row.putString("Dimension",link.dimension());row.put("Position",PetPositions.write(link.pos()));food.add(row);
        });tag.put("FoodLinks",food);
        ListTag miners = new ListTag();
        miningSnapshots.forEach((id, snapshot) -> {
            CompoundTag row = new CompoundTag();
            PetCompat.putUUID(row, "Id", id);
            row.put("Data", snapshot.copy());
            miners.add(row);
        });
        tag.put("MiningSnapshots", miners);
        ListTag woods=new ListTag();woodSnapshots.forEach((id,snapshot)->{CompoundTag row=new CompoundTag();PetCompat.putUUID(row, "Id",id);row.put("Data",snapshot.copy());woods.add(row);});tag.put("WoodSnapshots",woods);
        ListTag caretakers=new ListTag();
        caretakerSnapshots.forEach((id,snapshot)->{CompoundTag row=new CompoundTag();PetCompat.putUUID(row, "Id",id);row.put("Data",snapshot.copy());caretakers.add(row);});
        tag.put("CaretakerSnapshots",caretakers);
        var areas=new ListTag();areaSnapshots.forEach((id,snapshot)->{var row=new CompoundTag();PetCompat.putUUID(row, "Id",id);row.put("Data",snapshot.copy());areas.add(row);});tag.put("AreaSnapshots",areas);
        var farmers=new ListTag();farmerSnapshots.forEach((id,snapshot)->{var row=new CompoundTag();PetCompat.putUUID(row, "Id",id);row.put("Data",snapshot.copy());farmers.add(row);});tag.put("FarmerSnapshots",farmers);
        return tag;
    }

    public void track(PetEntity pet) {
        UUID owner = pet.getOwnerUUID();
        if (!pet.isTame() || !pet.isAlive() || pet.isRemoved() || owner == null || pending.containsKey(pet.getUUID())
            || entries.containsKey(pet.getUUID()) && entries.get(pet.getUUID()).dead()) return;
        ChestLifecycle.sync(pet);
        PetWorkChunks.track(pet);
        Entry updated = new Entry(pet.getUUID(), owner, pet.kind().id, PetText.petName(pet),
            pet.level().dimension().identifier().toString(), pet.blockPosition().immutable(),
            pet.level().getGameTime(),false);
        Entry old = entries.put(pet.getUUID(), updated);
        FoodLink nextFood=pet.foodBasketPos()==null?null:new FoodLink(updated.dimension(),pet.foodBasketPos().immutable());
        FoodLink oldFood=nextFood==null?foodLinks.remove(pet.getUUID()):foodLinks.put(pet.getUUID(),nextFood);
        if(!java.util.Objects.equals(nextFood,oldFood)) setDirty();
        var area=WorkAreaBounds.snapshot(pet);area.putBoolean("WorkEnabled",pet.workEnabled());
        if(!area.equals(areaSnapshots.get(pet.getUUID()))) {areaSnapshots.put(pet.getUUID(),area);setDirty();}
        if (old != null && !old.owner().equals(owner)) {miningSnapshots.remove(pet.getUUID());woodSnapshots.remove(pet.getUUID());caretakerSnapshots.remove(pet.getUUID());farmerSnapshots.remove(pet.getUUID());}
        if (pet.kind() == PetKind.MINER) trackMining(pet);
        if(pet.kind()==PetKind.WOODCUTTER) {
            CompoundTag previous=woodSnapshots.getOrDefault(pet.getUUID(),new CompoundTag());
            WoodSettings.applyQueued(pet,previous.getCompoundOrEmpty("Pending"));
            CompoundTag fresh=WoodSettings.snapshot(pet);
            if(!fresh.equals(previous)) {woodSnapshots.put(pet.getUUID(),fresh);setDirty();}
        } else woodSnapshots.remove(pet.getUUID());
        if(pet.kind()==PetKind.CARETAKER) {
            CompoundTag previous=caretakerSnapshots.getOrDefault(pet.getUUID(),new CompoundTag());
            CaretakerSettings.applyQueued(pet,previous.getCompoundOrEmpty("Pending"));
            CompoundTag fresh=CaretakerSettings.snapshot(pet);
            if(!fresh.equals(previous)) {caretakerSnapshots.put(pet.getUUID(),fresh);setDirty();}
        } else if(caretakerSnapshots.remove(pet.getUUID())!=null) setDirty();
        if(pet.kind()==PetKind.FARMER) {
            var previous=farmerSnapshots.getOrDefault(pet.getUUID(),new CompoundTag());FarmerSettings.applyQueued(pet,previous);
            var fresh=FarmerSettings.snapshot(pet);if(!fresh.equals(previous)) {farmerSnapshots.put(pet.getUUID(),fresh);setDirty();}
        } else if(farmerSnapshots.remove(pet.getUUID())!=null) setDirty();
        if (old != null && (!old.owner().equals(updated.owner()) || !old.dimension().equals(updated.dimension())))
            { courierSources.remove(pet.getUUID()); courierBaskets.remove(pet.getUUID()); extraSources.remove(pet.getUUID()); }
        if (old == null || !old.owner().equals(updated.owner()) || !old.name().equals(updated.name())
            || !old.dimension().equals(updated.dimension()) || !old.position().equals(updated.position())) {
            setDirty();
        }
    }

    public void remove(PetEntity pet) {
        forgetFood(pet.getUUID());
        PetWorkChunks.forget(pet);
        if (pet.level() instanceof ServerLevel level) ChestLifecycle.detach(level.getServer(), pet.getUUID());
        boolean removedEntry = entries.remove(pet.getUUID()) != null;
        boolean removedAction = pending.remove(pet.getUUID()) != null;
        boolean removedGlow = highlighted.remove(pet.getUUID());
        boolean removedSources = courierSources.remove(pet.getUUID()) != null;
        removedSources |= extraSources.remove(pet.getUUID()) != null;
        boolean removedBaskets = courierBaskets.remove(pet.getUUID()) != null;
        boolean removedMining = miningSnapshots.remove(pet.getUUID()) != null;
        removedMining |= woodSnapshots.remove(pet.getUUID())!=null;
        removedMining |= caretakerSnapshots.remove(pet.getUUID())!=null;
        removedMining |= farmerSnapshots.remove(pet.getUUID())!=null;
        removedMining |= areaSnapshots.remove(pet.getUUID())!=null;
        if (removedEntry || removedAction || removedGlow || removedSources || removedMining || removedBaskets) setDirty();
    }

    CompoundTag workArea(UUID id) {return areaSnapshots.getOrDefault(id,new CompoundTag()).copy();}

    void forgetFood(UUID id) {if(foodLinks.remove(id)!=null) setDirty();}
    int foodUsers(ServerLevel level,BlockPos basket) {
        String dimension=level.dimension().identifier().toString();int count=0;
        for(var row:foodLinks.entrySet()) {
            Entry entry=entries.get(row.getKey());FoodLink link=row.getValue();
            if(entry!=null && !entry.dead() && dimension.equals(link.dimension()) && basket.equals(link.pos())) count++;
        }
        return count;
    }

    /** Count actual shared stock plus loaded linked packs so a first visitor cannot
     * repeatedly refill its pack at the expense of pets still walking to the basket. */
    int foodAllowance(PetEntity pet,ServerLevel level,BlockPos basket,net.minecraft.world.Container stock) {
        String dimension=level.dimension().identifier().toString();int users=0;long total=FoodSupply.foodCount(stock);
        for(var row:foodLinks.entrySet()) {
            var entry=entries.get(row.getKey());var link=row.getValue();
            if(entry==null || entry.dead() || !dimension.equals(link.dimension()) || !basket.equals(link.pos()))continue;
            users++;
            PetEntity member=row.getKey().equals(pet.getUUID())?pet:findLoaded(level.getServer(),row.getKey());
            if(member!=null && !member.isRemoved() && basket.equals(member.foodBasketPos()))total+=FoodSupply.foodCount(member.foodInventory());
        }
        if(users<=1)return Integer.MAX_VALUE;
        int share=(int)Math.min(192,Math.max(1,(total+users-1)/users));
        return Math.max(0,share-FoodSupply.foodCount(pet.foodInventory()));
    }

    public void died(PetEntity pet) {
        remove(pet);
        if(!pet.isTame() || pet.getOwnerUUID()==null) return;
        entries.put(pet.getUUID(),new Entry(pet.getUUID(),pet.getOwnerUUID(),pet.kind().id,PetText.petName(pet),
            pet.level().dimension().identifier().toString(),pet.blockPosition().immutable(),pet.level().getGameTime(),true));
        setDirty();
    }

    private void trackMining(PetEntity pet) {
        CompoundTag old = miningSnapshots.getOrDefault(pet.getUUID(), new CompoundTag());
        if (old.contains("PendingMinutes")) pet.setMiningTripMinutes(old.getIntOr("PendingMinutes", 0));
        CompoundTag changes = old.getCompoundOrEmpty("Pending");
        for (String key : changes.keySet()) {
            if (changes.getBooleanOr(key, false)) pet.disabled().add(key);
            else pet.disabled().remove(key);
            if (pet.disabled().contains(key) && pet.priority().equals(key)) pet.setPriority("");
        }
        boolean priorityChanged=old.contains("PendingPriority");
        if(priorityChanged) {
            String priority=old.getStringOr("PendingPriority", "");
            pet.setPriority(pet.disabled().contains(priority)?"":priority);
        }
        if (!changes.isEmpty() || priorityChanged) { PetWork.cancelBreak(pet); MinerWork.clear(pet); pet.getNavigation().stop(); }
        java.util.Map<String, Integer> carried = new HashMap<>();
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            var stack = pet.inventory().getItem(i);
            if (!stack.isEmpty()) carried.merge(MinerWork.materialKey(stack), stack.getCount(), Integer::sum);
        }
        Set<String> keys = new java.util.TreeSet<>(pet.discoveries().keySet());
        keys.addAll(pet.miningMaterials().keySet());
        keys.addAll(carried.keySet());
        ListTag materials = new ListTag();
        for (String key : keys) {
            CompoundTag row = new CompoundTag();
            row.putString("Key", key);
            row.putInt("Count", pet.miningMaterials().getOrDefault(key, -1));
            row.putInt("Carried", carried.getOrDefault(key, 0));
            row.putBoolean("Disabled", pet.disabled().contains(key));
            materials.add(row);
        }
        CompoundTag fresh = new CompoundTag();
        fresh.put("Materials", materials);
        fresh.putInt("TripMinutes", pet.miningTripMinutes());
        fresh.putString("Priority",pet.priority());
        if (!fresh.equals(old)) { miningSnapshots.put(pet.getUUID(), fresh); setDirty(); }
    }

    public ListTag miningMaterials(UUID id) {
        return miningSnapshots.getOrDefault(id, new CompoundTag()).getListOrEmpty("Materials").copy();
    }

    public int miningMinutes(UUID id) {
        CompoundTag snapshot = miningSnapshots.get(id);
        return snapshot == null || !snapshot.contains("TripMinutes") ? 2
            : Math.max(1, Math.min(1440, snapshot.getIntOr("TripMinutes", 0)));
    }

    public String miningPriority(UUID id) { return miningSnapshots.getOrDefault(id,new CompoundTag()).getStringOr("Priority", ""); }
    public CompoundTag woodSettings(UUID id) {
        var data=woodSnapshots.getOrDefault(id,new CompoundTag()).copy();WoodSettings.upgrade(data);return data;
    }
    public boolean setWoodSetting(ServerPlayer player,UUID id,String action,String key) {
        Entry entry=entries.get(id);
        if(entry==null || entry.dead() || pending.containsKey(id) || !entry.owner().equals(player.getUUID()) || !entry.kind().equals(PetKind.WOODCUTTER.id)) return false;
        PetEntity pet=findLoaded(player.level().getServer(),id);
        if(pet!=null) {if(!pet.ownedBy(player)) return false;track(pet);}
        CompoundTag snapshot=woodSnapshots.get(id);
        if(snapshot==null || !WoodSettings.change(snapshot,action,key)) return false;
        if(pet!=null) track(pet);
        setDirty();return true;
    }

    public CompoundTag caretakerSettings(UUID id) {return caretakerSnapshots.getOrDefault(id,new CompoundTag()).copy();}
    public boolean setCaretakerSetting(ServerPlayer player,UUID id,String action) {
        return setCaretakerSetting(player,id,action,"");
    }
    public boolean setCaretakerSetting(ServerPlayer player,UUID id,String action,String key) {
        Entry entry=entries.get(id);
        if(entry==null || entry.dead() || pending.containsKey(id) || !entry.owner().equals(player.getUUID()) || !entry.kind().equals(PetKind.CARETAKER.id)) return false;
        PetEntity pet=findLoaded(player.level().getServer(),id);
        if(pet!=null) {if(!pet.ownedBy(player)) return false;track(pet);}
        CompoundTag snapshot=caretakerSnapshots.get(id);
        if(snapshot==null || !CaretakerSettings.change(snapshot,action,key)) return false;
        if(pet!=null) track(pet);
        setDirty();return true;
    }

    public CompoundTag farmerSettings(UUID id) {return farmerSnapshots.getOrDefault(id,new CompoundTag()).copy();}
    public boolean setFarmerPriority(ServerPlayer player,UUID id,String key) {
        Entry entry=entries.get(id);
        if(entry==null || entry.dead() || pending.containsKey(id) || !entry.owner().equals(player.getUUID()) || !entry.kind().equals(PetKind.FARMER.id)) return false;
        PetEntity pet=findLoaded(player.level().getServer(),id);
        if(pet!=null) {if(!pet.ownedBy(player)) return false;track(pet);}
        var settings=farmerSnapshots.get(id);if(settings==null || !FarmerSettings.change(settings,key)) return false;
        if(pet!=null) track(pet);setDirty();return true;
    }

    public boolean setMiningPriority(ServerPlayer player,UUID id,String key) {
        Entry entry=entries.get(id);
        if(entry==null || entry.dead() || pending.containsKey(id) || !entry.owner().equals(player.getUUID()) || !entry.kind().equals(PetKind.MINER.id)) return false;
        PetEntity pet=findLoaded(player.level().getServer(),id);
        if(pet!=null) {if(!pet.ownedBy(player)) return false;track(pet);}
        CompoundTag snapshot=miningSnapshots.get(id);
        if(snapshot==null) return false;
        ListTag materials=snapshot.getListOrEmpty("Materials");
        for(int i=0;i<materials.size();i++) {
            CompoundTag row=materials.getCompoundOrEmpty(i);
            if(!key.equals(row.getStringOr("Key", ""))) continue;
            String priority=key.equals(snapshot.getStringOr("Priority", ""))?"":key;
            snapshot.putString("Priority",priority);snapshot.putString("PendingPriority",priority);
            if(!priority.isEmpty()) {
                row.putBoolean("Disabled",false);
                CompoundTag changes=snapshot.getCompoundOrEmpty("Pending");changes.putBoolean(key,false);snapshot.put("Pending",changes);
            }
            if(pet!=null) track(pet);
            setDirty();return true;
        }
        return false;
    }

    public record SettingResult(String message, boolean success, boolean queued) { }

    void clearJobSelections(UUID id) {
        courierSources.remove(id);courierBaskets.remove(id);extraSources.remove(id);setDirty();
    }

    public SettingResult resetAssignment(ServerPlayer player,UUID id,boolean wholeJob) {
        Entry entry=entries.get(id);
        if(entry==null || entry.dead() || !entry.owner().equals(player.getUUID())) return new SettingResult("Bu pet sana ait değil",false,false);
        if(PetPouchData.get(player.level().getServer()).stored(id)) return new SettingResult("Pet kesede; önce keseden çıkar",false,false);
        if(!wholeJob && (entry.kind().equals(PetKind.ALCHEMIST.id) || entry.kind().equals(PetKind.COURIER.id) || entry.kind().equals(PetKind.ENERGY.id))) return new SettingResult("Bu pet çalışma alanı kullanmıyor",false,false);
        if(pending.containsKey(id)) return new SettingResult("Pet için bekleyen başka bir işlem var",false,false);
        String message=wholeJob?"Görev sıfırlandı":"Alan seçimi sıfırlandı";
        PetEntity pet=findLoaded(player.level().getServer(),id);
        if(pet!=null) {
            if(!pet.ownedBy(player)) return new SettingResult("Bu pet sana ait değil",false,false);
            pet.resetAssignment(wholeJob);track(pet);return new SettingResult(message,true,false);
        }
        pending.put(id,new Pending(player.getUUID(),wholeJob?"reset_job":"reset_area"));setDirty();
        for(ServerLevel level:player.level().getServer().getAllLevels()) if(level.dimension().identifier().toString().equals(entry.dimension())) {
            level.getChunkSource().addTicketWithRadius(PetTickets.WORK_SETTING,PetCompat.chunk(entry.position()),3);break;
        }
        return new SettingResult("Sıfırlama pet yüklenince uygulanacak",false,true);
    }

    boolean workEnabled(UUID id) {
        Pending action=pending.get(id);
        if(action!=null && (action.action().equals("work_start") || action.action().equals("work_stop"))) return action.action().equals("work_start");
        return areaSnapshots.getOrDefault(id,new CompoundTag()).getBooleanOr("WorkEnabled", false);
    }

    public SettingResult setWorkState(ServerPlayer player,UUID id,boolean enabled) {
        Entry entry=entries.get(id);
        if(entry==null || entry.dead() || !entry.owner().equals(player.getUUID())) return new SettingResult("Bu pet sana ait değil",false,false);
        if(PetPouchData.get(player.level().getServer()).stored(id)) return new SettingResult("Pet kesede; önce keseden çıkar",false,false);
        Pending old=pending.get(id);
        if(old!=null && !old.action().equals("work_start") && !old.action().equals("work_stop")) return new SettingResult("Pet için bekleyen başka bir işlem var",false,false);
        PetEntity pet=findLoaded(player.level().getServer(),id);
        String message=enabled?"Çalışmaya devam ediyor":"Çalışma durduruldu";
        if(pet!=null) {
            if(!pet.ownedBy(player)) return new SettingResult("Bu pet sana ait değil",false,false);
            pending.remove(id);pet.setWorkEnabled(enabled);track(pet);setDirty();return new SettingResult(message,true,false);
        }
        pending.put(id,new Pending(player.getUUID(),enabled?"work_start":"work_stop"));setDirty();
        for(ServerLevel level:player.level().getServer().getAllLevels()) if(level.dimension().identifier().toString().equals(entry.dimension())) {
            level.getChunkSource().addTicketWithRadius(PetTickets.WORK_SETTING,PetCompat.chunk(entry.position()),3);break;
        }
        return new SettingResult(message+" isteği alındı; pet yüklenince uygulanacak",false,true);
    }

    public SettingResult setMiningMinutes(ServerPlayer player, UUID id, String input) {
        Entry entry = entries.get(id);
        if (entry == null || entry.dead() || !entry.owner().equals(player.getUUID()) || !entry.kind().equals(PetKind.MINER.id))
            return new SettingResult("Bu madenci sana ait değil", false, false);
        if (pending.containsKey(id)) return new SettingResult("Madenci için bekleyen bir işlem var", false, false);
        int minutes = PetJobRules.parseMiningMinutes(input);
        if (minutes < 1) return new SettingResult("1–1440 arasında bir dakika yaz", false, false);
        PetEntity pet = findLoaded(player.level().getServer(), id);
        if (pet != null) {
            if (!pet.ownedBy(player)) return new SettingResult("Bu madenci sana ait değil", false, false);
            track(pet);
            pet.setMiningTripMinutes(minutes);
            track(pet);
            return new SettingResult("Çalışma süresi " + minutes + " dk olarak ayarlandı", true, false);
        }
        CompoundTag snapshot = miningSnapshots.computeIfAbsent(id, ignored -> new CompoundTag());
        snapshot.putInt("TripMinutes", minutes);
        snapshot.putInt("PendingMinutes", minutes);
        setDirty();
        return new SettingResult(minutes + " dk ayarı pet yüklenince uygulanacak", false, true);
    }

    public boolean toggleMiningMaterial(ServerPlayer player, UUID id, String key) {
        Entry entry = entries.get(id);
        if (entry == null || entry.dead() || pending.containsKey(id) || !entry.owner().equals(player.getUUID()) || !entry.kind().equals(PetKind.MINER.id)) return false;
        PetEntity pet = findLoaded(player.level().getServer(), id);
        if (pet != null) {
            if (!pet.ownedBy(player)) return false;
            track(pet);
        }
        CompoundTag snapshot = miningSnapshots.get(id);
        if (snapshot == null) return false;
        ListTag materials = snapshot.getListOrEmpty("Materials");
        for (int i = 0; i < materials.size(); i++) {
            CompoundTag row = materials.getCompoundOrEmpty(i);
            if (!row.getStringOr("Key", "").equals(key)) continue;
            boolean disabled = !row.getBooleanOr("Disabled", false);
            row.putBoolean("Disabled", disabled);
            CompoundTag changes = snapshot.getCompoundOrEmpty("Pending");
            changes.putBoolean(key, disabled);
            snapshot.put("Pending", changes);
            if(disabled && key.equals(snapshot.getStringOr("Priority", ""))) {snapshot.putString("Priority","");snapshot.putString("PendingPriority","");}
            if (pet != null) track(pet);
            setDirty();
            return true;
        }
        return false;
    }

    public boolean applyPending(PetEntity pet) {
        Pending action = pending.remove(pet.getUUID());
        if (action == null) return false;
        setDirty();
        if (!pet.isTame() || !action.owner().equals(pet.getOwnerUUID())) return false;
        if(action.action().equals("work_start") || action.action().equals("work_stop")) {pet.setWorkEnabled(action.action().equals("work_start"));track(pet);}
        else if(action.action().equals("reset_area") || action.action().equals("reset_job")) {
            if(action.action().equals("reset_job")) clearJobSelections(pet.getUUID());
            pet.resetAssignment(action.action().equals("reset_job"));track(pet);
        }
        else if (action.action().equals("release")) pet.releaseFromRoster();
        else if (action.action().equals("kill")) pet.killFromRoster();
        else if (action.action().equals("recall") && pet.kind() == PetKind.MINER
            && pet.level() instanceof ServerLevel level) {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(action.owner());
            if (owner == null) { pending.put(pet.getUUID(), action); return false; }
            MinerRecall.Result result = MinerRecall.call(pet, owner);
            if (result.success()) WorkFeedback.success(owner, result.message());
            else WorkFeedback.error(owner, result.message());
        }
        else if(action.action().equals("builder_call") && pet.kind().constructor()) {
            var owner=pet.level().getServer().getPlayerList().getPlayer(action.owner());
            if(owner==null) {pending.put(pet.getUUID(),action);return false;}
            var result=BuilderRecall.call(pet,owner);if(result.success())WorkFeedback.success(owner,result.message());else WorkFeedback.error(owner,result.message());
        }
        return true;
    }

    MinerRecall.Result summonBuilder(ServerPlayer owner,UUID id) {
        var entry=entries.get(id);
        if(entry==null || entry.dead() || !entry.owner().equals(owner.getUUID()) || !(entry.kind().equals(PetKind.BUILDER.id) || entry.kind().equals(PetKind.COPIER.id)))return new MinerRecall.Result("Bu inşaatçı sana ait değil",false);
        if(PetPouchData.get(owner.level().getServer()).stored(id))return new MinerRecall.Result("İnşaatçı kesede; önce keseden çıkar",false);
        var live=findLoaded(owner.level().getServer(),id);if(live!=null)return BuilderRecall.call(live,owner);
        if(!entry.dimension().equals(owner.level().dimension().identifier().toString()))return new MinerRecall.Result("İnşaatçıyla aynı boyutta olmalısın",false);
        if(pending.containsKey(id))return new MinerRecall.Result("İnşaatçı için bekleyen bir işlem var",false);
        pending.put(id,new Pending(owner.getUUID(),"builder_call"));setDirty();
        owner.level().getChunkSource().addTicketWithRadius(PetTickets.POST_TELEPORT,PetCompat.chunk(entry.position()),3);
        return new MinerRecall.Result("İnşaatçının bölgesi yükleniyor; ardından yanına gelecek",false,true);
    }

    public MinerRecall.Result recall(ServerPlayer owner, UUID id) {
        if(PetPouchData.get(owner.level().getServer()).stored(id)) return new MinerRecall.Result("Madenci kesede; önce keseden çıkar",false);
        Entry entry = entries.get(id);
        if (entry == null || entry.dead() || !entry.owner().equals(owner.getUUID()) || !entry.kind().equals(PetKind.MINER.id))
            return new MinerRecall.Result("Bu madenci sana ait değil", false);
        if (pending.containsKey(id)) return new MinerRecall.Result("Madenci için bekleyen bir işlem var", false);
        PetEntity pet = findLoaded(owner.level().getServer(), id);
        if (pet != null) {
            MinerRecall.Result result = MinerRecall.call(pet, owner);
            if (result.success()) track(pet);
            return result;
        }
        pending.put(id, new Pending(owner.getUUID(), "recall"));
        setDirty();
        return new MinerRecall.Result("Madenci yüklü değil; bölgesi yüklenince sandığına çağrılacak", false, true);
    }

    public List<Entry> ownedBy(UUID owner) {
        List<Entry> result = new ArrayList<>();
        for (Entry entry : entries.values()) if (entry.owner().equals(owner)) result.add(entry);
        result.sort(Comparator.comparing(Entry::kind).thenComparing(Entry::name));
        return result;
    }

    public static PetEntity findLoaded(MinecraftServer server, UUID id) {
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity instanceof PetEntity pet) return pet;
        }
        return null;
    }

    public static void refreshLoaded(MinecraftServer server) {
        PetRosterData roster = get(server);
        if (roster.loadedIndexed) return;
        for (ServerLevel level : server.getAllLevels()) {
            for (Entity entity : level.getAllEntities()) {
                if (entity instanceof PetEntity pet && pet.isTame()) {
                    roster.track(pet);
                }
            }
        }
        roster.loadedIndexed = true;
    }

    public boolean isHighlighted(UUID id) {
        return highlighted.contains(id);
    }

    public boolean toggleHighlight(ServerPlayer requester, UUID id) {
        Entry entry = entries.get(id);
        if (entry == null || entry.dead() || !entry.owner().equals(requester.getUUID())) return false;
        if (!highlighted.add(id)) highlighted.remove(id);
        setDirty();
        return true;
    }

    public boolean courierSourceSelected(UUID petId, long position) {
        return courierSources.getOrDefault(petId, Set.of()).contains(position);
    }

    public boolean courierBasketSelected(UUID petId, long position) {
        return courierBaskets.getOrDefault(petId, Set.of()).contains(position);
    }
    public boolean toggleCourierBasket(ServerPlayer requester, UUID petId, long position) {
        Entry pet = entries.get(petId);
        if (pet == null || pet.dead() || !pet.owner().equals(requester.getUUID()) || !pet.kind().equals(PetKind.COURIER.id)
            || !pet.dimension().equals(requester.level().dimension().identifier().toString())) return false;
        if(!courierBasketSelected(petId,position) && !CourierRange.check(requester,petId,BlockPos.of(position))) return false;
        ChestRegistry.Entry basket = ChestRegistry.get(requester.level().getServer()).at(requester.level(), BlockPos.of(position));
        if (basket == null) {
            BlockPos pos = BlockPos.of(position);
            ServerLevel level = requester.level();
            if (!level.hasChunkAt(pos) || pet.position().distSqr(pos) > 64 * 64
                || !(level.getBlockState(pos).getBlock() instanceof WorkChestBlock block) || block.role() != ChestRole.FOOD) return false;
            ChestRegistry.get(requester.level().getServer()).put(level, pos, requester.getUUID(), ChestRole.FOOD);
            basket = ChestRegistry.get(requester.level().getServer()).at(level, pos);
        }
        if (basket.role() != ChestRole.FOOD) return false;
        Set<Long> selected = courierBaskets.computeIfAbsent(petId, ignored -> new HashSet<>());
        if (!selected.add(position)) selected.remove(position);
        if (selected.isEmpty()) courierBaskets.remove(petId);
        setDirty();
        return true;
    }

    public boolean courierSourceSelected(UUID petId, ChestRegistry.Entry source) {
        return source != null && (courierSourceSelected(petId, source.pos().asLong())
            || source.partner() != null && courierSourceSelected(petId, source.partner().asLong()));
    }

    public boolean toggleCourierSource(ServerPlayer requester, UUID petId, long position) {
        Entry pet = entries.get(petId);
        if (pet == null || pet.dead() || !pet.owner().equals(requester.getUUID())
            || !pet.kind().equals(PetKind.COURIER.id)
            || !pet.dimension().equals(requester.level().dimension().identifier().toString())) return false;
        if(!courierSourceSelected(petId,position) && !CourierRange.check(requester,petId,BlockPos.of(position))) return false;
        CourierSource custom = extraSources.getOrDefault(petId, Map.of()).values().stream().filter(source -> source.contains(position)).findFirst().orElse(null);
        if (custom != null) {
            Set<Long> selected = courierSources.computeIfAbsent(petId, ignored -> new HashSet<>());
            long key = custom.pos().asLong();
            boolean enabled = selected.contains(key) || custom.partner() != null && selected.contains(custom.partner().asLong());
            selected.remove(key); if (custom.partner() != null) selected.remove(custom.partner().asLong());
            if (!enabled) selected.add(key);
            setDirty(); return true;
        }
        ChestRegistry.Entry source = ChestRegistry.get(requester.level().getServer()).sources(requester.getUUID(), requester.level())
            .stream().filter(candidate -> candidate.contains(position)).findFirst().orElse(null);
        if (source == null) return false;
        Set<Long> selected = courierSources.computeIfAbsent(petId, ignored -> new HashSet<>());
        toggleSource(selected, source);
        if (selected.isEmpty()) courierSources.remove(petId);
        setDirty();
        return true;
    }

    static void toggleSource(Set<Long> selected, ChestRegistry.Entry source) {
        boolean wasSelected = selected.contains(source.pos().asLong())
            || source.partner() != null && selected.contains(source.partner().asLong());
        selected.remove(source.pos().asLong());
        if (source.partner() != null) selected.remove(source.partner().asLong());
        if (!wasSelected) selected.add(source.pos().asLong());
    }

    void forgetChestSources(String dimension, Set<BlockPos> positions) {
        boolean changed = false;
        Set<BlockPos> affected = new HashSet<>(positions);
        for (var entry : extraSources.entrySet()) {
            Entry courier = entries.get(entry.getKey());
            if (courier == null || !courier.dimension().equals(dimension)) continue;
            var iterator = entry.getValue().values().iterator();
            while (iterator.hasNext()) {
                CourierSource source = iterator.next();
                if (positions.stream().anyMatch(pos -> source.contains(pos.asLong()))) {
                    affected.add(source.pos()); if (source.partner() != null) affected.add(source.partner());
                    iterator.remove(); changed = true;
                }
            }
        }
        for (var selections : List.of(courierSources, courierBaskets))
            for (var selection : selections.entrySet()) {
                Entry courier = entries.get(selection.getKey());
                if (courier == null || !courier.dimension().equals(dimension)) continue;
                for (BlockPos pos : affected) changed |= selection.getValue().remove(pos.asLong());
            }
        if (changed) setDirty();
    }

    public SettingResult selectCourierChest(ServerPlayer player, UUID id, BlockPos pos) {
        PetEntity loaded = findLoaded(player.level().getServer(), id);
        if (loaded != null && loaded.ownedBy(player)) track(loaded);
        Entry courier = entries.get(id);
        ServerLevel level = player.level();
        if (courier == null || courier.dead() || !courier.owner().equals(player.getUUID()) || !courier.kind().equals(PetKind.COURIER.id)
            || !courier.dimension().equals(level.dimension().identifier().toString())) return new SettingResult("Kendi kargocunu aynı boyutta seç", false, false);
        BlockPos center=CourierRange.center(level,id);
        if(center==null) return new SettingResult("Önce kargocunun ana deposunu ata",false,false);
        if(!CourierRange.contains(center,pos)) return new SettingResult("Sandık kargocunun merkezinden uzakta; sınır her yönde 256 blok",false,false);
        if (CourierSourceAccess.at(level, pos) == null) return new SettingResult("Bu bloktan eşya alınamıyor; kilitli veya açılmamış sandık olabilir", false, false);
        if (loaded != null && loaded.chestPos() != null && ChestLifecycle.sameChest(level, loaded.chestPos(), pos))
            return new SettingResult("Ana depo kendi kaynağı olamaz", false, false);
        var role = ChestRegistry.get(player.level().getServer()).at(level, pos);
        if (role != null && (!role.owner().equals(player.getUUID()) || role.role() == ChestRole.FOOD || role.role() == ChestRole.COURIER))
            return new SettingResult("Bu sandık kaynak olarak kullanılamaz", false, false);
        CourierSource source = CourierSource.capture(level, pos);
        if(source.partner()!=null && !CourierRange.contains(center,source.partner()))
            return new SettingResult("Çift sandığın diğer yarısı kargocunun merkezinden uzakta",false,false);
        extraSources.computeIfAbsent(id, ignored -> new HashMap<>()).put(source.pos().asLong(), source);
        boolean wasSelected = courierSourceSelected(id, source.pos().asLong()) || source.partner() != null && courierSourceSelected(id, source.partner().asLong());
        Set<Long> selected = courierSources.computeIfAbsent(id, ignored -> new HashSet<>());
        selected.remove(source.pos().asLong()); if (source.partner() != null) selected.remove(source.partner().asLong());
        if (!wasSelected) selected.add(source.pos().asLong());
        setDirty();
        return new SettingResult("Kaynak sandık " + (wasSelected ? "kaldırıldı: " : "seçildi: ") + source.pos().toShortString(), true, false);
    }

    List<CourierSource> inventorySources(UUID petId, ServerLevel level) {
        Entry courier = entries.get(petId);
        if (courier == null || !courier.dimension().equals(level.dimension().identifier().toString())) return List.of();
        Map<Long, CourierSource> result = new HashMap<>();
        for (ChestRegistry.Entry entry : ChestRegistry.get(level.getServer()).sources(courier.owner(), level)) {
            result.put(entry.pos().asLong(), new CourierSource(entry.pos(), entry.partner(), "", entry.role().title + (entry.partner() == null ? "" : " (Çift)")));
        }
        for (CourierSource source : extraSources.getOrDefault(petId, Map.of()).values()) {
            var role = ChestRegistry.get(level.getServer()).at(level, source.pos());
            if (role != null && (!role.owner().equals(courier.owner()) || role.role() == ChestRole.COURIER || role.role() == ChestRole.FOOD)) continue;
            if (result.values().stream().noneMatch(existing -> existing.contains(source.pos().asLong())
                || source.partner() != null && existing.contains(source.partner().asLong()))) result.put(source.pos().asLong(), source);
        }
        return result.values().stream().sorted(Comparator.comparing(CourierSource::name).thenComparing(CourierSource::pos)).toList();
    }

    boolean selectedSource(UUID id, CourierSource source) {
        return source != null && (courierSourceSelected(id, source.pos().asLong()) || source.partner() != null && courierSourceSelected(id, source.partner().asLong()));
    }
    ListTag sourceRows(UUID id, ServerLevel level, PetEntity pet) {
        ListTag rows = new ListTag();
        for (CourierSource source : inventorySources(id, level)) {
            CompoundTag row = new CompoundTag(); row.putLong("Key", source.pos().asLong()); row.putString("Role", source.name());
            row.putString("Pos", source.pos().toShortString()); row.putBoolean("Selected", selectedSource(id, source));
            row.putInt("Reserve", pet == null ? 0 : pet.courierReserve(source.pos().asLong())); rows.add(row);
        }
        return rows;
    }
    ListTag basketRows(UUID id, ServerLevel level) {
        Entry courier = entries.get(id);
        ListTag result = new ListTag();
        if (courier == null || !courier.dimension().equals(level.dimension().identifier().toString())) return result;
        var registry = ChestRegistry.get(level.getServer());
        Set<BlockPos> baskets = new HashSet<>();
        registry.foodBaskets(courier.dimension()).forEach(entry -> baskets.add(entry.pos()));
        BlockPos center = courier.position();
        for (int x = (center.getX()-32)>>4; x <= (center.getX()+32)>>4; x++)
            for (int z = (center.getZ()-32)>>4; z <= (center.getZ()+32)>>4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x,z);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    BlockPos pos = entity.getBlockPos();
                    if (center.distSqr(pos) > 32*32 || !(entity.getBlockState().getBlock() instanceof WorkChestBlock block) || block.role() != ChestRole.FOOD) continue;
                    baskets.add(pos);
                }
            }
        for (BlockPos pos : baskets.stream().sorted().toList()) {
            CompoundTag row = new CompoundTag(); row.putLong("Key", pos.asLong()); row.putString("Role", "Yemek sepeti");
            row.putString("Pos", pos.toShortString()); row.putBoolean("Selected", courierBasketSelected(id,pos.asLong())); result.add(row);
        }
        return result;
    }
    void pruneSources(ServerLevel level) {
        String dimension = level.dimension().identifier().toString();
        Set<BlockPos> invalid = new HashSet<>();
        for (var selections : extraSources.entrySet()) {
            Entry courier = entries.get(selections.getKey());
            if (courier == null || !courier.dimension().equals(dimension)) continue;
            for (CourierSource source : selections.getValue().values()) if (!source.valid(level)) invalid.add(source.pos());
        }
        if (!invalid.isEmpty()) forgetChestSources(dimension, invalid);
    }

    public boolean act(ServerPlayer requester, UUID id, String action) {
        Entry dead=entries.get(id);
        if(dead!=null && dead.dead()) {
            if(!dead.owner().equals(requester.getUUID()) || !action.equals("forget_dead")) return false;
            entries.remove(id);setDirty();return true;
        }
        if(PetPouchData.get(requester.level().getServer()).stored(id)) {WorkFeedback.error(requester,PetText.message("feedback.pet.pet_kesede_once_keseden_cikar"));return false;}
        Entry entry = entries.get(id);
        if (entry == null || !entry.owner().equals(requester.getUUID())
            || (!action.equals("release") && !action.equals("kill"))) return false;
        PetEntity loaded = findLoaded(requester.level().getServer(), id);
        if (loaded != null && !loaded.ownedBy(requester)) {
            entries.remove(id);
            setDirty();
            return false;
        }
        if (loaded != null && loaded.ownedBy(requester)) {
            if (action.equals("release")) loaded.releaseFromRoster();
            else loaded.killFromRoster();
        } else {
            ChestLifecycle.detach(requester.level().getServer(), id);
            entries.remove(id);
            highlighted.remove(id);
            courierSources.remove(id);
            extraSources.remove(id);
            courierBaskets.remove(id);
            miningSnapshots.remove(id);
            woodSnapshots.remove(id);
            areaSnapshots.remove(id);
            caretakerSnapshots.remove(id);
            farmerSnapshots.remove(id);
            pending.put(id, new Pending(requester.getUUID(), action));
            setDirty();
            requester.sendSystemMessage(PetText.message("text.pet.su_an_yuklu_degil_i_slem_bulundugu", PetText.text(entry.name())));
        }
        return true;
    }
}

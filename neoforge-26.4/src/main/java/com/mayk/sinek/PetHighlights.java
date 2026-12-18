package com.mayk.sinek;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.Entity;

/** Owner-local outline: the server never changes a pet's global glowing flag. */
final class PetHighlights {
    private static final Set<UUID> SELECTED = new HashSet<>();
    private static final Set<UUID> APPLIED = new HashSet<>();

    private PetHighlights() { }

    static void update(CompoundTag roster) {
        SELECTED.clear();
        ListTag pets = roster.getListOrEmpty("Pets");
        for (int i = 0; i < pets.size(); i++) {
            CompoundTag row = pets.getCompoundOrEmpty(i);
            if (PetCompat.hasUUID(row, "Id") && row.getBooleanOr("Highlighted", false)) SELECTED.add(PetCompat.getUUID(row, "Id"));
        }
    }

    static void tick(Minecraft client) {
        if (client.level == null) {
            SELECTED.clear();
            APPLIED.clear();
            return;
        }
        Set<UUID> current = new HashSet<>();
        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof PetEntity pet)) continue;
            UUID id = pet.getUUID();
            if (SELECTED.contains(id)) {
                pet.setLocalOutline(true);
                current.add(id);
            } else if (APPLIED.contains(id)) {
                pet.setLocalOutline(false);
            }
        }
        APPLIED.clear();
        APPLIED.addAll(current);
    }
}

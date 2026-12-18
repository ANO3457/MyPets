package com.mayk.sinek;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/** Owner-local green boundaries; displaying them never adds chunk tickets. */
final class KeeperBorders {
    private static final Map<UUID, CompoundTag> SELECTED = new HashMap<>();

    static void clear() { SELECTED.clear(); }

    static boolean enabled(UUID id) { return SELECTED.containsKey(id); }

    static void toggle(CompoundTag data) {
        UUID id = data.getUUID("Id");
        if (SELECTED.remove(id) == null) SELECTED.put(id, data.copy());
    }

    static void update(CompoundTag data) {
        if (data.contains("Pets")) {
            var rows = data.getList("Pets", 10);
            var seen = new java.util.HashSet<UUID>();
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.getCompound(i);
                if (!row.hasUUID("Id")) continue;
                seen.add(row.getUUID("Id"));
                update(row);
            }
            SELECTED.keySet().removeIf(id -> !seen.contains(id));
        } else if (data.hasUUID("Id") && enabled(data.getUUID("Id"))) {
            if (data.getBoolean("Dead") || data.getBoolean("Stored")) SELECTED.remove(data.getUUID("Id"));
            else if (data.contains("KeeperChunks") || data.getCompound("WorkArea").contains("MinX")) SELECTED.put(data.getUUID("Id"), data.copy());
            else SELECTED.remove(data.getUUID("Id"));
        }
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var client = Minecraft.getInstance();
        if (client.level == null || client.player == null || SELECTED.isEmpty()) return;
        var pose = new com.mojang.blaze3d.vertex.PoseStack();
        pose.mulPose(event.getPoseStack());
        var camera = event.getCamera().getPosition();
        var buffers = client.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        var lines = buffers.getBuffer(RenderType.lines());
        String dim = client.level.dimension().location().toString();
        for (var data : SELECTED.values()) {
            if (!dim.equals(data.getString("Dimension"))) continue;
            var area = data.getCompound("WorkArea");
            if (area.contains("MinX")) {
                var box = new AABB(area.getInt("MinX"), area.getInt("MinY"), area.getInt("MinZ"), area.getInt("MaxX"), area.getInt("MaxY"), area.getInt("MaxZ"));
                LevelRenderer.renderLineBox(pose, lines, box, .15F, 1F, .25F, .9F);
                if (data.getString("Kind").equals(PetKind.COURIER.id)) LevelRenderer.renderLineBox(pose, lines,
                    new AABB(box.minX, client.player.getY() - .05, box.minZ, box.maxX, client.player.getY() + .05, box.maxZ), .15F, 1F, .25F, .9F);
            }
            for (long key : data.getLongArray("KeeperChunks")) {
                var chunk = new ChunkPos(key);
                if (client.player.distanceToSqr(chunk.getMiddleBlockX(), client.player.getY(), chunk.getMiddleBlockZ()) > 192 * 192) continue;
                double x = chunk.getMinBlockX(), z = chunk.getMinBlockZ();
                LevelRenderer.renderLineBox(pose, lines, new AABB(x, client.level.getMinBuildHeight(), z, x + 16, client.level.getMaxBuildHeight(), z + 16), .15F, 1F, .25F, .9F);
                LevelRenderer.renderLineBox(pose, lines, new AABB(x, client.player.getY() - .05, z, x + 16, client.player.getY() + .05, z + 16), .15F, 1F, .25F, .9F);
            }
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}

package com.mayk.sinek;

import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/** Owner-local translucent voxel ghost. No preview block is ever placed in the real world. */
final class CopierPreview {
    static boolean visible = true;
    private static BlueprintData blueprint;
    private static BlockPos origin;
    private static int turns;
    private static String dimension = "";
    private static boolean confirmed;

    static void update(CompoundTag data) {
        if (data.contains("CopyBlueprint")) try { blueprint = BlueprintData.load(data.getCompound("CopyBlueprint")); } catch (IllegalArgumentException e) { blueprint = null; }
        if (data.getInt("CopyUnits") == 0) blueprint = null;
        origin = data.contains("CopyOrigin") ? PetPositions.read(data.getCompound("CopyOrigin")) : null;
        turns = data.getInt("CopyTurns");
        dimension = data.getString("Dimension");
        confirmed = data.getBoolean("CopyConfirmed") || data.getBoolean("CopyFinished");
    }

    static void register() {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> { blueprint = null; origin = null; });
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            var client = Minecraft.getInstance();
            var consumers = context.consumers();
            if (!visible || confirmed || blueprint == null || origin == null || client.level == null || consumers == null
                || !dimension.equals(client.level.dimension().location().toString())) return;
            var pose = context.matrixStack();
            var camera = context.camera().getPosition();
            pose.pushPose();
            pose.translate(-camera.x, -camera.y, -camera.z);

            List<PlacedGhost> ghosts = new ArrayList<>(blueprint.cells.size());
            Map<BlockPos, Boolean> fullCubes = new HashMap<>(blueprint.cells.size());
            for (var cell : blueprint.cells) {
                var placed = blueprint.transform(cell, origin, turns);
                var pos = placed.offset();
                if (pos.distToCenterSqr(camera.x, camera.y, camera.z) > 128 * 128 || !context.frustum().isVisible(new AABB(pos))) continue;
                boolean blocked = !BuilderWork.replaceable(client.level, pos);
                var boxes = placed.state().getShape(client.level, pos).toAabbs();
                boolean fullCube = boxes.size() == 1 && isFullCube(boxes.get(0));
                if (fullCube) fullCubes.put(pos, blocked);
                ghosts.add(new PlacedGhost(pos, boxes, blocked, fullCube));
            }

            // Pass 1: Translucent outer faces ONLY. Never request another RenderType while writing debugQuads!
            VertexConsumer fills = null;
            List<BoxOutline> outlines = new ArrayList<>(ghosts.size());
            Matrix4f mat = pose.last().pose();
            for (var g : ghosts) {
                float r = g.blocked ? 1.0F : 0.22F;
                float gr = g.blocked ? 0.25F : 0.84F;
                float b = g.blocked ? 0.18F : 1.0F;
                float fillAlpha = g.blocked ? 0.36F : 0.22F;
                float lineAlpha = g.blocked ? 0.85F : 0.42F;
                for (var box : g.boxes) {
                    var w = box.move(g.pos).deflate(0.002);
                    boolean drawOutline = !g.fullCube;
                    for (Direction dir : Direction.values()) {
                        if (g.fullCube) {
                            Boolean neighborBlocked = fullCubes.get(g.pos.relative(dir));
                            if (neighborBlocked != null && neighborBlocked == g.blocked) continue;
                            drawOutline = true;
                        }
                        if (fills == null) fills = consumers.getBuffer(RenderType.debugQuads());
                        addFaceQuad(mat, fills, w, dir, r, gr, b, fillAlpha);
                    }
                    if (drawOutline) {
                        outlines.add(new BoxOutline(w, r, gr, b, lineAlpha));
                    }
                }
            }
            if (fills != null && consumers instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch(RenderType.debugQuads());
            }

            // Pass 2: Wireframe outlines, hanging entities, and outer bounds strictly AFTER debugQuads finishes.
            var lines = consumers.getBuffer(RenderType.lines());
            for (var o : outlines) {
                LevelRenderer.renderLineBox(pose, lines, o.box, o.r, o.g, o.b, o.a);
            }
            for (var decoration : blueprint.decorations) {
                var d = decoration.transform(blueprint, origin, turns);
                net.minecraft.world.entity.decoration.HangingEntity ghost;
                if (d.type().equals("painting")) ghost = new net.minecraft.world.entity.decoration.Painting(client.level, d.offset(), d.facing(),
                    client.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.PAINTING_VARIANT).getHolderOrThrow(
                        net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.PAINTING_VARIANT, net.minecraft.resources.ResourceLocation.parse(d.variant()))));
                else ghost = d.type().equals("glow_frame")
                    ? new net.minecraft.world.entity.decoration.GlowItemFrame(client.level, d.offset(), d.facing())
                    : new net.minecraft.world.entity.decoration.ItemFrame(client.level, d.offset(), d.facing());
                var box = ghost.getBoundingBox();
                if (box.getCenter().distanceToSqr(camera) <= 128 * 128 && context.frustum().isVisible(box))
                    LevelRenderer.renderLineBox(pose, lines, box, 0.85F, 0.92F, 0.32F, 0.85F);
            }

            var size = blueprint.rotatedSize(turns);
            LevelRenderer.renderLineBox(pose, lines, new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(origin), net.minecraft.world.phys.Vec3.atLowerCornerOf(origin.offset(size))), 0.32F, 0.92F, 1.0F, 0.78F);
            pose.popPose();
            if (consumers instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch(RenderType.lines());
            }
        });
    }

    private record PlacedGhost(BlockPos pos, List<AABB> boxes, boolean blocked, boolean fullCube) {}
    private record BoxOutline(AABB box, float r, float g, float b, float a) {}

    private static boolean isFullCube(AABB box) {
        return box.getXsize() >= 0.99 && box.getYsize() >= 0.99 && box.getZsize() >= 0.99;
    }

    private static void addFaceQuad(Matrix4f mat, VertexConsumer out, AABB w, Direction dir, float r, float g, float b, float a) {
        float shade = switch (dir) {
            case UP -> 1.0F;
            case NORTH, SOUTH -> 0.86F;
            case EAST, WEST -> 0.74F;
            case DOWN -> 0.62F;
        };
        float cr = r * shade, cg = g * shade, cb = b * shade;
        float x0 = (float) w.minX, y0 = (float) w.minY, z0 = (float) w.minZ;
        float x1 = (float) w.maxX, y1 = (float) w.maxY, z1 = (float) w.maxZ;
        switch (dir) {
            case DOWN -> {
                v(mat, out, x0, y0, z0, cr, cg, cb, a);
                v(mat, out, x1, y0, z0, cr, cg, cb, a);
                v(mat, out, x1, y0, z1, cr, cg, cb, a);
                v(mat, out, x0, y0, z1, cr, cg, cb, a);
            }
            case UP -> {
                v(mat, out, x0, y1, z1, cr, cg, cb, a);
                v(mat, out, x1, y1, z1, cr, cg, cb, a);
                v(mat, out, x1, y1, z0, cr, cg, cb, a);
                v(mat, out, x0, y1, z0, cr, cg, cb, a);
            }
            case NORTH -> {
                v(mat, out, x1, y0, z0, cr, cg, cb, a);
                v(mat, out, x0, y0, z0, cr, cg, cb, a);
                v(mat, out, x0, y1, z0, cr, cg, cb, a);
                v(mat, out, x1, y1, z0, cr, cg, cb, a);
            }
            case SOUTH -> {
                v(mat, out, x0, y0, z1, cr, cg, cb, a);
                v(mat, out, x1, y0, z1, cr, cg, cb, a);
                v(mat, out, x1, y1, z1, cr, cg, cb, a);
                v(mat, out, x0, y1, z1, cr, cg, cb, a);
            }
            case WEST -> {
                v(mat, out, x0, y0, z0, cr, cg, cb, a);
                v(mat, out, x0, y0, z1, cr, cg, cb, a);
                v(mat, out, x0, y1, z1, cr, cg, cb, a);
                v(mat, out, x0, y1, z0, cr, cg, cb, a);
            }
            case EAST -> {
                v(mat, out, x1, y0, z1, cr, cg, cb, a);
                v(mat, out, x1, y0, z0, cr, cg, cb, a);
                v(mat, out, x1, y1, z0, cr, cg, cb, a);
                v(mat, out, x1, y1, z1, cr, cg, cb, a);
            }
        }
    }

    private static void v(Matrix4f mat, VertexConsumer out, float x, float y, float z, float r, float g, float b, float a) {
        out.addVertex(mat, x, y, z).setColor(r, g, b, a);
    }
}

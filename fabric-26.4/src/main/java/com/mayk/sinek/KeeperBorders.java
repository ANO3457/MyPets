package com.mayk.sinek;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

/** Owner-local green boundaries; displaying them never adds chunk tickets. */
final class KeeperBorders {
    private static final Map<UUID,CompoundTag> SELECTED=new HashMap<>();
    static boolean enabled(UUID id) {return SELECTED.containsKey(id);}
    static void toggle(CompoundTag data) {UUID id=PetCompat.getUUID(data, "Id");if(SELECTED.remove(id)==null) SELECTED.put(id,data.copy());}
    static void update(CompoundTag data) {
        if(data.contains("Pets")) {
            var rows=data.getListOrEmpty("Pets");var seen=new java.util.HashSet<UUID>();
            for(int i=0;i<rows.size();i++) {var row=rows.getCompoundOrEmpty(i);if(!PetCompat.hasUUID(row, "Id")) continue;seen.add(PetCompat.getUUID(row, "Id"));update(row);}
            SELECTED.keySet().removeIf(id->!seen.contains(id));
        } else if(PetCompat.hasUUID(data, "Id") && enabled(PetCompat.getUUID(data, "Id"))) {
            if(data.getBooleanOr("Dead", false) || data.getBooleanOr("Stored", false)) SELECTED.remove(PetCompat.getUUID(data, "Id"));
            else if(data.contains("KeeperChunks") || data.getCompoundOrEmpty("WorkArea").contains("MinX")) SELECTED.put(PetCompat.getUUID(data, "Id"),data.copy());
            else SELECTED.remove(PetCompat.getUUID(data, "Id"));
        }
    }
    static void register() {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->SELECTED.clear());
        LevelRenderEvents.COLLECT_SUBMITS.register(context->{
            var client=Minecraft.getInstance();if(client.level==null || client.player==null || SELECTED.isEmpty()) return;
            var pose=context.poseStack();var camera=context.levelState().cameraRenderState.pos;pose.pushPose();pose.translate(-camera.x,-camera.y,-camera.z);
            var boxes=new java.util.ArrayList<AABB>();String dim=client.level.dimension().identifier().toString();
            for(var data:SELECTED.values()) {
                if(!dim.equals(data.getStringOr("Dimension", ""))) continue;
                var area=data.getCompoundOrEmpty("WorkArea");
                if(area.contains("MinX")) {
                    var box=new AABB(area.getIntOr("MinX", 0),area.getIntOr("MinY", 0),area.getIntOr("MinZ", 0),area.getIntOr("MaxX", 0),area.getIntOr("MaxY", 0),area.getIntOr("MaxZ", 0));
                    boxes.add(box);
                    if(data.getStringOr("Kind", "").equals(PetKind.COURIER.id)) boxes.add(
                        new AABB(box.minX,client.player.getY()-.05,box.minZ,box.maxX,client.player.getY()+.05,box.maxZ));
                }
                for(long key:data.getLongArray("KeeperChunks").orElseGet(() -> new long[0])) {
                    var chunk=PetCompat.chunk(key);if(client.player.distanceToSqr(chunk.getMiddleBlockX(),client.player.getY(),chunk.getMiddleBlockZ())>192*192) continue;
                    double x=chunk.getMinBlockX(),z=chunk.getMinBlockZ();
                    boxes.add(new AABB(x,client.level.getMinY(),z,x+16,client.level.getMaxY()+1,z+16));
                    boxes.add(new AABB(x,client.player.getY()-.05,z,x+16,client.player.getY()+.05,z+16));
                }
            }
            float width=client.gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
            context.submitNodeCollector().submitCustomGeometry(pose,RenderTypes.lines(),(transform,lines)->{
                for(var box:boxes) lineBox(transform,lines,box,.15F,1F,.25F,.9F,width);
            });
            pose.popPose();
        });
    }
    /** Same twelve edges as the removed LevelRenderer.renderLineBox helper. */
    static void lineBox(com.mojang.blaze3d.vertex.PoseStack.Pose pose,com.mojang.blaze3d.vertex.VertexConsumer lines,AABB box,float r,float g,float b,float a,float width) {
        float x0=(float)box.minX,y0=(float)box.minY,z0=(float)box.minZ,x1=(float)box.maxX,y1=(float)box.maxY,z1=(float)box.maxZ;
        float[][] edges={
            {x0,y0,z0,x1,y0,z0},{x0,y0,z0,x0,y1,z0},{x0,y0,z0,x0,y0,z1},{x1,y0,z0,x1,y1,z0},{x1,y1,z0,x0,y1,z0},{x0,y1,z0,x0,y1,z1},
            {x0,y1,z1,x0,y0,z1},{x0,y0,z1,x1,y0,z1},{x1,y0,z1,x1,y0,z0},{x0,y1,z1,x1,y1,z1},{x1,y0,z1,x1,y1,z1},{x1,y1,z0,x1,y1,z1}};
        for(var e:edges) {
            float nx=e[3]-e[0],ny=e[4]-e[1],nz=e[5]-e[2];float len=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);if(len==0) continue;
            nx/=len;ny/=len;nz/=len;
            lines.addVertex(pose,e[0],e[1],e[2]).setColor(r,g,b,a).setNormal(pose,nx,ny,nz).setLineWidth(width);
            lines.addVertex(pose,e[3],e[4],e[5]).setColor(r,g,b,a).setNormal(pose,nx,ny,nz).setLineWidth(width);
        }
    }
}

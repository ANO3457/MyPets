package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;

/** Continuous door and compact three-dimensional samples in labelled shelf trays. */
public final class FridgeRenderer implements BlockEntityRenderer<FridgeBlockEntity> {
    private final net.minecraft.client.renderer.entity.ItemRenderer items;
    public FridgeRenderer(BlockEntityRendererProvider.Context context) {items=context.getItemRenderer();}
    @Override public void render(FridgeBlockEntity fridge,float partialTick,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        var state=fridge.getBlockState();
        if(!(state.getBlock() instanceof FridgeBlock)) return;
        pose.pushPose();pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(180-state.getValue(FridgeBlock.FACING).toYRot()));
        float angle=fridge.doorAngle(partialTick);
        pose.pushPose();pose.translate(-.5,0,-.5);
        pose.translate(FridgeDoorGeometry.PIVOT_X,0,FridgeDoorGeometry.PIVOT_Z);pose.mulPose(Axis.YP.rotationDegrees(angle));pose.translate(-FridgeDoorGeometry.PIVOT_X,0,-FridgeDoorGeometry.PIVOT_Z);
        var atlas=net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS;
        var sprite=net.minecraft.client.Minecraft.getInstance().getTextureAtlas(atlas).apply(Sinek.id("block/buzdolabi"));
        var vertices=buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(atlas));
        for(var box:FridgeDoorGeometry.boxes(state.getValue(FridgeBlock.PART))) draw(box,pose,vertices,sprite,light,overlay);
        pose.popPose();
        if(angle>3) {
            var shelves=fridge.shelfGroups();
            for(int i=0;i<shelves.size();i++) {
                var group=shelves.get(i);
                int seed=fridge.getBlockPos().hashCode()+i;
                var model=items.getModel(group.item(),fridge.getLevel(),null,seed);
                var tray=FridgeShelfDisplay.tray(group,i,state.getValue(FridgeBlock.PART),model.isGui3d());
                var trayVertices=buffers.getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(atlas));
                for(var box:tray.boxes())draw(box,pose,trayVertices,sprite,light,overlay);
                for(var layer:tray.layers()) {
                    pose.pushPose();pose.translate(layer.x(),layer.y(),layer.z());
                    pose.mulPose(Axis.XP.rotationDegrees(layer.pitch()));pose.mulPose(Axis.ZP.rotationDegrees(layer.spin()));
                    // Keep block items cubic and preserve the extruded sides of item sprites.
                    pose.scale(layer.scale(),layer.scale(),layer.depth());
                    items.render(group.item(),ItemDisplayContext.NONE,false,pose,buffers,light,overlay,model);
                    pose.popPose();
                }
                var font=net.minecraft.client.Minecraft.getInstance().font;String quantity="×"+tray.count();
                pose.pushPose();pose.translate(tray.x(),tray.y(),tray.z());pose.mulPose(Axis.YP.rotationDegrees(180));pose.scale(.0026F,-.0026F,.0026F);
                font.drawInBatch(quantity,-font.width(quantity)*.5F,-4,0xFFF5DE,false,pose.last().pose(),buffers,
                    net.minecraft.client.gui.Font.DisplayMode.NORMAL,0,light);pose.popPose();
            }
        }
        pose.popPose();
    }
    private static void draw(FridgeDoorGeometry.Box b,PoseStack pose,com.mojang.blaze3d.vertex.VertexConsumer vertices,
                             net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,int light,int overlay) {
        float x=b.x()/16,y=b.y()/16,z=b.z()/16,X=b.X()/16,Y=b.Y()/16,Z=b.Z()/16;
        float[][][] faces={{{x,y,z},{x,Y,z},{X,Y,z},{X,y,z}},{{X,y,Z},{X,Y,Z},{x,Y,Z},{x,y,Z}},
            {{x,y,Z},{x,Y,Z},{x,Y,z},{x,y,z}},{{X,y,z},{X,Y,z},{X,Y,Z},{X,y,Z}},
            {{x,Y,z},{x,Y,Z},{X,Y,Z},{X,Y,z}},{{x,y,Z},{x,y,z},{X,y,z},{X,y,Z}}};
        float[][] normals={{0,0,-1},{0,0,1},{-1,0,0},{1,0,0},{0,1,0},{0,-1,0}};
        float[] us={sprite.getU(b.u()),sprite.getU(b.u()),sprite.getU(b.U()),sprite.getU(b.U())};
        float[] vs={sprite.getV(b.V()),sprite.getV(b.v()),sprite.getV(b.v()),sprite.getV(b.V())};
        var transform=pose.last();
        for(int face=0;face<6;face++) for(int corner=0;corner<4;corner++) {
            var p=faces[face][corner];var n=normals[face];
            vertices.vertex(transform.pose(),p[0],p[1],p[2]).color(255,255,255,255).uv(us[corner],vs[corner]).overlayCoords(overlay)
                .uv2(light).normal(transform.normal(),n[0],n[1],n[2]).endVertex();
        }
    }
}

package com.mayk.sinek;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteGetter;
import net.minecraft.client.resources.model.sprite.SpriteId;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Continuous door and compact three-dimensional samples in labelled shelf trays. */
public final class FridgeRenderer implements BlockEntityRenderer<FridgeBlockEntity, FridgeRenderer.State> {
    private static final SpriteId SPRITE=new SpriteId(TextureAtlas.LOCATION_BLOCKS,Sinek.id("block/buzdolabi"));
    static final class Shelf {
        final ItemStackRenderState item=new ItemStackRenderState();
        FridgeShelfDisplay.Tray tray;
    }
    public static final class State extends BlockEntityRenderState {
        boolean valid;
        float yaw,angle;
        FridgeBlock.Part part=FridgeBlock.Part.SINGLE;
        final List<Shelf> shelves=new ArrayList<>();
    }
    private final ItemModelResolver items;
    private final SpriteGetter sprites;
    private final net.minecraft.client.gui.Font font;
    public FridgeRenderer(BlockEntityRendererProvider.Context context) {items=context.itemModelResolver();sprites=context.sprites();font=context.font();}
    @Override public State createRenderState() {return new State();}
    @Override public void extractRenderState(FridgeBlockEntity fridge,State state,float partialTick,Vec3 camera,ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(fridge,state,partialTick,camera,breakProgress);
        var block=fridge.getBlockState();
        state.valid=block.getBlock() instanceof FridgeBlock;
        state.shelves.clear();
        if(!state.valid) return;
        state.yaw=180-block.getValue(FridgeBlock.FACING).toYRot();
        state.part=block.getValue(FridgeBlock.PART);
        state.angle=fridge.doorAngle(partialTick);
        if(state.angle>3) {
            var groups=fridge.shelfGroups();
            for(int i=0;i<groups.size();i++) {
                var group=groups.get(i);var shelf=new Shelf();
                items.updateForTopItem(shelf.item,group.item(),ItemDisplayContext.NONE,fridge.getLevel(),null,fridge.getBlockPos().hashCode()+i);
                shelf.tray=FridgeShelfDisplay.tray(group,i,state.part,shelf.item.usesBlockLight());
                state.shelves.add(shelf);
            }
        }
    }
    @Override public void submit(State state,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        if(!state.valid) return;
        int light=state.lightCoords,overlay=OverlayTexture.NO_OVERLAY;
        var sprite=sprites.get(SPRITE);
        var renderType=RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS); // 26.x name of the old entityCutoutNoCull
        pose.pushPose();pose.translate(.5,0,.5);
        pose.rotate(Axis.YP.rotationDegrees(state.yaw));
        pose.pushPose();pose.translate(-.5,0,-.5);
        pose.translate(FridgeDoorGeometry.PIVOT_X,0,FridgeDoorGeometry.PIVOT_Z);pose.rotate(Axis.YP.rotationDegrees(state.angle));pose.translate(-FridgeDoorGeometry.PIVOT_X,0,-FridgeDoorGeometry.PIVOT_Z);
        var door=FridgeDoorGeometry.boxes(state.part);
        collector.submitCustomGeometry(pose,renderType,(transform,vertices)->{for(var box:door) draw(box,transform,vertices,sprite,light,overlay);});
        pose.popPose();
        for(var shelf:state.shelves) {
            var tray=shelf.tray;
            collector.submitCustomGeometry(pose,renderType,(transform,vertices)->{for(var box:tray.boxes()) draw(box,transform,vertices,sprite,light,overlay);});
            for(var layer:tray.layers()) {
                pose.pushPose();pose.translate(layer.x(),layer.y(),layer.z());
                pose.rotate(Axis.XP.rotationDegrees(layer.pitch()));pose.rotate(Axis.ZP.rotationDegrees(layer.spin()));
                // Keep block items cubic and preserve the extruded sides of item sprites.
                pose.scale(layer.scale(),layer.scale(),layer.depth());
                shelf.item.submit(pose,collector,light,overlay,0);
                pose.popPose();
            }
            String quantity="×"+tray.count();
            pose.pushPose();pose.translate(tray.x(),tray.y(),tray.z());pose.rotate(Axis.YP.rotationDegrees(180));pose.scale(.0026F,-.0026F,.0026F);
            // Old Font treated 0xFFF5DE (no alpha) as opaque; 26.x needs the alpha byte.
            collector.submitText(pose,-font.width(quantity)*.5F,-4,net.minecraft.network.chat.Component.literal(quantity).getVisualOrderText(),false,
                net.minecraft.client.gui.Font.DisplayMode.NORMAL,light,0xFFFFF5DE,0,0);
            pose.popPose();
        }
        pose.popPose();
    }
    private static void draw(FridgeDoorGeometry.Box b,PoseStack.Pose transform,com.mojang.blaze3d.vertex.VertexConsumer vertices,
                             TextureAtlasSprite sprite,int light,int overlay) {
        float x=b.x()/16,y=b.y()/16,z=b.z()/16,X=b.X()/16,Y=b.Y()/16,Z=b.Z()/16;
        float[][][] faces={{{x,y,z},{x,Y,z},{X,Y,z},{X,y,z}},{{X,y,Z},{X,Y,Z},{x,Y,Z},{x,y,Z}},
            {{x,y,Z},{x,Y,Z},{x,Y,z},{x,y,z}},{{X,y,z},{X,Y,z},{X,Y,Z},{X,y,Z}},
            {{x,Y,z},{x,Y,Z},{X,Y,Z},{X,Y,z}},{{x,y,Z},{x,y,z},{X,y,z},{X,y,Z}}};
        float[][] normals={{0,0,-1},{0,0,1},{-1,0,0},{1,0,0},{0,1,0},{0,-1,0}};
        float[] us={sprite.getU(b.u()),sprite.getU(b.u()),sprite.getU(b.U()),sprite.getU(b.U())};
        float[] vs={sprite.getV(b.V()),sprite.getV(b.v()),sprite.getV(b.v()),sprite.getV(b.V())};
        for(int face=0;face<6;face++) for(int corner=0;corner<4;corner++) {
            var p=faces[face][corner];var n=normals[face];
            vertices.addVertex(transform.pose(),p[0],p[1],p[2]).setColor(255,255,255,255).setUv(us[corner],vs[corner]).setOverlay(overlay)
                .setLight(light).setNormal(transform,n[0],n[1],n[2]);
        }
    }
}

package com.mayk.sinek;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BlockEntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.client.KeyMapping;
import net.minecraft.nbt.CompoundTag;
import org.lwjgl.glfw.GLFW;

public class SinekClient implements ClientModInitializer {
    private static KeyMapping ROSTER_KEY;

    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry.getInstance().register(EnergyParticles.ARC,WarmElectricParticle.Provider::new);
        CopierPreview.register();
        ClientPlayNetworking.registerGlobalReceiver(CopierPackets.CHOOSE,(client,handler,buf,sender)->{var data=buf.readNbt();if(data!=null)client.execute(()->client.setScreen(new BlueprintChoiceScreen(data)));});
        ClientPlayNetworking.registerGlobalReceiver(CopierPackets.OVERWRITE,(client,handler,buf,sender)->{var data=buf.readNbt();if(data!=null)client.execute(()->BlueprintChoiceScreen.confirmation(data,false));});
        ClientPlayNetworking.registerGlobalReceiver(CopierPackets.RESET_CONFIRM,(client,handler,buf,sender)->{var data=buf.readNbt();if(data!=null)client.execute(()->BlueprintChoiceScreen.confirmation(data,true));});
        ClientPlayNetworking.registerGlobalReceiver(CopierPackets.SAVED,(client,handler,buf,sender)->{buf.readNbt();client.execute(()->client.setScreen(null));});
        ClientPlayNetworking.registerGlobalReceiver(CopierPackets.MODE_STARTED,(client,handler,buf,sender)->{buf.readNbt();client.execute(()->client.setScreen(null));});
        ClientPlayNetworking.registerGlobalReceiver(CopierPackets.SHEET,(client,handler,buf,sender)->{var tag=buf.readNbt();if(tag!=null)client.execute(()->client.setScreen(new BlueprintScreen(tag)));});
        KeeperBorders.register();
        ChestSortButton.register();
        ClientPlayNetworking.registerGlobalReceiver(PetRosterPackets.KEEPER_REGION,(client,handler,buf,sender)->{
            var data=buf.readNbt();if(data!=null) client.execute(()->KeeperBorders.update(data));
        });
        // Full-color custom egg sprites must not receive vanilla SpawnEggItem color multiplication.
        net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry.ITEM.register(
            (stack, tintIndex) -> 0xFFFFFF, Sinek.PET_EGGS.values().toArray(new net.minecraft.world.item.Item[0]));
        ClientPlayNetworking.registerGlobalReceiver(PetPouchPackets.OPEN,(client,handler,buf,sender)-> {
            CompoundTag data=buf.readNbt();
            if(data!=null) client.execute(()->client.setScreen(new PetPouchScreen(data)));
        });
        net.minecraft.client.gui.screens.MenuScreens.register(Sinek.DEPOT_MENU, DepotScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(Sinek.FOOD_BASKET_MENU,FoodBasketScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(EnergySystem.STATION_MENU,EnergyStationScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(EnergySystem.UPGRADE_MENU,EnergyUpgradeScreen::new);
        net.minecraft.client.gui.screens.MenuScreens.register(Sinek.BLUEPRINT_COPY_MENU,BlueprintCopyScreen::new);
        BlockEntityRendererRegistry.register(Sinek.WORK_CHEST_ENTITY, WorkChestRenderer::new);
        BlockEntityRendererRegistry.register(Sinek.FRIDGE_ENTITY, FridgeRenderer::new);
        for (WorkChestBlock block : Sinek.WORK_CHESTS.values()) {
            if (block.role() == ChestRole.FOOD) continue;
            WorkChestBlockEntity itemChest = new WorkChestBlockEntity(BlockPos.ZERO,
                block.defaultBlockState().setValue(WorkChestBlock.FACING, Direction.SOUTH));
            BuiltinItemRendererRegistry.INSTANCE.register(block.asItem(), (stack, mode, pose, buffers, light, overlay) ->
                Minecraft.getInstance().getBlockEntityRenderDispatcher().renderItem(itemChest, pose, buffers, light, overlay));
        }
        EntityModelLayerRegistry.registerModelLayer(SinekModel.LAYER, SinekModel::createBodyLayer);
        EntityModelLayerRegistry.registerModelLayer(PetModel.generatorLayer(),StoneGeneratorGeometry::create);
        EntityRendererRegistry.register(Sinek.SINEK_ENTITY, SinekRenderer::new);
        for (PetKind kind : PetKind.values()) {
            EntityModelLayerRegistry.registerModelLayer(PetModel.layer(kind), () -> PetGeometry.create(kind));
            EntityRendererRegistry.register(Sinek.PET_TYPES.get(kind), context -> new PetRenderer(context, kind));
        }
        ClientPlayNetworking.registerGlobalReceiver(PetPackets.OPEN, (client, handler, buf, responseSender) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> {
                if(data.getString("Kind").equals(PetKind.COPIER.id)) {CopierPreview.update(data);if(client.screen instanceof CopierScreen screen && screen.entityId()==data.getInt("EntityId")) screen.update(data);else if(!data.getBoolean("BuilderRefresh"))client.setScreen(new CopierScreen(data));return;}
                if(data.getBoolean("GeneratorScreen")) {if(client.screen instanceof MinerGeneratorScreen screen && screen.entityId()==data.getInt("EntityId"))screen.update(data);else if(!data.getBoolean("EnergyRefresh"))client.setScreen(new MinerGeneratorScreen(data));return;}
                if(data.getString("Kind").equals(PetKind.BUILDER.id)) {if(client.screen instanceof BuilderScreen screen && screen.entityId()==data.getInt("EntityId")) screen.update(data);else if(!data.getBoolean("BuilderRefresh")) client.setScreen(new BuilderScreen(data));return;}
                if(data.getString("Kind").equals(PetKind.ENERGY.id)) {if(client.screen instanceof EnergyPetScreen screen) screen.update(data);else if(!data.getBoolean("EnergyRefresh")) client.setScreen(new EnergyPetScreen(data));return;}
                if(client.screen instanceof FarmerSettingsScreen farmer && farmer.entityId()==data.getInt("EntityId")) {farmer.update(data);return;}
                KeeperBorders.update(data);
                if(client.screen instanceof PetResetScreen reset && reset.entityId()==data.getInt("EntityId")) {reset.update(data);return;}
                if(client.screen instanceof WoodSettingsScreen wood && wood.entityId()==data.getInt("EntityId")) {wood.update(data);return;}
                int page = client.screen instanceof PetScreen old && old.entityId() == data.getInt("EntityId")
                    ? old.page() : client.screen instanceof PetInventoryScreen inventory
                        && inventory.entityId() == data.getInt("EntityId") ? inventory.returnPage() : 0;
                boolean baskets = client.screen instanceof PetScreen old && old.entityId() == data.getInt("EntityId") && old.baskets();
                PetScreen screen = new PetScreen(data, page); screen.baskets(baskets); client.setScreen(screen);
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(PetPackets.INVENTORY, (client, handler, buf, responseSender) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> {
                if (client.screen instanceof PetInventoryScreen inventory && inventory.entityId() == data.getInt("EntityId")) {
                    inventory.update(data);
                } else if (data.getBoolean("Open") && client.screen instanceof PetScreen pet
                    && pet.entityId() == data.getInt("EntityId")) {
                    client.setScreen(new PetInventoryScreen(data, pet.page()));
                } else if(data.getBoolean("Open") && (client.screen instanceof CopierScreen || client.screen instanceof EnergyPetScreen || client.screen instanceof BuilderScreen || client.screen instanceof MinerGeneratorScreen)) {
                    client.setScreen(new PetInventoryScreen(data,0));
                }
            });
        });
        ROSTER_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.pet.pet_roster", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "category.pet"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PetHighlights.tick(client);
            while (ROSTER_KEY.consumeClick()) {
                if (client.player != null && client.screen == null
                    && ClientPlayNetworking.canSend(PetRosterPackets.REQUEST)) PetRosterScreen.request();
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(PetRosterPackets.OPEN, (client, handler, buf, responseSender) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> {
                PetHighlights.update(data);
                KeeperBorders.update(data);
                if (client.screen instanceof PetRosterScreen open) open.update(data);
                else client.setScreen(new PetRosterScreen(data));
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(PetRosterPackets.HIGHLIGHTS, (client, handler, buf, responseSender) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> PetHighlights.update(data));
        });
    }

    public static void prioritizeRosterKey(Minecraft client) {
        if (client.player == null || client.screen != null || client.getOverlay() != null || ROSTER_KEY == null) return;
        var social = client.options.keySocialInteractions;
        if (!ROSTER_KEY.isDefault() || !social.isDefault()
            || !ClientPlayNetworking.canSend(PetRosterPackets.REQUEST)) return;

        // Depending on the loader, one press can be queued on either or both matching bindings.
        if (ROSTER_KEY.consumeClick() | social.consumeClick()) {
            while (ROSTER_KEY.consumeClick() | social.consumeClick()) { }
            PetRosterScreen.request();
        }
    }
}

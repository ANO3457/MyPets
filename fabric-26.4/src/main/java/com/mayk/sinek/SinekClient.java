package com.mayk.sinek;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.nbt.CompoundTag;

public class SinekClient implements ClientModInitializer {
    private static KeyMapping ROSTER_KEY;

    private static <M extends AbstractContainerMenu, U extends net.minecraft.client.gui.screens.Screen & net.minecraft.client.gui.screens.inventory.MenuAccess<M>>
    void screen(MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory) {
        Registry.register(BuiltInClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(type), factory);
    }
    @Override
    public void onInitializeClient() {
        net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry.getInstance().register(EnergyParticles.ARC,WarmElectricParticle.Provider::new);
        Registry.register(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, WorkChestItemRenderer.TYPE_ID, WorkChestItemRenderer.Unbaked.MAP_CODEC);
        CopierPreview.register();
        PetClientPayloads.receive(CopierPackets.CHOOSE, (client, buf) ->{var data=buf.readNbt();if(data!=null)client.execute(()->client.gui.setScreen(new BlueprintChoiceScreen(data)));});
        PetClientPayloads.receive(CopierPackets.OVERWRITE, (client, buf) ->{var data=buf.readNbt();if(data!=null)client.execute(()->BlueprintChoiceScreen.confirmation(data,false));});
        PetClientPayloads.receive(CopierPackets.RESET_CONFIRM, (client, buf) ->{var data=buf.readNbt();if(data!=null)client.execute(()->BlueprintChoiceScreen.confirmation(data,true));});
        PetClientPayloads.receive(CopierPackets.SAVED, (client, buf) ->{buf.readNbt();client.execute(()->client.gui.setScreen(null));});
        PetClientPayloads.receive(CopierPackets.MODE_STARTED, (client, buf) ->{buf.readNbt();client.execute(()->client.gui.setScreen(null));});
        PetClientPayloads.receive(CopierPackets.SHEET, (client, buf) ->{var tag=buf.readNbt();if(tag!=null)client.execute(()->client.gui.setScreen(new BlueprintScreen(tag)));});
        KeeperBorders.register();
        ChestSortButton.register();
        PetClientPayloads.receive(PetRosterPackets.KEEPER_REGION, (client, buf) ->{
            var data=buf.readNbt();if(data!=null) client.execute(()->KeeperBorders.update(data));
        });
        // Spawn egg sprites are untinted: 26.x items only tint when their items/*.json asks for it.
        PetClientPayloads.receive(PetPouchPackets.OPEN, (client, buf) -> {
            CompoundTag data=buf.readNbt();
            if(data!=null) client.execute(()->client.gui.setScreen(new PetPouchScreen(data)));
        });
        screen(Sinek.DEPOT_MENU, DepotScreen::new);
        screen(Sinek.FOOD_BASKET_MENU,FoodBasketScreen::new);
        screen(EnergySystem.STATION_MENU,EnergyStationScreen::new);
        screen(EnergySystem.UPGRADE_MENU,EnergyUpgradeScreen::new);
        screen(Sinek.BLUEPRINT_COPY_MENU,BlueprintCopyScreen::new);
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Sinek.WORK_CHEST_ENTITY),
            (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<WorkChestBlockEntity, WorkChestRenderer.State>) WorkChestRenderer::new);
        Registry.register(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Sinek.FRIDGE_ENTITY),
            (net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider<FridgeBlockEntity, FridgeRenderer.State>) FridgeRenderer::new);
        ModelLayerRegistry.registerModelLayer(SinekModel.LAYER, SinekModel::createBodyLayer);
        ModelLayerRegistry.registerModelLayer(PetModel.generatorLayer(),StoneGeneratorGeometry::create);
        EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Sinek.SINEK_ENTITY, SinekRenderer::new);
        for (PetKind kind : PetKind.values()) {
            ModelLayerRegistry.registerModelLayer(PetModel.layer(kind), () -> PetGeometry.create(kind));
            EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, Sinek.PET_TYPES.get(kind), context -> new PetRenderer(context, kind));
        }
        PetClientPayloads.receive(PetPackets.OPEN, (client, buf) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> {
                if(data.getStringOr("Kind", "").equals(PetKind.COPIER.id)) {CopierPreview.update(data);if(client.gui.screen() instanceof CopierScreen screen && screen.entityId()==data.getIntOr("EntityId", 0)) screen.update(data);else if(!data.getBooleanOr("BuilderRefresh", false))client.gui.setScreen(new CopierScreen(data));return;}
                if(data.getBooleanOr("GeneratorScreen", false)) {if(client.gui.screen() instanceof MinerGeneratorScreen screen && screen.entityId()==data.getIntOr("EntityId", 0))screen.update(data);else if(!data.getBooleanOr("EnergyRefresh", false))client.gui.setScreen(new MinerGeneratorScreen(data));return;}
                if(data.getStringOr("Kind", "").equals(PetKind.BUILDER.id)) {if(client.gui.screen() instanceof BuilderScreen screen && screen.entityId()==data.getIntOr("EntityId", 0)) screen.update(data);else if(!data.getBooleanOr("BuilderRefresh", false)) client.gui.setScreen(new BuilderScreen(data));return;}
                if(data.getStringOr("Kind", "").equals(PetKind.ENERGY.id)) {if(client.gui.screen() instanceof EnergyPetScreen screen) screen.update(data);else if(!data.getBooleanOr("EnergyRefresh", false)) client.gui.setScreen(new EnergyPetScreen(data));return;}
                if(client.gui.screen() instanceof FarmerSettingsScreen farmer && farmer.entityId()==data.getIntOr("EntityId", 0)) {farmer.update(data);return;}
                KeeperBorders.update(data);
                if(client.gui.screen() instanceof PetResetScreen reset && reset.entityId()==data.getIntOr("EntityId", 0)) {reset.update(data);return;}
                if(client.gui.screen() instanceof WoodSettingsScreen wood && wood.entityId()==data.getIntOr("EntityId", 0)) {wood.update(data);return;}
                int page = client.gui.screen() instanceof PetScreen old && old.entityId() == data.getIntOr("EntityId", 0)
                    ? old.page() : client.gui.screen() instanceof PetInventoryScreen inventory
                        && inventory.entityId() == data.getIntOr("EntityId", 0) ? inventory.returnPage() : 0;
                boolean baskets = client.gui.screen() instanceof PetScreen old && old.entityId() == data.getIntOr("EntityId", 0) && old.baskets();
                PetScreen screen = new PetScreen(data, page); screen.baskets(baskets); client.gui.setScreen(screen);
            });
        });
        PetClientPayloads.receive(PetPackets.INVENTORY, (client, buf) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> {
                if (client.gui.screen() instanceof PetInventoryScreen inventory && inventory.entityId() == data.getIntOr("EntityId", 0)) {
                    inventory.update(data);
                } else if (data.getBooleanOr("Open", false) && client.gui.screen() instanceof PetScreen pet
                    && pet.entityId() == data.getIntOr("EntityId", 0)) {
                    client.gui.setScreen(new PetInventoryScreen(data, pet.page()));
                } else if(data.getBooleanOr("Open", false) && (client.gui.screen() instanceof CopierScreen || client.gui.screen() instanceof EnergyPetScreen || client.gui.screen() instanceof BuilderScreen || client.gui.screen() instanceof MinerGeneratorScreen)) {
                    client.gui.setScreen(new PetInventoryScreen(data,0));
                }
            });
        });
        ROSTER_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.pet.pet_roster", InputConstants.Type.KEYBOARD, InputConstants.KEY_P, KeyMapping.Category.register(Sinek.id("pet"))));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            PetHighlights.tick(client);
            while (ROSTER_KEY.consumeClick()) {
                if (client.player != null && client.gui.screen() == null
                    && ClientPlayNetworking.canSend(PetRosterPackets.REQUEST)) PetRosterScreen.request();
            }
        });
        PetClientPayloads.receive(PetRosterPackets.OPEN, (client, buf) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> {
                PetHighlights.update(data);
                KeeperBorders.update(data);
                if (client.gui.screen() instanceof PetRosterScreen open) open.update(data);
                else client.gui.setScreen(new PetRosterScreen(data));
            });
        });
        PetClientPayloads.receive(PetRosterPackets.HIGHLIGHTS, (client, buf) -> {
            CompoundTag data = buf.readNbt();
            if (data != null) client.execute(() -> PetHighlights.update(data));
        });
    }

    public static void prioritizeRosterKey(Minecraft client) {
        if (client.player == null || client.gui.screen() != null || client.gui.overlay() != null || ROSTER_KEY == null) return;
        var social = client.options.keyOtherPlayers;
        if (!ROSTER_KEY.isDefault() || !social.isDefault()
            || !ClientPlayNetworking.canSend(PetRosterPackets.REQUEST)) return;

        // Depending on the loader, one press can be queued on either or both matching bindings.
        if (ROSTER_KEY.consumeClick() | social.consumeClick()) {
            while (ROSTER_KEY.consumeClick() | social.consumeClick()) { }
            PetRosterScreen.request();
        }
    }
}

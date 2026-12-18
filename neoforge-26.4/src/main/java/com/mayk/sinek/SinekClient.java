package com.mayk.sinek;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.ClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.RegisterEvent;

public final class SinekClient {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Sinek.id("pet"));
    private static final KeyMapping ROSTER_KEY = new KeyMapping(
        "key.pet.pet_roster", InputConstants.Type.KEYBOARD, InputConstants.KEY_P, CATEGORY);

    private SinekClient() { }

    public static void register(IEventBus modBus) {
        modBus.addListener(SinekClient::onRegister);
        modBus.addListener(SinekClient::onRegisterLayers);
        modBus.addListener(SinekClient::onRegisterKeyMappings);
        NeoForge.EVENT_BUS.addListener(SinekClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(SinekClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(CopierPreview::render);
        NeoForge.EVENT_BUS.addListener(KeeperBorders::render);
        NeoForge.EVENT_BUS.addListener(ChestSortButton::onScreenInit);
    }

    private static <M extends AbstractContainerMenu, U extends net.minecraft.client.gui.screens.Screen & net.minecraft.client.gui.screens.inventory.MenuAccess<M>>
    void screen(RegisterEvent.RegisterHelper<MenuScreens.ScreenConstructor<?, ?>> helper, MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory) {
        helper.register(BuiltInRegistries.MENU.getKey(type), factory);
    }

    /** 26.x moved screens, renderers, particle providers and special item renderers into client registries. */
    private static void onRegister(RegisterEvent event) {
        event.register(ClientRegistries.MENU_SCREEN, helper -> {
            screen(helper, Sinek.DEPOT_MENU, DepotScreen::new);
            screen(helper, Sinek.FOOD_BASKET_MENU, FoodBasketScreen::new);
            screen(helper, EnergySystem.STATION_MENU, EnergyStationScreen::new);
            screen(helper, EnergySystem.UPGRADE_MENU, EnergyUpgradeScreen::new);
            screen(helper, Sinek.BLUEPRINT_COPY_MENU, BlueprintCopyScreen::new);
        });
        event.register(ClientRegistries.PARTICLE_PROVIDER, helper -> helper.register(BuiltInRegistries.PARTICLE_TYPE.getKey(EnergyParticles.ARC),
            net.minecraft.client.particle.ParticleResources.instantiateSpriteParticleRegistration(EnergyParticles.ARC, WarmElectricParticle.Provider::new)));
        event.register(ClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, helper ->
            helper.register(WorkChestItemRenderer.TYPE_ID, WorkChestItemRenderer.Unbaked.MAP_CODEC));
        event.register(ClientRegistries.BLOCK_ENTITY_RENDERER, helper -> {
            helper.register(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Sinek.WORK_CHEST_ENTITY),
                (BlockEntityRendererProvider<WorkChestBlockEntity, WorkChestRenderer.State>) WorkChestRenderer::new);
            helper.register(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Sinek.FRIDGE_ENTITY),
                (BlockEntityRendererProvider<FridgeBlockEntity, FridgeRenderer.State>) FridgeRenderer::new);
        });
        event.register(ClientRegistries.ENTITY_RENDERER, helper -> {
            helper.register(BuiltInRegistries.ENTITY_TYPE.getKey(Sinek.SINEK_ENTITY), (EntityRendererProvider<SinekEntity>) SinekRenderer::new);
            for (PetKind kind : PetKind.values())
                helper.register(BuiltInRegistries.ENTITY_TYPE.getKey(Sinek.PET_TYPES.get(kind)),
                    (EntityRendererProvider<PetEntity>) context -> new PetRenderer(context, kind));
        });
    }

    private static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SinekModel.LAYER, SinekModel::createBodyLayer);
        event.registerLayerDefinition(PetModel.generatorLayer(), StoneGeneratorGeometry::create);
        for (PetKind kind : PetKind.values()) {
            event.registerLayerDefinition(PetModel.layer(kind), () -> PetGeometry.create(kind));
        }
    }

    // Spawn egg sprites are untinted: 26.x items only tint when their items/*.json asks for it.

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(ROSTER_KEY);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        ChestSortButton.onClientTick(client);
        PetHighlights.tick(client);
        while (ROSTER_KEY.consumeClick()) {
            if (client.player != null && client.gui.screen() == null) PetRosterScreen.request();
        }
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CopierPreview.clear();
        KeeperBorders.clear();
    }

    static void handlePacket(Identifier channel, CompoundTag data) {
        var client = Minecraft.getInstance();
        if (channel.equals(CopierPackets.CHOOSE)) {
            if (data != null) client.gui.setScreen(new BlueprintChoiceScreen(data));
        } else if (channel.equals(CopierPackets.OVERWRITE)) {
            if (data != null) BlueprintChoiceScreen.confirmation(data, false);
        } else if (channel.equals(CopierPackets.RESET_CONFIRM)) {
            if (data != null) BlueprintChoiceScreen.confirmation(data, true);
        } else if (channel.equals(CopierPackets.SAVED) || channel.equals(CopierPackets.MODE_STARTED)) {
            client.gui.setScreen(null);
        } else if (channel.equals(CopierPackets.SHEET)) {
            if (data != null) client.gui.setScreen(new BlueprintScreen(data));
        } else if (channel.equals(PetRosterPackets.KEEPER_REGION)) {
            if (data != null) KeeperBorders.update(data);
        } else if (channel.equals(PetPouchPackets.OPEN)) {
            if (data != null) client.gui.setScreen(new PetPouchScreen(data));
        } else if (channel.equals(PetPackets.OPEN)) {
            if (data == null) return;
            if (data.getStringOr("Kind", "").equals(PetKind.COPIER.id)) {
                CopierPreview.update(data);
                if (client.gui.screen() instanceof CopierScreen screen && screen.entityId() == data.getIntOr("EntityId", 0)) screen.update(data);
                else if (!data.getBooleanOr("BuilderRefresh", false)) client.gui.setScreen(new CopierScreen(data));
                return;
            }
            if (data.getBooleanOr("GeneratorScreen", false)) {
                if (client.gui.screen() instanceof MinerGeneratorScreen screen && screen.entityId() == data.getIntOr("EntityId", 0)) screen.update(data);
                else if (!data.getBooleanOr("EnergyRefresh", false)) client.gui.setScreen(new MinerGeneratorScreen(data));
                return;
            }
            if (data.getStringOr("Kind", "").equals(PetKind.BUILDER.id)) {
                if (client.gui.screen() instanceof BuilderScreen screen && screen.entityId() == data.getIntOr("EntityId", 0)) screen.update(data);
                else if (!data.getBooleanOr("BuilderRefresh", false)) client.gui.setScreen(new BuilderScreen(data));
                return;
            }
            if (data.getStringOr("Kind", "").equals(PetKind.ENERGY.id)) {
                if (client.gui.screen() instanceof EnergyPetScreen screen) screen.update(data);
                else if (!data.getBooleanOr("EnergyRefresh", false)) client.gui.setScreen(new EnergyPetScreen(data));
                return;
            }
            if (client.gui.screen() instanceof FarmerSettingsScreen farmer && farmer.entityId() == data.getIntOr("EntityId", 0)) {
                farmer.update(data);
                return;
            }
            KeeperBorders.update(data);
            if (client.gui.screen() instanceof PetResetScreen reset && reset.entityId() == data.getIntOr("EntityId", 0)) {
                reset.update(data);
                return;
            }
            if (client.gui.screen() instanceof WoodSettingsScreen wood && wood.entityId() == data.getIntOr("EntityId", 0)) {
                wood.update(data);
                return;
            }
            int page = client.gui.screen() instanceof PetScreen old && old.entityId() == data.getIntOr("EntityId", 0)
                ? old.page() : client.gui.screen() instanceof PetInventoryScreen inventory
                    && inventory.entityId() == data.getIntOr("EntityId", 0) ? inventory.returnPage() : 0;
            boolean baskets = client.gui.screen() instanceof PetScreen old && old.entityId() == data.getIntOr("EntityId", 0) && old.baskets();
            PetScreen screen = new PetScreen(data, page);
            screen.baskets(baskets);
            client.gui.setScreen(screen);
        } else if (channel.equals(PetPackets.INVENTORY)) {
            if (data == null) return;
            if (client.gui.screen() instanceof PetInventoryScreen inventory && inventory.entityId() == data.getIntOr("EntityId", 0)) {
                inventory.update(data);
            } else if (data.getBooleanOr("Open", false) && client.gui.screen() instanceof PetScreen pet
                && pet.entityId() == data.getIntOr("EntityId", 0)) {
                client.gui.setScreen(new PetInventoryScreen(data, pet.page()));
            } else if (data.getBooleanOr("Open", false) && (client.gui.screen() instanceof CopierScreen || client.gui.screen() instanceof EnergyPetScreen
                || client.gui.screen() instanceof BuilderScreen || client.gui.screen() instanceof MinerGeneratorScreen)) {
                client.gui.setScreen(new PetInventoryScreen(data, 0));
            }
        } else if (channel.equals(PetRosterPackets.OPEN)) {
            if (data == null) return;
            PetHighlights.update(data);
            KeeperBorders.update(data);
            if (client.gui.screen() instanceof PetRosterScreen open) open.update(data);
            else client.gui.setScreen(new PetRosterScreen(data));
        } else if (channel.equals(PetRosterPackets.HIGHLIGHTS)) {
            if (data != null) PetHighlights.update(data);
        }
    }

    public static void prioritizeRosterKey(Minecraft client) {
        if (client.player == null || client.gui.screen() != null || client.gui.overlay() != null || ROSTER_KEY == null) return;
        var social = client.options.keyOtherPlayers;
        if (!ROSTER_KEY.isDefault() || !social.isDefault()) return;

        // Depending on the loader, one press can be queued on either or both matching bindings.
        if (ROSTER_KEY.consumeClick() | social.consumeClick()) {
            while (ROSTER_KEY.consumeClick() | social.consumeClick()) { }
            PetRosterScreen.request();
        }
    }
}

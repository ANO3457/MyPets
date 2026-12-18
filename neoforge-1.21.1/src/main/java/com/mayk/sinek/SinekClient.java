package com.mayk.sinek;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.IEventBus;

import org.lwjgl.glfw.GLFW;

public final class SinekClient {
    private static final KeyMapping ROSTER_KEY = new KeyMapping(
        "key.pet.pet_roster", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, "category.pet");

    private SinekClient() { }

    public static void register(IEventBus modBus) {
        modBus.addListener(SinekClient::onRegisterMenus);
        modBus.addListener(SinekClient::onRegisterClientExtensions);
        modBus.addListener(SinekClient::onRegisterParticles);
        modBus.addListener(SinekClient::onRegisterLayers);
        modBus.addListener(SinekClient::onRegisterRenderers);
        modBus.addListener(SinekClient::onRegisterItemColors);
        modBus.addListener(SinekClient::onRegisterKeyMappings);
        NeoForge.EVENT_BUS.addListener(SinekClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(SinekClient::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(CopierPreview::render);
        NeoForge.EVENT_BUS.addListener(KeeperBorders::render);
        NeoForge.EVENT_BUS.addListener(ChestSortButton::onScreenInit);
    }

    private static void onRegisterMenus(RegisterMenuScreensEvent event) {
            event.register(Sinek.DEPOT_MENU, DepotScreen::new);
            event.register(Sinek.FOOD_BASKET_MENU, FoodBasketScreen::new);
            event.register(EnergySystem.STATION_MENU, EnergyStationScreen::new);
            event.register(EnergySystem.UPGRADE_MENU, EnergyUpgradeScreen::new);
            event.register(Sinek.BLUEPRINT_COPY_MENU, BlueprintCopyScreen::new);
        }

    private static void onRegisterClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        for (var block : Sinek.WORK_CHESTS.values()) {
            event.registerItem(WorkChestItemRenderer.createExtension(() -> block), block.asItem());
        }
    }

    private static void onRegisterParticles(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(EnergyParticles.ARC, WarmElectricParticle.Provider::new);
    }

    private static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SinekModel.LAYER, SinekModel::createBodyLayer);
        event.registerLayerDefinition(PetModel.generatorLayer(), StoneGeneratorGeometry::create);
        for (PetKind kind : PetKind.values()) {
            event.registerLayerDefinition(PetModel.layer(kind), () -> PetGeometry.create(kind));
        }
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(Sinek.WORK_CHEST_ENTITY, WorkChestRenderer::new);
        event.registerBlockEntityRenderer(Sinek.FRIDGE_ENTITY, FridgeRenderer::new);
        event.registerEntityRenderer(Sinek.SINEK_ENTITY, SinekRenderer::new);
        for (PetKind kind : PetKind.values()) {
            event.registerEntityRenderer(Sinek.PET_TYPES.get(kind), context -> new PetRenderer(context, kind));
        }
    }

    private static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        // Full-color custom egg sprites must not receive vanilla SpawnEggItem color multiplication.
        event.register((stack, tintIndex) -> 0xFFFFFF,
            Sinek.PET_EGGS.values().toArray(new net.minecraft.world.item.Item[0]));
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ROSTER_KEY);
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        ChestSortButton.onClientTick(client);
        PetHighlights.tick(client);
        while (ROSTER_KEY.consumeClick()) {
            if (client.player != null && client.screen == null) PetRosterScreen.request();
        }
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CopierPreview.clear();
        KeeperBorders.clear();
    }

    static void handlePacket(ResourceLocation channel, CompoundTag data) {
        var client = Minecraft.getInstance();
        if (channel.equals(CopierPackets.CHOOSE)) {
            if (data != null) client.setScreen(new BlueprintChoiceScreen(data));
        } else if (channel.equals(CopierPackets.OVERWRITE)) {
            if (data != null) BlueprintChoiceScreen.confirmation(data, false);
        } else if (channel.equals(CopierPackets.RESET_CONFIRM)) {
            if (data != null) BlueprintChoiceScreen.confirmation(data, true);
        } else if (channel.equals(CopierPackets.SAVED) || channel.equals(CopierPackets.MODE_STARTED)) {
            client.setScreen(null);
        } else if (channel.equals(CopierPackets.SHEET)) {
            if (data != null) client.setScreen(new BlueprintScreen(data));
        } else if (channel.equals(PetRosterPackets.KEEPER_REGION)) {
            if (data != null) KeeperBorders.update(data);
        } else if (channel.equals(PetPouchPackets.OPEN)) {
            if (data != null) client.setScreen(new PetPouchScreen(data));
        } else if (channel.equals(PetPackets.OPEN)) {
            if (data == null) return;
            if (data.getString("Kind").equals(PetKind.COPIER.id)) {
                CopierPreview.update(data);
                if (client.screen instanceof CopierScreen screen && screen.entityId() == data.getInt("EntityId")) screen.update(data);
                else if (!data.getBoolean("BuilderRefresh")) client.setScreen(new CopierScreen(data));
                return;
            }
            if (data.getBoolean("GeneratorScreen")) {
                if (client.screen instanceof MinerGeneratorScreen screen && screen.entityId() == data.getInt("EntityId")) screen.update(data);
                else if (!data.getBoolean("EnergyRefresh")) client.setScreen(new MinerGeneratorScreen(data));
                return;
            }
            if (data.getString("Kind").equals(PetKind.BUILDER.id)) {
                if (client.screen instanceof BuilderScreen screen && screen.entityId() == data.getInt("EntityId")) screen.update(data);
                else if (!data.getBoolean("BuilderRefresh")) client.setScreen(new BuilderScreen(data));
                return;
            }
            if (data.getString("Kind").equals(PetKind.ENERGY.id)) {
                if (client.screen instanceof EnergyPetScreen screen) screen.update(data);
                else if (!data.getBoolean("EnergyRefresh")) client.setScreen(new EnergyPetScreen(data));
                return;
            }
            if (client.screen instanceof FarmerSettingsScreen farmer && farmer.entityId() == data.getInt("EntityId")) {
                farmer.update(data);
                return;
            }
            KeeperBorders.update(data);
            if (client.screen instanceof PetResetScreen reset && reset.entityId() == data.getInt("EntityId")) {
                reset.update(data);
                return;
            }
            if (client.screen instanceof WoodSettingsScreen wood && wood.entityId() == data.getInt("EntityId")) {
                wood.update(data);
                return;
            }
            int page = client.screen instanceof PetScreen old && old.entityId() == data.getInt("EntityId")
                ? old.page() : client.screen instanceof PetInventoryScreen inventory
                    && inventory.entityId() == data.getInt("EntityId") ? inventory.returnPage() : 0;
            boolean baskets = client.screen instanceof PetScreen old && old.entityId() == data.getInt("EntityId") && old.baskets();
            PetScreen screen = new PetScreen(data, page);
            screen.baskets(baskets);
            client.setScreen(screen);
        } else if (channel.equals(PetPackets.INVENTORY)) {
            if (data == null) return;
            if (client.screen instanceof PetInventoryScreen inventory && inventory.entityId() == data.getInt("EntityId")) {
                inventory.update(data);
            } else if (data.getBoolean("Open") && client.screen instanceof PetScreen pet
                && pet.entityId() == data.getInt("EntityId")) {
                client.setScreen(new PetInventoryScreen(data, pet.page()));
            } else if (data.getBoolean("Open") && (client.screen instanceof CopierScreen || client.screen instanceof EnergyPetScreen
                || client.screen instanceof BuilderScreen || client.screen instanceof MinerGeneratorScreen)) {
                client.setScreen(new PetInventoryScreen(data, 0));
            }
        } else if (channel.equals(PetRosterPackets.OPEN)) {
            if (data == null) return;
            PetHighlights.update(data);
            KeeperBorders.update(data);
            if (client.screen instanceof PetRosterScreen open) open.update(data);
            else client.setScreen(new PetRosterScreen(data));
        } else if (channel.equals(PetRosterPackets.HIGHLIGHTS)) {
            if (data != null) PetHighlights.update(data);
        }
    }

    public static void prioritizeRosterKey(Minecraft client) {
        if (client.player == null || client.screen != null || client.getOverlay() != null || ROSTER_KEY == null) return;
        var social = client.options.keySocialInteractions;
        if (!ROSTER_KEY.isDefault() || !social.isDefault()) return;

        // Depending on the loader, one press can be queued on either or both matching bindings.
        if (ROSTER_KEY.consumeClick() | social.consumeClick()) {
            while (ROSTER_KEY.consumeClick() | social.consumeClick()) { }
            PetRosterScreen.request();
        }
    }
}

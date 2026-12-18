package com.mayk.sinek;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;

public final class SinekClient {
    private static final KeyMapping.Category CATEGORY = new KeyMapping.Category(Sinek.id("pet"));
    private static final KeyMapping ROSTER_KEY = new KeyMapping(
        "key.pet.pet_roster", InputConstants.Type.KEYBOARD, InputConstants.KEY_P, CATEGORY);

    private SinekClient() { }

    public static void register(net.minecraftforge.eventbus.api.bus.BusGroup modBus) {
        // Runs after Sinek's own RegisterEvent listener for each registry; acts once everything it needs exists.
        net.minecraftforge.registries.RegisterEvent.getBus(modBus).addListener(event -> registerClientRegistries());
        EntityRenderersEvent.RegisterLayerDefinitions.BUS.addListener(SinekClient::onRegisterLayers);
        RegisterKeyMappingsEvent.BUS.addListener(SinekClient::onRegisterKeyMappings);
        TickEvent.ClientTickEvent.Post.BUS.addListener(SinekClient::onClientTick);
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(SinekClient::onLoggingOut);
        ScreenEvent.Init.Post.BUS.addListener(ChestSortButton::onScreenInit);
    }

    private static <M extends AbstractContainerMenu, U extends net.minecraft.client.gui.screens.Screen & net.minecraft.client.gui.screens.inventory.MenuAccess<M>>
    void screen(MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> factory) {
        add(BuiltInClientRegistries.MENU_SCREEN, BuiltInRegistries.MENU.getKey(type), factory);
    }

    /**
     * 26.x moved screens, renderers, particle providers and special item renderers into client registries.
     * Forge 67.0.0 fires no RegisterEvent for them and they are already frozen, so open each one briefly.
     * Runs during mod registration, before the first resource reload reads them.
     */
    private static boolean clientRegistered;

    private static void registerClientRegistries() {
        if (clientRegistered || Sinek.DEPOT_MENU == null || Sinek.FOOD_BASKET_MENU == null || Sinek.BLUEPRINT_COPY_MENU == null
            || EnergySystem.STATION_MENU == null || EnergySystem.UPGRADE_MENU == null || EnergyParticles.ARC == null
            || Sinek.WORK_CHEST_ENTITY == null || Sinek.FRIDGE_ENTITY == null || Sinek.SINEK_ENTITY == null
            || Sinek.PET_TYPES.size() != PetKind.values().length) return;
        clientRegistered = true;
        screen(Sinek.DEPOT_MENU, DepotScreen::new);
        screen(Sinek.FOOD_BASKET_MENU, FoodBasketScreen::new);
        screen(EnergySystem.STATION_MENU, EnergyStationScreen::new);
        screen(EnergySystem.UPGRADE_MENU, EnergyUpgradeScreen::new);
        screen(Sinek.BLUEPRINT_COPY_MENU, BlueprintCopyScreen::new);
        open(BuiltInClientRegistries.PARTICLE_PROVIDER, registry -> com.mayk.sinek.mixin.ParticleResourcesAccess.mypets$registerSprite(
            (net.minecraft.core.WritableRegistry<net.minecraft.client.particle.ParticleProvider<?>>) registry, EnergyParticles.ARC, WarmElectricParticle.Provider::new));
        add(BuiltInClientRegistries.SPECIAL_MODEL_RENDERER_TYPE, WorkChestItemRenderer.TYPE_ID, WorkChestItemRenderer.Unbaked.MAP_CODEC);
        add(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Sinek.WORK_CHEST_ENTITY),
            (BlockEntityRendererProvider<WorkChestBlockEntity, WorkChestRenderer.State>) WorkChestRenderer::new);
        add(BuiltInClientRegistries.BLOCK_ENTITY_RENDERER, BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(Sinek.FRIDGE_ENTITY),
            (BlockEntityRendererProvider<FridgeBlockEntity, FridgeRenderer.State>) FridgeRenderer::new);
        add(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(Sinek.SINEK_ENTITY), (EntityRendererProvider<SinekEntity>) SinekRenderer::new);
        for (PetKind kind : PetKind.values())
            add(BuiltInClientRegistries.ENTITY_RENDERER, BuiltInRegistries.ENTITY_TYPE.getKey(Sinek.PET_TYPES.get(kind)),
                (EntityRendererProvider<PetEntity>) context -> new PetRenderer(context, kind));
    }

    private static <T> void add(net.minecraft.core.Registry<T> registry, Identifier id, T value) {
        open(registry, open -> net.minecraft.core.Registry.register(open, id, value));
    }

    /** Client registries are frozen after bootstrap; Forge's MappedRegistry patch allows a brief unfreeze. */
    private static <T> void open(net.minecraft.core.Registry<T> registry, java.util.function.Consumer<net.minecraft.core.Registry<T>> action) {
        var mapped = (net.minecraft.core.MappedRegistry<T>) registry;
        mapped.unfreeze();
        try {
            action.accept(registry);
        } finally {
            mapped.freeze();
        }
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
        // Forge sorts categories that vanilla does not know by their translated name.
        event.register(ROSTER_KEY);
    }

    private static void onClientTick(TickEvent.ClientTickEvent.Post event) {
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

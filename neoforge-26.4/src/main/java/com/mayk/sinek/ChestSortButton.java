package com.mayk.sinek;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.neoforged.neoforge.client.event.ScreenEvent;

final class ChestSortButton {
    private static Screen activeScreen;
    private static Button activeButton;
    private static ChestMenu activeMenu;

    static void onScreenInit(ScreenEvent.Init.Post event) {
        Screen screen = event.getScreen();
        if (!(screen instanceof ContainerScreen || screen instanceof DepotScreen || screen instanceof FoodBasketScreen)
            || !(screen instanceof AbstractContainerScreen<?> container) || !(container.getMenu() instanceof ChestMenu menu)) {
            if (screen == activeScreen) clear();
            return;
        }
        int guiHeight = screen instanceof DepotScreen ? 248 : 114 + menu.getRowCount() * 18;
        var button = Button.builder(Component.translatable("gui.pet.sort"), clicked -> {
            if (!menu.getCarried().isEmpty() || Minecraft.getInstance().getConnection() == null) return;
            SinekNetwork.sendToServer(new SinekNetwork.C2SChestSort(menu.containerId));
        }).bounds((screen.width + 176) / 2 + 2, (screen.height - guiHeight) / 2 + 5, 54, 20)
            .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("gui.pet.sort.tooltip"))).build();
        event.addListener(button);
        activeScreen = screen;
        activeButton = button;
        activeMenu = menu;
    }

    static void onClientTick(Minecraft client) {
        if (activeScreen == null) return;
        if (client.gui.screen() != activeScreen) {
            clear();
            return;
        }
        activeButton.active = activeMenu.getCarried().isEmpty() && client.getConnection() != null;
    }

    private static void clear() {
        activeScreen = null;
        activeButton = null;
        activeMenu = null;
    }
}

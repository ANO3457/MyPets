package com.mayk.sinek;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;

final class ChestSortButton {
    static void register() {
        ScreenEvents.AFTER_INIT.register((client,screen,width,height)-> {
            if(!(screen instanceof ContainerScreen || screen instanceof DepotScreen || screen instanceof FoodBasketScreen)
                || !(screen instanceof AbstractContainerScreen<?> container) || !(container.getMenu() instanceof ChestMenu menu)) return;
            int guiHeight=screen instanceof DepotScreen?248:114+menu.getRowCount()*18;
            var button=Button.builder(Component.translatable("gui.pet.sort"),clicked-> {
                if(!menu.getCarried().isEmpty() || !ClientPlayNetworking.canSend(ChestSortPackets.SORT)) return;
                var packet=FriendlyByteBufs.create();packet.writeVarInt(menu.containerId);PetClientPayloads.send(ChestSortPackets.SORT,packet);
            }).bounds((width+176)/2+2,(height-guiHeight)/2+5,54,20)
                .tooltip(Tooltip.create(Component.translatable("gui.pet.sort.tooltip"))).build();
            Screens.getWidgets(screen).add(button);
            ScreenEvents.afterTick(screen).register(current->button.active=menu.getCarried().isEmpty() && ClientPlayNetworking.canSend(ChestSortPackets.SORT));
        });
    }
}

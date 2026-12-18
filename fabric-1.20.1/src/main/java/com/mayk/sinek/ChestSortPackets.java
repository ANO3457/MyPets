package com.mayk.sinek;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ChestMenu;

final class ChestSortPackets {
    static final net.minecraft.resources.ResourceLocation SORT=Sinek.id("chest_sort");
    static void register() {
        ServerPlayNetworking.registerGlobalReceiver(SORT,(server,player,handler,buf,sender)-> {
            int menuId=buf.readVarInt();server.execute(()->sortOpen(player,menuId));
        });
    }
    static boolean sortOpen(ServerPlayer player,int menuId) {
        var menu=player.containerMenu;
        if(menu.containerId!=menuId || !(menu instanceof ChestMenu chest) || !menu.stillValid(player)
            || !menu.getCarried().isEmpty() || player.isSpectator()) return false;
        var storage=chest.getContainer();
        if(storage instanceof DepotPageContainer page) storage=page.storage();
        if(!ChestSorting.sort(storage)) return false;
        menu.broadcastFullState();return true;
    }
}

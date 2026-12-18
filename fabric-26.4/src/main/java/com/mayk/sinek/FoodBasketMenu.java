package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;

/** Standard four-row storage plus a live server-authoritative feeder count. */
public final class FoodBasketMenu extends ChestMenu {
    private final ContainerData count;
    private ServerLevel level;
    private BlockPos pos;
    public FoodBasketMenu(int id,Inventory inventory) {this(id,inventory,new SimpleContainer(36));}
    private FoodBasketMenu(int id,Inventory inventory,Container storage) {
        super(Sinek.FOOD_BASKET_MENU,id,inventory,storage,4);count=new SimpleContainerData(2);addDataSlots(count);
    }
    FoodBasketMenu(int id,Inventory inventory,Container storage,ServerLevel level,BlockPos pos) {
        this(id,inventory,storage);this.level=level;this.pos=pos.immutable();refreshCount();
    }
    private void refreshCount() {
        if(level==null)return;int total=PetRosterData.get(level.getServer()).foodUsers(level,pos);
        count.set(0,total&65535);count.set(1,total>>>16);
    }
    public int linkedPets() {return (count.get(0)&65535)|((count.get(1)&65535)<<16);}
    @Override public void broadcastChanges() {refreshCount();super.broadcastChanges();}
    @Override public void broadcastFullState() {refreshCount();super.broadcastFullState();}
}

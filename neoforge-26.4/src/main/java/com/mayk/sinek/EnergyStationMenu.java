package com.mayk.sinek;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class EnergyStationMenu extends AbstractContainerMenu {
    private final Container storage;
    private final EnergyStationBlockEntity station;
    private final ContainerData data=new SimpleContainerData(18);
    public EnergyStationMenu(int id,Inventory inventory) {this(id,inventory,new SimpleContainer(6),null);}
    EnergyStationMenu(int id,Inventory inventory,EnergyStationBlockEntity station) {this(id,inventory,station,station);}
    private EnergyStationMenu(int id,Inventory inventory,Container storage,EnergyStationBlockEntity station) {
        super(EnergySystem.STATION_MENU,id);this.storage=storage;this.station=station;
        for(int i=0;i<5;i++) addSlot(new Slot(storage,i,i<4?36+i*18:150,EnergyStationLayout.FUEL_Y,Slot.Section.CONTAINER) {@Override public boolean mayPlace(ItemStack stack) {return EnergyStationBlockEntity.fuelTicks(stack)>0;}});
        addSlot(new Slot(storage,5,204,EnergyStationLayout.FUEL_Y,Slot.Section.CONTAINER) {@Override public boolean mayPlace(ItemStack stack) {return false;}});
        EnergyUpgradeMenu.playerSlots(this,inventory,48,EnergyStationLayout.INVENTORY_Y);addDataSlots(data);refresh();
    }
    private void value(int index,int value) {data.set(index*2,value&65535);data.set(index*2+1,value>>>16);}
    void addPlayer(Inventory inventory,int x,int y) {for(int row=0;row<3;row++) for(int col=0;col<9;col++) addSlot(new Slot(inventory,col+row*9+9,x+col*18,y+row*18,Slot.Section.INVENTORY));for(int col=0;col<9;col++) addSlot(new Slot(inventory,col,x+col*18,y+58,Slot.Section.HOTBAR));}
    int value(int index) {return (data.get(index*2)&65535)|((data.get(index*2+1)&65535)<<16);}
    private void refresh() {if(station!=null) {value(0,(int)station.energy);value(1,station.capacity());value(2,station.burnRemaining);value(3,station.burnTotal);value(4,station.generated);value(5,station.output());value(6,station.status);value(7,station.stage);value(8,station.petId==null?0:1);}}
    @Override public void broadcastChanges() {refresh();super.broadcastChanges();}
    @Override public void broadcastFullState() {refresh();super.broadcastFullState();}
    @Override public boolean stillValid(Player player) {return storage.stillValid(player);}
    @Override public ItemStack quickMoveStack(Player player,int index) {
        var slot=slots.get(index);if(!slot.hasItem()) return ItemStack.EMPTY;
        var stack=slot.getItem();var original=stack.copy();
        if(index<6) {if(!moveItemStackTo(stack,6,slots.size(),true)) return ItemStack.EMPTY;}
        else if(EnergyStationBlockEntity.fuelTicks(stack)<=0 || !moveItemStackTo(stack,0,5,false)) return ItemStack.EMPTY;
        if(stack.isEmpty()) slot.set(ItemStack.EMPTY);else slot.setChanged();return original;
    }
    @Override public boolean clickMenuButton(Player player,int button) {
        if(button!=0 || station==null || !stillValid(player) || !station.canUse(player)) return false;
        if(station.petId!=null && station.getLevel() instanceof net.minecraft.server.level.ServerLevel level && level.getEntity(station.petId) instanceof PetEntity pet) EnergySystem.unbind(pet);
        station.petId=null;station.petName="";station.setChanged();return true;
    }
}

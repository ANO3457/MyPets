package com.mayk.sinek;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class EnergyUpgradeMenu extends AbstractContainerMenu {
    private final PetEntity pet;
    private final Container materials;
    private final ContainerData data=new SimpleContainerData(2);
    public EnergyUpgradeMenu(int id,Inventory inventory) {this(id,inventory,null);}
    EnergyUpgradeMenu(int id,Inventory inventory,PetEntity pet) {
        super(EnergySystem.UPGRADE_MENU,id);this.pet=pet;materials=pet==null?new SimpleContainer(3):pet.energy().materials;
        addDataSlots(data);refresh();
        for(int i=0;i<3;i++) {final int slot=i;addSlot(new Slot(materials,i,74+i*46,91,Slot.Section.CONTAINER) {
            @Override public boolean mayPlace(ItemStack stack) {var wanted=EnergyPetState.requirements(upgrade())[slot];return !wanted.isEmpty() && ItemStack.isSameItemSameComponents(wanted,stack);}
            @Override public int getMaxStackSize() {var wanted=EnergyPetState.requirements(upgrade())[slot];return wanted.isEmpty()?64:wanted.getCount();}
        });}
        playerSlots(this,inventory,48,154);
    }
    // Protected addSlot cannot be accessed on another menu instance.
    static void playerSlots(AbstractContainerMenu menu,Inventory inventory,int x,int y) {
        if(menu instanceof EnergyUpgradeMenu upgrades) upgrades.addPlayer(inventory,x,y);
        else if(menu instanceof EnergyStationMenu station) station.addPlayer(inventory,x,y);
    }
    void addPlayer(Inventory inventory,int x,int y) {for(int row=0;row<3;row++) for(int col=0;col<9;col++) addSlot(new Slot(inventory,col+row*9+9,x+col*18,y+row*18,Slot.Section.INVENTORY));for(int col=0;col<9;col++) addSlot(new Slot(inventory,col,x+col*18,y+58,Slot.Section.HOTBAR));}
    int upgrade() {return data.get(0);}
    int mastery() {return data.get(1);}
    boolean ready() {
        if(mastery()<3 || upgrade()>=3) return false;var wanted=EnergyPetState.requirements(upgrade());
        for(int i=0;i<3;i++) if(!ItemStack.isSameItemSameComponents(wanted[i],materials.getItem(i)) || materials.getItem(i).getCount()<wanted[i].getCount()) return false;return true;
    }
    private void refresh() {if(pet!=null) {data.set(0,pet.energy().upgrade);data.set(1,pet.workLevel());}}
    @Override public void broadcastChanges() {refresh();super.broadcastChanges();}
    @Override public void broadcastFullState() {refresh();super.broadcastFullState();}
    @Override public boolean clickMenuButton(Player player,int button) {
        if(button!=0 || pet==null || !stillValid(player)) return false;
        boolean result=pet.energy().upgrade(pet);refresh();return result;
    }
    @Override public boolean stillValid(Player player) {return pet==null || pet.isAlive() && !pet.isRemoved() && pet.ownedBy(player) && pet.level()==player.level() && pet.distanceToSqr(player)<=64D*64;}
    @Override public ItemStack quickMoveStack(Player player,int index) {
        var slot=slots.get(index);if(!slot.hasItem()) return ItemStack.EMPTY;var stack=slot.getItem();var original=stack.copy();
        if(index<3) {if(!moveItemStackTo(stack,3,slots.size(),true)) return ItemStack.EMPTY;}
        else {boolean moved=false;for(int i=0;i<3;i++) if(slots.get(i).mayPlace(stack)) moved|=moveItemStackTo(stack,i,i+1,false);if(!moved) return ItemStack.EMPTY;}
        if(stack.isEmpty()) slot.set(ItemStack.EMPTY);else slot.setChanged();return original;
    }
}

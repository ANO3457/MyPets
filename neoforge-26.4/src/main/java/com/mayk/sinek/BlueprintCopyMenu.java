package com.mayk.sinek;

import java.util.UUID;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;

public final class BlueprintCopyMenu extends AbstractContainerMenu {
    private final PetEntity pet;
    final SimpleContainer papers=new SimpleContainer(3);
    public BlueprintCopyMenu(int id,Inventory inventory){this(id,inventory,null);}
    BlueprintCopyMenu(int id,Inventory inventory,PetEntity pet){
        super(Sinek.BLUEPRINT_COPY_MENU,id);this.pet=pet;
        for(int i=0;i<3;i++){final int at=i;addSlot(new Slot(papers,i,35+i*64,45,Slot.Section.CONTAINER){
            @Override public boolean mayPlace(ItemStack stack){return at<2 && stack.is(Sinek.BLUEPRINT) && filled(stack)==(at==0);}
            @Override public int getMaxStackSize(){return 1;}
        });}
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,col+row*9+9,27+col*18,112+row*18,Slot.Section.INVENTORY));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,27+col*18,170,Slot.Section.HOTBAR));
    }
    static boolean filled(ItemStack stack){return PetItemData.has(stack) && PetItemData.nullable(stack).contains("Blueprint");}
    boolean ready(){return slots.get(0).mayPlace(papers.getItem(0)) && slots.get(1).mayPlace(papers.getItem(1)) && papers.getItem(2).isEmpty();}
    @Override public boolean clickMenuButton(Player player,int button){
        if(button!=0 || pet==null || !stillValid(player) || !ready())return false;
        var source=papers.getItem(0);
        try{BlueprintData.load(PetItemData.nullable(source).getCompoundOrEmpty("Blueprint"));}catch(IllegalArgumentException ex){return false;}
        CopySelection.sheetId(source);var copy=source.copyWithCount(1);PetItemData.edit(copy, tagData -> PetCompat.putUUID(tagData, "SheetId",UUID.randomUUID()));
        papers.removeItem(1,1);papers.setItem(2,copy);broadcastChanges();return true;
    }
    @Override public boolean stillValid(Player player){return pet==null || pet.isAlive() && !pet.isRemoved() && pet.ownedBy(player) && pet.level()==player.level() && pet.distanceToSqr(player)<=64D*64;}
    @Override public void removed(Player player){super.removed(player);if(!player.level().isClientSide())clearContainer(player,papers);}
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(index<0 || index>=slots.size())return ItemStack.EMPTY;var slot=slots.get(index);if(!slot.hasItem())return ItemStack.EMPTY;
        var stack=slot.getItem();var original=stack.copy();
        if(index<3){if(!moveItemStackTo(stack,3,slots.size(),true))return ItemStack.EMPTY;}
        else {int dest=filled(stack)?0:1;if(!slots.get(dest).mayPlace(stack) || !moveItemStackTo(stack,dest,dest+1,false))return ItemStack.EMPTY;}
        if(stack.isEmpty())slot.set(ItemStack.EMPTY);else slot.setChanged();slot.onTake(player,stack);return original;
    }
}

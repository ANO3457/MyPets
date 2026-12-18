package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class FridgeBlockEntity extends RandomizableContainerBlockEntity {
    private NonNullList<ItemStack> items=NonNullList.withSize(27,ItemStack.EMPTY);
    private int viewers;
    private float openness,previousOpenness;
    private java.util.List<FridgeShelves.Group> displayedShelves;
    public FridgeBlockEntity(BlockPos pos,BlockState state) {super(Sinek.FRIDGE_ENTITY,pos,state);}
    @Override public int getContainerSize() {return 27;}
    @Override protected NonNullList<ItemStack> getItems() {return items;}
    @Override protected void setItems(NonNullList<ItemStack> value) {items=value;}
    java.util.List<FridgeShelves.Group> shelfGroups() {
        if(displayedShelves!=null) return displayedShelves;
        var inventory=level==null?this:FridgeBlock.inventory(level,worldPosition);
        var all=FridgeShelves.groups(inventory==null?this:inventory);
        int offset=getBlockState().getValue(FridgeBlock.PART)==FridgeBlock.Part.LOWER?6:0;
        return all.stream().skip(offset).limit(6).toList();
    }
    static void clientTick(net.minecraft.world.level.Level level,BlockPos pos,BlockState state,FridgeBlockEntity fridge) {
        fridge.previousOpenness=fridge.openness;
        fridge.openness=FridgeDoorMotion.next(fridge.openness,state.getValue(FridgeBlock.OPEN));
    }
    float doorAngle(float partialTick) {return FridgeDoorMotion.angle(previousOpenness,openness,partialTick);}
    @Override public void setChanged() {
        super.setChanged();
        if(level!=null && !level.isClientSide() && level.getBlockEntity(worldPosition)==this) {
            level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);
            var partner=FridgeBlock.partner(level,worldPosition);
            if(partner!=null) {var state=level.getBlockState(partner);level.sendBlockUpdated(partner,state,state,2);}
        }
    }
    @Override public CompoundTag getUpdateTag(net.minecraft.core.HolderGetter.Provider registries) {
        var tag=new CompoundTag();var groups=new net.minecraft.nbt.ListTag();
        for(var group:shelfGroups()) {
            var entry=new CompoundTag();entry.put("Item",PetCompat.saveStack(registries,group.item()));
            entry.putIntArray("Counts",group.counts().stream().mapToInt(Integer::intValue).toArray());groups.add(entry);
        }
        tag.put("ShelfGroups",groups);return tag;
    }
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }
    @Override protected Component getDefaultName() {return Component.translatable("block.pet.buzdolabi");}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inventory) {return ChestMenu.threeRows(id,inventory,this);}
    @Override public void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);items=NonNullList.withSize(27,ItemStack.EMPTY);
        var tag=PetCompat.read(input);var registries=input.lookup();
        if(!tryLoadLootTable(input)) ContainerHelper.loadAllItems(input, items);
        displayedShelves=null;
        if(tag.contains("ShelfGroups")) {
            var groups=new java.util.ArrayList<FridgeShelves.Group>();var entries=tag.getListOrEmpty("ShelfGroups");
            for(int i=0;i<Math.min(6,entries.size());i++) {
                var entry=entries.getCompoundOrEmpty(i);var item=PetCompat.parseStack(registries, entry.getCompoundOrEmpty("Item"));
                if(item.isEmpty()) continue;
                var counts=java.util.Arrays.stream(entry.getIntArray("Counts").orElseGet(() -> new int[0])).limit(54).filter(n->n>0 && n<=item.getMaxStackSize()).boxed().toList();
                if(!counts.isEmpty()) groups.add(new FridgeShelves.Group(item,counts));
            }
            displayedShelves=groups;
        }
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);if(!trySaveLootTable(output)) ContainerHelper.saveAllItems(output, items);
    }
    @Override public void startOpen(net.minecraft.world.entity.ContainerUser user) {if(!user.getLivingEntity().isSpectator()) {viewers++;updateOpen();}}
    @Override public void stopOpen(net.minecraft.world.entity.ContainerUser user) {if(!user.getLivingEntity().isSpectator()) {viewers=Math.max(0,viewers-1);updateOpen();}}
    /** Was FridgeBlock.onRemove before 26.x. */
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if(level instanceof net.minecraft.server.level.ServerLevel server)
            for(var player:server.players()) if(player.containerMenu.slots.stream().anyMatch(slot->slot.container==this
                || slot.container instanceof net.minecraft.world.CompoundContainer pair && pair.contains(this))) player.closeContainer();
        net.minecraft.world.Containers.dropContents(level,pos,this);
    }
    void updateOpen() {
        if(level==null || level.isClientSide() || level.getBlockEntity(worldPosition)!=this) return;
        var state=level.getBlockState(worldPosition);if(!(state.getBlock() instanceof FridgeBlock)) return;
        boolean open=viewers>0;
        if(state.getValue(FridgeBlock.OPEN)!=open) {
            level.setBlock(worldPosition,state.setValue(FridgeBlock.OPEN,open),3);
            level.playSound(null,worldPosition,open?net.minecraft.sounds.SoundEvents.IRON_DOOR_OPEN:net.minecraft.sounds.SoundEvents.IRON_DOOR_CLOSE,
                net.minecraft.sounds.SoundSource.BLOCKS,.3F,1.4F);
        }
    }

    private net.minecraftforge.common.util.LazyOptional<net.minecraftforge.items.IItemHandler> itemCap;
    private net.minecraft.world.level.block.entity.BlockEntity cachedPartner;

    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, net.minecraft.core.Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && !remove) {
            BlockPos partnerPos = level == null ? null : FridgeBlock.partner(level, worldPosition);
            net.minecraft.world.level.block.entity.BlockEntity partnerBe =
                partnerPos != null && level != null ? level.getBlockEntity(partnerPos) : null;
            if (itemCap == null || !itemCap.isPresent() || cachedPartner != partnerBe) {
                if (itemCap != null) itemCap.invalidate();
                cachedPartner = partnerBe;
                net.minecraft.world.Container storage = level == null ? this : FridgeBlock.inventory(level, worldPosition);
                net.minecraft.world.Container target = storage != null ? storage : this;
                itemCap = net.minecraftforge.common.util.LazyOptional.of(() -> new net.minecraftforge.items.wrapper.InvWrapper(target));
            }
            return itemCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        if (itemCap != null) {
            itemCap.invalidate();
            itemCap = null;
        }
        cachedPartner = null;
    }

    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        invalidateCaps();
    }
}

package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.util.Mth;

public class WorkChestBlockEntity extends RandomizableContainerBlockEntity implements LidBlockEntity {
    private NonNullList<ItemStack> items;
    private int tier;
    private boolean stoneGenerator;
    boolean stoneGenerator(){return stoneGenerator;}
    void stoneGenerator(boolean value) {
        if(stoneGenerator==value)return;stoneGenerator=value;setChanged();
        if(level!=null)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
    }
    int tier() {return tier;}
    void upgradeTier(int requested) {
        requested=PetMastery.level(requested);
        if(requested<=tier || !(getBlockState().getBlock() instanceof WorkChestBlock block) || block.role()==ChestRole.FOOD) return;
        if(level instanceof ServerLevel server) for(var player:server.players())
            if(player.containerMenu.slots.stream().anyMatch(slot->slot.container==this
                || slot.container instanceof net.minecraft.world.CompoundContainer pair && pair.contains(this)
                || slot.container instanceof DepotPageContainer page && page.uses(this))) player.closeContainer();
        var expanded=NonNullList.withSize(ChestMastery.size(block.role(),requested),ItemStack.EMPTY);
        for(int i=0;i<items.size();i++) expanded.set(i,items.get(i));
        items=expanded;tier=requested;setChanged();invalidateCaps();
        if(level!=null) level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
    }
    private float openness;
    private float previousOpenness;
    private int viewers;
    private int petUsers;
    private boolean legacyPairCheck;
    boolean needsLegacyPairCheck() { return legacyPairCheck; }

    public WorkChestBlockEntity(BlockPos pos, BlockState state) {
        super(Sinek.WORK_CHEST_ENTITY, pos, state);
        items = NonNullList.withSize(size(state), ItemStack.EMPTY);
    }

    static int size(BlockState state) {
        if (state.getBlock() instanceof WorkChestBlock block) {
            if (block.role() == ChestRole.FOOD) return 36;
            if (block.role() == ChestRole.COURIER) return 54;
        }
        return 27;
    }

    @Override public int getContainerSize() { return items.size(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> value) { items = value; }
    @Override protected Component getDefaultName() {
        String name=stoneGenerator?"Taş jeneratörü":getBlockState().getBlock() instanceof WorkChestBlock block?block.role().title:"Görev sandığı";
        return tier==0?PetText.text(name):PetText.message(name.equals("Ana depo")?"ui.pet.kademe_ad":"ui.pet.kademe_sandik",tier,PetText.text(name));
    }
    @Override protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        if(level instanceof ServerLevel server && getBlockState().getBlock() instanceof WorkChestBlock block && block.role()==ChestRole.FOOD)
            return new FoodBasketMenu(id,inventory,this,server,getBlockPos());
        if(items.size()>54) return new DepotMenu(id,inventory,this);
        return new ChestMenu(new MenuType[]{MenuType.GENERIC_9x3,MenuType.GENERIC_9x4,MenuType.GENERIC_9x5,MenuType.GENERIC_9x6}[items.size()/9-3],id,inventory,this,items.size()/9);
    }
    @Override public void startOpen(net.minecraft.world.entity.ContainerUser user) {
        if (level instanceof ServerLevel serverLevel && !user.getLivingEntity().isSpectator()) {
            viewers++;
            updateOpen(serverLevel);
        }
    }
    @Override public void stopOpen(net.minecraft.world.entity.ContainerUser user) {
        if (level instanceof ServerLevel serverLevel && !user.getLivingEntity().isSpectator()) {
            viewers = Math.max(0, viewers - 1);
            updateOpen(serverLevel);
            if (viewers == 0 && petUsers == 0
                && (!(getBlockState().getBlock() instanceof WorkChestBlock block) || block.role() != ChestRole.FOOD))
                serverLevel.playSound(null, worldPosition, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1F);
        }
    }
    public void setPetOpen(boolean open) {
        petUsers = Math.max(0, petUsers + (open ? 1 : -1));
        if (level instanceof ServerLevel serverLevel) updateOpen(serverLevel);
    }
    private void updateOpen(ServerLevel serverLevel) {
        // A player may still close a menu after its chest was broken. Never recreate that block.
        if (serverLevel.getBlockEntity(worldPosition) != this
            || !serverLevel.getBlockState(worldPosition).is(getBlockState().getBlock())) return;
        boolean open = viewers > 0 || petUsers > 0;
        BlockState state = getBlockState();
        if (state.getValue(WorkChestBlock.OPEN) != open)
            serverLevel.setBlock(worldPosition, state.setValue(WorkChestBlock.OPEN, open), 3);
    }
    public static void serverTick(Level level, BlockPos pos, BlockState state, WorkChestBlockEntity chest) {
        if(level.getGameTime()%20L==0L) ChestExpansion.tick((ServerLevel)level,pos);
        if (chest.legacyPairCheck && level.getGameTime() % 20L == 0L
            && WorkChestAccess.repairLegacyPair((ServerLevel) level, pos)) {
            chest.legacyPairCheck = false;
            chest.setChanged();
        }
        chest.updateOpen((ServerLevel) level);
    }
    public static void clientTick(Level level, BlockPos pos, BlockState state, WorkChestBlockEntity chest) {
        chest.previousOpenness = chest.openness;
        chest.openness = PetCompat.clamp(chest.openness + (state.getValue(WorkChestBlock.OPEN) ? 0.1F : -0.1F), 0F, 1F);
    }
    @Override public float getOpenNess(float partialTick) {
        return Mth.lerp(partialTick, previousOpenness, openness);
    }
    @Override public void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);
        CompoundTag tag = PetCompat.read(input);
        tier=PetMastery.level(tag.getIntOr("MasteryTier", 0));
        stoneGenerator=tag.getBooleanOr("StoneGenerator", false);
        int capacity=getBlockState().getBlock() instanceof WorkChestBlock block?ChestMastery.size(block.role(),tier):size(getBlockState());
        items = NonNullList.withSize(capacity, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        legacyPairCheck = !tag.contains("PairFormat");
    }
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("MasteryTier",tier);
        output.putBoolean("StoneGenerator",stoneGenerator);
        ContainerHelper.saveAllItems(output, items);
        if (!legacyPairCheck) output.putInt("PairFormat", 1);
    }
    /** Block entities in a removed block drop their contents here in 26.x (was Block.onRemove). */
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel serverLevel && !ChestLifecycle.converting())
            ChestLifecycle.removed(serverLevel, pos, state);
        net.minecraft.world.Containers.dropContents(level, pos, this);
        if (level instanceof ServerLevel serverLevel && !ChestLifecycle.converting())
            ChestRegistry.get(serverLevel.getServer()).remove(serverLevel, pos);
    }
    @Override public CompoundTag getUpdateTag(net.minecraft.core.HolderGetter.Provider registries) {return saveWithoutMetadata(registries);}
    @Override public net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket getUpdatePacket() {return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);}

    private net.minecraftforge.common.util.LazyOptional<net.minecraftforge.items.IItemHandler> itemCap;
    private net.minecraft.world.level.block.entity.BlockEntity cachedPartner;

    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap, net.minecraft.core.Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER && !remove) {
            BlockPos partnerPos = level instanceof ServerLevel serverLevel ? WorkChestAccess.partner(serverLevel, worldPosition) : null;
            net.minecraft.world.level.block.entity.BlockEntity partnerBe =
                partnerPos != null && level != null ? level.getBlockEntity(partnerPos) : null;
            if (itemCap == null || !itemCap.isPresent() || cachedPartner != partnerBe) {
                if (itemCap != null) itemCap.invalidate();
                cachedPartner = partnerBe;
                net.minecraft.world.Container storage = level instanceof ServerLevel serverLevel ? WorkChestAccess.at(serverLevel, worldPosition) : this;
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

package com.mayk.sinek;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class EnergyStationBlockEntity extends RandomizableContainerBlockEntity implements WorldlyContainer {
    static final int ACTIVE_FUEL=4,REMAINDER=5;
    private NonNullList<ItemStack> items=NonNullList.withSize(6,ItemStack.EMPTY);
    UUID owner,petId;
    String petName="";
    long energy;
    int stage,capacityStage,burnRemaining,burnTotal,status,generated;
    private long outputTick=Long.MIN_VALUE;
    private long outputUsed;
    final Source source=new Source();
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> source);
    private LazyOptional<IItemHandler> unsidedItemCap;
    private final Map<Direction, LazyOptional<IItemHandler>> sidedItemCaps = new EnumMap<>(Direction.class);
    EnergyStationBlockEntity(BlockPos pos,BlockState state) {super(EnergySystem.STATION_ENTITY,pos,state);}
    int capacity() {return EnergyPetState.CAPACITY[capacityStage];}
    int output() {return EnergyPetState.PRODUCTION[stage]*4;}
    /** 26.x fuel is the cooking_fuel item component; positive means "is fuel" (placement checks). */
    static int fuelTicks(ItemStack stack) {return !stack.isEmpty() && stack.has(net.minecraft.core.component.DataComponents.COOKING_FUEL)?1:0;}
    /** Same burn time vanilla furnaces use. */
    int burnTicks(ItemStack stack) {
        if(!(level instanceof ServerLevel server) || fuelTicks(stack)<=0) return 0;
        return Math.max(0,net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt.getFromItem(stack,net.minecraft.core.component.DataComponents.COOKING_FUEL,
            net.minecraft.world.item.component.CookingFuel::burnTime,getLootContext(server),0));
    }
    boolean canBind(ServerPlayer player,PetEntity pet) {return (owner==null || owner.equals(player.getUUID())) && (petId==null || petId.equals(pet.getUUID()));}
    boolean canUse(net.minecraft.world.entity.player.Player player) {return owner==null || owner.equals(player.getUUID());}
    static void tick(net.minecraft.world.level.Level world,BlockPos pos,BlockState state,EnergyStationBlockEntity station) {
        if(!(world instanceof ServerLevel level)) return;
        station.generated=0;
        PetEntity pet=station.petId!=null && level.getEntity(station.petId) instanceof PetEntity found?found:null;
        if(pet!=null && (!pet.isAlive() || !pet.isTame() || !java.util.Objects.equals(pet.getOwnerUUID(),station.owner)
            || !pet.energy().here(pet) || !pos.equals(pet.energy().station))) {station.petId=null;station.petName="";station.setChanged();pet=null;}
        station.status=0;
        if(pet!=null) {
            station.stage=pet.energy().stage(pet);station.capacityStage=Math.max(station.capacityStage,station.stage);
            station.petName=pet.getName().getString();
            if(!pet.workEnabled()) station.status=1;
            else if(pet.satiety()==0 || pet.foodDetour()) station.status=2;
            else if(pet.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos))>6.25 || !level.noCollision(pet,pet.getBoundingBox().deflate(.00001))) station.status=3;
            else if(station.energy>=station.capacity()) station.status=4;
            else if(station.burnRemaining<=0 && !station.startFuel()) station.status=5;
            else {
                station.status=6;
                station.generated=(int)Math.min(EnergyPetState.PRODUCTION[station.stage],station.capacity()-station.energy);
                station.energy+=station.generated;
                pet.energy().totalGenerated+=station.generated;
                // One burn tick per productive server tick, identical at every mastery/upgrade.
                station.burnRemaining--;
                if(++pet.energy().productiveTicks>=100) {pet.energy().productiveTicks=0;pet.rewardWork("energy",1);}
                station.setChanged();
            }
            if(pet.workEnabled() && !pet.foodDetour() && pet.satiety()>0 && pet.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos))<=6.25) pet.status(station.statusText());
            pet.generatingEnergy(station.generated>0);
        }
        EnergyCableNetwork.push(station,level);
        if(level.getGameTime()%10==0) {
            int charge=(int)Math.min(3,station.energy*3/Math.max(1,station.capacity()));
            var next=state.setValue(EnergyStationBlock.ACTIVE,station.generated>0).setValue(EnergyStationBlock.CHARGE,charge).setValue(EnergyStationBlock.UPGRADE,Math.max(0,station.stage-3));
            if(next!=state) level.setBlock(pos,next,3);
        }
    }
    private boolean startFuel() {
        ItemStack fuel=items.get(ACTIVE_FUEL);int reserve=-1;
        if(fuel.isEmpty()) for(int i=0;i<4;i++) if(fuelTicks(items.get(i))>0) {reserve=i;fuel=items.get(i);break;}
        int ticks=burnTicks(fuel);
        if(ticks<=0) return false;
        var template=fuel.getItem().getCraftingRemainder();
        ItemStack remainder=template==null?ItemStack.EMPTY:template.create();
        if(!remainder.isEmpty() && !items.get(REMAINDER).isEmpty() && (!ItemStack.isSameItemSameComponents(items.get(REMAINDER),remainder) || items.get(REMAINDER).getCount()+remainder.getCount()>remainder.getMaxStackSize())) return false;
        if(reserve>=0) {items.set(ACTIVE_FUEL,fuel);items.set(reserve,ItemStack.EMPTY);}
        fuel.shrink(1);
        if(!remainder.isEmpty()) {if(items.get(REMAINDER).isEmpty()) items.set(REMAINDER,remainder);else items.get(REMAINDER).grow(remainder.getCount());}
        burnRemaining=burnTotal=ticks;setChanged();return true;
    }
    String statusText() {return switch(status) {
        case 1 -> "Çalışma duraklatıldı";case 2 -> "Pet yemek arıyor";case 3 -> "Pet istasyona geliyor";
        case 4 -> "Enerji deposu dolu";case 5 -> !items.get(REMAINDER).isEmpty()?"Yakıt veya boş kap çıkışını kontrol et":"Yakıt bekliyor";
        case 6 -> "Enerji üretiyor";default -> "Bağlı pet bekleniyor";
    };}
    final class Source implements IEnergyStorage {
        @Override public boolean canReceive() { return false; }
        @Override public int receiveEnergy(int maxReceive, boolean simulate) { return 0; }
        @Override public boolean canExtract() { return true; }

        @Override public int extractEnergy(int maxExtract, boolean simulate) {
            if (maxExtract <= 0) return 0;
            long tick = level == null ? 0 : level.getGameTime();
            long used = outputTick == tick ? outputUsed : 0;
            int taken = (int) Math.min(Math.min((long) maxExtract, energy), Math.max(0L, output() - used));
            if (taken > 0 && !simulate) {
                outputTick = tick;
                outputUsed = used + taken;
                energy -= taken;
                setChanged();
            }
            return taken;
        }

        @Override public int getEnergyStored() { return (int) Math.min(Integer.MAX_VALUE, energy); }
        @Override public int getMaxEnergyStored() { return capacity(); }
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY && !remove) {
            if (!energyCap.isPresent()) energyCap = LazyOptional.of(() -> source);
            return energyCap.cast();
        }
        if (cap == ForgeCapabilities.ITEM_HANDLER && !remove) {
            if (side == null) {
                if (unsidedItemCap == null || !unsidedItemCap.isPresent()) unsidedItemCap = LazyOptional.of(() -> new InvWrapper(this));
                return unsidedItemCap.cast();
            }
            var sided = sidedItemCaps.computeIfAbsent(side, s -> LazyOptional.of(() -> new SidedInvWrapper(this, s)));
            if (!sided.isPresent()) {
                sided = LazyOptional.of(() -> new SidedInvWrapper(this, side));
                sidedItemCaps.put(side, sided);
            }
            return sided.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
        if (unsidedItemCap != null) { unsidedItemCap.invalidate(); unsidedItemCap = null; }
        sidedItemCaps.values().forEach(LazyOptional::invalidate);
        sidedItemCaps.clear();
    }

    @Override public int getContainerSize() {return 6;}
    @Override protected NonNullList<ItemStack> getItems() {return items;}
    @Override protected void setItems(NonNullList<ItemStack> value) {items=value;}
    @Override protected Component getDefaultName() {return Component.translatable("block.pet.jenerator_istasyonu").append(petName.isEmpty()?"":" · "+petName);}
    @Override protected AbstractContainerMenu createMenu(int id,Inventory inventory) {return new EnergyStationMenu(id,inventory,this);}
    @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) {return canUse(player) && super.stillValid(player);}
    @Override public boolean canPlaceItem(int slot,ItemStack stack) {return slot>=0 && slot<=ACTIVE_FUEL && fuelTicks(stack)>0;}
    @Override public int[] getSlotsForFace(Direction side) {return side==Direction.DOWN?new int[]{REMAINDER}:new int[]{0,1,2,3};}
    @Override public boolean canPlaceItemThroughFace(int slot,ItemStack stack,Direction side) {return canPlaceItem(slot,stack);}
    @Override public boolean canTakeItemThroughFace(int slot,ItemStack stack,Direction side) {return slot==REMAINDER;}
    @Override protected void saveAdditional(net.minecraft.world.level.storage.ValueOutput output) {
        super.saveAdditional(output);ContainerHelper.saveAllItems(output, items);var tag=new CompoundTag();
        if(owner!=null) PetCompat.putUUID(tag, "Owner",owner);if(petId!=null) PetCompat.putUUID(tag, "Pet",petId);
        tag.putString("PetName",petName);tag.putLong("Energy",energy);tag.putInt("Stage",stage);tag.putInt("CapacityStage",capacityStage);
        tag.putInt("BurnRemaining",burnRemaining);tag.putInt("BurnTotal",burnTotal);PetCompat.write(output,tag);
    }
    @Override public void loadAdditional(net.minecraft.world.level.storage.ValueInput input) {
        super.loadAdditional(input);items=NonNullList.withSize(6,ItemStack.EMPTY);ContainerHelper.loadAllItems(input, items);var tag=PetCompat.read(input);
        owner=PetCompat.hasUUID(tag, "Owner")?PetCompat.getUUID(tag, "Owner"):null;petId=PetCompat.hasUUID(tag, "Pet")?PetCompat.getUUID(tag, "Pet"):null;petName=tag.getStringOr("PetName", "");
        stage=Math.max(0,Math.min(6,tag.getIntOr("Stage", 0)));capacityStage=Math.max(stage,Math.min(6,tag.getIntOr("CapacityStage", 0)));
        energy=Math.max(0,Math.min(capacity(),tag.getLongOr("Energy", 0L)));burnTotal=Math.max(0,tag.getIntOr("BurnTotal", 0));burnRemaining=Math.max(0,Math.min(burnTotal,tag.getIntOr("BurnRemaining", 0)));
    }
    /** Was EnergyStationBlock.onRemove before 26.x. */
    @Override public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if(level instanceof ServerLevel server && petId!=null && server.getEntity(petId) instanceof PetEntity pet) EnergySystem.unbind(pet);
        net.minecraft.world.Containers.dropContents(level,pos,this);EnergyCableNetwork.invalidate(level);
    }
}

package com.mayk.sinek;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Bounded, loaded-chunk work loops. No worker reads hidden ores or forces chunks. */
public final class PetWork {
    private static final WeakHashMap<PetEntity, TreeTask> TREE_TASKS = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Map<Long, Long>> TREE_BLOCKED = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Integer> TREE_ORPHAN_CURSORS = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Boolean> WOOD_IDLE_DEPOSIT = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Long> WOOD_CARGO_SINCE = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Long> FARMER_CARGO_SINCE = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Boolean> FARMER_RETURN = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, Long> WOOD_PARKED = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, BreakTask> BREAK_TASKS = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, DepositTask> DEPOSIT_TASKS = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, DepositTask> BONE_MEAL_TASKS = new WeakHashMap<>();
    private static final WeakHashMap<PetEntity, FarmerPath> FARMER_PATHS = new WeakHashMap<>();
    private static final String[] CROPS = {"auto", "wheat", "carrots", "potatoes", "beetroots"};

    private PetWork() { }

    static BlockPos chunkTarget(PetEntity pet) {
        if(pet.kind().constructor()) return BuilderEscape.chunkTarget(pet);
        if (pet.kind() == PetKind.MINER) return pet.stoneGenerator()?pet.workTarget():MinerWork.chunkTarget(pet);
        TreeTask tree = TREE_TASKS.get(pet);
        return tree == null ? pet.workTarget() : tree.logs.peekFirst();
    }

    public static String[] crops() { return CROPS; }

    public static void tick(PetEntity pet) {
        if (!(pet.level() instanceof ServerLevel level)) return;
        if(pet.kind()==PetKind.COPIER) {CopierWork.tick(pet,level);return;}
        if(pet.kind()==PetKind.BUILDER) {BuilderWork.tick(pet,level);return;}
        if(pet.stoneGenerator()) {StoneGeneratorWork.tick(pet,level);return;}
        if(pet.kind()==PetKind.ENERGY) {EnergySystem.tick(pet,level);return;}
        if (pet.kind() == PetKind.LOADER) { pet.keeper().tick(pet,level); return; }
        if (pet.kind() == PetKind.CARETAKER || pet.kind() == PetKind.COURIER
            || pet.kind() == PetKind.ALCHEMIST) {
            NewPetWork.tick(pet, level);
            return;
        }
        BreakTask breaking = BREAK_TASKS.get(pet);
        if (breaking != null && level.getGameTime() - breaking.lastTick > 30) cancelBreak(pet);
        if (pet.areaVolume() == 0) {
            cancelAnimations(pet);
            pet.status("Alan seçilmedi");
            return;
        }
        if (pet.chestPos() == null) {
            cancelAnimations(pet);
            pet.status("Sandık seçilmedi");
            return;
        }
        Container chest = pet.chest();
        if (chest == null) {
            cancelAnimations(pet);
            pet.status("Sandık yüklü değil");
            return;
        }
        if (pet.kind() == PetKind.MINER) {
            MinerWork.tick(pet, level, chest);
            return;
        }
        if(pet.kind()==PetKind.WOODCUTTER && !woodCutInProgress(pet) && !shouldDeposit(pet) && !DEPOSIT_TASKS.containsKey(pet)) {
            if(pet.workLevel()>=3 && WoodMastery.take(pet,level,WoodMastery::fruit,"Ustalık: yere düşen meyveyi topladı")) return;
            if(WoodStock.collect(pet,level)) return;
        }
        if (pet.kind() == PetKind.WOODCUTTER && !TREE_TASKS.containsKey(pet) && !shouldDeposit(pet)
            && !DEPOSIT_TASKS.containsKey(pet) && WoodReplanting.tick(pet, level)) return;
        if(pet.kind()==PetKind.WOODCUTTER && !TREE_TASKS.containsKey(pet) && !shouldDeposit(pet)
            && !DEPOSIT_TASKS.containsKey(pet) && WoodMastery.tick(pet,level)) return;
        if (DEPOSIT_TASKS.containsKey(pet) || shouldDeposit(pet)) {
            cancelBreak(pet);
            closeBoneMealChest(pet);
            if (!DEPOSIT_TASKS.containsKey(pet) && !canDeposit(pet, chest)) {
                waitForStorage(pet, level, "Sandık dolu; yer açılmasını bekliyor");
                return;
            }
            if (!PetFlightPath.readyToDeposit(pet,level,pet.chestPos())) {
                closeChest(pet);
                pet.status("Eşyaları sandığa taşıyor");
                PetFlightPath.approachDeposit(pet,level,pet.chestPos());
                return;
            }
            if (!depositWithAnimation(pet, level, chest)) return;
            if (hasCargo(pet)) {
                pet.status("Sandık dolu");
                return;
            }
        }
        switch (pet.kind()) {
            case FARMER -> farm(pet, level, chest);
            case WOODCUTTER -> woodcut(pet, level, chest);
            case MINER -> { }
            default -> { }
        }
    }

    public static void cancelAnimations(PetEntity pet) {
        NewPetWork.cancel(pet);
        cancelBreak(pet);
        closeChest(pet);
        closeBoneMealChest(pet);
    }

    public static void clearMiningState(PetEntity pet) {
        MinerWork.clear(pet);
        cancelBreak(pet);
    }

    public static void clearFarmerState(PetEntity pet) {
        FARMER_PATHS.remove(pet);
        FARMER_CARGO_SINCE.remove(pet);
        FARMER_RETURN.remove(pet);
        pet.workTarget(null);
        pet.getNavigation().stop();
        cancelBreak(pet);
        closeBoneMealChest(pet);
    }

    public static void clearWoodState(PetEntity pet) {
        pet.woodPlantingSites().clear();
        pet.woodLeaves().clear();
        TREE_TASKS.remove(pet);
        TREE_BLOCKED.remove(pet);
        TREE_ORPHAN_CURSORS.remove(pet);
        WOOD_IDLE_DEPOSIT.remove(pet);
        WOOD_CARGO_SINCE.remove(pet);
        WOOD_PARKED.remove(pet);
        pet.getNavigation().stop();
        cancelBreak(pet);
    }

    public static boolean hasBoneMeal(PetEntity pet) {
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            if (pet.inventory().getItem(i).is(Items.BONE_MEAL)) return true;
        }
        Container chest = pet.chest();
        return chest != null && hasItem(chest, Items.BONE_MEAL);
    }

    public static void resetMiningMemory(PetEntity pet) {
        if (pet.kind() != PetKind.MINER) return;
        pet.resetMiningMemory();
        clearMiningState(pet);
        pet.workTarget(null);
        pet.getNavigation().stop();
        pet.status("Yol hafızası sıfırlandı");
    }

    static void cancelBreak(PetEntity pet) {
        BreakTask task = BREAK_TASKS.remove(pet);
        if (task != null && pet.level() instanceof ServerLevel level) {
            level.destroyBlockProgress(pet.getId(), task.pos, -1);
        }
    }

    static boolean breakProgress(PetEntity pet, ServerLevel level, BlockPos pos, int steps) {
        BreakTask task = BREAK_TASKS.get(pet);
        if (task == null || !task.pos.equals(pos) || task.block != level.getBlockState(pos).getBlock()) {
            cancelBreak(pet);
            task = new BreakTask(pos.immutable(), level.getBlockState(pos).getBlock());
            BREAK_TASKS.put(pet, task);
        }
        task.lastTick = level.getGameTime();
        pet.swing(InteractionHand.MAIN_HAND);
        if (task.step++ < steps) {
            level.destroyBlockProgress(pet.getId(), pos, Math.min(9, task.step * 10 / steps - 1));
            return false;
        }
        cancelBreak(pet);
        return true;
    }
    static boolean woodCutInProgress(PetEntity pet) {var task=BREAK_TASKS.get(pet);return task!=null && task.woodCut;}
    static boolean woodCutProgress(PetEntity pet,ServerLevel level,BlockPos pos) {
        BreakTask task=BREAK_TASKS.get(pet);
        if(task==null || !task.pos.equals(pos) || task.block!=level.getBlockState(pos).getBlock() || !task.woodCut) {
            cancelBreak(pet);task=new BreakTask(pos.immutable(),level.getBlockState(pos).getBlock());
            task.woodCut=true;task.startedAt=level.getGameTime();BREAK_TASKS.put(pet,task);
        }
        task.lastTick=level.getGameTime();pet.swing(InteractionHand.MAIN_HAND);
        if(task.cutDuration==0 || task.cutMastery!=pet.workLevel() || task.cutState!=level.getBlockState(pos)) {
            task.cutState=level.getBlockState(pos);task.cutMastery=pet.workLevel();
            task.cutDuration=PetMastery.woodCutTicks(task.cutMastery,task.cutState,level,pos);
        }
        if(task.cutDuration==Integer.MAX_VALUE) return false;
        long elapsed=level.getGameTime()-task.startedAt;int duration=task.cutDuration;
        if(elapsed<duration) {level.destroyBlockProgress(pet.getId(),pos,(int)Math.min(9,elapsed*10/duration));return false;}
        cancelBreak(pet);return true;
    }

    static boolean depositWithAnimation(PetEntity pet, ServerLevel level, Container chest) {
        if (hasCargo(pet) && !canDeposit(pet, chest)) {
            waitForStorage(pet, level, pet.kind()==PetKind.MINER
                ? "Madenci sandığı dolu; yer açılmasını bekliyor" : "Sandık dolu; yer açılmasını bekliyor");
            return false;
        }
        BlockPos pos = pet.chestPos();
        if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity)
            && !(level.getBlockEntity(pos) instanceof WorkChestBlockEntity)) {
            deposit(pet, chest);
            return true;
        }
        DepositTask task = DEPOSIT_TASKS.get(pet);
        if (task == null || !task.pos.equals(pos)) {
            closeChest(pet);
            WorkChestBlock.setPetOpen(level, pos, true);
            level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 1.0F);
            DEPOSIT_TASKS.put(pet, new DepositTask(pos.immutable(), level.getGameTime()));
            pet.status("Sandığı açıyor");
            return false;
        }
        if (!task.deposited) {
            if (level.getGameTime() - task.openedAt < 10) return false;
            deposit(pet, chest);
            task.deposited = true;
            pet.status("Eşyaları sandığa koyuyor");
            return false;
        }
        if (level.getGameTime() - task.openedAt < 20) return false;
        closeChest(pet);
        return true;
    }

    static void closeChest(PetEntity pet) {
        DepositTask task = DEPOSIT_TASKS.remove(pet);
        if (task == null || !(pet.level() instanceof ServerLevel level) || !level.hasChunkAt(task.pos)
            || (!(level.getBlockEntity(task.pos) instanceof ChestBlockEntity)
                && !(level.getBlockEntity(task.pos) instanceof WorkChestBlockEntity))) return;
        WorkChestBlock.setPetOpen(level, task.pos, false);
        level.playSound(null, task.pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    static void waitForStorage(PetEntity pet, ServerLevel level, String status) {
        closeChest(pet);
        NewPetWork.closeTransferChest(pet, level);
        cancelBreak(pet);
        PetFlightPath.clear(pet);
        pet.getNavigation().stop();
        pet.setDeltaMovement(Vec3.ZERO);
        pet.status(status);
    }

    private static void closeBoneMealChest(PetEntity pet) {
        DepositTask task = BONE_MEAL_TASKS.remove(pet);
        if (task == null || !(pet.level() instanceof ServerLevel level) || !level.hasChunkAt(task.pos)
            || (!(level.getBlockEntity(task.pos) instanceof ChestBlockEntity)
                && !(level.getBlockEntity(task.pos) instanceof WorkChestBlockEntity))) return;
        WorkChestBlock.setPetOpen(level, task.pos, false);
        level.playSound(null, task.pos, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    private static boolean fetchBoneMeal(PetEntity pet, ServerLevel level, Container chest) {
        if (hasInventoryItem(pet, Items.BONE_MEAL) && !BONE_MEAL_TASKS.containsKey(pet)) return true;
        if (!hasItem(chest, Items.BONE_MEAL) && !hasInventoryItem(pet, Items.BONE_MEAL)) {
            closeBoneMealChest(pet);
            pet.status("Sandıkta kemik tozu kalmadı");
            return false;
        }
        BlockPos pos = pet.chestPos();
        if (pet.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 1.0D, pos.getZ() + 0.5D) > 12.0D
            || !PetFlightPath.chestReachableAt(pet,level,pet.position(),pos,12)) {
            closeBoneMealChest(pet);
            PetFlightPath.approach(pet,level,pos);
            pet.status("Sandıktan kemik tozu almaya gidiyor");
            return false;
        }
        pet.getNavigation().stop();
        DepositTask task = BONE_MEAL_TASKS.get(pet);
        if (task == null) {
            if (level.getBlockEntity(pos) instanceof ChestBlockEntity
                || level.getBlockEntity(pos) instanceof WorkChestBlockEntity) {
                WorkChestBlock.setPetOpen(level, pos, true);
                level.playSound(null, pos, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
            BONE_MEAL_TASKS.put(pet, new DepositTask(pos.immutable(), level.getGameTime()));
            pet.status("Kemik tozu için sandığı açıyor");
            return false;
        }
        if (!task.deposited) {
            if (level.getGameTime() - task.openedAt < 10) return false;
            int needed = 16;
            for (int i = 0; i < chest.getContainerSize() && needed > 0; i++) {
                ItemStack stack = chest.getItem(i);
                if (!stack.is(Items.BONE_MEAL)) continue;
                int requested = Math.min(needed, stack.getCount());
                ItemStack left = pet.inventory().addItem(new ItemStack(Items.BONE_MEAL, requested));
                int taken = requested - left.getCount();
                if (taken > 0) {
                    stack.shrink(taken);
                    chest.setChanged();
                    needed -= taken;
                }
            }
            task.deposited = true;
            pet.status(needed == 16 ? "Kemik tozu için yer açmalı" : "Sandıktan kemik tozu aldı");
            return false;
        }
        if (level.getGameTime() - task.openedAt < 20) return false;
        closeBoneMealChest(pet);
        return hasInventoryItem(pet, Items.BONE_MEAL);
    }

    static boolean hasCargo(PetEntity pet) {
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            ItemStack stack = pet.inventory().getItem(i);
            if (!stack.isEmpty() && !isWorkerSupply(pet, stack)) return true;
        }
        return false;
    }

    private static boolean isWorkerSupply(PetEntity pet, ItemStack stack) {
        return pet.kind() == PetKind.FARMER && stack.is(Items.BONE_MEAL);
    }

    private static boolean shouldDeposit(PetEntity pet) {
        int occupied = 0;
        int count = 0;
        boolean fullStack = false;
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            ItemStack stack = pet.inventory().getItem(i);
            if (!stack.isEmpty() && !isWorkerSupply(pet, stack)) {
                occupied++;
                count += stack.getCount();
                if (stack.getCount() >= 64) fullStack = true;
            }
        }
        if (pet.kind() == PetKind.WOODCUTTER) {
            if (occupied == 0) {
                WOOD_IDLE_DEPOSIT.remove(pet);
                WOOD_CARGO_SINCE.remove(pet);
                return false;
            }
            long now = pet.level().getGameTime();
            long since = WOOD_CARGO_SINCE.computeIfAbsent(pet, unused -> now);
            return fullStack || occupied >= 12 || WOOD_IDLE_DEPOSIT.containsKey(pet)
                || now - since >= 1200;
        }
        if (pet.kind() == PetKind.FARMER) {
            if (occupied == 0) {
                FARMER_CARGO_SINCE.remove(pet); FARMER_RETURN.remove(pet); return false;
            }
            long now = pet.level().getGameTime();
            long since = FARMER_CARGO_SINCE.computeIfAbsent(pet, unused -> now);
            if (occupied >= 12 || count >= 64 || fullStack || now - since >= 400)
                FARMER_RETURN.put(pet, true);
            // The return decision survives every work tick until the whole cargo is unloaded.
            return FARMER_RETURN.containsKey(pet);
        }
        return occupied >= 12 || count >= 64;
    }

    static boolean canDeposit(PetEntity pet, Container chest) {
        for (int index = 0; index < pet.inventory().getContainerSize(); index++) {
            ItemStack cargo = pet.inventory().getItem(index);
            if (cargo.isEmpty() || isWorkerSupply(pet, cargo)) continue;
            if(pet.kind()==PetKind.WOODCUTTER && WoodReplanting.plant(cargo)!=null && chest.countItem(cargo.getItem())>=64) return true;
            for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                ItemStack stored = chest.getItem(slot);
                if (stored.isEmpty() || (ItemStack.isSameItemSameComponents(stored, cargo)
                    && stored.getCount() < Math.min(stored.getMaxStackSize(), chest.getMaxStackSize()))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void deposit(PetEntity pet, Container chest) {
        for (int index = 0; index < pet.inventory().getContainerSize(); index++) {
            ItemStack cargo = pet.inventory().getItem(index);
            if (cargo.isEmpty() || isWorkerSupply(pet, cargo)) continue;
            if(pet.kind()==PetKind.WOODCUTTER && WoodReplanting.plant(cargo)!=null) {
                int excess=cargo.getCount()-Math.max(0,64-chest.countItem(cargo.getItem()));
                if(excess>0) {var left=cargo.split(excess);pet.spawnAtLocation(left);}
            }
            for (int slot = 0; slot < chest.getContainerSize() && !cargo.isEmpty(); slot++) {
                ItemStack stored = chest.getItem(slot);
                if (!stored.isEmpty() && ItemStack.isSameItemSameComponents(stored, cargo)) {
                    int count = Math.min(cargo.getCount(), stored.getMaxStackSize() - stored.getCount());
                    if (count > 0) {
                        stored.grow(count);
                        cargo.shrink(count);
                        chest.setChanged();
                    }
                }
            }
            for (int slot = 0; slot < chest.getContainerSize() && !cargo.isEmpty(); slot++) {
                if (chest.getItem(slot).isEmpty()) {
                    int count = Math.min(cargo.getCount(), cargo.getMaxStackSize());
                    ItemStack placed = cargo.copy();
                    placed.setCount(count);
                    chest.setItem(slot, placed);
                    cargo.shrink(count);
                }
            }
            pet.inventory().setItem(index, cargo);
        }
    }

    private static boolean takeOne(Container chest, Item item) {
        for (int i = 0; i < chest.getContainerSize(); i++) {
            ItemStack stack = chest.getItem(i);
            if (stack.is(item)) {
                stack.shrink(1);
                chest.setChanged();
                return true;
            }
        }
        return false;
    }

    private static boolean hasItem(Container chest, Item item) {
        for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(item)) return true;
        return false;
    }

    static void storeDrops(PetEntity pet, List<ItemStack> drops) {
        for (ItemStack drop : drops) {
            ItemStack left = pet.inventory().addItem(drop.copy());
            if (!left.isEmpty()) pet.spawnAtLocation(left);
        }
    }

    private static boolean approachTree(PetEntity pet, ServerLevel level, TreeTask task, BlockPos log) {
        pet.getLookControl().setLookAt(log.getX() + 0.5D, log.getY() + 0.5D, log.getZ() + 0.5D);
        if (pet.distanceToSqr(log.getX() + 0.5D, log.getY() + 0.5D,
            log.getZ() + 0.5D) <= 3.5D * 3.5D) {PetFlightPath.clear(pet);pet.getNavigation().stop();return true;}
        BlockPos obstacle = log;
        BlockHitResult hit = level.clip(new ClipContext(pet.getEyePosition(), Vec3.atCenterOf(log),
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pet));
        if (hit.getType() == HitResult.Type.BLOCK && level.hasChunkAt(hit.getBlockPos())
            && inWoodArea(pet, hit.getBlockPos())
            && WoodCompatibility.canopy(level.getBlockState(hit.getBlockPos()))
            && task.leavesCleared < 512) {
            obstacle = hit.getBlockPos();
            if (pet.distanceToSqr(obstacle.getX() + 0.5D, obstacle.getY() + 0.5D,
                obstacle.getZ() + 0.5D) <= 3.5D * 3.5D) {
                if (breakProgress(pet, level, obstacle, 1)) {
                    BlockState leaves = level.getBlockState(obstacle);
                    List<ItemStack> drops = Block.getDrops(leaves, level, obstacle,
                        level.getBlockEntity(obstacle), pet, new ItemStack(pet.workLevel()>=3 && pet.collectLeaves() && leaves.is(net.minecraft.tags.BlockTags.LEAVES)?Items.SHEARS:Items.IRON_AXE));
                    if (level.setBlock(obstacle, Blocks.AIR.defaultBlockState(), 3)) {
                        level.levelEvent(2001, obstacle, Block.getId(leaves));
                        storeDrops(pet, drops);
                        task.leavesCleared++;
                        task.deferred = 0;
                        task.stalls = 0;
                        task.obstacle = null;
                        task.movementTarget = null;
                        pet.status("Dala ulaşmak için yaprakları açıyor");
                    }
                }
                return false;
            }
        }
        if (!obstacle.equals(task.obstacle) || task.movementTarget == null
            || !treeStandSafe(pet,level,task.movementTarget)) {
            task.obstacle = obstacle.immutable();
            task.movementTarget = reachableTreeStand(pet, level, obstacle);
            task.lastDistance = Double.POSITIVE_INFINITY;
            task.stalls = 0;
            pet.getNavigation().stop();
        }
        BlockPos stand = task.movementTarget;
        if (stand == null) {
            deferTreeLog(pet, task, level.getGameTime());
            return false;
        }
        double distance = pet.distanceToSqr(stand.getX() + 0.5D,
            stand.getY() + 0.5D, stand.getZ() + 0.5D);
        if (distance + 0.1D < task.lastDistance) {
            task.lastDistance = distance;
            task.stalls = 0;
        } else task.stalls++;
        if (task.stalls >= 20) {
            deferTreeLog(pet, task, level.getGameTime());
            return false;
        }
        PetFlightPath.to(pet,level,stand,.5);
        pet.status("Dala yaklaşıyor");
        return false;
    }

    private static BlockPos reachableTreeStand(PetEntity pet, ServerLevel level, BlockPos obstacle) {
        BlockPos best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        // Dense trunks may have no empty adjacent voxel; use a full-body safe stand within reach.
        for (BlockPos candidate : BlockPos.betweenClosed(obstacle.offset(-3,-3,-3),obstacle.offset(3,3,3))) {
            BlockPos side=candidate.immutable();
            if(side.distSqr(obstacle)>9 || !treeStandSafe(pet,level,side)) continue;
            double distance=pet.distanceToSqr(side.getX()+.5,side.getY()+.18,side.getZ()+.5);
            if(distance>=bestDistance) continue;
            bestDistance=distance;best=side;
        }
        return best;
    }

    private static boolean treeStandSafe(PetEntity pet,ServerLevel level,BlockPos pos) {
        var body=pet.getBoundingBox().move(pos.getX()+.5-pet.getX(),pos.getY()+.18-pet.getY(),pos.getZ()+.5-pet.getZ());
        return PetSpawning.safeBody(level,body) && level.noCollision(pet,body);
    }

    private static void deferTreeLog(PetEntity pet, TreeTask task, long now) {
        PetFlightPath.clear(pet);
        cancelBreak(pet);
        pet.getNavigation().stop();
        BlockPos target = task.logs.removeFirst();
        task.logs.addLast(target);
        task.obstacle = null;
        task.movementTarget = null;
        task.lastDistance = Double.POSITIVE_INFINITY;
        task.stalls = 0;
        if (++task.deferred >= task.logs.size()) {
            TREE_BLOCKED.computeIfAbsent(pet, unused -> new HashMap<>())
                .put(task.base.asLong(), now + 400);
            TREE_TASKS.remove(pet);
            pet.status("Bu ağacın kalan dallarına yol bulamadı; sonra deneyecek");
        } else pet.status("Uzak dalı erteleyip diğer oduna gidiyor");
    }

    private static Block cropBlock(String crop) {
        return switch (crop) {
            case "carrots" -> Blocks.CARROTS;
            case "potatoes" -> Blocks.POTATOES;
            case "beetroots" -> Blocks.BEETROOTS;
            default -> Blocks.WHEAT;
        };
    }

    private static Item cropSeed(String crop) {
        return switch (crop) {
            case "carrots" -> Items.CARROT;
            case "potatoes" -> Items.POTATO;
            case "beetroots" -> Items.BEETROOT_SEEDS;
            default -> Items.WHEAT_SEEDS;
        };
    }

    static String cropId(BlockState state) {
        if (state.is(Blocks.WHEAT)) return "wheat";
        if (state.is(Blocks.CARROTS)) return "carrots";
        if (state.is(Blocks.POTATOES)) return "potatoes";
        if (state.is(Blocks.BEETROOTS)) return "beetroots";
        return CropCompatibility.id(state);
    }

    static boolean acceptsCrop(PetEntity pet, String crop) {
        return crop != null && (pet.crop().equals("auto") || pet.crop().equals(crop));
    }

    private static boolean hasSource(PetEntity pet, Container chest, Item item) {
        if (hasInventoryItem(pet, item)) return true;
        return hasItem(chest, item);
    }

    private static boolean hasInventoryItem(PetEntity pet, Item item) {
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            if (pet.inventory().getItem(i).is(item)) return true;
        }
        return false;
    }

    private static boolean takeOneSource(PetEntity pet, Container chest, Item item) {
        if (takeOneInventory(pet, item)) return true;
        return takeOne(chest, item);
    }

    private static boolean takeOneInventory(PetEntity pet, Item item) {
        for (int i = 0; i < pet.inventory().getContainerSize(); i++) {
            ItemStack stack = pet.inventory().getItem(i);
            if (stack.is(item)) {
                stack.shrink(1);
                pet.inventory().setItem(i, stack);
                return true;
            }
        }
        return false;
    }

    private static BlockState plantingState(PetEntity pet, Container chest) {
        if (!pet.crop().equals("auto")) {
            return hasSource(pet, chest, cropSeed(pet.crop())) ? cropBlock(pet.crop()).defaultBlockState() : null;
        }
        for(Container source:new Container[]{pet.inventory(),chest}) for(int slot=0;slot<source.getContainerSize();slot++) {
            ItemStack stack=source.getItem(slot);if(stack.isEmpty()) continue;
            BlockState plant=CropCompatibility.plantingState(stack.getItem());
            if(plant!=null) return plant;
        }
        return null;
    }
    private static BlockState plantFor(PetEntity pet,ServerLevel level,Container chest,BlockPos pos,BlockState available) {
        BlockState remembered=pet.crop().equals("auto")?pet.farmerReplants().get(pos.asLong()):null;
        BlockState plant=remembered!=null?remembered:available;
        if(plant==null) return null;
        plant=CropCompatibility.placement(pet,level,pos,plant);
        if(plant==null) return null;
        Item seed=CropCompatibility.seed(level,pos,plant);
        return seed!=Items.AIR && hasSource(pet,chest,seed)?plant:null;
    }

    private static boolean blockedFarmTarget(FarmerPath path, BlockPos pos, long now) {
        Long until = path.blockedUntil.get(pos.asLong());
        if (until == null) return false;
        if (until > now) return true;
        path.blockedUntil.remove(pos.asLong());
        return false;
    }

    private static boolean approachFarm(PetEntity pet, BlockPos target, FarmerPath path, long now) {
        if (!target.equals(path.target)) {
            path.target = target.immutable();
            path.lastDistance = Double.POSITIVE_INFINITY;
            path.stalls = 0;
            pet.getNavigation().stop();
        }
        pet.getLookControl().setLookAt(target.getX() + 0.5D,
            target.getY() + 0.5D, target.getZ() + 0.5D);
        double distance = pet.distanceToSqr(target.getX() + 0.5D,
            target.getY() + 0.5D, target.getZ() + 0.5D);
        if (distance <= 1.8D * 1.8D && (!(pet.level() instanceof ServerLevel level)
            || PetFlightPath.targetReachableAt(pet,level,pet.position(),target,1.8D*1.8D))) {
            PetFlightPath.clear(pet);
            path.target = null;
            path.stalls = 0;
            return true;
        }
        if (distance + 0.1D < path.lastDistance) {
            path.lastDistance = distance;
            path.stalls = 0;
        } else path.stalls++;
        if (PetFlightPath.failed(pet) || path.stalls>=12 && !PetFlightPath.active(pet)) {
            path.blockedUntil.put(target.asLong(), now + 200);
            path.target = null;
            pet.workTarget(null);
            pet.getNavigation().stop();
            pet.status("Bu ekine ulaşamadı; diğerlerini deniyor");
            return false;
        }
        if(pet.level() instanceof ServerLevel level) PetFlightPath.to(pet,level,target,1.3*1.3);
        if(!FarmerSafety.safePath(pet)) {
            path.blockedUntil.put(target.asLong(),now+200);path.target=null;pet.workTarget(null);pet.getNavigation().stop();
            pet.status("Dikenli/zehirli yol için ustalık 1 gerekiyor");return false;
        }
        pet.status("Ekine yaklaşıyor");
        return false;
    }

    private static void farm(PetEntity pet, ServerLevel level, Container chest) {
        FarmerSettings.scan(pet,level);
        int maximum=PetMastery.farmerActions(pet.workLevel());
        long before=pet.workEvents();
        BlockPos initial=pet.workTarget();Set<Long> completed=new HashSet<>();
        farmSingle(pet,level,chest,false);
        if(pet.workEvents()<=before) return;
        if(initial!=null) completed.add(initial.asLong());
        int done=1;
        for(int step=1;step<maximum;step++) {
            BlockState available=plantingState(pet,chest);BlockPos nearest=null;double bestScore=Double.NEGATIVE_INFINITY;
            for(BlockPos candidate:BlockPos.betweenClosed(pet.blockPosition().offset(-2,-2,-2),pet.blockPosition().offset(2,2,2))) {
                if(completed.contains(candidate.asLong()) || !inFarmArea(pet,candidate) || level.getChunkSource().getChunkNow(candidate.getX()>>4,candidate.getZ()>>4)==null) continue;
                double d=pet.distanceToSqr(candidate.getX()+.5,candidate.getY()+.5,candidate.getZ()+.5);
                if(d>1.8*1.8) continue;
                var state=level.getBlockState(candidate);
                if(FarmerSafety.avoids(pet,state)) continue;
                if(!(acceptsCrop(pet,cropId(state)) && CropCompatibility.mature(level,candidate,state))
                    && !(state.isAir() && plantFor(pet,level,chest,candidate,available)!=null)
                    && !(acceptsCrop(pet,cropId(state)) && hasSource(pet,chest,Items.BONE_MEAL)
                        && state.getBlock() instanceof BonemealableBlock growing && growing.isValidBonemealTarget(level,candidate,state,net.minecraft.world.level.block.BonemealSource.INTERACTION))) continue;
                var path=FARMER_PATHS.get(pet);
                if(path!=null && blockedFarmTarget(path,candidate,level.getGameTime())) continue;
                double score=-d+(pet.priority().equals(cropId(state))?10000:0);
                if(score>bestScore) {nearest=candidate.immutable();bestScore=score;}
            }
            if(nearest==null) break;
            before=pet.workEvents();pet.workTarget(nearest);
            completed.add(nearest.asLong());
            farmSingle(pet,level,chest,true);
            if(pet.workEvents()<=before) break;
            done++;
        }
        if(done>1) pet.status("Ustalık: yakındaki "+done+" işi birlikte tamamladı");
    }

    private static void farmSingle(PetEntity pet, ServerLevel level, Container chest, boolean extra) {
        FarmerPath path = FARMER_PATHS.computeIfAbsent(pet, unused -> new FarmerPath());
        long now = level.getGameTime();
        if(!extra) {
            BlockPos preferred=FarmerSettings.priorityTarget(pet,level,hasSource(pet,chest,Items.BONE_MEAL),pos->!blockedFarmTarget(path,pos,now));
            if(preferred!=null && !preferred.equals(pet.workTarget())) {cancelBreak(pet);pet.workTarget(preferred);}
        }
        BlockState availablePlant=plantingState(pet,chest);
        BlockPos target = pet.workTarget();
        if (target != null && !blockedFarmTarget(path, target, now)
            && inFarmArea(pet, target) && level.hasChunkAt(target)) {
            BlockState state = level.getBlockState(target);
            if(FarmerSafety.avoids(pet,state)) {pet.workTarget(null);path.blockedUntil.put(target.asLong(),now+200);pet.status("Dikenli/zehirli bitki için ustalık 1 gerekiyor");return;}
            String growingCrop = cropId(state);
            boolean accepted = acceptsCrop(pet, growingCrop);
            boolean mature = accepted && CropCompatibility.mature(level, target, state);
            BlockState planting=state.isAir()?plantFor(pet,level,chest,target,availablePlant):null;
            boolean plant = planting!=null;
            boolean fertilize = accepted && !mature && hasSource(pet, chest, Items.BONE_MEAL)
                && state.getBlock() instanceof BonemealableBlock growing && growing.isValidBonemealTarget(level,target,state,net.minecraft.world.level.block.BonemealSource.INTERACTION);
            if (mature || plant || fertilize) {
                if (!fertilize) closeBoneMealChest(pet);
                if (fertilize && !fetchBoneMeal(pet, level, chest)) return;
                if (!approachFarm(pet, target, path, now)) return;
                if (mature) {
                    if(CropCompatibility.pickable(state)) {
                        cancelBreak(pet);
                        var picked=CropCompatibility.pick(pet,level,target,state);
                        if(picked!=null) {
                            storeDrops(pet,picked);pet.rewardWork("crop:"+growingCrop,6);
                            pet.status("Meyveleri topladı; dal ve sarmaşık yerinde kaldı");
                        } else {
                            path.blockedUntil.put(target.asLong(),now+200);
                            pet.status("Bitkinin meyve toplama işlemi uygun değil; gövdesini koruyor");
                        }
                        pet.workTarget(null);return;
                    }
                    if (!extra && !breakProgress(pet, level, target, 2)) return;
                    pet.swing(InteractionHand.MAIN_HAND);
                    level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
                        target.getX()+.5,target.getY()+.6,target.getZ()+.5,4,.2,.1,.2,0);
                    List<ItemStack> drops = Block.getDrops(state, level, target, level.getBlockEntity(target), null, ItemStack.EMPTY);
                    BlockState young = CropCompatibility.replant(state);
                    Item seed = young == null ? Items.AIR : CropCompatibility.seed(level,target,state);
                    boolean replanted = false;
                    if (!CropCompatibility.riceTop(state) && young != null && young.canSurvive(level,target) && seed != Items.AIR) {
                        replanted = takeOneSource(pet,chest,seed);
                        if (!replanted) for (ItemStack drop : drops) if (drop.is(seed) && !drop.isEmpty()) { drop.shrink(1); replanted=true; break; }
                    }
                    if (!level.setBlock(target, replanted ? young : Blocks.AIR.defaultBlockState(), 3)) {
                        if (replanted) storeDrops(pet,List.of(new ItemStack(seed)));
                        return;
                    }
                    if(replanted) pet.farmerReplants().remove(target.asLong());
                    else if(young!=null && !CropCompatibility.riceTop(state) && pet.farmerReplants().size()<4096)
                        pet.farmerReplants().put(target.asLong(),young);
                    level.levelEvent(2001, target, Block.getId(state));
                    storeDrops(pet, drops);
                    pet.rewardWork("crop:" + growingCrop, 6);
                    Long planted = pet.plantedAt().remove(target.asLong());
                    if (planted != null) pet.recordGrowth(growingCrop, level.getGameTime() - planted);
                    if (CropCompatibility.isStemFruit(state)) {
                        pet.status("Meyveyi topladı; sap yerinde kaldı");
                    } else if (CropCompatibility.riceTop(state)) {
                        pet.status("Pirinç başağını topladı; sudaki kök yeniden büyüyecek");
                    } else if (replanted) {
                        pet.plantedAt().put(target.asLong(), level.getGameTime());
                        pet.rewardWork("plant:" + growingCrop, 2);
                        pet.status("Olgun ekin hasat edilip yeniden ekildi");
                    } else pet.status("Olgun ekin hasat edildi; tohum bekliyor");
                } else if (plant) {
                    String toPlant=cropId(planting);
                    Item seed=CropCompatibility.seed(level,target,planting);
                    if (takeOneSource(pet, chest, seed)) {
                        if(!level.setBlock(target,planting,3)) {storeDrops(pet,List.of(new ItemStack(seed)));return;}
                        pet.farmerReplants().remove(target.asLong());
                        pet.plantedAt().put(target.asLong(), level.getGameTime());
                        pet.rewardWork("plant:" + toPlant, 2);
                        pet.status("Ekin ekildi: " + toPlant);
                    }
                } else if (fertilize && state.getBlock() instanceof BonemealableBlock growing
                    && growing.isValidBonemealTarget(level, target, state, net.minecraft.world.level.block.BonemealSource.INTERACTION)
                    && takeOneInventory(pet, Items.BONE_MEAL)) {
                    growing.performBonemeal(level, level.getRandom(), target, state, net.minecraft.world.level.block.BonemealSource.INTERACTION);
                    if (!level.getBlockState(target).equals(state)) {
                        pet.rewardWork("fertilize:" + growingCrop, 1);
                    }
                    pet.status("Sandıktaki kemik tozunu kullandı");
                }
                pet.workTarget(null);
                return;
            }
        }
        closeBoneMealChest(pet);
        cancelBreak(pet);
        pet.workTarget(null);
        // Previously planted mature crops are known targets; choose the nearest productive one.
        List<Long> plantingPositions = new ArrayList<>(pet.plantedAt().keySet());
        BlockPos knownMature = null;
        double knownScore = Double.NEGATIVE_INFINITY;
        for (long packed : plantingPositions) {
            BlockPos pos = BlockPos.of(packed);
            if (!inFarmArea(pet, pos) || !level.hasChunkAt(pos)
                || blockedFarmTarget(path, pos, now)) continue;
            BlockState state = level.getBlockState(pos);
            String foundCrop = cropId(state);
            if(FarmerSafety.avoids(pet,state)) continue;
            if (foundCrop == null) {
                pet.plantedAt().remove(packed);
                continue;
            }
            if (!acceptsCrop(pet, foundCrop)) continue;
            if (CropCompatibility.mature(level,pos,state)) {
                double score = farmTargetScore(pet, pos, foundCrop);
                if (score > knownScore) {
                    knownScore = score;
                    knownMature = pos;
                }
            }
        }
        if (knownMature != null) {
            pet.workTarget(knownMature);
            return;
        }
        int count = Math.min(pet.workUrge() >= 60 ? 2048 : 1024, pet.areaVolume());
        String otherCrop = null;
        boolean boneMealAvailable = hasSource(pet, chest, Items.BONE_MEAL);
        BlockPos matureTarget = null;
        BlockPos plantTarget = null;
        BlockPos fertilizeTarget = null;
        double matureScore = Double.NEGATIVE_INFINITY;
        double plantScore = Double.NEGATIVE_INFINITY;
        double fertilizeScore = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            BlockPos sample = pet.areaAt(pet.workCursor());
            pet.workCursor(pet.workCursor() + 1);
            if (sample == null) continue;
            // Players often select the soil layer; crops stand one block above it.
            for (int offset = -1; offset <= 4; offset++) {
                BlockPos pos = sample.above(offset);
                if (!inFarmArea(pet, pos) || !level.hasChunkAt(pos)
                    || blockedFarmTarget(path, pos, now)) continue;
                BlockState state = level.getBlockState(pos);
                String foundCrop = cropId(state);
                if(FarmerSafety.avoids(pet,state)) continue;
                boolean accepted = acceptsCrop(pet, foundCrop);
                if (foundCrop != null && !accepted) otherCrop = foundCrop;
                if (accepted && CropCompatibility.mature(level,pos,state)) {
                    double score = farmTargetScore(pet, pos, foundCrop);
                    if (score > matureScore) {
                        matureScore = score;
                        matureTarget = pos;
                    }
                    continue;
                }
                BlockState planting=state.isAir()?plantFor(pet,level,chest,pos,availablePlant):null;
                if (planting!=null) {
                    double score = farmTargetScore(pet, pos, cropId(planting));
                    if (score > plantScore) {
                        plantScore = score;
                        plantTarget = pos;
                    }
                    continue;
                }
                if (accepted && boneMealAvailable
                    && state.getBlock() instanceof BonemealableBlock growing
                    && growing.isValidBonemealTarget(level, pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION)) {
                    long planted = pet.plantedAt().getOrDefault(pos.asLong(), level.getGameTime());
                    long expected = pet.averageGrowth(foundCrop);
                    if (expected == 0 || level.getGameTime() - planted >= expected / 2) {
                        double score = farmTargetScore(pet, pos, foundCrop);
                        if (score > fertilizeScore) {
                            fertilizeScore = score;
                            fertilizeTarget = pos;
                        }
                    }
                }
            }
        }
        BlockPos next = matureTarget != null ? matureTarget
            : plantTarget != null ? plantTarget : fertilizeTarget;
        if (next != null) {
            pet.workTarget(next);
            return;
        }
        if (hasCargo(pet)) {
            FARMER_RETURN.put(pet, true);
            pet.status("Hasat beklerken ürünleri sandığa bırakacak");
            return;
        }
        if (otherCrop != null) pet.status("Alanda " + otherCrop + " var; ekin ayarı " + pet.crop());
        else pet.status("Ekinleri izliyor");
        BlockPos one = pet.cornerOne();
        BlockPos two = pet.cornerTwo();
        if (one != null && two != null) {
            double x = (one.getX() + two.getX() + 1) / 2.0D;
            double y = Math.min(one.getY(), two.getY()) + 2.0D;
            double z = (one.getZ() + two.getZ() + 1) / 2.0D;
            if (pet.distanceToSqr(x, y, z) > 16.0D) {
                pet.getNavigation().moveTo(x, y, z, pet.flightSpeed());
            }
        }
    }

    private static double farmTargetScore(PetEntity pet, BlockPos pos, String crop) {
        double distance = Math.sqrt(pet.distanceToSqr(pos.getX() + 0.5D,
            pos.getY() + 0.5D, pos.getZ() + 0.5D));
        return (pet.priority().equals(crop)?10000:0) + Math.min(20.0D, pet.workReward("crop:" + crop) * 0.05D) + pet.cravingBonus("crop:"+crop) - distance * 1.5D;
    }

    public static boolean inFarmArea(PetEntity pet, BlockPos pos) {
        BlockPos one = pet.cornerOne();
        BlockPos two = pet.cornerTwo();
        if (one == null || two == null) return false;
        return pos.getX() >= Math.min(one.getX(), two.getX())
            && pos.getX() <= Math.max(one.getX(), two.getX())
            && pos.getZ() >= Math.min(one.getZ(), two.getZ())
            && pos.getZ() <= Math.max(one.getZ(), two.getZ())
            && pos.getY() >= Math.min(one.getY(), two.getY()) - 1
            && pos.getY() <= Math.max(one.getY(), two.getY()) + 4;
    }

    private static void woodcut(PetEntity pet, ServerLevel level, Container chest) {
        Long nextScan = WOOD_PARKED.get(pet);
        if (nextScan != null) {
            parkWoodcutter(pet);
            if (level.getGameTime() < nextScan) return;
            WOOD_PARKED.put(pet, level.getGameTime() + 40);
        }
        TreeTask task = TREE_TASKS.get(pet);
        if(task!=null && (pet.disabled().contains(task.tree) || !pet.priority().isEmpty() && !pet.priority().equals(task.tree))) {
            cancelBreak(pet);TREE_TASKS.remove(pet);pet.workTarget(null);task=null;
        }
        if (task != null && !task.logs.isEmpty()) {
            BlockPos target = task.logs.peekFirst();
            if (!level.hasChunkAt(target)) {
                pet.status("Ağaç bölgesi yüklü değil");
                return;
            }
            if (!inWoodArea(pet, target) || !woodSpecies(level.getBlockState(target)).equals(task.wood)) {
                cancelBreak(pet);
                task.logs.removeFirst();
                return;
            }
            if (!approachTree(pet, level, task, target)) return;
            if (!woodCutProgress(pet, level, target)) return;
            BlockState state = level.getBlockState(target);
            List<ItemStack> drops = Block.getDrops(state, level, target, level.getBlockEntity(target),
                pet, PetMastery.woodTool(pet.workLevel(), level));
            if (!level.setBlock(target, Blocks.AIR.defaultBlockState(), 3)) return;
            level.levelEvent(2001, target, Block.getId(state));
            storeDrops(pet, drops);
            WoodMastery.rememberLeaves(pet,level,target);
            int priorLogs = pet.discoveries().getOrDefault(task.tree, 0);
            pet.discover(task.tree);
            if (!task.tree.equals(task.wood)) {
                var seed = BuiltInRegistries.ITEM.getValue(Identifier.parse(task.tree));
                WoodSaplings.remember(pet, new ItemStack(seed));
            }
            pet.rewardWork("wood:" + task.tree, priorLogs == 0 ? 5 : 2);
            pet.status("Odun topluyor: " + task.tree);
            if (isSoil(level.getBlockState(target.below()))) {
                if (WoodReplanting.inArea(pet,target) && pet.woodPlantingSites().size()<4096)
                    pet.woodPlantingSites().add(target.asLong());
            }
            task.logs.removeFirst();
            task.deferred = 0;
            task.obstacle = null;
            task.movementTarget = null;
            task.lastDistance = Double.POSITIVE_INFINITY;
            task.stalls = 0;
            if (task.logs.isEmpty()) {
                pet.rewardWork("tree:" + task.tree, 6);
                TREE_TASKS.remove(pet);
            }
            return;
        }
        cancelBreak(pet);
        TREE_TASKS.remove(pet);
        int count = Math.min(pet.workUrge() >= 60 ? 1024 : 512, pet.areaVolume());
        TreeTask best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        Set<Long> checked = new HashSet<>();
        int examined = 0;
        searchTrees: for (int i = 0; i < count; i++) {
            BlockPos sample = pet.areaAt(pet.workCursor());
            pet.workCursor(pet.workCursor() + 1);
            if (sample == null) continue;
            // The selected layer is usually the grass under the tree, not the first log.
            for (int offset = -1; offset <= 3; offset++) {
                BlockPos base = sample.above(offset);
                if (!inWoodRootArea(pet, base) || !level.hasChunkAt(base)) continue;
                BlockState state = level.getBlockState(base);
                if (!isNaturalLog(state) || !isSoil(level.getBlockState(base.below()))) continue;
                Map<Long, Long> blocked = TREE_BLOCKED.get(pet);
                if (blocked != null && blocked.getOrDefault(base.asLong(), 0L) > level.getGameTime()) continue;
                if (!checked.add(base.asLong())) continue;
                TreeTask found = findTree(level, pet, base);
                if (found != null && canCutTree(pet, found.tree)) {
                    for (BlockPos log : found.logs) {
                        if (inWoodRootArea(pet, log) && isSoil(level.getBlockState(log.below()))) {
                            checked.add(log.asLong());
                        }
                    }
                    double distance = Math.sqrt(pet.distanceToSqr(base.getX() + 0.5D,
                        base.getY() + 0.5D, base.getZ() + 0.5D));
                    double score = found.logs.size() * 0.4D
                        + Math.min(20.0D, pet.workReward("wood:" + found.tree) * 0.05D)
                        + pet.cravingBonus("wood:" + found.tree)
                        - distance * 2.0D;
                    if (score > bestScore) {
                        bestScore = score;
                        best = found;
                    }
                }
                if (++examined >= 12) break searchTrees;
            }
        }
        if (best != null) {
            WOOD_PARKED.remove(pet);
            TREE_TASKS.put(pet, best);
            return;
        }
        TreeTask orphan = findOrphanTree(pet, level);
        if (orphan != null) {
            WOOD_PARKED.remove(pet);
            TREE_TASKS.put(pet, orphan);
            pet.status("Ağacın kalan dallarını buldu");
            return;
        }
        if (hasCargo(pet)) {
            WOOD_IDLE_DEPOSIT.put(pet, true);
            pet.status("Ağaç kalmadı; eşyaları sandığa götürüyor");
        } else {
            WOOD_PARKED.put(pet, level.getGameTime() + 40);
            parkWoodcutter(pet);
        }
    }

    private static void parkWoodcutter(PetEntity pet) {
        BlockPos chest = pet.chestPos();
        double x = chest.getX() + 0.5, y = chest.getY() + 1.02, z = chest.getZ() + 0.5;
        pet.status("Sandığın üzerinde yeni ağaç bekliyor");
        if (pet.distanceToSqr(x, y, z) <= 0.15 * 0.15) {
            pet.getNavigation().stop();
            pet.getMoveControl().setWantedPosition(pet.getX(), pet.getY(), pet.getZ(), 0);
            pet.setDeltaMovement(Vec3.ZERO);
        } else if (pet.distanceToSqr(x, y, z) <= 4) {
            pet.getNavigation().stop();
            pet.getMoveControl().setWantedPosition(x, y, z, pet.flightSpeed() * 0.5);
        } else pet.getNavigation().moveTo(x, y, z, pet.flightSpeed());
    }

    private static TreeTask findOrphanTree(PetEntity pet, ServerLevel level) {
        if (pet.discoveries().isEmpty()) return null;
        boolean knowsSharedTrunkTree = pet.discoveries().keySet().stream().anyMatch(key -> key.endsWith("_sapling"));
        BlockPos one = pet.cornerOne();
        BlockPos two = pet.cornerTwo();
        int minY = Math.max(level.getMinY(), Math.min(one.getY(), two.getY()) - 2);
        int maxY = Math.min(level.getMaxY()+1 - 1, Math.max(one.getY(), two.getY()) + 64);
        int height = maxY - minY + 1;
        int side = 17;
        int volume = side * side * height;
        int cursor = TREE_ORPHAN_CURSORS.getOrDefault(pet, 0);
        BlockPos center = pet.blockPosition();
        for (int i = 0; i < Math.min(1024, volume); i++) {
            int index = Math.floorMod(cursor + i, volume);
            BlockPos pos = new BlockPos(center.getX() - 8 + index % side,
                minY + (index / side) % height,
                center.getZ() - 8 + index / (side * height));
            if (!inWoodRootColumn(pet, pos) || !level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            String wood = woodSpecies(state);
            if (wood.isEmpty() || (!pet.discoveries().containsKey(wood) && (!knowsSharedTrunkTree || wood.indexOf(':') >= 0))) continue;
            Map<Long, Long> blocked = TREE_BLOCKED.get(pet);
            if (blocked != null && blocked.entrySet().stream().anyMatch(entry ->
                entry.getValue() > level.getGameTime()
                    && Math.pow(BlockPos.of(entry.getKey()).getX() - pos.getX(), 2)
                        + Math.pow(BlockPos.of(entry.getKey()).getZ() - pos.getZ(), 2)
                        < 24.0D * 24.0D)) continue;
            TreeTask found = findTree(level, pet, pos, true);
            if (found != null && pet.discoveries().containsKey(found.tree) && canCutTree(pet, found.tree)) {
                TREE_ORPHAN_CURSORS.put(pet, Math.floorMod(cursor + i + 1, volume));
                return found;
            }
        }
        TREE_ORPHAN_CURSORS.put(pet, Math.floorMod(cursor + 1024, volume));
        return null;
    }

    private static boolean inWoodArea(PetEntity pet, BlockPos pos) {
        BlockPos one = pet.cornerOne();
        BlockPos two = pet.cornerTwo();
        if (one == null || two == null) return false;
        int minY = Math.min(one.getY(), two.getY());
        int maxY = Math.max(one.getY(), two.getY());
        return pos.getX() >= Math.min(one.getX(), two.getX()) - 24
            && pos.getX() <= Math.max(one.getX(), two.getX()) + 24
            && pos.getZ() >= Math.min(one.getZ(), two.getZ()) - 24
            && pos.getZ() <= Math.max(one.getZ(), two.getZ()) + 24
            && pos.getY() >= minY - 2 && pos.getY() <= maxY + 64;
    }

    private static boolean inWoodRootArea(PetEntity pet, BlockPos pos) {
        BlockPos one = pet.cornerOne();
        BlockPos two = pet.cornerTwo();
        if (one == null || two == null) return false;
        return inWoodRootColumn(pet, pos)
            && pos.getY() >= Math.min(one.getY(), two.getY()) - 2
            && pos.getY() <= Math.max(one.getY(), two.getY()) + 3;
    }

    private static boolean inWoodRootColumn(PetEntity pet, BlockPos pos) {
        BlockPos one = pet.cornerOne();
        BlockPos two = pet.cornerTwo();
        return one != null && two != null
            && pos.getX() >= Math.min(one.getX(), two.getX())
            && pos.getX() <= Math.max(one.getX(), two.getX())
            && pos.getZ() >= Math.min(one.getZ(), two.getZ())
            && pos.getZ() <= Math.max(one.getZ(), two.getZ());
    }

    private static boolean canCutTree(PetEntity pet, String tree) {
        return !pet.disabled().contains(tree) && (pet.priority().isEmpty() || pet.priority().equals(tree));
    }

    private static boolean isSoil(BlockState state) { return WoodCompatibility.soil(state); }
    private static boolean isNaturalLog(BlockState state) { return WoodCompatibility.log(state); }
    private static String woodKey(BlockState state) { return WoodCompatibility.key(state); }
    private static String woodSpecies(BlockState state) { return WoodCompatibility.species(state); }

    private static TreeTask findTree(ServerLevel level, PetEntity pet, BlockPos base) {
        return findTree(level, pet, base, false);
    }

    private static TreeTask findTree(ServerLevel level, PetEntity pet, BlockPos base,
                                     boolean allowLeaflessRemainder) {
        String type = woodSpecies(level.getBlockState(base));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<Long> queued = new HashSet<>();
        List<BlockPos> logs = new ArrayList<>();
        queue.add(base);
        queued.add(base.asLong());
        boolean leaves = false;
        Map<Block, Integer> crown = new HashMap<>();
        Set<Long> countedLeaves = new HashSet<>();
        boolean sharedTrunk = type.indexOf(':') < 0;
        while (!queue.isEmpty() && logs.size() < 4096) {
            BlockPos pos = queue.removeFirst();
            if (!inWoodArea(pet, pos) || !level.hasChunkAt(pos)) continue;
            if (!woodSpecies(level.getBlockState(pos)).equals(type)) continue;
            logs.add(pos);
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        BlockPos next = pos.offset(dx, dy, dz);
                        if (!inWoodArea(pet, next) || !level.hasChunkAt(next)) continue;
                        BlockState state = level.getBlockState(next);
                        if (WoodCompatibility.canopy(state)) {
                            leaves = true;
                            if (sharedTrunk && state.is(net.minecraft.tags.BlockTags.LEAVES) && countedLeaves.add(next.asLong())) {
                                crown.merge(state.getBlock(), 1, Integer::sum);
                            }
                        }
                        if (woodSpecies(state).equals(type) && queued.add(next.asLong())) queue.addLast(next);
                    }
                }
            }
        }
        if ((!leaves && !allowLeaflessRemainder) || logs.isEmpty()) return null;
        logs.sort((a, b) -> {
            int height = Integer.compare(a.getY(), b.getY());
            if (height != 0) return height;
            return Double.compare(pet.distanceToSqr(a.getX(), a.getY(), a.getZ()),
                pet.distanceToSqr(b.getX(), b.getY(), b.getZ()));
        });
        return new TreeTask(base, type, WoodCompatibility.crownSpecies(type, crown), new ArrayDeque<>(logs));
    }

    private static Item saplingFor(String wood) { return WoodCompatibility.sapling(wood); }

    private static final class TreeTask {
        final BlockPos base;
        final String wood;
        final String tree;
        final ArrayDeque<BlockPos> logs;
        BlockPos obstacle;
        BlockPos movementTarget;
        double lastDistance = Double.POSITIVE_INFINITY;
        int stalls;
        int deferred;
        int leavesCleared;

        TreeTask(BlockPos base, String wood, String tree, ArrayDeque<BlockPos> logs) {
            this.base = base;
            this.wood = wood;
            this.tree = tree;
            this.logs = logs;
        }
    }

    private static final class FarmerPath {
        final Map<Long, Long> blockedUntil = new HashMap<>();
        BlockPos target;
        double lastDistance = Double.POSITIVE_INFINITY;
        int stalls;
    }

    private static final class BreakTask {
        final BlockPos pos;
        final Block block;
        int step;
        boolean woodCut;
        int cutDuration,cutMastery;
        BlockState cutState;
        long startedAt;
        long lastTick;

        BreakTask(BlockPos pos, Block block) {
            this.pos = pos;
            this.block = block;
        }
    }

    private static final class DepositTask {
        final BlockPos pos;
        final long openedAt;
        boolean deposited;

        DepositTask(BlockPos pos, long openedAt) {
            this.pos = pos;
            this.openedAt = openedAt;
        }
    }
}


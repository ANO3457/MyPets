package com.mayk.sinek;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Pet assignments outlive chunk unloads; a job chest is a temporary role on a normal chest. */
final class ChestLifecycle {
    private static int converting;
    private ChestLifecycle() { }
    static boolean converting() { return converting > 0; }
    private static String dimension(ServerLevel level) { return level.dimension().identifier().toString(); }

    static void indexLoaded(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels())
            for (Entity entity : level.getAllEntities())
                if (entity instanceof PetEntity pet && pet.isTame()) sync(pet);
    }

    static void sync(PetEntity pet) {
        if (!(pet.level() instanceof ServerLevel level) || !pet.isTame() || pet.getOwnerUUID() == null) return;
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        ChestRegistry.Binding link = registry.binding(pet.getUUID());
        String dim = dimension(level);
        if (link == null) link = new ChestRegistry.Binding(pet.getOwnerUUID(), dim, pet.chestPos(), pet.ingredientPos());
        if (!link.owner().equals(pet.getOwnerUUID()) || !link.dimension().equals(dim)) {
            detach(level.getServer(), pet.getUUID());
            link = new ChestRegistry.Binding(pet.getOwnerUUID(), dim, null, null);
        }
        BlockPos main = valid(level, link.chest(), pet.getOwnerUUID(),
            pet.kind() == PetKind.ALCHEMIST ? ChestRole.ALCHEMIST_OUTPUT : ChestRole.forPet(pet.kind())) ? link.chest() : null;
        BlockPos input = pet.kind() == PetKind.ALCHEMIST && valid(level, link.ingredient(), pet.getOwnerUUID(), ChestRole.ALCHEMIST)
            ? link.ingredient() : null;
        if(main!=null && level.hasChunkAt(main) && !ChestMastery.canAssign(level,main,pet.workLevel())) main=null;
        if(input!=null && level.hasChunkAt(input) && !ChestMastery.canAssign(level,input,pet.workLevel())) input=null;
        registry.bind(pet.getUUID(), new ChestRegistry.Binding(pet.getOwnerUUID(), dim, main, input));
        pet.applyChestAssignments(main, input);
        ChestMastery.sync(pet);
    }

    private static boolean valid(ServerLevel level, BlockPos pos, UUID owner, ChestRole role) {
        if (pos == null) return false;
        ChestRegistry.Entry entry = ChestRegistry.get(level.getServer()).at(level, pos);
        if (entry == null || entry.role() != role || !entry.owner().equals(owner)) return false;
        if (!level.hasChunkAt(pos)) return true;
        BlockState state = level.getBlockState(pos);
        return level.getBlockEntity(pos) instanceof Container
            && (state.getBlock() instanceof WorkChestBlock block && block.role() == role
                || role == ChestRole.ALCHEMIST_OUTPUT && state.is(Blocks.CHEST));
    }

    static boolean sameChest(ServerLevel level, BlockPos first, BlockPos second) {
        return first != null && second != null && (first.equals(second)
            || second.equals(WorkChestAccess.partner(level, first))
            || ChestRegistry.get(level.getServer()).group(dimension(level), first).contains(second));
    }

    static void assigned(PetEntity pet, BlockPos previous) {
        if (!(pet.level() instanceof ServerLevel level) || pet.getOwnerUUID() == null) return;
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        String dim = dimension(level);
        registry.bind(pet.getUUID(), new ChestRegistry.Binding(pet.getOwnerUUID(), dim, pet.chestPos(), pet.ingredientPos()));
        for (BlockPos pos : new BlockPos[] {pet.chestPos(), pet.ingredientPos()})
            if (pos != null) registry.finishRestore(dim, registry.group(dim, pos));
        if (previous != null) restoreUnused(level.getServer(), dim, previous);
        ChestMastery.sync(pet);
    }

    static void detach(MinecraftServer server, UUID id) {
        ChestRegistry.Binding old = ChestRegistry.get(server).forget(id);
        if (old == null) return;
        if (old.chest() != null) restoreUnused(server, old.dimension(), old.chest());
        if (old.ingredient() != null) restoreUnused(server, old.dimension(), old.ingredient());
    }

    private static ServerLevel level(MinecraftServer server, String dimension) {
        for (ServerLevel level : server.getAllLevels()) if (dimension(level).equals(dimension)) return level;
        return null;
    }

    private static void restoreUnused(MinecraftServer server, String dim, BlockPos pos) {
        ChestRegistry registry = ChestRegistry.get(server);
        Set<BlockPos> group = registry.group(dim, pos);
        if (registry.hasUsers(dim, group)) return;
        ServerLevel level = level(server, dim);
        if (level == null) return;
        List<ChestRegistry.Entry> entries = group.stream().map(p -> registry.at(dim, p)).filter(Objects::nonNull).toList();
        if (entries.isEmpty()) return;
        for (ChestRegistry.Entry entry : entries) registry.queueRestore(entry);
        restorePending(level);
    }

    /** Called before the removed block entity is discarded, for players, explosions and other removals. */
    static void removed(ServerLevel level, BlockPos pos, BlockState removedState) {
        if (converting()) return;
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        ChestRegistry.Entry entry = registry.at(level, pos);
        if (entry == null || entry.role() == ChestRole.FOOD) {
            registry.remove(level, pos);
            PetRosterData.get(level.getServer()).forgetChestSources(dimension(level), Set.of(pos));
            return;
        }
        Set<BlockPos> group = registry.group(dimension(level), pos);
        if (removedState.hasProperty(WorkChestBlock.TYPE) && removedState.getValue(WorkChestBlock.TYPE) != ChestType.SINGLE)
            group.add(pos.relative(WorkChestBlock.connectedDirection(removedState)));
        List<ChestRegistry.Entry> previous = group.stream().map(p -> registry.at(level, p)).filter(Objects::nonNull).toList();
        indexLoaded(level.getServer());
        Set<UUID> changed = registry.invalidate(dimension(level), group);
        registry.removeGroup(dimension(level), group);
        PetRosterData.get(level.getServer()).forgetChestSources(dimension(level), group);
        for (UUID id : changed) {
            PetEntity pet = PetRosterData.findLoaded(level.getServer(), id);
            if (pet != null) sync(pet);
        }
        for (ChestRegistry.Entry half : previous) if (!half.pos().equals(pos)) registry.queueRestore(half);
        restorePending(level);
    }

    static void restorePending(ServerLevel level) {
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        String dim = dimension(level);
        for (ChestRegistry.Entry entry : registry.pendingRestores(dim)) {
            Set<BlockPos> group = new HashSet<>(Set.of(entry.pos()));
            if (entry.partner() != null && registry.at(dim, entry.partner()) != null) group.add(entry.partner());
            if (registry.hasUsers(dim, group)) { registry.finishRestore(dim, group); continue; }
            if (group.stream().anyMatch(pos -> !level.hasChunkAt(pos))) continue;
            if (group.stream().map(pos -> registry.at(dim, pos)).filter(Objects::nonNull)
                .anyMatch(current -> current.role() != entry.role() || !current.owner().equals(entry.owner()))) {
                registry.finishRestore(dim, group);
                continue;
            }
            List<BlockPos> converted = new ArrayList<>();
            converting++;
            try {
                // Save both original states first, before replacing one half updates the other.
                List<BlockState> states = group.stream().map(level::getBlockState).toList();
                int i = 0;
                for (BlockPos pos : group) {
                    BlockState state = states.get(i++);
                    ChestRegistry.Entry current = registry.at(level, pos);
                    if (current != null && (current.role() != entry.role() || !current.owner().equals(entry.owner()))) continue;
                    if (state.getBlock() instanceof WorkChestBlock block && block.role() == entry.role() && block.role() != ChestRole.FOOD) {
                        restoreHalf(level, pos, state, group.size() == 2);
                        converted.add(pos);
                    }
                }
                registry.removeGroup(dim, group);
                PetRosterData.get(level.getServer()).forgetChestSources(dim, group);
                for (BlockPos pos : converted) level.updateNeighborsAt(pos, Blocks.CHEST);
            } finally { converting--; }
        }
    }

    private static void restoreHalf(ServerLevel level, BlockPos pos, BlockState state, boolean doubleChest) {
        BlockEntity oldEntity = level.getBlockEntity(pos);
        if (!(oldEntity instanceof Container old)) return;
        CompoundTag saved = oldEntity.saveWithoutMetadata(level.registryAccess());
        List<ItemStack> overflow = new ArrayList<>();
        for (int i = 27; i < old.getContainerSize(); i++) if (!old.getItem(i).isEmpty()) overflow.add(old.getItem(i).copy());
        for (var player : level.players()) if (player.containerMenu.slots.stream().anyMatch(slot -> slot.container == old
            || slot.container instanceof CompoundContainer pair && pair.contains(old)
            || slot.container instanceof DepotPageContainer page && page.uses(old))) player.closeContainer();
        old.clearContent(); // onRemove must not duplicate the inventory while the shell changes.
        BlockState normal = normalState(state, doubleChest);
        level.setBlock(pos, normal, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        BlockEntity replacement = level.getBlockEntity(pos);
        if (replacement != null) { replacement.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), saved)); replacement.setChanged(); }
        else throw new IllegalStateException("Normal chest block entity missing at " + pos);
        for (ItemStack stack : overflow) Block.popResource(level, pos, stack);
    }

    static BlockState normalState(BlockState state, boolean doubleChest) {
        BlockState normal = Blocks.CHEST.defaultBlockState();
        if (state.hasProperty(ChestBlock.FACING)) normal = normal.setValue(ChestBlock.FACING, state.getValue(ChestBlock.FACING));
        if (doubleChest && state.hasProperty(ChestBlock.TYPE)) normal = normal.setValue(ChestBlock.TYPE, state.getValue(ChestBlock.TYPE));
        return normal;
    }
}

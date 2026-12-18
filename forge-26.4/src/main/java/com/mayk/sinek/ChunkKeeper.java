package com.mayk.sinek;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** A maximum of nine side-connected chunks, saved with the pet rather than permanent force-load flags. */
final class ChunkKeeper {
    private static final int[] CAPACITY = {1, 2, 4, 6, 9};
    private static final int[] COST = {32, 64, 3, 12};
    int tier;
    final Set<Long> chunks = new LinkedHashSet<>();
    private int patrol;
    private BlockPos destination;
    private long nextPatrol;
    int capacity() { return CAPACITY[Math.max(0, Math.min(4, tier))]; }
    Item nextMaterial() { return tier >= 2 ? Items.NETHERITE_INGOT : Items.DIAMOND; }
    int nextCost() { return tier >= 4 ? 0 : COST[Math.max(0, tier)]; }
    void screenData(CompoundTag data) {
        data.putInt("KeeperCapacity",capacity());
        data.putInt("KeeperTier",tier);
        data.putInt("KeeperNextCost",nextCost());
        data.putInt("KeeperNextCapacity",CAPACITY[Math.min(4,tier+1)]);
        data.putString("KeeperNextItem",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(nextMaterial()).toString());
        data.putString("KeeperUpgrade",upgradeDescription());
        data.putLongArray("KeeperChunks",chunks.stream().mapToLong(Long::longValue).toArray());
    }
    String upgradeDescription() {
        return tier >= 4 ? "Son kademe: 9 chunk (3×3)" : nextCost() + (nextMaterial() == Items.NETHERITE_INGOT ? " netherit külçesi" : " elmas") + " → " + CAPACITY[tier + 1] + " chunk";
    }
    boolean upgrade(PetEntity pet, Player player, ItemStack held) {
        if (!pet.ownedBy(player) || tier >= 4 || !held.is(nextMaterial())) return false;
        if (held.getCount() < nextCost()) return false;
        if (!player.getAbilities().instabuild) held.shrink(nextCost());
        tier++;
        PetWorkChunks.track(pet);
        return true;
    }
    String select(PetEntity pet, BlockPos clicked) {
        ChunkPos pos = PetCompat.chunk(clicked); long key = pos.pack();
        if (chunks.contains(key)) {
            Set<Long> remaining = new LinkedHashSet<>(chunks); remaining.remove(key);
            if (!connected(remaining)) return "Bu chunk bağlantı köprüsü; önce uçtaki chunk'ları kaldır";
            chunks.remove(key); destination = null; PetWorkChunks.track(pet);
            return null;
        }
        if (chunks.size() >= capacity()) return "Chunk hakkı dolu: " + chunks.size() + "/" + capacity() + "; " + upgradeDescription();
        Set<Long> proposed = new LinkedHashSet<>(chunks); proposed.add(key);
        if (!connected(proposed)) return "Yeni chunk seçilenlere kenardan temas etmeli; boşluk veya çapraz bağlantı olmaz";
        if (!footprint(proposed)) return "Seçilen chunk'lar en fazla 3×3 bölgeye sığmalı";
        chunks.add(key); destination = null; PetWorkChunks.track(pet);
        return null;
    }
    static boolean connected(Set<Long> values) {
        if (values.isEmpty()) return true;
        Set<Long> seen = new LinkedHashSet<>(); ArrayDeque<Long> queue = new ArrayDeque<>();
        queue.add(values.iterator().next());
        while (!queue.isEmpty()) {
            long key = queue.removeFirst(); if (!seen.add(key)) continue;
            ChunkPos c = PetCompat.chunk(key);
            for (int[] direction : new int[][]{{1,0},{-1,0},{0,1},{0,-1}}) {
                long neighbor = ChunkPos.pack(c.x() + direction[0], c.z() + direction[1]);
                if (values.contains(neighbor) && !seen.contains(neighbor)) queue.add(neighbor);
            }
        }
        return seen.size() == values.size();
    }
    static boolean footprint(Set<Long> values) {
        int minX=Integer.MAX_VALUE,maxX=Integer.MIN_VALUE,minZ=Integer.MAX_VALUE,maxZ=Integer.MIN_VALUE;
        for (long value : values) { ChunkPos c=PetCompat.chunk(value); minX=Math.min(minX,c.x());maxX=Math.max(maxX,c.x());minZ=Math.min(minZ,c.z());maxZ=Math.max(maxZ,c.z()); }
        return values.isEmpty() || (long)maxX-minX<3 && (long)maxZ-minZ<3;
    }
    void clear() { chunks.clear(); destination=null; }
    void save(CompoundTag tag) { tag.putInt("KeeperTier",tier); tag.putLongArray("KeeperChunks",chunks.stream().mapToLong(Long::longValue).toArray()); }
    void load(CompoundTag tag) {
        tier=Math.max(0,Math.min(4,tag.getIntOr("KeeperTier", 0))); clear();
        for(long value:tag.getLongArray("KeeperChunks").orElseGet(() -> new long[0])) { if(chunks.size()>=capacity()) break;chunks.add(value); }
        if(!connected(chunks) || !footprint(chunks)) clear();
    }
    void tick(PetEntity pet, ServerLevel level) {
        if (chunks.isEmpty()) {pet.status("Bekçi asasıyla chunk seç");return;}
        long now=level.getGameTime();
        if(destination==null || now>=nextPatrol || PetFlightPath.failed(pet)
            || pet.distanceToSqr(Vec3.atCenterOf(destination))<2 && PetFlightPath.targetReachableAt(pet,level,pet.position(),destination,2)) {
            PetFlightPath.clear(pet);
            var selected=chunks.stream().toList();int turn=patrol++;ChunkPos chunk=ChunkPos.unpack(selected.get(Math.floorMod(turn,selected.size())));
            int corner=Math.floorMod(turn/selected.size(),4);
            int x=chunk.getMinBlockX()+(corner==0 || corner==3?4:11),z=chunk.getMinBlockZ()+(corner<2?4:11);
            if(level.getChunkSource().getChunkNow(chunk.x(),chunk.z())==null) {pet.status("Seçilen chunk yükleniyor");return;}
            int ground=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            destination=patrolPoint(pet,level,chunk,x,z,ground);
            nextPatrol=now+1200;
            pet.rewardWork("keeper:patrol",1);
        }
        if(destination!=null) PetFlightPath.to(pet,level,destination,1);
        pet.status("Bölgeyi koruyor: "+chunks.size()+"/"+capacity()+" chunk aktif");
    }

    private static BlockPos patrolPoint(PetEntity pet,ServerLevel level,ChunkPos chunk,int x,int z,int ground) {
        // A shallow roof used to force the patrol point above the sealed room.
        // Prefer clear cells at the pet's current altitude, including nearby cells
        // when the nominal corner lands in a wall, before trying surface air.
        for(int base:new int[]{pet.getBlockY(),ground+1}) for(int dy:new int[]{0,1,-1,2,-2,3,-3,4,-4,5,6,7})
            for(int radius=0;radius<=3;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++) {
                if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
                var candidate=new BlockPos(x+dx,base+dy,z+dz);
                if(candidate.getY()<=level.getMinY() || candidate.getY()>=level.getMaxY()+1-1 || !PetCompat.chunk(candidate).equals(chunk))continue;
                if(PetFlightPath.free(pet,level,candidate))return candidate;
            }
        return null;
    }
}

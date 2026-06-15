package com.danyulnorman.silenceintheforest;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class VashtaWorldData extends SavedData {
    private static final String DATA_KEY = "silence_in_the_forest_trees";

    // Chunks already scanned for oak trees — prevents re-rolling activation on every load
    private final Set<ChunkPos> scannedChunks = new HashSet<>();
    // Tree root block positions (base log of each Vashta-active tree)
    private final Set<BlockPos> activeTrees = new HashSet<>();
    // Infected placed blocks: position → game tick at which block hatches
    private final Map<BlockPos, Long> infectedBlocks = new HashMap<>();
    // Hatched block positions — visually consumed, now exert proximity pressure
    private final Set<BlockPos> hatchedBlocks = new HashSet<>();

    public VashtaWorldData() {}

    public static VashtaWorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(VashtaWorldData::load, VashtaWorldData::new, DATA_KEY);
    }

    public static VashtaWorldData load(CompoundTag tag) {
        VashtaWorldData data = new VashtaWorldData();

        ListTag chunks = tag.getList("ScannedChunks", Tag.TAG_LONG);
        for (Tag t : chunks) {
            data.scannedChunks.add(new ChunkPos(((LongTag) t).getAsLong()));
        }

        ListTag trees = tag.getList("ActiveTrees", Tag.TAG_COMPOUND);
        for (Tag t : trees) {
            data.activeTrees.add(NbtUtils.readBlockPos((CompoundTag) t));
        }

        ListTag infected = tag.getList("InfectedBlocks", Tag.TAG_COMPOUND);
        for (Tag t : infected) {
            CompoundTag entry = (CompoundTag) t;
            BlockPos pos = NbtUtils.readBlockPos(entry.getCompound("Pos"));
            long hatchAt = entry.getLong("HatchAt");
            data.infectedBlocks.put(pos, hatchAt);
        }

        ListTag hatched = tag.getList("HatchedBlocks", Tag.TAG_COMPOUND);
        for (Tag t : hatched) {
            data.hatchedBlocks.add(NbtUtils.readBlockPos((CompoundTag) t));
        }

        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag chunks = new ListTag();
        for (ChunkPos cp : scannedChunks) {
            chunks.add(LongTag.valueOf(cp.toLong()));
        }
        tag.put("ScannedChunks", chunks);

        ListTag trees = new ListTag();
        for (BlockPos pos : activeTrees) {
            trees.add(NbtUtils.writeBlockPos(pos));
        }
        tag.put("ActiveTrees", trees);

        ListTag infected = new ListTag();
        for (Map.Entry<BlockPos, Long> entry : infectedBlocks.entrySet()) {
            CompoundTag e = new CompoundTag();
            e.put("Pos", NbtUtils.writeBlockPos(entry.getKey()));
            e.putLong("HatchAt", entry.getValue());
            infected.add(e);
        }
        tag.put("InfectedBlocks", infected);

        ListTag hatched = new ListTag();
        for (BlockPos pos : hatchedBlocks) {
            hatched.add(NbtUtils.writeBlockPos(pos));
        }
        tag.put("HatchedBlocks", hatched);

        return tag;
    }

    public boolean isChunkScanned(ChunkPos pos) { return scannedChunks.contains(pos); }
    public void markChunkScanned(ChunkPos pos) { scannedChunks.add(pos); setDirty(); }

    public boolean isActiveTree(BlockPos pos) { return activeTrees.contains(pos); }
    public Set<BlockPos> getActiveTrees() { return Collections.unmodifiableSet(activeTrees); }
    public void addActiveTree(BlockPos pos) { activeTrees.add(pos); setDirty(); }
    public void removeActiveTree(BlockPos pos) { activeTrees.remove(pos); setDirty(); }

    public Map<BlockPos, Long> getInfectedBlocks() { return Collections.unmodifiableMap(infectedBlocks); }
    public void addInfectedBlock(BlockPos pos, long hatchAt) { infectedBlocks.put(pos, hatchAt); setDirty(); }
    public void removeInfectedBlock(BlockPos pos) { infectedBlocks.remove(pos); setDirty(); }

    public Set<BlockPos> getHatchedBlocks() { return Collections.unmodifiableSet(hatchedBlocks); }
    public void addHatchedBlock(BlockPos pos) { hatchedBlocks.add(pos); setDirty(); }
    public void removeHatchedBlock(BlockPos pos) { hatchedBlocks.remove(pos); setDirty(); }
}

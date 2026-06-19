package com.danyulnorman.silenceintheforest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class VashtaWorldData extends SavedData {

    private final Set<ChunkPos> scannedChunks = new HashSet<>();
    private final Set<BlockPos> activeTrees = new HashSet<>();
    private final Map<BlockPos, Long> infectedBlocks = new HashMap<>();
    private final Set<BlockPos> hatchedBlocks = new HashSet<>();

    public VashtaWorldData() {}

    private record InfectedEntry(BlockPos pos, long hatchAt) {
        static final Codec<InfectedEntry> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                BlockPos.CODEC.fieldOf("p").forGetter(InfectedEntry::pos),
                Codec.LONG.fieldOf("t").forGetter(InfectedEntry::hatchAt)
            ).apply(instance, InfectedEntry::new)
        );
    }

    public static final Codec<VashtaWorldData> CODEC = RecordCodecBuilder.create(instance ->
        instance.group(
            ChunkPos.CODEC.listOf()
                .optionalFieldOf("scanned_chunks", List.of())
                .forGetter(d -> List.copyOf(d.scannedChunks)),
            BlockPos.CODEC.listOf()
                .optionalFieldOf("active_trees", List.of())
                .forGetter(d -> List.copyOf(d.activeTrees)),
            InfectedEntry.CODEC.listOf()
                .optionalFieldOf("infected_blocks", List.of())
                .forGetter(d -> d.infectedBlocks.entrySet().stream()
                    .map(e -> new InfectedEntry(e.getKey(), e.getValue()))
                    .collect(Collectors.toList())),
            BlockPos.CODEC.listOf()
                .optionalFieldOf("hatched_blocks", List.of())
                .forGetter(d -> List.copyOf(d.hatchedBlocks))
        ).apply(instance, (scanned, trees, infected, hatched) -> {
            VashtaWorldData data = new VashtaWorldData();
            data.scannedChunks.addAll(scanned);
            data.activeTrees.addAll(trees);
            infected.forEach(e -> data.infectedBlocks.put(e.pos(), e.hatchAt()));
            data.hatchedBlocks.addAll(hatched);
            return data;
        })
    );

    public static final SavedDataType<VashtaWorldData> TYPE = new SavedDataType<>(
        Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, "trees"),
        VashtaWorldData::new,
        CODEC,
        DataFixTypes.LEVEL
    );

    public static VashtaWorldData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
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

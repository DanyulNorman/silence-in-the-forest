package com.danyulnorman.silenceintheforest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class VashtaTreeManager {
    // Per-player accumulated seconds spent near an active tree
    private static final Map<UUID, Integer> proximitySeconds    = new HashMap<>();
    // Per-player randomly-rolled threshold (re-rolled each fresh approach)
    private static final Map<UUID, Integer> proximityThresholds = new HashMap<>();

    // --- Chunk scanning ---

    public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        if (level.dimension() != Level.OVERWORLD) return;
        VashtaWorldData data = VashtaWorldData.get(level.getServer());
        ChunkPos chunkPos = chunk.getPos();
        if (data.isChunkScanned(chunkPos)) return;
        data.markChunkScanned(chunkPos);
        scanChunkForTrees(level, chunk, data);
    }

    private static void scanChunkForTrees(ServerLevel level, LevelChunk chunk, VashtaWorldData data) {
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        int minY = level.getMinY();
        List<BlockPos> candidates = new ArrayList<>();

        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = minX + lx;
                int z = minZ + lz;

                // Check biome directly from chunk's noise data to avoid level-level chunk dispatch.
                // Quart position = block position >> 2 (1 quart = 4 blocks). Y quart 16 = block Y 64.
                Holder<Biome> biome = chunk.getNoiseBiome(x >> 2, 16, z >> 2);
                if (!biome.is(BiomeTags.IS_FOREST)) continue;

                // MOTION_BLOCKING_NO_LEAVES: top of trunk (leaves excluded from heightmap)
                int topY = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, lx, lz);

                // Scan downward from trunk top to find the base log (log with non-log below).
                // Use chunk.getBlockState() — direct O(1) section lookup, no level dispatch.
                for (int y = topY; y >= Math.max(topY - 12, minY + 1); y--) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!chunk.getBlockState(pos).is(Blocks.OAK_LOG)) continue;
                    BlockPos below = pos.below();
                    if (!chunk.getBlockState(below).is(Blocks.OAK_LOG)
                            && !chunk.getBlockState(below).is(Blocks.OAK_WOOD)) {
                        candidates.add(pos);
                        break;
                    }
                }
            }
        }

        int activated = 0;
        for (BlockPos base : candidates) {
            if (level.getRandom().nextFloat() < SifConfig.TREE_ACTIVATION_RATE) {
                data.addActiveTree(base);
                activated++;
            }
        }
        if (activated > 0) {
            SilenceInTheForest.LOGGER.debug("[SiF] Chunk {} — activated {}/{} Vashta trees",
                    chunk.getPos(), activated, candidates.size());
        }
    }

    // --- Proximity: called once per second from server tick ---

    public static void tickProximity(MinecraftServer server) {
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) return;
        VashtaWorldData data = VashtaWorldData.get(server);
        if (data.getActiveTrees().isEmpty()) return;

        // Night: day-time ticks 12000–23999 (midnight ≈ 18000)
        boolean isNight = overworld.getOverworldClockTime() % 24000 >= 12000;

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (player.level() != overworld) continue;
            UUID uuid = player.getUUID();

            // Already marked — clear any accumulator and threshold
            if (PresenceTracker.isMarked(uuid)) {
                proximitySeconds.remove(uuid);
                proximityThresholds.remove(uuid);
                continue;
            }

            // Immune players are ignored entirely
            if (PresenceTracker.isImmune(uuid)) {
                proximitySeconds.remove(uuid);
                proximityThresholds.remove(uuid);
                continue;
            }

            boolean near = false;
            BlockPos playerPos = player.blockPosition();
            double radiusSq = SifConfig.PROXIMITY_RADIUS * SifConfig.PROXIMITY_RADIUS;
            for (BlockPos tree : data.getActiveTrees()) {
                if (playerPos.distSqr(tree) < radiusSq) { near = true; break; }
            }
            // Hatched blocks (post-hatch, visually consumed) exert the same proximity
            // pressure as active trees — players must dismantle them to stay safe.
            if (!near) {
                for (BlockPos hatchedPos : data.getHatchedBlocks()) {
                    if (playerPos.distSqr(hatchedPos) < radiusSq) { near = true; break; }
                }
            }

            if (near) {
                // Roll a fresh threshold on first tick of each approach
                if (!proximityThresholds.containsKey(uuid)) {
                    int range = SifConfig.PROXIMITY_SECONDS_MAX - SifConfig.PROXIMITY_SECONDS_MIN;
                    int threshold = SifConfig.PROXIMITY_SECONDS_MIN
                            + overworld.getRandom().nextInt(range + 1);
                    proximityThresholds.put(uuid, threshold);
                }
                // Night counts double — feels more dangerous in the dark
                int increment = isNight ? SifConfig.NIGHT_MULTIPLIER : 1;
                int secs = proximitySeconds.getOrDefault(uuid, 0) + increment;
                if (secs >= proximityThresholds.get(uuid)) {
                    PresenceTracker.mark(uuid);
                    proximitySeconds.remove(uuid);
                    proximityThresholds.remove(uuid);
                    trySpread(overworld, data, playerPos);
                    SilenceInTheForest.syncToAll(server);
                    SilenceInTheForest.LOGGER.info("[SiF] {} marked by Vashta tree proximity (night={})",
                            player.getName().getString(), isNight);
                } else {
                    proximitySeconds.put(uuid, secs);
                }
            } else {
                // Left proximity — reset both so next approach gets a fresh roll
                proximitySeconds.remove(uuid);
                proximityThresholds.remove(uuid);
            }
        }
    }

    // Small chance to spread to a nearby unactivated oak tree when a player gets marked
    private static void trySpread(ServerLevel level, VashtaWorldData data, BlockPos nearPos) {
        if (level.getRandom().nextFloat() >= SifConfig.SPREAD_CHANCE) return;
        int r = (int) SifConfig.SPREAD_RADIUS;
        for (int dx = -r; dx <= r; dx += 4) {
            for (int dz = -r; dz <= r; dz += 4) {
                int x = nearPos.getX() + dx;
                int z = nearPos.getZ() + dz;
                for (int y = nearPos.getY() - 5; y <= nearPos.getY() + 10; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.getBlockState(pos).is(Blocks.OAK_LOG)) continue;
                    if (level.getBlockState(pos.below()).is(Blocks.OAK_LOG)) continue;
                    if (!data.isActiveTree(pos)) {
                        data.addActiveTree(pos);
                        SilenceInTheForest.LOGGER.info("[SiF] Vashta spread to new tree at {}", pos);
                        return;
                    }
                }
            }
        }
    }

    // --- Hatch: called every 5 seconds from server tick ---

    public static void tickHatch(MinecraftServer server) {
        ServerLevel overworld = server.getLevel(Level.OVERWORLD);
        if (overworld == null) return;
        VashtaWorldData data = VashtaWorldData.get(server);
        if (data.getInfectedBlocks().isEmpty()) return;

        long now = overworld.getGameTime();
        List<BlockPos> toHatch = new ArrayList<>();
        for (Map.Entry<BlockPos, Long> entry : data.getInfectedBlocks().entrySet()) {
            if (now >= entry.getValue()) toHatch.add(entry.getKey());
        }

        boolean markedAnyone = false;
        for (BlockPos pos : toHatch) {
            BlockState hatchedState = SifBlocks.getHatchedState(overworld.getBlockState(pos));
            if (hatchedState != null) overworld.setBlock(pos, hatchedState, 3);
            data.removeInfectedBlock(pos);
            data.addHatchedBlock(pos);

            ServerPlayer nearest = findNearestPlayer(server, overworld, pos, 16.0);
            if (nearest != null && !PresenceTracker.isMarked(nearest.getUUID())
                    && !PresenceTracker.isImmune(nearest.getUUID())) {
                PresenceTracker.mark(nearest.getUUID());
                markedAnyone = true;
                SilenceInTheForest.LOGGER.info("[SiF] Infected block hatched at {} — marked {}",
                        pos, nearest.getName().getString());
            }
        }
        if (markedAnyone) SilenceInTheForest.syncToAll(server);
    }

    public static ServerPlayer findNearestPlayer(MinecraftServer server, ServerLevel level,
                                                  BlockPos pos, double maxDist) {
        ServerPlayer nearest = null;
        double bestSq = maxDist * maxDist;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.level() != level) continue;
            double dsq = p.blockPosition().distSqr(pos);
            if (dsq < bestSq) { bestSq = dsq; nearest = p; }
        }
        return nearest;
    }

    public static void onPlayerLeave(UUID uuid) {
        proximitySeconds.remove(uuid);
        proximityThresholds.remove(uuid);
    }
}

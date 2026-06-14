package com.danyulnorman.silenceintheforest;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SilenceInTheForest implements ModInitializer {
    public static final String MOD_ID = "silence_in_the_forest";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    private static final float TICK_DELTA         = 1f / 20f;
    private static final float RATE_IDLE          = 2.0f;
    private static final float RATE_WALK          = 1.0f;
    private static final float RATE_SPRINT        = 0.25f;
    private static final double MOVE_THRESHOLD_SQ = 0.003 * 0.003;

    // Cluster radius: how far from a tree root a log can be and still be "part of" that tree
    private static final double TREE_LOG_RADIUS_SQ = 8.0 * 8.0;

    private int tickCounter = 0;

    @Override
    public void onInitialize() {
        SifBlocks.register();
        registerCommands();
        registerChunkLoadEvent();
        registerBlockBreakEvent();
        registerPlayerJoinEvent();
        registerPlayerLeaveEvent();
        registerCountdownTick();
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(
                Commands.literal("sif")
                    .then(Commands.literal("debug")
                        .then(Commands.literal("mark")
                            .executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                PresenceTracker.mark(player.getUUID());
                                syncToAll(ctx.getSource().getServer());
                                ctx.getSource().sendSuccess(
                                    () -> Component.literal("[SiF] Marked for presence."), false);
                                return 1;
                            }))
                        .then(Commands.literal("unmark")
                            .executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                PresenceTracker.unmark(player.getUUID());
                                syncToAll(ctx.getSource().getServer());
                                ctx.getSource().sendSuccess(
                                    () -> Component.literal("[SiF] Marking removed."), false);
                                return 1;
                            }))
                        .then(Commands.literal("trees")
                            .executes(ctx -> {
                                VashtaWorldData data = VashtaWorldData.get(ctx.getSource().getServer());
                                ctx.getSource().sendSuccess(() -> Component.literal(
                                    "[SiF] Active trees: " + data.getActiveTrees().size()
                                    + "  |  Infected blocks: " + data.getInfectedBlocks().size()), false);
                                return 1;
                            }))
                        .then(Commands.literal("activatetree")
                            .executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                ServerLevel level = player.serverLevel();
                                VashtaWorldData data = VashtaWorldData.get(player.getServer());
                                BlockPos pp = player.blockPosition();
                                // Find nearest unactivated oak log base within 15 blocks
                                for (int dx = -10; dx <= 10; dx++) {
                                    for (int dz = -10; dz <= 10; dz++) {
                                        for (int dy = -5; dy <= 15; dy++) {
                                            BlockPos check = pp.offset(dx, dy, dz);
                                            if (!level.getBlockState(check).is(Blocks.OAK_LOG)) continue;
                                            if (level.getBlockState(check.below()).is(Blocks.OAK_LOG)) continue;
                                            if (!data.isActiveTree(check)) {
                                                data.addActiveTree(check);
                                                if (SifConfig.DEBUG_TREES) syncDebugToAll(player.getServer());
                                                ctx.getSource().sendSuccess(
                                                    () -> Component.literal("[SiF] Tree activated at " + check), false);
                                                return 1;
                                            }
                                        }
                                    }
                                }
                                ctx.getSource().sendFailure(
                                    Component.literal("[SiF] No unactivated oak log base found within 15 blocks."));
                                return 0;
                            }))
                        .then(Commands.literal("cleartrees")
                            .executes(ctx -> {
                                VashtaWorldData data = VashtaWorldData.get(ctx.getSource().getServer());
                                int count = data.getActiveTrees().size();
                                for (BlockPos pos : new java.util.HashSet<>(data.getActiveTrees())) {
                                    data.removeActiveTree(pos);
                                }
                                if (SifConfig.DEBUG_TREES) syncDebugToAll(ctx.getSource().getServer());
                                ctx.getSource().sendSuccess(
                                    () -> Component.literal("[SiF] Cleared " + count + " active trees."), false);
                                return 1;
                            }))
                        .then(Commands.literal("showtrees")
                            .executes(ctx -> {
                                SifConfig.DEBUG_TREES = !SifConfig.DEBUG_TREES;
                                MinecraftServer server = ctx.getSource().getServer();
                                if (SifConfig.DEBUG_TREES) {
                                    syncDebugToAll(server);
                                } else {
                                    // Send empty packet to clear client outlines
                                    syncDebugClearAll(server);
                                }
                                boolean on = SifConfig.DEBUG_TREES;
                                ctx.getSource().sendSuccess(
                                    () -> Component.literal("[SiF] Tree debug outlines: " + (on ? "ON" : "OFF")), false);
                                return 1;
                            }))
                        .then(Commands.literal("hatchnow")
                            .executes(ctx -> {
                                MinecraftServer server = ctx.getSource().getServer();
                                VashtaWorldData data = VashtaWorldData.get(server);
                                ServerLevel overworld = server.getLevel(net.minecraft.world.level.Level.OVERWORLD);
                                if (overworld == null || data.getInfectedBlocks().isEmpty()) {
                                    ctx.getSource().sendFailure(Component.literal("[SiF] No infected blocks to hatch."));
                                    return 0;
                                }
                                java.util.List<BlockPos> blocks = new java.util.ArrayList<>(data.getInfectedBlocks().keySet());
                                int hatched = 0;
                                for (BlockPos pos : blocks) {
                                    net.minecraft.world.level.block.state.BlockState cur = overworld.getBlockState(pos);
                                    if (cur.is(SifBlocks.INFECTED_OAK_LOG)) {
                                        overworld.setBlock(pos, SifBlocks.INFECTED_OAK_LOG_HATCHED.defaultBlockState()
                                                .setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS,
                                                        cur.getValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS)), 3);
                                    } else if (cur.is(SifBlocks.INFECTED_OAK_PLANKS)) {
                                        overworld.setBlock(pos, SifBlocks.INFECTED_OAK_PLANKS_HATCHED.defaultBlockState(), 3);
                                    }
                                    data.removeInfectedBlock(pos);
                                    ServerPlayer nearest = VashtaTreeManager.findNearestPlayer(server, overworld, pos, 64.0);
                                    if (nearest != null && !PresenceTracker.isMarked(nearest.getUUID())) {
                                        PresenceTracker.mark(nearest.getUUID());
                                        hatched++;
                                    }
                                }
                                if (hatched > 0) syncToAll(server);
                                if (SifConfig.DEBUG_TREES) syncDebugToAll(server);
                                int finalHatched = hatched;
                                ctx.getSource().sendSuccess(
                                    () -> Component.literal("[SiF] Hatched " + blocks.size() + " block(s), marked " + finalHatched + " player(s)."), false);
                                return 1;
                            }))
                    )
            )
        );
    }

    private void registerChunkLoadEvent() {
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) ->
            VashtaTreeManager.onChunkLoad(level, chunk)
        );
    }

    private void registerBlockBreakEvent() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel)) return;
            // Only care about natural oak logs in an active tree cluster
            if (!state.is(Blocks.OAK_LOG) && !state.is(Blocks.OAK_WOOD)) return;
            VashtaWorldData data = VashtaWorldData.get(serverLevel.getServer());
            for (BlockPos treeRoot : data.getActiveTrees()) {
                if (pos.distSqr(treeRoot) <= TREE_LOG_RADIUS_SQ) {
                    // Drop an infected log in addition to the regular oak log
                    Block.popResource(level, pos, new ItemStack(SifBlocks.INFECTED_OAK_LOG));
                    break;
                }
            }
        });
    }

    private void registerPlayerJoinEvent() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            syncTo(handler.player);
            if (SifConfig.DEBUG_TREES) syncDebugTo(handler.player);
        });
    }

    private void registerPlayerLeaveEvent() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            VashtaTreeManager.onPlayerLeave(handler.player.getUUID())
        );
    }

    private void registerCountdownTick() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            tickCounter++;

            // Proximity and hatch checks throttled to once per second
            if (tickCounter % 20 == 0) {
                VashtaTreeManager.tickProximity(server);
            }
            // Hatch checks every 5 seconds; debug sync piggybacks on same interval
            if (tickCounter % 100 == 0) {
                VashtaTreeManager.tickHatch(server);
                if (SifConfig.DEBUG_TREES) syncDebugToAll(server);
            }

            // Countdown and death for marked players
            boolean changed = false;
            for (UUID uuid : new java.util.HashSet<>(PresenceTracker.getAll())) {
                ServerPlayer p = server.getPlayerList().getPlayer(uuid);
                if (p == null) continue;

                Vec3 vel = p.getDeltaMovement();
                boolean sprinting = p.isSprinting();
                boolean moving = (vel.x * vel.x + vel.z * vel.z) > MOVE_THRESHOLD_SQ;

                if (sprinting) {
                    if (PresenceTracker.tickSprint(uuid, TICK_DELTA)) {
                        PresenceTracker.unmark(uuid);
                        changed = true;
                        continue;
                    }
                } else {
                    PresenceTracker.resetSprintTimer(uuid);
                }

                float rate = sprinting ? RATE_SPRINT : (moving ? RATE_WALK : RATE_IDLE);
                if (PresenceTracker.tickCountdown(uuid, TICK_DELTA * rate)) {
                    ServerLevel level = p.serverLevel();
                    Skeleton skeleton = EntityType.SKELETON.create(level);
                    if (skeleton != null) {
                        skeleton.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0f);
                        for (EquipmentSlot slot : EquipmentSlot.values()) {
                            ItemStack item = p.getItemBySlot(slot);
                            if (!item.isEmpty()) skeleton.setItemSlot(slot, item.copy());
                        }
                        if (skeleton.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
                            skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                        }
                        skeleton.addEffect(new MobEffectInstance(
                                MobEffects.POISON, Integer.MAX_VALUE, 0, false, true));
                        skeleton.setPersistenceRequired();
                        level.addFreshEntity(skeleton);
                    }
                    p.getAbilities().invulnerable = false;
                    p.kill();
                    PresenceTracker.unmark(uuid);
                    changed = true;
                }
            }
            if (changed) syncToAll(server);
        });
    }

    // --- Sync helpers ---

    public static void syncToAll(MinecraftServer server) {
        FriendlyByteBuf buf = buildSyncPacket();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, SifPackets.MARK_SYNC, buf);
        }
    }

    private static void syncTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, SifPackets.MARK_SYNC, buildSyncPacket());
    }

    private static FriendlyByteBuf buildSyncPacket() {
        FriendlyByteBuf buf = PacketByteBufs.create();
        Set<UUID> marked = PresenceTracker.getAll();
        buf.writeInt(marked.size());
        for (UUID uuid : marked) buf.writeUUID(uuid);
        return buf;
    }

    public static void syncDebugClearAll(MinecraftServer server) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeInt(0); // no trees
        buf.writeInt(0); // no infected blocks
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, SifPackets.TREE_DEBUG_SYNC, buf);
        }
    }

    public static void syncDebugToAll(MinecraftServer server) {
        FriendlyByteBuf buf = buildDebugPacket(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, SifPackets.TREE_DEBUG_SYNC, buf);
        }
    }

    private static void syncDebugTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, SifPackets.TREE_DEBUG_SYNC,
                buildDebugPacket(player.getServer()));
    }

    private static FriendlyByteBuf buildDebugPacket(MinecraftServer server) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        VashtaWorldData data = VashtaWorldData.get(server);

        Set<BlockPos> trees = data.getActiveTrees();
        buf.writeInt(trees.size());
        for (BlockPos pos : trees) buf.writeBlockPos(pos);

        Map<BlockPos, Long> infected = data.getInfectedBlocks();
        buf.writeInt(infected.size());
        for (BlockPos pos : infected.keySet()) buf.writeBlockPos(pos);

        return buf;
    }
}

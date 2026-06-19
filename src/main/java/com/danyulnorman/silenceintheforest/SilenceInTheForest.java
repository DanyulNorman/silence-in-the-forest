package com.danyulnorman.silenceintheforest;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import com.danyulnorman.silenceintheforest.entity.VashtaShadowEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.Identifier;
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

    // Track which players have had infected crafting recipes unlocked this session
    private static final java.util.Set<UUID> recipesAwarded = new java.util.HashSet<>();
    // Grave position stored at death; consumed on next respawn to give the soul compass
    private static final Map<UUID, BlockPos> pendingCompass = new ConcurrentHashMap<>();

    @Override
    public void onInitialize() {
        SifConfig.load();
        SifBlocks.register();
        SifEntities.register();
        PayloadTypeRegistry.clientboundPlay().register(SifPackets.MarkSyncPayload.TYPE, SifPackets.MarkSyncPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(SifPackets.TreeDebugSyncPayload.TYPE, SifPackets.TreeDebugSyncPayload.CODEC);
        registerCommands();
        registerChunkLoadEvent();
        registerBlockBreakEvent();
        registerPlayerJoinEvent();
        registerPlayerLeaveEvent();
        registerCountdownTick();
        registerRespawnCompass();
    }

    private void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
            dispatcher.register(
                Commands.literal("sif")
                    // Permission level 2 matches vanilla's other cheat-tier commands
                    // (/gamemode, /give) — only usable by ops, or the host player when
                    // "Allow Cheats" is on in singleplayer. Keeps debug-only commands
                    // like unmark/immune/hatchnow out of reach during normal play.
                    .requires(source -> source.permissions().hasPermission(new net.minecraft.server.permissions.Permission.HasCommandLevel(net.minecraft.server.permissions.PermissionLevel.GAMEMASTERS)))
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
                                ServerLevel level = player.level();
                                VashtaWorldData data = VashtaWorldData.get(level.getServer());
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
                                                if (SifConfig.DEBUG_TREES) syncDebugToAll(level.getServer());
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
                        .then(Commands.literal("immune")
                            .executes(ctx -> {
                                ServerPlayer player = ctx.getSource().getPlayerOrException();
                                boolean on = PresenceTracker.toggleImmune(player.getUUID());
                                ctx.getSource().sendSuccess(
                                    () -> Component.literal("[SiF] Debug immunity: " + (on ? "ON" : "OFF")), false);
                                return 1;
                            }))
                        .then(Commands.literal("countdown")
                            .then(Commands.argument("seconds", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 3600))
                                .executes(ctx -> {
                                    int secs = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "seconds");
                                    PresenceTracker.setCountdownSeconds(secs);
                                    ctx.getSource().sendSuccess(
                                        () -> Component.literal("[SiF] Countdown set to " + secs + "s."), false);
                                    return 1;
                                })))
                        .then(Commands.literal("shadow")
                            .then(Commands.literal("tilt")
                                .then(Commands.argument("degrees", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0f, 30f))
                                    .executes(ctx -> {
                                        float deg = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "degrees");
                                        SifConfig.DEBUG_SHADOW_TILT = deg;
                                        ctx.getSource().sendSuccess(
                                            () -> Component.literal("[SiF] Shadow tilt: " + deg + "°"), false);
                                        return 1;
                                    })))
                            .then(Commands.literal("visible")
                                .executes(ctx -> {
                                    SifConfig.DEBUG_SHADOW_VISIBLE = !SifConfig.DEBUG_SHADOW_VISIBLE;
                                    boolean on = SifConfig.DEBUG_SHADOW_VISIBLE;
                                    ctx.getSource().sendSuccess(
                                        () -> Component.literal("[SiF] Shadow visible: " + (on ? "ON" : "OFF")), false);
                                    return 1;
                                }))
                            .then(Commands.literal("distance")
                                .then(Commands.argument("blocks", com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0.1f, 3.0f))
                                    .executes(ctx -> {
                                        float dist = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "blocks");
                                        SifConfig.DEBUG_SHADOW_DISTANCE = dist;
                                        ctx.getSource().sendSuccess(
                                            () -> Component.literal("[SiF] Shadow distance: " + dist + " blocks"), false);
                                        return 1;
                                    }))))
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
                                    net.minecraft.world.level.block.state.BlockState hatchedState =
                                            SifBlocks.getHatchedState(overworld.getBlockState(pos));
                                    if (hatchedState != null) overworld.setBlock(pos, hatchedState, 3);
                                    data.removeInfectedBlock(pos);
                                    ServerPlayer nearest = VashtaTreeManager.findNearestPlayer(server, overworld, pos, 64.0);
                                    if (nearest != null && !PresenceTracker.isMarked(nearest.getUUID())
                                            && !PresenceTracker.isImmune(nearest.getUUID())) {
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
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) ->
            VashtaTreeManager.onChunkLoad(level, chunk)
        );
    }

    private void registerBlockBreakEvent() {
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> {
            if (!(level instanceof ServerLevel serverLevel)) return;

            // Grave broken — cancel pending compass and remove from breaker's inventory
            if (state.is(SifBlocks.VASHTA_GRAVE)) {
                pendingCompass.values().remove(pos);
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    ItemStack stack = player.getInventory().getItem(i);
                    if (!stack.is(Items.COMPASS)) continue;
                    LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
                    if (tracker == null || tracker.target().isEmpty()) continue;
                    if (tracker.target().get().pos().equals(pos)) {
                        player.getInventory().setItem(i, ItemStack.EMPTY);
                        break;
                    }
                }
                return;
            }

            // Only care about natural oak logs in an active tree cluster
            if (!state.is(Blocks.OAK_LOG) && !state.is(Blocks.OAK_WOOD)) return;
            VashtaWorldData data = VashtaWorldData.get(serverLevel.getServer());

            // Find which active tree this log belongs to
            BlockPos matchedRoot = null;
            for (BlockPos treeRoot : data.getActiveTrees()) {
                if (pos.distSqr(treeRoot) <= TREE_LOG_RADIUS_SQ) { matchedRoot = treeRoot; break; }
            }
            if (matchedRoot == null) return;

            // Remove vanilla oak log drops and add infected_oak_log directly to
            // inventory so it stacks with existing infected logs instead of each
            // pickup going to its own slot.
            var drops = serverLevel.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(1.5),
                e -> e.getItem().is(Items.OAK_LOG) || e.getItem().is(Items.OAK_WOOD));
            int count = 0;
            for (var e : drops) { count += e.getItem().getCount(); e.discard(); }
            if (count == 0) count = 1; // creative mode has no item drops
            ItemStack infected = new ItemStack(SifBlocks.INFECTED_OAK_LOG, count);
            if (!player.getInventory().add(infected)) Block.popResource(level, pos, infected);
            if (player instanceof ServerPlayer sp) awardInfectedRecipes(sp);

            // Deregister the tree once all its oak logs have been removed
            if (!hasRemainingOakLogs(serverLevel, matchedRoot)) {
                data.removeActiveTree(matchedRoot);
                if (SifConfig.DEBUG_TREES) syncDebugToAll(serverLevel.getServer());
                LOGGER.info("[SiF] Active tree at {} fully removed", matchedRoot);
            }
        });
    }

    private static boolean hasRemainingOakLogs(ServerLevel level, BlockPos root) {
        int r = 8;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                for (int dy = 0; dy <= r; dy++) {
                    if ((double)(dx * dx + dy * dy + dz * dz) > TREE_LOG_RADIUS_SQ) continue;
                    BlockPos check = root.offset(dx, dy, dz);
                    net.minecraft.world.level.block.state.BlockState s = level.getBlockState(check);
                    if (s.is(Blocks.OAK_LOG) || s.is(Blocks.OAK_WOOD)) return true;
                }
            }
        }
        return false;
    }

    private void registerPlayerJoinEvent() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            syncTo(handler.player);
            if (SifConfig.DEBUG_TREES) syncDebugTo(handler.player);
        });
    }

    private void registerRespawnCompass() {
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
            BlockPos gravePos = pendingCompass.remove(newPlayer.getUUID());
            if (gravePos == null) return;
            ItemStack compass = new ItemStack(Items.COMPASS);
            compass.set(DataComponents.LODESTONE_TRACKER,
                new LodestoneTracker(
                    java.util.Optional.of(GlobalPos.of(net.minecraft.world.level.Level.OVERWORLD, gravePos)),
                    false));
            compass.set(DataComponents.CUSTOM_NAME,
                Component.literal("Soul Compass").withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.ITALIC));
            if (!newPlayer.getInventory().add(compass)) {
                Block.popResource(newPlayer.level(), newPlayer.blockPosition(), compass);
            }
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

            // Proximity, hatch, contamination, and countdown sync throttled to once per second
            if (tickCounter % 20 == 0) {
                VashtaTreeManager.tickProximity(server);
                contaminateInventories(server);
                // Keep client vignette in sync with actual server remaining time
                if (!PresenceTracker.getAll().isEmpty()) syncToAll(server);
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
                    ServerLevel level = (ServerLevel) p.level();
                    BlockPos deathPos = p.blockPosition();

                    // Collect all player items before kill so they don't scatter
                    java.util.List<ItemStack> chestItems = new java.util.ArrayList<>();
                    for (int si = 0; si < p.getInventory().getContainerSize(); si++) {
                        ItemStack stack = p.getInventory().getItem(si);
                        if (!stack.isEmpty()) chestItems.add(stack.copy());
                    }
                    p.getInventory().clearContent();

                    // Place a carved bone grave marker near the death position as a landmark
                    BlockPos gravePos = null;
                    for (BlockPos c : new BlockPos[]{deathPos, deathPos.above(),
                            deathPos.north(), deathPos.south(), deathPos.east(), deathPos.west()}) {
                        if (level.getBlockState(c).isAir()) { gravePos = c; break; }
                    }
                    if (gravePos != null) {
                        level.setBlock(gravePos, SifBlocks.VASHTA_GRAVE.defaultBlockState(), 3);
                        // Queue a soul compass for the player's next respawn pointing here
                        pendingCompass.put(uuid, gravePos);
                    }

                    // Spawn a hostile VashtaShadow carrying the player's inventory.
                    // Items drop when the shadow is killed — player must hunt their own remains.
                    VashtaShadowEntity shadow = SifEntities.VASHTA_SHADOW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                    if (shadow != null) {
                        shadow.setPos(deathPos.getX() + 0.5, deathPos.getY(), deathPos.getZ() + 0.5);
                        shadow.setYRot(p.getYRot());
                        shadow.setXRot(0f);
                        shadow.setPlayerUUID(uuid);
                        shadow.setPlayerName(p.getName().getString());
                        shadow.setInventoryContents(chestItems);
                        shadow.setAnchor(deathPos);
                        shadow.setCustomName(Component.literal("Remains of " + p.getName().getString()));
                        shadow.setCustomNameVisible(true);
                        shadow.setPersistenceRequired();
                        level.addFreshEntity(shadow);
                        p.sendSystemMessage(
                            Component.literal("[SiF] ").withStyle(ChatFormatting.DARK_GRAY)
                                .append(Component.literal("Your remains haunt ")
                                    .withStyle(ChatFormatting.GRAY))
                                .append(Component.literal(
                                    deathPos.getX() + ", " + deathPos.getY() + ", " + deathPos.getZ())
                                    .withStyle(ChatFormatting.WHITE)));
                    } else if (!chestItems.isEmpty()) {
                        // Shadow couldn't spawn — drop items directly so they're not lost
                        for (ItemStack item : chestItems) Block.popResource(level, deathPos, item);
                    }

                    p.getAbilities().invulnerable = false;
                    p.kill(level);
                    PresenceTracker.unmark(uuid);
                    changed = true;
                }
            }
            if (changed) syncToAll(server);
        });
    }

    // --- Inventory contamination ---

    private static void contaminateInventories(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            var inv = player.getInventory();
            boolean hasInfected = false;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (isInfectedItem(inv.getItem(i))) { hasInfected = true; break; }
            }
            if (!hasInfected) continue;
            // Unlock infected recipes the first time a player has infected items
            if (recipesAwarded.add(player.getUUID())) awardInfectedRecipes(player);
            // Clear vanilla slots first, then re-add as infected so inventory.add()
            // merges with existing infected stacks instead of leaving split piles.
            java.util.List<ItemStack> toConvert = new java.util.ArrayList<>();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                Item infected = infectedEquivalent(stack.getItem());
                if (infected != null) {
                    toConvert.add(new ItemStack(infected, stack.getCount()));
                    inv.setItem(i, ItemStack.EMPTY);
                }
            }
            for (ItemStack stack : toConvert) {
                if (!inv.add(stack) && !stack.isEmpty()) {
                    player.drop(stack, false);
                }
            }
        }
    }

    private static void awardInfectedRecipes(ServerPlayer player) {
        player.awardRecipesByKey(java.util.List.of(
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, Identifier.fromNamespaceAndPath(MOD_ID, "infected_oak_planks")),
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, Identifier.fromNamespaceAndPath(MOD_ID, "infected_oak_stairs")),
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, Identifier.fromNamespaceAndPath(MOD_ID, "infected_oak_slab")),
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, Identifier.fromNamespaceAndPath(MOD_ID, "infected_oak_fence")),
            net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, Identifier.fromNamespaceAndPath(MOD_ID, "infected_oak_fence_gate"))
        ));
    }

    private static boolean isInfectedItem(ItemStack stack) {
        return !stack.isEmpty() && (
            stack.is(SifBlocks.INFECTED_OAK_LOG.asItem()) ||
            stack.is(SifBlocks.INFECTED_OAK_PLANKS.asItem()) ||
            stack.is(SifBlocks.INFECTED_OAK_STAIRS.asItem()) ||
            stack.is(SifBlocks.INFECTED_OAK_SLAB.asItem()) ||
            stack.is(SifBlocks.INFECTED_OAK_FENCE.asItem()) ||
            stack.is(SifBlocks.INFECTED_OAK_FENCE_GATE.asItem()));
    }

    private static Item infectedEquivalent(Item item) {
        if (item == Items.OAK_LOG)        return SifBlocks.INFECTED_OAK_LOG.asItem();
        if (item == Items.OAK_PLANKS)     return SifBlocks.INFECTED_OAK_PLANKS.asItem();
        if (item == Items.OAK_STAIRS)     return SifBlocks.INFECTED_OAK_STAIRS.asItem();
        if (item == Items.OAK_SLAB)       return SifBlocks.INFECTED_OAK_SLAB.asItem();
        if (item == Items.OAK_FENCE)      return SifBlocks.INFECTED_OAK_FENCE.asItem();
        if (item == Items.OAK_FENCE_GATE) return SifBlocks.INFECTED_OAK_FENCE_GATE.asItem();
        return null;
    }

    // --- Sync helpers ---

    public static void syncToAll(MinecraftServer server) {
        SifPackets.MarkSyncPayload payload = buildSyncPayload();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static void syncTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, buildSyncPayload());
    }

    private static SifPackets.MarkSyncPayload buildSyncPayload() {
        Map<UUID, Float> data = new java.util.LinkedHashMap<>();
        for (UUID uuid : PresenceTracker.getAll()) {
            data.put(uuid, PresenceTracker.getRemaining(uuid));
        }
        return new SifPackets.MarkSyncPayload(data);
    }

    public static void syncDebugClearAll(MinecraftServer server) {
        SifPackets.TreeDebugSyncPayload payload =
            new SifPackets.TreeDebugSyncPayload(java.util.List.of(), java.util.List.of());
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    public static void syncDebugToAll(MinecraftServer server) {
        SifPackets.TreeDebugSyncPayload payload = buildDebugPayload(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, payload);
        }
    }

    private static void syncDebugTo(ServerPlayer player) {
        ServerPlayNetworking.send(player, buildDebugPayload(player.level().getServer()));
    }

    private static SifPackets.TreeDebugSyncPayload buildDebugPayload(MinecraftServer server) {
        VashtaWorldData data = VashtaWorldData.get(server);
        java.util.List<BlockPos> trees = new java.util.ArrayList<>(data.getActiveTrees());
        java.util.List<BlockPos> infected = new java.util.ArrayList<>(data.getInfectedBlocks().keySet());
        return new SifPackets.TreeDebugSyncPayload(trees, infected);
    }
}

package com.danyulnorman.silenceintheforest.entity;

import com.danyulnorman.silenceintheforest.SifConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.SimpleContainer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class VashtaShadowEntity extends Zombie {

    private static final EntityDataAccessor<String> DATA_PLAYER_UUID =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> DATA_PLAYER_NAME =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Optional<BlockPos>> DATA_ANCHOR =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);

    // Stop chasing and return home beyond this distance
    private static final int RETURN_RADIUS = 16;

    // Holds the dead player's full inventory — dropped in full when the shadow is killed.
    // 41 slots mirrors the player container: 36 main + 4 armor + 1 offhand.
    private final SimpleContainer inventory = new SimpleContainer(41);

    public VashtaShadowEntity(EntityType<? extends Zombie> type, Level level) {
        super(type, level);
    }

    /** Fills the shadow's inventory from a compact list of non-empty stacks. */
    public void setInventoryContents(List<ItemStack> items) {
        for (int i = 0; i < Math.min(items.size(), inventory.getContainerSize()); i++) {
            inventory.setItem(i, items.get(i).copy());
        }
    }

    // --- Synced data ---

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PLAYER_UUID, "");
        builder.define(DATA_PLAYER_NAME, "");
        builder.define(DATA_ANCHOR, Optional.empty());
    }

    public void setPlayerUUID(UUID uuid) {
        this.entityData.set(DATA_PLAYER_UUID, uuid.toString());
    }

    public Optional<UUID> getPlayerUUID() {
        String raw = this.entityData.get(DATA_PLAYER_UUID);
        if (raw.isEmpty()) return Optional.empty();
        try { return Optional.of(UUID.fromString(raw)); }
        catch (IllegalArgumentException e) { return Optional.empty(); }
    }

    public void setPlayerName(String name) {
        this.entityData.set(DATA_PLAYER_NAME, name);
    }

    public String getPlayerName() {
        return this.entityData.get(DATA_PLAYER_NAME);
    }

    public void setAnchor(BlockPos pos) {
        this.entityData.set(DATA_ANCHOR, Optional.of(pos));
    }

    public BlockPos getAnchorPos() {
        return this.entityData.get(DATA_ANCHOR).orElse(this.blockPosition());
    }

    // --- AI ---

    @Override
    protected void addBehaviourGoals() {
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, new ReturnToAnchorGoal(this, 1.0, RETURN_RADIUS));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0));

        this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    // The Vashta exists outside natural rules — no daylight burning
    @Override
    protected boolean isSunSensitive() {
        return false;
    }

    // Drop the dead player's full inventory on kill (no looting multiplier — these are
    // the player's own items, not loot table drops).
    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) spawnAtLocation(level, stack);
        }
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        getPlayerUUID().ifPresent(uuid -> output.putString("PlayerUUID", uuid.toString()));
        output.putString("PlayerName", getPlayerName());
        BlockPos anchor = getAnchorPos();
        output.putInt("AnchorX", anchor.getX());
        output.putInt("AnchorY", anchor.getY());
        output.putInt("AnchorZ", anchor.getZ());
        ValueOutput.ValueOutputList items = output.childrenList("Inventory");
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                ValueOutput entry = items.addChild();
                entry.putInt("Slot", i);
                entry.store("Item", ItemStack.CODEC, stack);
            }
        }
    }

    @Override
    public void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        input.getString("PlayerUUID").ifPresent(s -> setPlayerUUID(UUID.fromString(s)));
        setPlayerName(input.getStringOr("PlayerName", ""));
        int x = input.getIntOr("AnchorX", 0);
        int y = input.getIntOr("AnchorY", 0);
        int z = input.getIntOr("AnchorZ", 0);
        setAnchor(new BlockPos(x, y, z));
        input.childrenListOrEmpty("Inventory").forEach(entry -> {
            int slot = entry.getIntOr("Slot", 0);
            entry.read("Item", ItemStack.CODEC).ifPresent(stack -> {
                if (slot < inventory.getContainerSize()) inventory.setItem(slot, stack);
            });
        });
    }

    // --- Inner goal: return to grave when pulled too far ---

    private static class ReturnToAnchorGoal extends Goal {
        private final VashtaShadowEntity mob;
        private final double speed;
        private final int returnRadiusSq;

        ReturnToAnchorGoal(VashtaShadowEntity mob, double speed, int returnRadius) {
            this.mob = mob;
            this.speed = speed;
            this.returnRadiusSq = returnRadius * returnRadius;
            this.setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return mob.blockPosition().distSqr(mob.getAnchorPos()) > returnRadiusSq;
        }

        @Override
        public boolean canContinueToUse() {
            // Keep navigating until within 4 blocks of anchor
            return mob.blockPosition().distSqr(mob.getAnchorPos()) > 16;
        }

        @Override
        public void start() {
            mob.setTarget(null);
            moveToAnchor();
        }

        @Override
        public void tick() {
            if (mob.getNavigation().isDone()) moveToAnchor();
        }

        private void moveToAnchor() {
            BlockPos a = mob.getAnchorPos();
            mob.getNavigation().moveTo(a.getX() + 0.5, a.getY(), a.getZ() + 0.5, speed);
        }
    }
}

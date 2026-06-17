package com.danyulnorman.silenceintheforest.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class VashtaShadowEntity extends Zombie {

    private static final EntityDataAccessor<Optional<UUID>> DATA_PLAYER_UUID =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<String> DATA_PLAYER_NAME =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Optional<BlockPos>> DATA_ANCHOR =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);

    // Wander radius while idle
    private static final int PATROL_RADIUS = 10;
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
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_PLAYER_UUID, Optional.empty());
        this.entityData.define(DATA_PLAYER_NAME, "");
        this.entityData.define(DATA_ANCHOR, Optional.empty());
    }

    public void setPlayerUUID(UUID uuid) {
        this.entityData.set(DATA_PLAYER_UUID, Optional.of(uuid));
    }

    public Optional<UUID> getPlayerUUID() {
        return this.entityData.get(DATA_PLAYER_UUID);
    }

    public void setPlayerName(String name) {
        this.entityData.set(DATA_PLAYER_NAME, name);
    }

    public String getPlayerName() {
        return this.entityData.get(DATA_PLAYER_NAME);
    }

    public void setAnchor(BlockPos pos) {
        this.entityData.set(DATA_ANCHOR, Optional.of(pos));
        this.restrictTo(pos, PATROL_RADIUS);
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
    protected void dropCustomDeathLoot(DamageSource source, int looting, boolean recentlyHit) {
        super.dropCustomDeathLoot(source, looting, recentlyHit);
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) spawnAtLocation(stack);
        }
    }

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        getPlayerUUID().ifPresent(uuid -> tag.putUUID("PlayerUUID", uuid));
        tag.putString("PlayerName", getPlayerName());
        tag.put("Anchor", NbtUtils.writeBlockPos(getAnchorPos()));
        ListTag items = new ListTag();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) {
                CompoundTag entry = new CompoundTag();
                entry.putByte("Slot", (byte) i);
                stack.save(entry);
                items.add(entry);
            }
        }
        tag.put("Inventory", items);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("PlayerUUID")) setPlayerUUID(tag.getUUID("PlayerUUID"));
        if (tag.contains("PlayerName")) setPlayerName(tag.getString("PlayerName"));
        if (tag.contains("Anchor")) setAnchor(NbtUtils.readBlockPos(tag.getCompound("Anchor")));
        if (tag.contains("Inventory", Tag.TAG_LIST)) {
            ListTag items = tag.getList("Inventory", Tag.TAG_COMPOUND);
            for (int i = 0; i < items.size(); i++) {
                CompoundTag entry = items.getCompound(i);
                int slot = entry.getByte("Slot") & 0xFF;
                if (slot < inventory.getContainerSize()) {
                    inventory.setItem(slot, ItemStack.of(entry));
                }
            }
        }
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

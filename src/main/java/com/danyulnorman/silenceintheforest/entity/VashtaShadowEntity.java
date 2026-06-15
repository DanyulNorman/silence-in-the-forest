package com.danyulnorman.silenceintheforest.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

public class VashtaShadowEntity extends Zombie {

    private static final EntityDataAccessor<Optional<UUID>> DATA_PLAYER_UUID =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Optional<BlockPos>> DATA_ANCHOR =
            SynchedEntityData.defineId(VashtaShadowEntity.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);

    // Wander radius while idle
    private static final int PATROL_RADIUS = 10;
    // Stop chasing and return home beyond this distance
    private static final int RETURN_RADIUS = 16;

    public VashtaShadowEntity(EntityType<? extends Zombie> type, Level level) {
        super(type, level);
    }

    // --- Synced data ---

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_PLAYER_UUID, Optional.empty());
        this.entityData.define(DATA_ANCHOR, Optional.empty());
    }

    public void setPlayerUUID(UUID uuid) {
        this.entityData.set(DATA_PLAYER_UUID, Optional.of(uuid));
    }

    public Optional<UUID> getPlayerUUID() {
        return this.entityData.get(DATA_PLAYER_UUID);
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

    // --- Persistence ---

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        getPlayerUUID().ifPresent(uuid -> tag.putUUID("PlayerUUID", uuid));
        tag.put("Anchor", NbtUtils.writeBlockPos(getAnchorPos()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("PlayerUUID")) setPlayerUUID(tag.getUUID("PlayerUUID"));
        if (tag.contains("Anchor")) setAnchor(NbtUtils.readBlockPos(tag.getCompound("Anchor")));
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

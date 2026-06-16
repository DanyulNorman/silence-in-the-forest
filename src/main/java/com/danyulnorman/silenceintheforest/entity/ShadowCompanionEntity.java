package com.danyulnorman.silenceintheforest.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Client-only, never-networked entity that exists purely so vanilla's (and any
 * shaderpack's) standard per-entity shadow rendering draws a blob underneath it.
 * Position is pushed in externally each frame via {@link #setTarget(Vec3)} and
 * applied on the next tick so normal partial-tick interpolation smooths the motion.
 */
public class ShadowCompanionEntity extends Entity {

    private Vec3 pendingPos;
    private Float pendingYaw;

    public ShadowCompanionEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.noCulling = true;
    }

    public void setTarget(Vec3 pos) {
        this.pendingPos = pos;
    }

    public void setTargetYaw(float yaw) {
        this.pendingYaw = yaw;
    }

    @Override
    public void tick() {
        this.setOldPosAndRot();
        if (pendingPos != null) {
            this.setPos(pendingPos.x, pendingPos.y, pendingPos.z);
        }
        if (pendingYaw != null) {
            this.setYRot(pendingYaw);
        }
    }

    @Override
    protected void defineSynchedData() {
        // Never networked — nothing to define.
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        // Never saved.
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        // Never saved.
    }

    @Override
    public boolean isInvisible() {
        // Must stay false — vanilla and shaderpack shadow rendering both skip invisible entities.
        return false;
    }
}

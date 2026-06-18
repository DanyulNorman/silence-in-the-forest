package com.danyulnorman.silenceintheforest.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/**
 * Client-only, never-networked entity that exists purely so vanilla's (and any
 * shaderpack's) standard per-entity shadow rendering draws a shadow underneath it.
 * Position is pushed in directly each render frame via {@link #pushPosition(Vec3, float)}.
 * putNonPlayerEntity (used to insert this entity into the level) does not add it to the
 * tick list, so tick() is essentially a no-op safety call — all motion is driven from
 * the AFTER_ENTITIES render event in SilenceInTheForestClient.
 */
public class ShadowCompanionEntity extends Entity {

    public UUID trackedPlayerUUID = null;

    public ShadowCompanionEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
        this.noCulling = true;
    }

    /**
     * Called every render frame from SilenceInTheForestClient.AFTER_ENTITIES.
     * Saves current pos/rot as "old" (for partial-tick interpolation on the next frame),
     * then moves to the new position and yaw.
     */
    public void pushPosition(Vec3 pos, float yaw) {
        this.setOldPosAndRot();
        this.setPos(pos.x, pos.y, pos.z);
        this.setYRot(yaw);
        this.setXRot(0f);
    }

    @Override
    public void tick() {
        this.setOldPosAndRot();
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isInvisible() {
        // Must stay false — vanilla and shaderpack shadow rendering both skip invisible entities.
        return false;
    }
}

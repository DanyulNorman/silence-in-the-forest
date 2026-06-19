package com.danyulnorman.silenceintheforest.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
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
    }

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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(ValueInput input) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean shouldRender(double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public boolean isInvisible() {
        // Must stay false — vanilla and shaderpack shadow rendering both skip invisible entities.
        return false;
    }
}

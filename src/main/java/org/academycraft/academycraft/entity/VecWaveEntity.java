package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Redirection's "wave" (port of the original's vecmanip WaveEffect): a couple of glowing rings that ripple outward
 * along a direction where a vector got turned around. Visual only (VecWaveRenderer); the direction travels in the
 * spawn packet as the entity's yaw / pitch. Not saved.
 */
public final class VecWaveEntity extends Entity {

    public static final int LIFE = 15;

    public VecWaveEntity(EntityType<? extends VecWaveEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** A wave at {@code at}, rippling toward {@code dir}. */
    public static void spawn(Level level, Vec3 at, Vec3 dir) {
        VecWaveEntity e = new VecWaveEntity(ModEntityTypes.VEC_WAVE.get(), level);
        Vec3 d = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) Math.toDegrees(-Math.asin(Math.max(-1, Math.min(1, d.y))));
        e.moveTo(at.x, at.y, at.z, yaw, pitch);
        level.addFreshEntity(e);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount >= LIFE) {
            discard();
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 64 * 64;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

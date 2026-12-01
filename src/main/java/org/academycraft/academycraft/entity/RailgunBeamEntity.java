package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Railgun's beam visual, ported from {@code cn.academy.entity.EntityRailgunFX} / {@code EntityRayBase}:
 * a stationary ray from the caster's eye along the fire direction, alive {@link #LIFE_TICKS}, that
 * grows to full length over {@link #BLEND_IN_TICKS}, then fades ({@link #BLEND_OUT_TICKS}) and thins
 * ({@link #SHRINK_TICKS}) toward the end of its life -- the original's own timings (150ms / 1000ms /
 * 800ms over a 50-tick life), converted to ticks. Rendered by {@code RailgunBeamRenderer}.
 * <p>
 * Unlike the original (client-only entity spawned by a broadcast message) this is one ordinary
 * server-spawned entity, like {@link ArcEffectEntity}; yaw/pitch ride along in the vanilla add-entity
 * packet, the length and owner are synced data.
 */
public final class RailgunBeamEntity extends Entity {

    public static final int LIFE_TICKS = 50;
    public static final float BLEND_IN_TICKS = 3f;
    public static final float BLEND_OUT_TICKS = 20f;
    public static final float SHRINK_TICKS = 16f;

    private static final EntityDataAccessor<Float> DATA_LENGTH =
            SynchedEntityData.defineId(RailgunBeamEntity.class, EntityDataSerializers.FLOAT);
    // Exact fire direction -- the spawn packet's yaw/pitch are byte-quantized (~1.4 deg), enough to
    // put the far end of a 64-block beam over a block away from the tunnel it actually carved.
    private static final EntityDataAccessor<org.joml.Vector3f> DATA_DIR =
            SynchedEntityData.defineId(RailgunBeamEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(RailgunBeamEntity.class, EntityDataSerializers.INT);

    public RailgunBeamEntity(EntityType<? extends RailgunBeamEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static RailgunBeamEntity spawn(Level level, Entity owner, Vec3 origin, Vec3 dir, float length) {
        RailgunBeamEntity beam = new RailgunBeamEntity(ModEntityTypes.RAILGUN_BEAM.get(), level);
        beam.setPos(origin);
        float yaw = (float) Math.toDegrees(-Math.atan2(dir.x, dir.z));
        float pitch = (float) Math.toDegrees(Math.asin(-dir.y));
        beam.setYRot(yaw);
        beam.setXRot(pitch);
        beam.yRotO = yaw;
        beam.xRotO = pitch;
        beam.entityData.set(DATA_LENGTH, length);
        beam.entityData.set(DATA_DIR, dir.normalize().toVector3f());
        beam.entityData.set(DATA_OWNER, owner.getId());
        level.addFreshEntity(beam);
        return beam;
    }

    public float getLength() {
        return entityData.get(DATA_LENGTH);
    }

    public Vec3 getBeamDirection() {
        org.joml.Vector3f d = entityData.get(DATA_DIR);
        return d.lengthSquared() < 1.0E-6f ? getViewVector(1f) : new Vec3(d);
    }

    public int getOwnerId() {
        return entityData.get(DATA_OWNER);
    }

    /** Fraction of the full length drawn so far (the original's blend-in growth). */
    public float getGrowth(float partialTick) {
        return Math.min(1f, (tickCount + partialTick) / BLEND_IN_TICKS);
    }

    public float getAlpha(float partialTick) {
        float left = LIFE_TICKS - (tickCount + partialTick);
        return left >= BLEND_OUT_TICKS ? 1f : Math.max(0f, left / BLEND_OUT_TICKS);
    }

    public float getWidthFactor(float partialTick) {
        float left = LIFE_TICKS - (tickCount + partialTick);
        return left >= SHRINK_TICKS ? 1f : Math.max(0f, left / SHRINK_TICKS);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        if (tickCount >= LIFE_TICKS) {
            discard();
            return;
        }
        // The original's SubArcHandler arcs along the beam were removed on user feedback (2026-11-11):
        // they read as an unwanted electric effect at the impact. spawnArcs() kept for easy restoring.
    }

    private static final int ARC_UNTIL_TICK = 30;
    private static final double ARC_SPACING = 2.5;
    private static final int MAX_ARCS = 20;

    private void spawnArcs() {
        Vec3 dir = getBeamDirection();
        double length = getLength();
        int count = 0;
        for (double d = 1.0 + random.nextDouble(); d < length && count < MAX_ARCS; d += ARC_SPACING * (0.7 + random.nextDouble() * 0.6)) {
            Vec3 jitter = new Vec3(random.nextDouble() - 0.5, random.nextDouble() - 0.5, random.nextDouble() - 0.5);
            Vec3 at = position().add(dir.scale(d)).add(jitter.scale(0.4));
            Vec3 arcDir = dir.add(jitter.scale(1.6)).normalize();
            level().addFreshEntity(ArcEffectEntity.spawn(level(), at, arcDir, 1.2f + random.nextFloat()));
            count++;
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_LENGTH, 0f);
        builder.define(DATA_DIR, new org.joml.Vector3f());
        builder.define(DATA_OWNER, -1);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

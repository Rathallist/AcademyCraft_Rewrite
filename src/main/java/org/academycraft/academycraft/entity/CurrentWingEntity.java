package org.academycraft.academycraft.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Current Wing's electric wings (the visual) and, client-side, the flight session's carrier: the
 * owner's client finds its own wing entity through {@link #localWings()} and flies the player while it
 * exists and is fully formed (see {@code client.CurrentWingController}) -- no separate state packet
 * needed, the synced charge time and speed travel with the entity.
 * <p>
 * Same refresh-or-die TTL as {@link MagnetChargeEntity}; the renderer ({@code CurrentWingRenderer})
 * re-anchors to the owner's back every frame.
 */
public final class CurrentWingEntity extends Entity {

    private static final int TTL_TICKS = 5;

    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(CurrentWingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_CHARGE_TICKS =
            SynchedEntityData.defineId(CurrentWingEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_SPEED =
            SynchedEntityData.defineId(CurrentWingEntity.class, EntityDataSerializers.FLOAT);
    /** {@link #STYLE_ELECTRIC} (Current Wing) or {@link #STYLE_VECTOR} (Vector Manipulation Flight: the original StormWing tornadoes). */
    private static final EntityDataAccessor<Byte> DATA_STYLE =
            SynchedEntityData.defineId(CurrentWingEntity.class, EntityDataSerializers.BYTE);
    public static final byte STYLE_ELECTRIC = 0, STYLE_VECTOR = 1;

    /** Client only: the local player's own wings, if any. */
    @Nullable
    private static CurrentWingEntity localWings;

    private int ttl = TTL_TICKS;
    private boolean loopStarted;

    public CurrentWingEntity(EntityType<? extends CurrentWingEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static CurrentWingEntity spawn(Level level, Entity owner, int chargeTicks, float speed) {
        return spawn(level, owner, chargeTicks, speed, STYLE_ELECTRIC);
    }

    public static CurrentWingEntity spawn(Level level, Entity owner, int chargeTicks, float speed, byte style) {
        CurrentWingEntity wings = new CurrentWingEntity(ModEntityTypes.CURRENT_WING.get(), level);
        wings.entityData.set(DATA_STYLE, style);
        wings.entityData.set(DATA_OWNER, owner.getId());
        wings.entityData.set(DATA_CHARGE_TICKS, chargeTicks);
        wings.entityData.set(DATA_SPEED, speed);
        wings.setPos(owner.position());
        level.addFreshEntity(wings);
        return wings;
    }

    /** Server: keep alive and roughly in place for one more tick. */
    public void refresh(Entity owner) {
        ttl = TTL_TICKS;
        setPos(owner.position());
    }

    @Nullable
    public static CurrentWingEntity localWings() {
        CurrentWingEntity w = localWings;
        if (w != null && w.isRemoved()) {
            localWings = null;
            return null;
        }
        return w;
    }

    @Nullable
    public Entity getOwner() {
        return level().getEntity(entityData.get(DATA_OWNER));
    }

    public byte getStyle() {
        return entityData.get(DATA_STYLE);
    }

    public float getSpeed() {
        return entityData.get(DATA_SPEED);
    }

    /** 0..1 how far the wings have formed. */
    public float getGrowth(float partialTick) {
        int charge = entityData.get(DATA_CHARGE_TICKS);
        return charge <= 0 ? 1f : Math.min(1f, (tickCount + partialTick) / charge);
    }

    public boolean isFormed() {
        return getGrowth(0) >= 1f;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (--ttl <= 0) {
                discard();
            }
            return;
        }
        Entity owner = getOwner();
        if (owner instanceof Player player && player.isLocalPlayer()) {
            localWings = this;
        }
        if (owner != null && getStyle() == STYLE_VECTOR) {
            // Flight: the original StormWing's whirling dust + looping storm_wing sound (client-only class).
            org.academycraft.academycraft.client.VecFlightClient.tick(this, owner, !loopStarted);
            loopStarted = true;
            return;
        }
        if (owner != null && random.nextFloat() < 0.5f * getGrowth(0)) {
            // Stray sparks off the wings, behind the shoulders.
            float yaw = (float) Math.toRadians(owner instanceof Player p ? p.yBodyRot : owner.getYRot());
            Vec3 back = new Vec3(Math.sin(yaw), 0, -Math.cos(yaw));
            Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw)).scale((random.nextDouble() - 0.5) * 3.2);
            Vec3 p = owner.position().add(0, 1.0 + random.nextDouble() * 1.2, 0).add(back.scale(0.5)).add(side);
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    @Override
    public void onClientRemoval() {
        if (localWings == this) {
            localWings = null;
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 128 * 128;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, -1);
        builder.define(DATA_CHARGE_TICKS, 40);
        builder.define(DATA_SPEED, 1f);
        builder.define(DATA_STYLE, STYLE_ELECTRIC);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

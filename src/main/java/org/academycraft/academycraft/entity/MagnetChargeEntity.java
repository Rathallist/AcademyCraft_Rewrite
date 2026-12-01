package org.academycraft.academycraft.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * The ammo item floating and spinning in front of the caster while {@code MagnetCannonSkill} charges
 * (user feedback 2026-11-11: "the item floating/turning in front of you and accelerating as you
 * channel"). Purely cosmetic.
 * <p>
 * The server only keeps it roughly in place (for tracking/culling) and alive via the same
 * refresh-or-die TTL as {@link IronSandBladeEntity}; the client renderer
 * ({@code MagnetChargeRenderer}) re-anchors it every frame to the owner's interpolated eye/look, so it
 * never lags behind the camera in first person. Spin speed ramps from {@link #SPIN_START} to
 * {@link #SPIN_FULL} degrees/tick over the synced full-charge time, measured from {@code tickCount}.
 */
public final class MagnetChargeEntity extends Entity {

    private static final int TTL_TICKS = 5;

    /** Where the item hovers relative to the owner's eye: forward along the look, right, and down. */
    public static final double FORWARD = 0.85, RIGHT = 0.3, DOWN = 0.28;

    public static final float SPIN_START = 4f, SPIN_FULL = 55f;

    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(MagnetChargeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<ItemStack> DATA_ITEM =
            SynchedEntityData.defineId(MagnetChargeEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> DATA_FULL_TICKS =
            SynchedEntityData.defineId(MagnetChargeEntity.class, EntityDataSerializers.INT);

    private int ttl = TTL_TICKS;

    public MagnetChargeEntity(EntityType<? extends MagnetChargeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static MagnetChargeEntity spawn(Level level, Entity owner, ItemStack ammo, int fullChargeTicks) {
        MagnetChargeEntity entity = new MagnetChargeEntity(ModEntityTypes.MAGNET_CHARGE.get(), level);
        entity.entityData.set(DATA_OWNER, owner.getId());
        entity.entityData.set(DATA_ITEM, ammo.copyWithCount(1));
        entity.entityData.set(DATA_FULL_TICKS, fullChargeTicks);
        entity.setPos(anchor(owner, 1f));
        level.addFreshEntity(entity);
        return entity;
    }

    /** The hover point for {@code owner} at {@code partialTick} -- shared by server, client tick and renderer. */
    public static Vec3 anchor(Entity owner, float partialTick) {
        Vec3 look = owner.getViewVector(partialTick);
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : right.normalize();
        return owner.getEyePosition(partialTick).add(look.scale(FORWARD)).add(right.scale(RIGHT)).add(0, -DOWN, 0);
    }

    /** Server: keep alive and roughly in place for one more tick. */
    public void refresh(Entity owner) {
        ttl = TTL_TICKS;
        setPos(anchor(owner, 1f));
    }

    @Nullable
    public Entity getOwner() {
        return level().getEntity(entityData.get(DATA_OWNER));
    }

    public ItemStack getItem() {
        return entityData.get(DATA_ITEM);
    }

    public int getFullChargeTicks() {
        return Math.max(1, entityData.get(DATA_FULL_TICKS));
    }

    /** 0..1 charge progress at {@code partialTick}. */
    public float getCharge(float partialTick) {
        return Math.min(1f, (tickCount + partialTick) / getFullChargeTicks());
    }

    /** Accumulated spin angle in degrees: angular speed ramps linearly, then holds at full. */
    public float getSpinDegrees(float partialTick) {
        float t = tickCount + partialTick;
        float full = getFullChargeTicks();
        if (t < full) {
            return SPIN_START * t + (SPIN_FULL - SPIN_START) * t * t / (2 * full);
        }
        return SPIN_START * full + (SPIN_FULL - SPIN_START) * full / 2 + SPIN_FULL * (t - full);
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
        // Client: magnetic sparks, more of them as the charge builds.
        Entity owner = getOwner();
        if (owner != null && random.nextFloat() < 0.15f + 0.7f * getCharge(0)) {
            Vec3 p = anchor(owner, 1f);
            level().addParticle(ParticleTypes.ELECTRIC_SPARK,
                    p.x + (random.nextDouble() - 0.5) * 0.3, p.y + (random.nextDouble() - 0.5) * 0.3,
                    p.z + (random.nextDouble() - 0.5) * 0.3, 0, 0, 0);
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, -1);
        builder.define(DATA_ITEM, ItemStack.EMPTY);
        builder.define(DATA_FULL_TICKS, 40);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

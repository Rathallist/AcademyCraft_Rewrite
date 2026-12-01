package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * An electron ball gathered beside its caster -- port of the original's {@code EntityMdBall}. It hangs at a random
 * offset in front of the caster (the original's sub-offset: yaw +-81 deg, 0.8..1.3 out, eye -1.2..+0.2), following
 * them, until the skill {@link #fire fires} it: then it swells (x1.5) and pops over {@link #BURST_TICKS}. Server
 * spawned, never saved; the owner / offset / burst tick are synced. Rendered by {@code client.renderer.MdBallRenderer}
 * (the original's 5 flickering core frames + glow).
 * <p>
 * Safety: a ball whose owner is gone, or that was never fired within {@link #MAX_UNFIRED} ticks, removes itself (e.g. a
 * channel dropped on logout never resolves).
 */
public final class MdBallEntity extends Entity {

    public static final int BURST_TICKS = 6;
    private static final int MAX_UNFIRED = 20 * 30;

    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(MdBallEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<org.joml.Vector3f> DATA_OFFSET =
            SynchedEntityData.defineId(MdBallEntity.class, EntityDataSerializers.VECTOR3);
    /** tickCount at which the ball was fired, -1 while still held. */
    private static final EntityDataAccessor<Integer> DATA_FIRED =
            SynchedEntityData.defineId(MdBallEntity.class, EntityDataSerializers.INT);

    public MdBallEntity(EntityType<? extends MdBallEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Spawns a ball at a random spot around {@code owner}'s front, like the original's constructor. */
    public static MdBallEntity spawn(Player owner) {
        MdBallEntity ball = new MdBallEntity(ModEntityTypes.MD_BALL.get(), owner.level());
        var rnd = owner.getRandom();
        float theta = -owner.getYRot() * Mth.DEG_TO_RAD + (rnd.nextFloat() * 2 - 1) * Mth.PI * 0.45f;
        float range = 0.8f + rnd.nextFloat() * 0.5f;
        Vec3 offset = new Vec3(Mth.sin(theta) * range, -1.2 + rnd.nextFloat() * 1.4, Mth.cos(theta) * range);
        ball.entityData.set(DATA_OWNER, owner.getId());
        ball.entityData.set(DATA_OFFSET, offset.toVector3f());
        ball.setPos(owner.getEyePosition().add(offset));
        owner.level().addFreshEntity(ball);
        return ball;
    }

    @Nullable
    public Entity getOwner() {
        int id = entityData.get(DATA_OWNER);
        return id < 0 ? null : level().getEntity(id);
    }

    public Vec3 getOffset() {
        return new Vec3(entityData.get(DATA_OFFSET));
    }

    /** Ball centre for a given owner eye position. */
    public Vec3 centreFrom(Vec3 ownerEye) {
        return ownerEye.add(getOffset());
    }

    public boolean isFired() {
        return entityData.get(DATA_FIRED) >= 0;
    }

    /** Ticks since firing (with partial tick), or -1 while held. */
    public float firedAge(float partialTick) {
        int at = entityData.get(DATA_FIRED);
        return at < 0 ? -1f : tickCount - at + partialTick;
    }

    /** Starts the pop animation; the ball removes itself {@link #BURST_TICKS} later. */
    public void fire() {
        if (!isFired()) {
            entityData.set(DATA_FIRED, tickCount);
        }
    }

    @Override
    public void tick() {
        super.tick();
        Entity owner = getOwner();
        if (owner != null) {
            setPos(centreFrom(owner.getEyePosition()));
        }
        if (level().isClientSide) {
            return;
        }
        if (owner == null || !owner.isAlive()) {
            discard();
            return;
        }
        float fired = firedAge(0f);
        if (fired >= BURST_TICKS || (fired < 0 && tickCount > MAX_UNFIRED)) {
            discard();
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 64 * 64;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, -1);
        builder.define(DATA_OFFSET, new org.joml.Vector3f());
        builder.define(DATA_FIRED, -1);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

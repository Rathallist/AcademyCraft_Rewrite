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
 * The real strike-point ground marker, mirroring {@code cn.academy.entity.EntityRippleMark}
 * (rendered by {@code client.renderer.RippleMarkEntityRenderer} using the real ported
 * {@code effects/ripple.png} texture and the original's own 3-staggered-ring cycle) -- replaces
 * this port's earlier particle-based approximation (real user feedback: the original already has
 * real assets for this, use them).
 * <p>
 * Unlike {@link ArcEffectEntity} (spawn-once, fixed, short-lived), this entity is spawned ONCE per
 * channel session and repositioned every tick via {@link #refresh} to follow the live raytraced aim
 * point -- {@code ThunderClapSkill} owns the reference (spawned in {@code onChannelStart}, refreshed
 * in {@code onChannelTick}, explicitly discarded in {@code onChannelEnd}). {@link #TTL_TICKS} is a
 * self-cleanup safety net, not the primary removal path: every {@code onChannelTick} call refreshes
 * it back up, so it only ever actually expires here if something skipped the normal end path
 * (logout mid-channel, etc.) -- same belt-and-suspenders convention as
 * {@code ChannelTracker#onLogout}'s own guard against a similar gap.
 */
public final class RippleMarkEntity extends Entity {

    private static final int TTL_TICKS = 5;

    /** RGB tint (default white = Thunder Clap). Meltdowner's Rocket Engine uses the original Jet Engine green. */
    private static final EntityDataAccessor<Integer> DATA_COLOR =
            SynchedEntityData.defineId(RippleMarkEntity.class, EntityDataSerializers.INT);

    private int ttl = TTL_TICKS;

    public RippleMarkEntity(EntityType<? extends RippleMarkEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public static RippleMarkEntity spawn(Level level, Vec3 pos) {
        RippleMarkEntity entity = new RippleMarkEntity(ModEntityTypes.RIPPLE_MARK.get(), level);
        entity.setPos(pos.x, pos.y, pos.z);
        return entity;
    }

    public RippleMarkEntity withColor(int rgb) {
        entityData.set(DATA_COLOR, rgb);
        return this;
    }

    public int getColor() {
        return entityData.get(DATA_COLOR);
    }

    /** Moves the marker to a new aim point and resets its self-cleanup countdown -- called every
     *  tick a channel session using this marker is still active. */
    public void refresh(Vec3 pos) {
        setPos(pos.x, pos.y, pos.z);
        ttl = TTL_TICKS;
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            return;
        }
        if (--ttl <= 0) {
            discard();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_COLOR, 0xFFFFFF);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

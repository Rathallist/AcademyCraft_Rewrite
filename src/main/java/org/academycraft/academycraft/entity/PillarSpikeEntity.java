package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pillar From Under's stone spear (visual only -- the damage is dealt by the skill when it spawns). A tapering stack of
 * the ground's own block that bursts up out of the ground, stands for a moment and sinks back ({@code
 * PillarSpikeRenderer}). Not saved (noSave), everything it needs is synced: ground block, height, lifetime, tilt.
 */
public final class PillarSpikeEntity extends Entity {

    public static final int RISE_TICKS = 3, SINK_TICKS = 10;

    private static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(PillarSpikeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_HEIGHT = SynchedEntityData.defineId(PillarSpikeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_LIFE = SynchedEntityData.defineId(PillarSpikeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_TILT_X = SynchedEntityData.defineId(PillarSpikeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TILT_Z = SynchedEntityData.defineId(PillarSpikeEntity.class, EntityDataSerializers.FLOAT);

    public PillarSpikeEntity(EntityType<? extends PillarSpikeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** Spawns a spike whose base sits at x/y/z (top of the ground block). */
    public static PillarSpikeEntity spawn(Level level, double x, double y, double z, BlockState ground, float height, int life,
                                          float tiltX, float tiltZ) {
        PillarSpikeEntity e = new PillarSpikeEntity(ModEntityTypes.PILLAR_SPIKE.get(), level);
        e.entityData.set(DATA_STATE, Block.getId(ground));
        e.entityData.set(DATA_HEIGHT, height);
        e.entityData.set(DATA_LIFE, life);
        e.entityData.set(DATA_TILT_X, tiltX);
        e.entityData.set(DATA_TILT_Z, tiltZ);
        e.setPos(x, y, z);
        level.addFreshEntity(e);
        return e;
    }

    public BlockState getGround() {
        BlockState st = Block.stateById(entityData.get(DATA_STATE));
        return st.isAir() ? Blocks.STONE.defaultBlockState() : st;
    }

    public float getSpikeHeight() {
        return entityData.get(DATA_HEIGHT);
    }

    public int getLife() {
        return entityData.get(DATA_LIFE);
    }

    public float getTiltX() {
        return entityData.get(DATA_TILT_X);
    }

    public float getTiltZ() {
        return entityData.get(DATA_TILT_Z);
    }

    /** 0..1 how far out of the ground the spike is. */
    public float getExtension(float partialTick) {
        float age = tickCount + partialTick;
        float rise = Math.min(1f, age / RISE_TICKS);
        float sink = Math.max(0f, Math.min(1f, (getLife() - age) / SINK_TICKS));
        return Math.min(rise, sink);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount >= getLife()) {
            discard();
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 96 * 96;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_STATE, Block.getId(Blocks.STONE.defaultBlockState()));
        builder.define(DATA_HEIGHT, 2f);
        builder.define(DATA_LIFE, 40);
        builder.define(DATA_TILT_X, 0f);
        builder.define(DATA_TILT_Z, 0f);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

package org.academycraft.academycraft.entity;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.particle.ModParticles;

/**
 * A Meltdowner electron ray -- port of the original's {@code EntityMdRaySmall} (Electron Bomb) and {@code EntityMDRay}
 * (Meltdowner) on top of {@code EntityRayBase}: a stationary green ray that grows in, then fades and thins out. Three
 * {@link Style}s carry the original renderer settings (widths / colours / textures) plus the in-between MEDIUM one
 * used by the Particle-Wave Cannon. Server-spawned like {@link RailgunBeamEntity}; rendered by
 * {@code client.renderer.MdRayRenderer}. Green motes ({@link ModParticles#MD}) drift off the ray while it lives.
 */
public final class MdRayEntity extends Entity {

    /** Original look per ray kind. Times in ticks (the original's ms / 50). */
    public enum Style {
        //            texture       inner  outer  glow  glowAlpha life blendIn blendOut shrink viewFix
        SMALL("mdray_small", 0.03f, 0.045f, 0.3f, 0.5f, 14, 4, 8, 10, false),
        MEDIUM("mdray", 0.08f, 0.11f, 0.8f, 0.7f, 30, 4, 12, 12, true),
        /** Multi Electron Assault: cannon-like but leaving from an electron ball, not the eye (no view fix). */
        BALL_BEAM("mdray", 0.06f, 0.085f, 0.6f, 0.65f, 25, 3, 10, 10, false),
        BIG("mdray", 0.17f, 0.22f, 1.5f, 0.8f, 50, 4, 14, 14, true);

        public final String texture;
        public final float innerRadius, outerRadius, glowWidth, glowAlpha;
        public final int life, blendIn, blendOut, shrink;
        /** Nudge the start below/right of the shooter's eye in first person (rays leaving the eye are seen edge-on). */
        public final boolean viewFix;

        Style(String texture, float innerRadius, float outerRadius, float glowWidth, float glowAlpha, int life,
              int blendIn, int blendOut, int shrink, boolean viewFix) {
            this.texture = texture;
            this.innerRadius = innerRadius;
            this.outerRadius = outerRadius;
            this.glowWidth = glowWidth;
            this.glowAlpha = glowAlpha;
            this.life = life;
            this.blendIn = blendIn;
            this.blendOut = blendOut;
            this.shrink = shrink;
            this.viewFix = viewFix;
        }
    }

    private static final EntityDataAccessor<Float> DATA_LENGTH =
            SynchedEntityData.defineId(MdRayEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<org.joml.Vector3f> DATA_DIR =
            SynchedEntityData.defineId(MdRayEntity.class, EntityDataSerializers.VECTOR3);
    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(MdRayEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_STYLE =
            SynchedEntityData.defineId(MdRayEntity.class, EntityDataSerializers.BYTE);

    public MdRayEntity(EntityType<? extends MdRayEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static MdRayEntity spawn(Level level, Entity owner, Vec3 origin, Vec3 dir, float length, Style style) {
        MdRayEntity ray = new MdRayEntity(ModEntityTypes.MD_RAY.get(), level);
        ray.setPos(origin);
        Vec3 d = dir.normalize();
        float yaw = (float) Math.toDegrees(-Math.atan2(d.x, d.z));
        float pitch = (float) Math.toDegrees(Math.asin(-d.y));
        ray.setYRot(yaw);
        ray.setXRot(pitch);
        ray.yRotO = yaw;
        ray.xRotO = pitch;
        ray.entityData.set(DATA_LENGTH, length);
        ray.entityData.set(DATA_DIR, d.toVector3f());
        ray.entityData.set(DATA_OWNER, owner.getId());
        ray.entityData.set(DATA_STYLE, (byte) style.ordinal());
        level.addFreshEntity(ray);
        return ray;
    }

    public Style getStyle() {
        int i = entityData.get(DATA_STYLE);
        return Style.values()[Math.max(0, Math.min(Style.values().length - 1, i))];
    }

    public float getLength() {
        return entityData.get(DATA_LENGTH);
    }

    public Vec3 getRayDirection() {
        org.joml.Vector3f d = entityData.get(DATA_DIR);
        return d.lengthSquared() < 1.0E-6f ? getViewVector(1f) : new Vec3(d);
    }

    public int getOwnerId() {
        return entityData.get(DATA_OWNER);
    }

    public float getGrowth(float partialTick) {
        return Math.min(1f, (tickCount + partialTick) / getStyle().blendIn);
    }

    public float getAlpha(float partialTick) {
        Style s = getStyle();
        float left = s.life - (tickCount + partialTick);
        return left >= s.blendOut ? 1f : Math.max(0f, left / s.blendOut);
    }

    public float getWidthFactor(float partialTick) {
        Style s = getStyle();
        float left = s.life - (tickCount + partialTick);
        return left >= s.shrink ? 1f : Math.max(0f, left / s.shrink);
    }

    @Override
    public void tick() {
        super.tick();
        Style style = getStyle();
        if (level().isClientSide) {
            // The original spawns one mote per tick at a random point along the ray (0.8 chance for the big one).
            int motes = style == Style.SMALL ? 1 : 2;
            for (int i = 0; i < motes; i++) {
                double d = random.nextDouble() * getLength();
                Vec3 p = position().add(getRayDirection().scale(d));
                double v = style == Style.SMALL ? 0.015 : 0.03;
                ParticleOptions md = ModParticles.MD.get();
                level().addParticle(md, p.x, p.y, p.z, (random.nextDouble() * 2 - 1) * v,
                        (random.nextDouble() * 2 - 1) * v, (random.nextDouble() * 2 - 1) * v);
            }
            return;
        }
        if (tickCount >= style.life) {
            discard();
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
        builder.define(DATA_STYLE, (byte) 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

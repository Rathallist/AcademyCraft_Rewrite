package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.client.render.arc.ArcGeometry;
import org.academycraft.academycraft.client.render.arc.ArcPatterns;

/**
 * Purely cosmetic zap-arc visual, mirroring {@code cn.academy.entity.EntityArc}: spawned at the
 * caster's eye, oriented along the cast direction, alive for {@link #LIFETIME_TICKS} ticks (matches
 * the original's {@code Life(10)} motion handler), rendered by
 * {@code client.renderer.ArcEffectEntityRenderer} using the real ported texture/geometry approach
 * (see {@link ArcGeometry}). Unlike the original -- which only ever spawned this on the casting
 * player's own client (a purely local, unsynced decorative entity, see
 * {@code ArcGenContextC}) -- this port spawns a single real server-authoritative entity via the
 * normal {@link Level#addFreshEntity}, so every nearby player sees the same effect for free through
 * ordinary entity tracking; no reason to limit visibility to the caster once it's a real networked
 * entity.
 */
public final class ArcEffectEntity extends Entity {

    public static final int LIFETIME_TICKS = 10;

    // Matches ArcGenContextC's own tuning of the "weak arc" instance: texWiggle=0.7 (chance per
    // tick to swap which pooled pattern is shown, creating a flicker), showWiggle=0.1/hideWiggle=0.4
    // (asymmetric chance per tick to toggle visibility off/back on).
    private static final float TEX_WIGGLE = 0.7f;
    private static final float SHOW_WIGGLE = 0.1f;
    private static final float HIDE_WIGGLE = 0.4f;

    private static final EntityDataAccessor<Float> DATA_RANGE =
            SynchedEntityData.defineId(ArcEffectEntity.class, EntityDataSerializers.FLOAT);

    // Client-only cosmetic RNG state -- each viewer flickers independently, which is fine (arguably
    // more natural than the original's single-client-only version) since this never affects gameplay.
    private int patternIndex;
    private boolean visible = true;

    public ArcEffectEntity(EntityType<? extends ArcEffectEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        // Only the client ever renders this, so only the client needs to touch ArcPatterns'
        // (otherwise pointlessly expensive on a dedicated server) pooled geometry.
        if (level.isClientSide()) {
            this.patternIndex = this.random.nextInt(ArcPatterns.weak().length);
        }
    }

    public static ArcEffectEntity spawn(Level level, Vec3 origin, Vec3 look, float range) {
        ArcEffectEntity entity = new ArcEffectEntity(ModEntityTypes.ARC_EFFECT.get(), level);
        entity.setPos(origin.x, origin.y, origin.z);
        float[] rot = directionToRot(look);
        entity.setYRot(rot[0]);
        entity.setXRot(rot[1]);
        entity.yRotO = rot[0];
        entity.xRotO = rot[1];
        entity.entityData.set(DATA_RANGE, range);
        return entity;
    }

    /**
     * Spawns {@code count} short zap arcs radiating from random points around {@code caster}'s
     * body -- the "crackling electricity around the player while channeling" effect
     * {@code ThunderClapSkill}/{@code CurrentChargingSkill} want (real user feedback), reusing this
     * same entity/renderer rather than a dedicated surround-specific entity: each spawned arc is
     * already short-lived ({@link #LIFETIME_TICKS}) and cheap, exactly like the single-beam zap
     * {@link #spawn} already produces -- calling this every few ticks from a channel's own
     * {@code onChannelTick} gives a continuous crackling look with no tracking/cleanup needed
     * (nothing outlives the channel by more than one {@link #LIFETIME_TICKS}).
     */
    public static void spawnSurround(Level level, net.minecraft.world.entity.Entity caster, int count) {
        Vec3 center = caster.position().add(0, caster.getBbHeight() * 0.5, 0);
        double bodyHeight = caster.getBbHeight();
        for (int i = 0; i < count; i++) {
            double theta = caster.getRandom().nextDouble() * Math.PI * 2;
            double height = (caster.getRandom().nextDouble() - 0.5) * bodyHeight;
            double radius = 0.4 + caster.getRandom().nextDouble() * 0.3;
            Vec3 origin = center.add(Math.cos(theta) * radius, height, Math.sin(theta) * radius);
            Vec3 dir = new Vec3(
                    caster.getRandom().nextDouble() - 0.5,
                    caster.getRandom().nextDouble() - 0.5,
                    caster.getRandom().nextDouble() - 0.5
            ).normalize();
            float range = 0.5f + caster.getRandom().nextFloat() * 0.5f;
            level.addFreshEntity(spawn(level, origin, dir, range));
        }
    }

    private static float[] directionToRot(Vec3 dir) {
        float pitch = (float) Math.toDegrees(Math.asin(-dir.y));
        float yaw = (float) Math.toDegrees(-Math.atan2(dir.x, dir.z));
        return new float[]{yaw, pitch};
    }

    public float getRange() {
        return entityData.get(DATA_RANGE);
    }

    public ArcGeometry.Arc getCurrentPattern() {
        ArcGeometry.Arc[] pool = ArcPatterns.weak();
        return pool[patternIndex % pool.length];
    }

    public boolean isVisible() {
        return visible;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_RANGE, 0f);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            if (random.nextFloat() < TEX_WIGGLE) {
                patternIndex = random.nextInt(ArcPatterns.weak().length);
            }
            float toggleChance = visible ? SHOW_WIGGLE : HIDE_WIGGLE;
            if (random.nextFloat() < toggleChance) {
                visible = !visible;
            }
            return;
        }
        if (tickCount >= LIFETIME_TICKS) {
            discard();
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

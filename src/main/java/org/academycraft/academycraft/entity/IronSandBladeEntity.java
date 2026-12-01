package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.particle.ModParticles;

/**
 * One blade of {@code IronSandSwordArmySkill}'s orbiting swarm. Deliberately dumb: a plain,
 * non-living, non-pickable {@link Entity} (so it never intercepts the owner's own crosshair, skill
 * raytraces or projectiles -- {@code Entity.isPickable()} defaults to {@code false}) whose position is
 * driven entirely server-side by {@code SwordArmyTracker} every tick via {@link #moveTowards}.
 * <p>
 * Same refresh-or-die safety net as {@code MagManipEntity}'s hover TTL: the tracker calls
 * {@link #moveTowards} (which refreshes {@link #ttl}) every tick; if it ever stops -- owner logged
 * out, died, changed dimension, server hiccup -- the blade discards itself after {@link #TTL_TICKS}
 * instead of hanging in the air forever. Rendered by {@code IronSandBladeRenderer} as a black,
 * vibrating iron sand blade pointed along its last movement direction.
 */
public final class IronSandBladeEntity extends Entity {

    private static final int TTL_TICKS = 5;

    private int ttl = TTL_TICKS;

    public IronSandBladeEntity(EntityType<? extends IronSandBladeEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static IronSandBladeEntity spawn(Level level, Vec3 pos) {
        IronSandBladeEntity blade = new IronSandBladeEntity(ModEntityTypes.IRON_SAND_BLADE.get(), level);
        blade.setPos(pos);
        level.addFreshEntity(blade);
        return blade;
    }

    /** Moves at most {@code maxStep} blocks toward {@code target}, faces the movement direction, and
     *  refreshes the self-cleanup TTL. Returns the remaining distance after moving. */
    public double moveTowards(Vec3 target, double maxStep) {
        ttl = TTL_TICKS;
        Vec3 delta = target.subtract(position());
        double dist = delta.length();
        Vec3 step = dist <= maxStep ? delta : delta.scale(maxStep / dist);
        if (step.lengthSqr() > 1.0E-6) {
            Vec3 dir = step.normalize();
            setYRot((float) (Math.toDegrees(Math.atan2(-dir.x, dir.z))));
            setXRot((float) (-Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, dir.y))))));
        }
        setPos(position().add(step));
        return Math.max(0, dist - step.length());
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            // Grains shedding off the blade, along its length -- a trail as it flies.
            if (random.nextFloat() < 0.7f) {
                Vec3 along = getViewVector(1f).scale(-0.5 + random.nextDouble() * 1.5);
                level().addParticle(ModParticles.IRON_SAND.get(),
                        getX() + along.x, getY() + getBbHeight() * 0.5 + along.y, getZ() + along.z,
                        (random.nextDouble() - 0.5) * 0.02, (random.nextDouble() - 0.5) * 0.02, (random.nextDouble() - 0.5) * 0.02);
            }
            return;
        }
        if (--ttl <= 0) {
            discard();
        }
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

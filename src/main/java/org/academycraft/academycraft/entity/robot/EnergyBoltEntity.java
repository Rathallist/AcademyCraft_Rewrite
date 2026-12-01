package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.entity.ModEntityTypes;

/**
 * Robot energy bolt: a straight, gravity-less projectile ({@code mob_projectile} damage, so it counts as a
 * projectile for Ion Sheath / Heavenly Garment). Dies on any hit or after {@link #MAX_LIFE} ticks; can't hit
 * other robots.
 */
public class EnergyBoltEntity extends Projectile {

    private static final int MAX_LIFE = 80;

    private float damage = 4f;

    public EnergyBoltEntity(EntityType<? extends EnergyBoltEntity> type, Level level) {
        super(type, level);
        this.setNoGravity(true);
    }

    public EnergyBoltEntity(Level level, LivingEntity owner, float damage) {
        this(ModEntityTypes.ENERGY_BOLT.get(), level);
        this.setOwner(owner);
        this.damage = damage;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > MAX_LIFE) {
            discard();
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hit.getType() != HitResult.Type.MISS
                && (level().isClientSide || !net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this, hit))) {
            hitTargetOrDeflectSelf(hit);
        }
        Vec3 v = getDeltaMovement();
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        ProjectileUtil.rotateTowardsMovement(this, 1.0f);
        if (level().isClientSide && tickCount % 2 == 0) {
            level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 0, 0, 0);
        }
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        // Robots' bolts pass their own side -- unless the bolt now belongs to someone else (Redirection sent it back).
        return super.canHitEntity(target) && !(target instanceof RobotEntity && getOwner() instanceof RobotEntity);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity owner = getOwner();
        result.getEntity().hurt(damageSources().mobProjectile(this, owner instanceof LivingEntity le ? le : null), damage);
    }

    @Override
    protected void onHit(HitResult result) {
        super.onHit(result);
        if (!level().isClientSide) {
            ((ServerLevel) level()).sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 6, 0.1, 0.1, 0.1, 0.15);
            discard();
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isOnFire() {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", damage);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        damage = tag.getFloat("Damage");
    }
}

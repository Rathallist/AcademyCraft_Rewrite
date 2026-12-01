package org.academycraft.academycraft.entity;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * {@code MagnetCannonSkill}'s fired slug -- a fast, slightly-dropping physical projectile, rendered by
 * vanilla's {@code ThrownItemRenderer} as the iron nugget sprite. Hits the first entity in its path
 * for the damage baked in at launch (plus a small knockback along its flight direction); hitting a
 * block just stops it with a metallic ping -- deliberately NO block damage, that's what keeps it a
 * "tamer railgun" (see the skill's lang description). Self-discards after {@link #MAX_LIFETIME_TICKS}
 * so a shot fired into the sky doesn't linger.
 */
public final class MagnetSlugEntity extends ThrowableItemProjectile {

    private static final double GRAVITY = 0.01;
    private static final int MAX_LIFETIME_TICKS = 60;
    private static final double KNOCKBACK = 0.4;

    private float damage;

    public MagnetSlugEntity(EntityType<? extends MagnetSlugEntity> type, Level level) {
        super(type, level);
    }

    public MagnetSlugEntity(Level level, LivingEntity owner, float damage) {
        super(ModEntityTypes.MAGNET_SLUG.get(), owner, level);
        this.damage = damage;
    }

    @Override
    protected Item getDefaultItem() {
        return Items.IRON_NUGGET;
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level) {
            if (tickCount > MAX_LIFETIME_TICKS) {
                discard();
                return;
            }
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY(), getZ(), 1, 0, 0, 0, 0);
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (level().isClientSide) {
            return;
        }
        Entity target = result.getEntity();
        Entity owner = getOwner();
        target.hurt(damageSources().thrown(this, owner), damage);
        if (target instanceof LivingEntity living) {
            Vec3 dir = getDeltaMovement().normalize();
            living.knockback(KNOCKBACK, -dir.x, -dir.z);
        }
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (level().isClientSide) {
            return;
        }
        level().playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.3f, 1.8f);
        discard();
    }
}

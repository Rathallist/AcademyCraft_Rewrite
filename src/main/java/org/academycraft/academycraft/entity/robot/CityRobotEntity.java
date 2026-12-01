package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Base of the WORKING-city robots (canon Academy City machines, user refs 2026-11-14): unlike
 * {@link RobotEntity} these are not monsters -- no Peaceful removal, no auto-aggro, never despawn (the city
 * generator places them as permanent population). Same machine traits as the hostile robots: in
 * {@code #academycraft:robots} (Data Wipe + electric weakness, see {@link RobotEntity#onIncomingDamage}),
 * effect immunities, metal sounds.
 * <p>
 * Attacking any city robot calls nearby {@link CitySecurityRobotEntity}s on the attacker (Phase 3 will
 * also count it as a crime).
 */
public abstract class CityRobotEntity extends PathfinderMob {

    public static final double ALERT_RADIUS = 16.0;

    protected CityRobotEntity(EntityType<? extends CityRobotEntity> type, Level level) {
        super(type, level);
    }

    /**
     * Wander goal for city robots: picks random targets ON THE STREET (asphalt / road markings / sidewalk tiles)
     * so they patrol and clean the streets instead of blundering into buildings and lots. Falls back to a plain
     * random target only rarely (e.g. a robot spawned off-street finds its way back).
     */
    public static class StreetStrollGoal extends net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal {
        public StreetStrollGoal(PathfinderMob mob, double speed) {
            super(mob, speed);
        }

        @Override
        protected net.minecraft.world.phys.Vec3 getPosition() {
            for (int i = 0; i < 12; i++) {
                net.minecraft.world.phys.Vec3 v = net.minecraft.world.entity.ai.util.LandRandomPos.getPos(mob, 12, 4);
                if (v != null && isStreet(mob.level(), BlockPos.containing(v).below())) {
                    return v;
                }
            }
            return mob.getRandom().nextInt(8) == 0 ? super.getPosition() : null;
        }

        private static boolean isStreet(Level level, BlockPos pos) {
            BlockState b = level.getBlockState(pos);
            return b.is(org.academycraft.academycraft.block.ModBlocks.ASPHALT.get())
                    || b.is(org.academycraft.academycraft.block.ModBlocks.ROAD_PAINT.get())
                    || b.is(org.academycraft.academycraft.block.ModBlocks.SIDEWALK_TILES.get());
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && source.getEntity() instanceof LivingEntity attacker
                && !(attacker instanceof CityRobotEntity)) {
            CitySecurityRobotEntity.alertNearby(this, attacker);
            org.academycraft.academycraft.city.CityCrimes.reportRobotAssault(attacker, this);
        }
        return hurt;
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        var e = effect.getEffect();
        if (e.is(MobEffects.POISON) || e.is(MobEffects.WITHER) || e.is(MobEffects.REGENERATION) || e.is(MobEffects.HUNGER)) {
            return false;
        }
        return super.canBeAffected(effect);
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        return other instanceof CityRobotEntity || super.isAlliedTo(other);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        // Wheels, not feet: a faint roll instead of footsteps.
        playSound(SoundEvents.MINECART_INSIDE, 0.04f, 1.6f);
    }
}

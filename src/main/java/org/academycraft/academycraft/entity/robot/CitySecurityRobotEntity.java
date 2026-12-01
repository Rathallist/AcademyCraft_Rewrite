package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.city.CityLaw;

/**
 * Canon Academy City security robot (ref Desktop/toaru/Security_robots.webp): a grey cylinder on three
 * wheeled skirt-legs with a green camera eye -- "a mobile criminal surveillance device" that enforces the
 * rules. Neutral: patrols and keeps its camera on nearby players, goes after anyone who attacks it or another
 * city robot nearby, and anyone {@link CityLaw#isWanted} (always false until Phase 3 reputation). Attack =
 * taser shock (damage + heavy slow).
 * <p>
 * Separate from the semi-ruin {@link SecurityBotEntity} (hostile humanoid, invented design) on purpose:
 * existing registry ids are kept for save compatibility.
 */
public class CitySecurityRobotEntity extends CityRobotEntity {

    public CitySecurityRobotEntity(EntityType<? extends CitySecurityRobotEntity> type, Level level) {
        super(type, level);
        this.xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 30.0)
                .add(Attributes.ARMOR, 6.0)
                .add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 24.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.5);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, true));
        this.goalSelector.addGoal(4, new TailSuspectGoal());
        this.goalSelector.addGoal(5, new StreetStrollGoal(this, 0.7));
        // Surveillance: much more eager than a normal mob to keep its camera on a player.
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 12f, 0.35f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, CityRobotEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10, true, false,
                e -> CityLaw.isWanted(e) && !org.academycraft.academycraft.city.Subdue.isSubdued(e)));
    }

    /** Last tick this robot was attacked / called in on someone: provoked chases outlast a cleared record briefly. */
    private int lastProvoked = -10000;

    /**
     * Drop the chase once the target is no longer wanted (e.g. {@code /academycraft reputation clear}) and hasn't
     * provoked this robot for 10 s -- otherwise a cleared player would be hunted forever.
     */
    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 == 0 && getTarget() instanceof Player p
                && (org.academycraft.academycraft.city.Subdue.isSubdued(p) || (!CityLaw.isWanted(p) && tickCount - lastProvoked > 200))) {
            setTarget(null);
        }
    }

    // ---- Code Red reinforcements (CityPursuit) ----

    /** Spawned by a Code Red wave: may despawn (unlike resident city robots) so waves never pile up. */
    private boolean pursuer;

    public void makePursuer(Player target) {
        pursuer = true;
        setTarget(target);
    }

    public boolean isPursuer() {
        return pursuer;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return pursuer;
    }

    @Override
    public void addAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Pursuer", pursuer);
    }

    @Override
    public void readAdditionalSaveData(net.minecraft.nbt.CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        pursuer = tag.getBoolean("Pursuer");
    }

    /**
     * Code Yellow surveillance: follow the nearest Code Yellow player at a distance and keep the camera on them
     * (Orange+ players are attacked instead, through the target goals).
     */
    private class TailSuspectGoal extends net.minecraft.world.entity.ai.goal.Goal {
        private Player suspect;
        private int repath;

        TailSuspectGoal() {
            setFlags(java.util.EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            if (getTarget() != null || tickCount % 10 != 0) {
                return false;
            }
            suspect = level().getNearestPlayer(CitySecurityRobotEntity.this, org.academycraft.academycraft.city.CityTuning.TAIL_RANGE);
            return suspect != null && !suspect.isCreative() && !suspect.isSpectator()
                    && org.academycraft.academycraft.city.CityCrimes.codeOf(suspect) == org.academycraft.academycraft.city.AlertCode.YELLOW;
        }

        @Override
        public boolean canContinueToUse() {
            return getTarget() == null && suspect != null && suspect.isAlive()
                    && distanceToSqr(suspect) < org.academycraft.academycraft.city.CityTuning.TAIL_RANGE * org.academycraft.academycraft.city.CityTuning.TAIL_RANGE * 1.5
                    && org.academycraft.academycraft.city.CityCrimes.codeOf(suspect) == org.academycraft.academycraft.city.AlertCode.YELLOW;
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(suspect, 30f, 30f);
            if (--repath <= 0) {
                repath = 10;
                double keep = org.academycraft.academycraft.city.CityTuning.TAIL_DISTANCE;
                if (distanceToSqr(suspect) > keep * keep) {
                    getNavigation().moveTo(suspect, 0.8);
                } else {
                    getNavigation().stop();
                }
            }
        }

        @Override
        public void stop() {
            suspect = null;
            getNavigation().stop();
        }
    }

    /** Called when {@code victim} (any city robot) is attacked: every security robot in range engages. */
    public static void alertNearby(LivingEntity victim, LivingEntity attacker) {
        if (attacker instanceof Player p && (p.isCreative() || p.isSpectator())) {
            return;
        }
        for (CitySecurityRobotEntity guard : victim.level().getEntitiesOfClass(CitySecurityRobotEntity.class,
                victim.getBoundingBox().inflate(ALERT_RADIUS))) {
            if (guard.getTarget() == null) {
                guard.setTarget(attacker);
            }
            if (guard.getTarget() == attacker) {
                guard.lastProvoked = guard.tickCount;
            }
        }
        // Judgment / Anti-Skill nearby respond too.
        for (org.academycraft.academycraft.entity.npc.EnforcerEntity enforcer : victim.level().getEntitiesOfClass(
                org.academycraft.academycraft.entity.npc.EnforcerEntity.class, victim.getBoundingBox().inflate(ALERT_RADIUS))) {
            if (enforcer != attacker) {
                enforcer.respondTo(attacker);
            }
        }
    }

    @Override
    public boolean doHurtTarget(Entity target) {
        boolean hit = super.doHurtTarget(target);
        if (hit && target instanceof LivingEntity living) {
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 3), this);
            playSound(org.academycraft.academycraft.sound.ModSounds.EM_ARC_WEAK.get(), 0.8f, 1.3f);
            if (level() instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, living.getX(), living.getY(0.5), living.getZ(),
                        12, 0.3, 0.4, 0.3, 0.2);
            }
        }
        return hit;
    }
}

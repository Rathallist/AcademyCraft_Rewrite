package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Heavy mech -- rare semi-ruin mini-boss (boss bar). Slow and heavily armored. Three attacks:
 * <ul>
 *   <li>melee punches;</li>
 *   <li><b>ground slam</b> when the target is close: arms rise for {@link #SLAM_WINDUP} ticks (telegraphed,
 *   you can back off), then everything within {@link #SLAM_RADIUS} takes damage and is thrown up;</li>
 *   <li><b>bolt barrage</b> when the target keeps its distance: 3 spread energy bolts from the arm cannon.</li>
 * </ul>
 * Slam animation is driven by entity event {@link #EVENT_SLAM} (client {@link #getSlamProgress}).
 */
public class HeavyMechEntity extends RobotEntity {

    private static final byte EVENT_SLAM = 60;
    private static final int SLAM_WINDUP = 14, SLAM_COOLDOWN = 100, BARRAGE_COOLDOWN = 70;
    private static final double SLAM_RADIUS = 4.5;
    private static final float SLAM_DAMAGE = 10f, BOLT_DAMAGE = 5f;

    private final ServerBossEvent bossEvent = (ServerBossEvent) new ServerBossEvent(
            Component.translatable("entity.academycraft.heavy_mech"), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10)
            .setDarkenScreen(false);

    private int slamCooldown = 40, barrageCooldown = 40, slamTimer = -1;
    /** Client: ticks left of the slam animation. */
    private int slamAnimTicks;

    public HeavyMechEntity(EntityType<? extends HeavyMechEntity> type, Level level) {
        super(type, level);
        this.xpReward = 40;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 150.0)
                .add(Attributes.ARMOR, 15.0)
                .add(Attributes.ARMOR_TOUGHNESS, 6.0)
                .add(Attributes.ATTACK_DAMAGE, 14.0)
                .add(Attributes.ATTACK_KNOCKBACK, 1.5)
                .add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.9)
                .add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.7));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 14f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        addTargetGoals();
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (slamCooldown > 0) {
            slamCooldown--;
        }
        if (barrageCooldown > 0) {
            barrageCooldown--;
        }
        if (slamTimer >= 0) {
            getNavigation().stop();
            if (--slamTimer < 0) {
                slamImpact();
            }
            return;
        }
        LivingEntity target = getTarget();
        if (target == null || !target.isAlive()) {
            return;
        }
        double dist = distanceToSqr(target);
        if (dist < SLAM_RADIUS * SLAM_RADIUS * 0.8 && slamCooldown <= 0) {
            slamTimer = SLAM_WINDUP;
            slamCooldown = SLAM_COOLDOWN;
            level().broadcastEntityEvent(this, EVENT_SLAM);
            playSound(SoundEvents.IRON_GOLEM_REPAIR, 1.2f, 0.5f);
        } else if (dist > 36 && barrageCooldown <= 0 && hasLineOfSight(target)) {
            barrageCooldown = BARRAGE_COOLDOWN;
            for (int i = 0; i < 3; i++) {
                shootBolt(this, target, BOLT_DAMAGE, 1.3f, 6f);
            }
        }
    }

    private void slamImpact() {
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 c = position();
        level.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y + 0.2, c.z, 6, 1.5, 0.1, 1.5, 0);
        level.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 0.8f, 0.6f);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(SLAM_RADIUS, 1.5, SLAM_RADIUS),
                e -> e != this && e.isAlive() && !(e instanceof RobotEntity) && e.distanceToSqr(this) <= SLAM_RADIUS * SLAM_RADIUS)) {
            if (e.hurt(damageSources().mobAttack(this), SLAM_DAMAGE)) {
                Vec3 away = e.position().subtract(c).normalize().scale(0.6);
                e.push(away.x, 0.6, away.z);
                e.hurtMarked = true;
            }
        }
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == EVENT_SLAM) {
            slamAnimTicks = SLAM_WINDUP + 4;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && slamAnimTicks > 0) {
            slamAnimTicks--;
        }
    }

    /** 0..1 arm raise for the slam (client); peaks just before impact, drops fast after. */
    public float getSlamProgress(float partial) {
        if (slamAnimTicks <= 0) {
            return 0f;
        }
        float t = SLAM_WINDUP + 4 - (slamAnimTicks - partial); // ticks since start
        return t < SLAM_WINDUP ? t / SLAM_WINDUP : Math.max(0f, 1f - (t - SLAM_WINDUP) / 4f);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    protected void playStepSound(net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 1.0f, 0.6f);
    }

    @Override
    public float getVoicePitch() {
        return 0.6f;
    }
}

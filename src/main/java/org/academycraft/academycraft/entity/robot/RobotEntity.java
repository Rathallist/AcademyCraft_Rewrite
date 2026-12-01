package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.entity.CloneEntity;

/**
 * Base of the semi-ruin city robots (user design 2026-11-14): hostile machines that hunt players and their
 * clones, never each other. Shared traits:
 * <ul>
 *   <li>members of {@code #academycraft:robots} (Data Wipe's target tag);</li>
 *   <li>circuits: electric ability damage x{@link #ELECTRIC_WEAKNESS};</li>
 *   <li>machines: can't drown (tag {@code minecraft:can_breathe_under_water}), immune to poison/wither/
 *   regeneration/hunger ({@code canBeAffected}), metal sounds.</li>
 * </ul>
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public abstract class RobotEntity extends Monster {

    public static final float ELECTRIC_WEAKNESS = 1.5f;

    protected RobotEntity(EntityType<? extends RobotEntity> type, Level level) {
        super(type, level);
    }

    /** Standard robot targeting: players and clones; retaliate against whoever hurt it (not other robots). */
    protected void addTargetGoals() {
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this, RobotEntity.class));
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, CloneEntity.class, true));
    }

    @Override
    public boolean canBeAffected(net.minecraft.world.effect.MobEffectInstance effect) {
        var e = effect.getEffect();
        if (e.is(net.minecraft.world.effect.MobEffects.POISON) || e.is(net.minecraft.world.effect.MobEffects.WITHER)
                || e.is(net.minecraft.world.effect.MobEffects.REGENERATION) || e.is(net.minecraft.world.effect.MobEffects.HUNGER)) {
            return false;
        }
        return super.canBeAffected(effect);
    }

    @Override
    public boolean isAlliedTo(net.minecraft.world.entity.Entity other) {
        return other instanceof RobotEntity || super.isAlliedTo(other);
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
        playSound(SoundEvents.IRON_GOLEM_STEP, 0.5f, 1.3f);
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // Tag-based so the working-city robots (CityRobotEntity, not a Monster) share the weakness.
        if (event.getEntity().getType().is(org.academycraft.academycraft.ability.vanilla.electromaster.skill.DataWipeSkill.ROBOTS)
                && event.getSource().is(ModDamageTypes.ELECTRIC)) {
            event.setAmount(event.getAmount() * ELECTRIC_WEAKNESS);
        }
    }

    /** Fires an {@link EnergyBoltEntity} from {@code shooter}'s eyes at {@code target}, with some spread. */
    public static void shootBolt(LivingEntity shooter, LivingEntity target, float damage, float speed, float spread) {
        shootBolt(shooter, new net.minecraft.world.phys.Vec3(shooter.getX(), shooter.getEyeY() - 0.1, shooter.getZ()),
                target, damage, speed, spread);
    }

    /** Same, from an explicit muzzle position. */
    public static void shootBolt(LivingEntity shooter, net.minecraft.world.phys.Vec3 origin, LivingEntity target,
                                 float damage, float speed, float spread) {
        Level level = shooter.level();
        double sx = origin.x, sy = origin.y, sz = origin.z;
        double dx = target.getX() - sx, dy = target.getY(0.5) - sy, dz = target.getZ() - sz;
        EnergyBoltEntity bolt = new EnergyBoltEntity(level, shooter, damage);
        bolt.setPos(sx, sy, sz);
        bolt.shoot(dx, dy, dz, speed, spread);
        level.addFreshEntity(bolt);
        shooter.playSound(org.academycraft.academycraft.sound.ModSounds.EM_ARC_WEAK.get(), 0.6f, 1.7f + shooter.getRandom().nextFloat() * 0.2f);
    }
}

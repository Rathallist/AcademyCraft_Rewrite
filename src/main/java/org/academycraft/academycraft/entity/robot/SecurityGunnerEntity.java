package org.academycraft.academycraft.entity.robot;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Security gunner -- the ranged security bot variant (user 2026-11-14): same chassis, a gun instead of the baton.
 * Since 2026-11-15 it holds the REAL assault rifle item (drawn by ArmedRobotRenderer) and fires its real rounds
 * (GunItem.fireAt: bullet damage, so riot armour protects) -- one round per attack, slow cadence; never dropped.
 */
public class SecurityGunnerEntity extends SecurityBotEntity implements RangedAttackMob {

    private static final float BOLT_DAMAGE = 3f, BOLT_SPEED = 1.1f, SPREAD = 10f;

    public SecurityGunnerEntity(EntityType<? extends SecurityGunnerEntity> type, Level level) {
        super(type, level);
        this.xpReward = 8;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 26.0)
                .add(Attributes.ARMOR, 5.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.24)
                .add(Attributes.FOLLOW_RANGE, 24.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.3);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 40, 60, 14f));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 10f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        addTargetGoals();
    }

    @Override
    public boolean isGunner() {
        return true;
    }

    @Override
    public void tick() {
        super.tick();
        // Shooting pose while it has a live target: vanilla RangedAttackGoal never sets "aggressive" (only the bow
        // goal does), and the model raises the arms on it. Synced through the mob flags.
        if (!level().isClientSide) {
            setAggressive(getTarget() != null && getTarget().isAlive());
        }
        // Equip (also gunners spawned before the rifle existed): never dropped -- guns stay Dark Side / schematic loot.
        if (!level().isClientSide && tickCount % 20 == 1 && !getMainHandItem().is(org.academycraft.academycraft.weapon.WeaponItems.ASSAULT_RIFLE.get())) {
            setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                    new net.minecraft.world.item.ItemStack(org.academycraft.academycraft.weapon.WeaponItems.ASSAULT_RIFLE.get()));
            setDropChance(net.minecraft.world.entity.EquipmentSlot.MAINHAND, 0f);
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        if (!org.academycraft.academycraft.weapon.GunItem.fireAt(this, target)) {
            shootBolt(this, target, BOLT_DAMAGE, BOLT_SPEED, SPREAD); // no rifle in hand (shouldn't happen): old bolt
        }
    }
}

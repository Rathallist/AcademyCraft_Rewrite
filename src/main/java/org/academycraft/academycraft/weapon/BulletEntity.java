package org.academycraft.academycraft.weapon;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.entity.ModEntityTypes;
import org.academycraft.academycraft.entity.npc.CityNpcEntity;
import org.academycraft.academycraft.entity.npc.EnforcerEntity;
import org.academycraft.academycraft.entity.robot.CityRobotEntity;

/**
 * A gun projectile (Phase 6): fast, visible (tracer, client.renderer.BulletRenderer), short-lived. Kinds:
 * <ul>
 *   <li>BULLET -- {@code academycraft:bullet} damage (a projectile type, respects armour).</li>
 *   <li>PELLET -- shotgun pellet: same damage type, slight drop, very short range.</li>
 *   <li>TASER -- stun gun bolt: ELECTRIC damage (so it hurts implants too) that never takes a target below half a
 *   heart, plus a stun. Fired by Anti-Skill, it can lead to an arrest (city.Subdue sees the shooter).</li>
 * </ul>
 * Hits reset the target's invulnerability frames so pellets and automatic fire all count. The shooter is the
 * damage's causing entity; enforcers' shots never hit citizens / city robots, clones' never hit their owner or the
 * owner's other clones.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = org.academycraft.academycraft.Academycraft.MODID)
public class BulletEntity extends Projectile {

    public enum Kind { BULLET, PELLET, TASER }

    private static final EntityDataAccessor<Byte> KIND = SynchedEntityData.defineId(BulletEntity.class, EntityDataSerializers.BYTE);
    private float damage = 5f;
    private int lifetime = 30;

    public BulletEntity(EntityType<? extends BulletEntity> type, Level level) {
        super(type, level);
    }

    public static BulletEntity create(Level level, LivingEntity shooter, Kind kind, float damage, int lifetime) {
        BulletEntity b = new BulletEntity(ModEntityTypes.BULLET.get(), level);
        b.setOwner(shooter);
        b.entityData.set(KIND, (byte) kind.ordinal());
        b.damage = damage;
        b.lifetime = lifetime;
        Vec3 eye = shooter.getEyePosition();
        b.setPos(eye.x, eye.y - 0.1, eye.z);
        return b;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, (byte) 0);
    }

    public Kind kind() {
        byte k = entityData.get(KIND);
        return k >= 0 && k < Kind.values().length ? Kind.values()[k] : Kind.BULLET;
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount > lifetime) {
            discard();
            return;
        }
        HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        // Fire NeoForge's impact event like vanilla projectiles do (Vector Manipulation Redirection cancels it).
        if (hit.getType() != HitResult.Type.MISS && !level().isClientSide
                && !net.neoforged.neoforge.event.EventHooks.onProjectileImpact(this, hit)) {
            hitTargetOrDeflectSelf(hit);
            if (isRemoved()) {
                return;
            }
        }
        Vec3 v = getDeltaMovement();
        setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
        if (kind() == Kind.PELLET) {
            setDeltaMovement(v.x * 0.92, v.y * 0.92 - 0.02, v.z * 0.92);
        }
        ProjectileUtil.rotateTowardsMovement(this, 1f); // (no spark trail on taser bolts: it hid the bolt)
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        if (!super.canHitEntity(target)) {
            return false;
        }
        Entity owner = getOwner();
        if (owner instanceof EnforcerEntity enforcer) {
            // Law enforcement only ever hits who it is after (no stray shots into the crowd).
            return target == enforcer.getTarget() || !(target instanceof CityNpcEntity || target instanceof CityRobotEntity);
        }
        if (owner instanceof org.academycraft.academycraft.entity.robot.RobotEntity && target instanceof org.academycraft.academycraft.entity.robot.RobotEntity) {
            return false; // hostile robots are allied: a gunner's rounds pass its own side
        }
        if (owner instanceof CloneEntity clone) {
            UUID ownerId = clone.getOwnerId();
            if (ownerId != null && (ownerId.equals(target.getUUID())
                    || target instanceof CloneEntity other && ownerId.equals(other.getOwnerId())
                    || target instanceof org.academycraft.academycraft.entity.VacantBodyEntity body && ownerId.equals(body.getSkinOwner()))) {
                return false;
            }
        }
        return true;
    }

    /** A taser bolt never takes a target below this. */
    public static final float TASER_FLOOR = 1f;

    /** Final damage stage (after armour, Subdue, implants): a taser hit leaves at least {@link #TASER_FLOOR}. */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onTaserDamage(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Pre event) {
        if (event.getSource().getDirectEntity() instanceof BulletEntity b && b.kind() == Kind.TASER) {
            LivingEntity e = event.getEntity();
            event.setNewDamage(Math.min(event.getNewDamage(), Math.max(0f, e.getHealth() + e.getAbsorptionAmount() - TASER_FLOOR)));
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        Entity target = result.getEntity();
        Entity owner = getOwner();
        LivingEntity attacker = owner instanceof LivingEntity le ? le : null;
        float dmg = damage;
        DamageSource src;
        if (kind() == Kind.TASER) {
            src = ModDamageTypes.source(ModDamageTypes.ELECTRIC, this, attacker);
            if (target instanceof LivingEntity living && living.getHealth() <= TASER_FLOOR) {
                dmg = 0; // already down: just re-stun
            }
            // Non-lethal floor applied LATE (onTaserDamage), after insulation / implants: pre-clamping here let an
            // insulated suit shrink the clamped hit so health only crept toward the floor and Subdue never fired.
        } else {
            src = ModDamageTypes.source(ModDamageTypes.BULLET, this, attacker);
        }
        target.invulnerableTime = 0; // every pellet / round counts
        boolean hurt = dmg <= 0 || target.hurt(src, dmg);
        if (hurt && kind() == Kind.TASER && target instanceof LivingEntity living) {
            int stun = Math.max(1, Math.round(GunType.STUN_TICKS * org.academycraft.academycraft.armor.ArmorPerks.stunFactor(living)));
            living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, 3), attacker);
            living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stun, 1), attacker);
            living.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, stun, 1), attacker);
        }
        discard();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (level() instanceof ServerLevel sl) {
            Vec3 p = result.getLocation();
            sl.sendParticles(kind() == Kind.TASER ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.SMOKE, p.x, p.y, p.z, 3, 0.05, 0.05, 0.05, 0.01);
            sl.playSound(null, p.x, p.y, p.z, SoundEvents.STONE_HIT, SoundSource.NEUTRAL, 0.4f, 1.6f);
        }
        discard();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("Damage", damage);
        tag.putInt("Lifetime", lifetime);
        tag.putByte("Kind", entityData.get(KIND));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        damage = tag.getFloat("Damage");
        lifetime = tag.getInt("Lifetime");
        entityData.set(KIND, tag.getByte("Kind"));
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distSq) {
        return distSq < 128 * 128;
    }
}

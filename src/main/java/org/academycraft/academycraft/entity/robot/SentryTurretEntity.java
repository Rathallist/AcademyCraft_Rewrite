package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.BodyRotationControl;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.effect.ModMobEffects;

/**
 * Sentry turret (user feedback 2026-11-14: "like a shulker, hidden in a block"). It lives in the one-block
 * cell next to its <i>host</i> block ({@link #getAttachFace()} points from the cell to the host, shulker
 * convention) and has two states:
 * <ul>
 *   <li><b>Hidden</b> -- retracted inside the host block: not rendered, invulnerable, not pickable, doesn't
 *   shoot. When the robot targeting picks a target within {@link #DEPLOY_RANGE}, it chooses the free face of
 *   its host block that can see the target (closest to it), moves to that cell and deploys.</li>
 *   <li><b>Deployed</b> -- slides out ({@link #getDeployProgress}, client), waits {@link #ARMING_TICKS}, then
 *   shoots. Retracts after {@link #RETRACT_AFTER} ticks without a target.</li>
 * </ul>
 * Never moves otherwise; can't be pushed. If its host block disappears, or it gets Data Wiped, it drops off
 * and falls to the ground (where it becomes a floor turret). Never despawns (it's part of a building).
 */
public class SentryTurretEntity extends RobotEntity implements RangedAttackMob {

    private static final EntityDataAccessor<Direction> ATTACH_FACE =
            SynchedEntityData.defineId(SentryTurretEntity.class, EntityDataSerializers.DIRECTION);
    private static final EntityDataAccessor<Boolean> DEPLOYED =
            SynchedEntityData.defineId(SentryTurretEntity.class, EntityDataSerializers.BOOLEAN);

    private static final double DEPLOY_RANGE = 14;
    private static final int ARMING_TICKS = 15, RETRACT_AFTER = 100;

    private int deployedTicks, idleTicks;
    /** Client slide animation 0 (inside block) .. 1 (fully out). */
    private float deploy, deployO;

    public SentryTurretEntity(EntityType<? extends SentryTurretEntity> type, Level level) {
        super(type, level);
        this.xpReward = 10;
        this.setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40.0)
                .add(Attributes.ARMOR, 10.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.FOLLOW_RANGE, 22.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACH_FACE, Direction.DOWN);
        builder.define(DEPLOYED, false);
    }

    /** City generator: start hidden inside the host block at {@code attachFace} (cell -> host). */
    public void mountHidden(Direction attachFace) {
        entityData.set(ATTACH_FACE, attachFace);
        entityData.set(DEPLOYED, false);
        setNoGravity(true);
    }

    public Direction getAttachFace() {
        return entityData.get(ATTACH_FACE);
    }

    public boolean isDeployed() {
        return entityData.get(DEPLOYED);
    }

    public float getDeployProgress(float partial) {
        return deployO + (deploy - deployO) * partial;
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(2, new RangedAttackGoal(this, 0.0, 25, 25, 20f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        addTargetGoals();
    }

    /** Base stays put; only the head turns. */
    @Override
    protected BodyRotationControl createBodyControl() {
        return new BodyRotationControl(this) {
            @Override
            public void clientTick() {
            }
        };
    }

    @Override
    public void performRangedAttack(LivingEntity target, float distanceFactor) {
        if (!isDeployed() || deployedTicks < ARMING_TICKS) {
            return;
        }
        shootBolt(this, muzzle(), target, 6f, 1.6f, 1.5f);
    }

    @Override
    public void tick() {
        super.tick();
        yBodyRot = yBodyRotO = 0;
        deployO = deploy;
        float goal = isDeployed() ? 1f : 0f;
        deploy += Math.signum(goal - deploy) * Math.min(0.12f, Math.abs(goal - deploy));
        if (level().isClientSide) {
            return;
        }
        boolean wiped = hasEffect(ModMobEffects.DATA_WIPED);
        boolean hostGone = level().getBlockState(blockPosition().relative(getAttachFace()))
                .getCollisionShape(level(), blockPosition().relative(getAttachFace())).isEmpty();
        if (wiped || (hostGone && !onGround())) {
            // Knocked off its mount: falls, and becomes a floor turret where it lands.
            if (getAttachFace() != Direction.DOWN) {
                entityData.set(ATTACH_FACE, Direction.DOWN);
            }
            entityData.set(DEPLOYED, true);
            setNoGravity(false);
        } else if (!isNoGravity() && onGround()) {
            setNoGravity(true);
        }
        Vec3 v = getDeltaMovement();
        setDeltaMovement(0, isNoGravity() ? 0 : Math.min(v.y, 0), 0);

        if (isDeployed()) {
            deployedTicks++;
            idleTicks = getTarget() == null ? idleTicks + 1 : 0;
            if (idleTicks > RETRACT_AFTER && !wiped && isNoGravity()) {
                entityData.set(DEPLOYED, false);
                playSound(SoundEvents.PISTON_CONTRACT, 0.6f, 1.4f);
            }
        } else {
            deployedTicks = 0;
            LivingEntity target = getTarget();
            if (target != null && target.isAlive() && distanceToSqr(target) < DEPLOY_RANGE * DEPLOY_RANGE) {
                tryDeployToward(target);
            }
        }
    }

    /** Picks the free face of the host block that sees {@code target} (closest to it) and pops out there. */
    private void tryDeployToward(LivingEntity target) {
        BlockPos host = blockPosition().relative(getAttachFace());
        BlockPos best = null;
        Direction bestDir = null;
        double bestDist = Double.MAX_VALUE;
        Vec3 eye = target.getEyePosition();
        for (Direction dir : Direction.values()) {
            BlockPos cell = host.relative(dir);
            if (!level().getBlockState(cell).getCollisionShape(level(), cell).isEmpty()) {
                continue;
            }
            if (!cell.equals(blockPosition()) && !level().getEntitiesOfClass(SentryTurretEntity.class,
                    new net.minecraft.world.phys.AABB(cell)).isEmpty()) {
                continue;
            }
            Vec3 from = Vec3.atCenterOf(cell);
            if (level().clip(new ClipContext(from, eye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                    .getType() != HitResult.Type.MISS) {
                continue;
            }
            double d = from.distanceToSqr(eye);
            if (d < bestDist) {
                bestDist = d;
                best = cell;
                bestDir = dir;
            }
        }
        if (best == null) {
            return;
        }
        setPos(best.getX() + 0.5, best.getY(), best.getZ() + 0.5);
        entityData.set(ATTACH_FACE, bestDir.getOpposite());
        entityData.set(DEPLOYED, true);
        idleTicks = 0;
        playSound(SoundEvents.PISTON_EXTEND, 0.6f, 1.3f);
    }

    /** Bolts leave from the cell center, pushed out along the mount normal. */
    private Vec3 muzzle() {
        Vec3 n = Vec3.atLowerCornerOf(getAttachFace().getOpposite().getNormal());
        return position().add(0, 0.5, 0).add(n.scale(0.3));
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!isDeployed() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false; // Safe inside its block.
        }
        return super.hurt(source, amount);
    }

    @Override
    public boolean isPickable() {
        return isDeployed() && super.isPickable();
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("AttachFace", (byte) getAttachFace().get3DDataValue());
        tag.putBoolean("Deployed", isDeployed());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(ATTACH_FACE, Direction.from3DDataValue(tag.getByte("AttachFace")));
        entityData.set(DEPLOYED, tag.getBoolean("Deployed"));
    }
}

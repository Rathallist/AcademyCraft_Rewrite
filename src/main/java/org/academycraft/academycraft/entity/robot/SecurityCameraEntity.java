package org.academycraft.academycraft.entity.robot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.city.CityTuning;
import org.academycraft.academycraft.effect.ModMobEffects;

/**
 * Academy City security camera (user request 2026-11-14): a wall-mounted surveillance device that WITNESSES
 * crimes (see {@code city.CityCrimes#witnessed}) but never attacks. It slowly sweeps +-{@link #SWEEP_DEG} degrees
 * and only sees inside a {@link #CONE_HALF_DEG}-degree half-angle cone, within {@link CityTuning#CAMERA_RANGE},
 * with line of sight. An entity (not a block) so the robot systems apply: Data Wipe blinds it (stops the sweep,
 * lens droops), electric weakness, destroying it is a crime if someone else sees it.
 * <p>
 * Mounting: {@link #ATTACH_FACE} points from the entity's cell to its wall (turret convention); the body faces
 * away from the wall, the head (camera) carries the sweep.
 */
public class SecurityCameraEntity extends CityRobotEntity {

    private static final EntityDataAccessor<Direction> ATTACH_FACE =
            SynchedEntityData.defineId(SecurityCameraEntity.class, EntityDataSerializers.DIRECTION);
    /** Mob effects aren't visible client-side, so the "blinded" look needs its own synced flag. */
    private static final EntityDataAccessor<Boolean> WIPED =
            SynchedEntityData.defineId(SecurityCameraEntity.class, EntityDataSerializers.BOOLEAN);
    public static final float SWEEP_DEG = 45f, CONE_HALF_DEG = 60f, PITCH = 22f;
    /** Entity feet height above the floor of its mounting cell (matches the generated model). */
    public static final double MOUNT_HEIGHT = 0.45;

    /**
     * Personal Camera (user 2026-12-01): the player who mounted it, null for city cameras. A personal camera never
     * reports crimes; its owner links it with a right-click and picks it back up with sneak + right-click.
     */
    @javax.annotation.Nullable
    private java.util.UUID owner;

    @javax.annotation.Nullable
    public java.util.UUID getOwner() {
        return owner;
    }

    public void setOwner(@javax.annotation.Nullable java.util.UUID owner) {
        this.owner = owner;
        if (owner != null) {
            setPersistenceRequired();
        }
    }

    public boolean isPersonal() {
        return owner != null;
    }

    @Override
    protected net.minecraft.world.InteractionResult mobInteract(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand) {
        if (owner == null || !owner.equals(player.getUUID())) {
            return net.minecraft.world.InteractionResult.PASS; // not yours: the Camera Hacking Tool's business
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
            if (sp.isShiftKeyDown()) {
                net.minecraft.world.item.ItemStack item = new net.minecraft.world.item.ItemStack(org.academycraft.academycraft.item.ModItems.PERSONAL_CAMERA.get());
                if (!sp.getInventory().add(item)) {
                    spawnAtLocation(item);
                }
                sp.getData(org.academycraft.academycraft.ability.ModAttachments.CAMERA_LINK_DATA).unlink(getUUID());
                discard();
            } else {
                org.academycraft.academycraft.contract.CameraService.link(sp, this, false);
            }
        }
        return net.minecraft.world.InteractionResult.sidedSuccess(level().isClientSide);
    }

    public SecurityCameraEntity(EntityType<? extends SecurityCameraEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        this.xpReward = 3;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 6.0)
                .add(Attributes.MOVEMENT_SPEED, 0.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(ATTACH_FACE, Direction.NORTH);
        builder.define(WIPED, false);
    }

    public Direction getAttachFace() {
        return entityData.get(ATTACH_FACE);
    }

    /** Mount on the wall at {@code toWall} (horizontal): faces the opposite way. */
    public void mount(Direction toWall) {
        if (toWall.getAxis().isHorizontal()) {
            entityData.set(ATTACH_FACE, toWall);
        }
        float yaw = baseYaw();
        setYRot(yaw);
        yBodyRot = yBodyRotO = yHeadRot = yHeadRotO = yaw;
    }

    private float baseYaw() {
        return getAttachFace().getOpposite().toYRot();
    }

    /** Spawn eggs / unmounted spawns: stick to the first solid horizontal neighbour. */
    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType spawnType,
                                        SpawnGroupData data) {
        BlockPos cell = BlockPos.containing(getX(), getY(), getZ());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(cell.relative(d)).isFaceSturdy(level, cell.relative(d), d.getOpposite())) {
                mount(d);
                break;
            }
        }
        return super.finalizeSpawn(level, difficulty, spawnType, data);
    }

    @Override
    protected void registerGoals() {
        // No AI: it only watches.
    }

    /**
     * Sweep offset (degrees, relative to the body) -- a pure function of WORLD time, so server (witness cone)
     * and client (rendering, with partial ticks) agree exactly and nothing has to be synced per tick. A full
     * left-right-left cycle takes ~16 s.
     */
    public float getSweepOffset(float partialTick) {
        if (isWiped()) {
            return 0f;
        }
        double t = level().getGameTime() + partialTick;
        return (float) Math.sin(t * 0.02) * SWEEP_DEG;
    }

    public float getCameraPitch() {
        return isWiped() ? 60f : PITCH;
    }

    public boolean isWiped() {
        return entityData.get(WIPED);
    }

    @Override
    public void tick() {
        super.tick();
        // Mounted: fixed in place. Torn off its wall (e.g. Magnetic Manipulation): falls like any object.
        BlockPos host = BlockPos.containing(getX(), getY(), getZ()).relative(getAttachFace());
        boolean mounted = level().getBlockState(host).isFaceSturdy(level(), host, getAttachFace().getOpposite());
        setNoGravity(mounted);
        if (mounted) {
            setDeltaMovement(Vec3.ZERO);
        }
        float base = baseYaw();
        setYRot(base);
        yBodyRot = yBodyRotO = base;
        if (!level().isClientSide) {
            boolean wiped = hasEffect(ModMobEffects.DATA_WIPED);
            if (wiped != isWiped()) {
                entityData.set(WIPED, wiped);
            }
        }
        // Head rotation only matters server-side (witness cone); the model animates the camera from
        // getSweepOffset itself, so client-side head lerping can't make it jitter.
        yHeadRot = yHeadRotO = base + getSweepOffset(0f);
        setXRot(getCameraPitch());
    }

    /** Is {@code actor} inside this camera's view right now? */
    public boolean canSee(LivingEntity actor) {
        if (!isAlive() || isWiped() || hasEffect(ModMobEffects.DATA_WIPED)
                || distanceToSqr(actor) > CityTuning.CAMERA_RANGE * CityTuning.CAMERA_RANGE) {
            return false;
        }
        Vec3 to = actor.getEyePosition().subtract(getEyePosition());
        double horiz = Math.sqrt(to.x * to.x + to.z * to.z);
        if (horiz > 0.5) {
            float yawTo = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90f;
            if (Math.abs(Mth.wrapDegrees(yawTo - (baseYaw() + getSweepOffset(0f)))) > CONE_HALF_DEG) {
                return false;
            }
        }
        return hasLineOfSight(actor);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void push(Entity entity) {
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, net.minecraft.world.damagesource.DamageSource source) {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("AttachFace", (byte) getAttachFace().get3DDataValue());
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        mount(Direction.from3DDataValue(tag.getByte("AttachFace")));
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
    }
}

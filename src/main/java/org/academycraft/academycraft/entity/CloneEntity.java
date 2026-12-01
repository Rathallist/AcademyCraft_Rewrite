package org.academycraft.academycraft.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.clone.CloneRegistry;
import org.academycraft.academycraft.sound.ModSounds;

import javax.annotation.Nullable;
import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/**
 * A Radio Noise clone (user design 2026-11-11): a living copy of its owner (wears their skin), level 1
 * or 2, with a player-shaped inventory (36 main slots + its own armour/offhand equipment slots; the
 * main hand always shows main slot 0). Owners can take control of it with Radio Noise (see
 * {@code ability.clone.PossessionManager}).
 * <p>
 * Behaviour, cycled by the owner right-clicking it with an empty hand (sneak + right-click opens its
 * inventory): {@link Mode#FOLLOW} (follow and defend the owner), {@link Mode#STAY} (hold position,
 * still shoots what comes in range), {@link Mode#GUARD} (defend the spot it was set to guard). It
 * fights with a small arc zap scaled by its level, never targets its owner or the owner's other
 * clones, and ignores damage from them. A clone whose owner hasn't learned Radio Noise isn't "linked":
 * it stays put and doesn't fight.
 * <p>
 * The {@link CloneRegistry} record is the source of truth for what exists; this entity refreshes it
 * while loaded and removes itself if its record was killed while it was unloaded (sacrifice).
 */
public class CloneEntity extends PathfinderMob implements SkinnedHumanoid {

    public enum Mode { FOLLOW, STAY, GUARD }

    public static final int INVENTORY_SIZE = 36;
    private static final double ARC_RANGE = 9;
    private static final double GUN_RANGE = 20;
    private static final double GUARD_RADIUS = 10;
    private static final int REGISTRY_REFRESH_TICKS = 40;
    private static final int ATTACK_WARNING_COOLDOWN = 200;
    private int lastAttackWarning = -ATTACK_WARNING_COOLDOWN;

    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Integer> DATA_LEVEL =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> DATA_MODE =
            SynchedEntityData.defineId(CloneEntity.class, EntityDataSerializers.BYTE);

    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SIZE);
    @Nullable
    private BlockPos guardPos;
    /** The clone's own CP/overload (-1 cp = full). Used as the player's gauges while possessed. */
    private float cloneCp = -1f;
    private float cloneOverload;

    /** Owner has learned Radio Noise -- refreshed whenever the owner is online; persisted for when they're not. */
    private boolean linked = true;
    /** Dying to soak its owner's overload (Radio Noise awakened network) -- the owner was already told. */
    private boolean sacrificed;

    public CloneEntity(EntityType<? extends CloneEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 0f); // Equipment is dropped manually in dropEquipment(), see there.
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 24)
                .add(Attributes.ATTACK_DAMAGE, 2);
    }

    /** Spawns a fresh clone of {@code owner} at {@code pos}. */
    public static CloneEntity create(ServerLevel level, UUID owner, int cloneLevel, Vec3 pos, float yaw) {
        CloneEntity clone = new CloneEntity(ModEntityTypes.CLONE.get(), level);
        clone.setOwner(owner);
        clone.setCloneLevel(cloneLevel);
        clone.moveTo(pos.x, pos.y, pos.z, yaw, 0);
        clone.setYHeadRot(yaw);
        level.addFreshEntity(clone);
        clone.refreshRecord();
        return clone;
    }

    // ---- data ----

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_OWNER, Optional.empty());
        builder.define(DATA_LEVEL, 1);
        builder.define(DATA_MODE, (byte) Mode.FOLLOW.ordinal());
    }

    @Nullable
    public UUID getOwnerId() {
        return entityData.get(DATA_OWNER).orElse(null);
    }

    public void setOwner(UUID owner) {
        entityData.set(DATA_OWNER, Optional.of(owner));
    }

    @Override
    @Nullable
    public UUID getSkinOwner() {
        return getOwnerId();
    }

    public int getCloneLevel() {
        return entityData.get(DATA_LEVEL);
    }

    public void setCloneLevel(int level) {
        entityData.set(DATA_LEVEL, Math.max(1, Math.min(2, level)));
    }

    public Mode getMode() {
        byte m = entityData.get(DATA_MODE);
        return Mode.values()[Math.max(0, Math.min(Mode.values().length - 1, m))];
    }

    public void setMode(Mode mode) {
        entityData.set(DATA_MODE, (byte) mode.ordinal());
        if (mode == Mode.GUARD) {
            guardPos = blockPosition();
        }
        getNavigation().stop();
        if (!level().isClientSide) {
            refreshRecord();
        }
    }

    public float getCloneCp() {
        float max = org.academycraft.academycraft.ability.data.CpData.cloneMaxCp(getCloneLevel());
        return cloneCp < 0 ? max : Math.min(cloneCp, max);
    }

    public float getCloneOverload() {
        return cloneOverload;
    }

    public void setGauges(float cp, float overload) {
        this.cloneCp = cp;
        this.cloneOverload = Math.max(0, overload);
    }

    public SimpleContainer getInventory() {
        return inventory;
    }

    @Nullable
    public Player getOwner() {
        UUID id = getOwnerId();
        return id == null ? null : level().getPlayerByUUID(id);
    }

    public boolean isOwnedBy(Entity entity) {
        return entity != null && entity.getUUID().equals(getOwnerId());
    }

    public boolean isLinked() {
        return linked;
    }

    @Override
    public boolean isAlliedTo(Entity other) {
        if (isOwnedBy(other)) {
            return true;
        }
        if (other instanceof CloneEntity clone && getOwnerId() != null && getOwnerId().equals(clone.getOwnerId())) {
            return true;
        }
        if (other instanceof VacantBodyEntity body && getOwnerId() != null && getOwnerId().equals(body.getSkinOwner())) {
            return true; // The owner's empty body during a possession.
        }
        return super.isAlliedTo(other);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !isAlliedTo(target) && super.canAttack(target);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        Entity attacker = source.getEntity();
        if (attacker != null && isAlliedTo(attacker)) {
            return false; // Friendly fire from the owner (e.g. a stray Railgun) or a sibling clone.
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && isAlive() && !level().isClientSide && tickCount - lastAttackWarning > ATTACK_WARNING_COOLDOWN
                && getOwner() instanceof ServerPlayer owner && linked) {
            lastAttackWarning = tickCount;
            // Chat (like the death message), not the action bar: other skills overwrite the action bar.
            owner.displayClientMessage(Component.translatable("gui.academycraft.clone.attacked", networkLabel(),
                    blockPosition().getX(), blockPosition().getY(), blockPosition().getZ())
                    .withStyle(net.minecraft.ChatFormatting.RED), false);
            owner.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, 0.7f, 0.6f);
        }
        return hurt;
    }

    // ---- lifecycle ----

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            return;
        }
        // Own gauges recover while it's on its own.
        float maxCp = org.academycraft.academycraft.ability.data.CpData.cloneMaxCp(getCloneLevel());
        if (cloneCp >= 0 && cloneCp < maxCp) {
            cloneCp = Math.min(maxCp, cloneCp + 0.0004f * maxCp);
        }
        if (cloneOverload > 0) {
            cloneOverload = Math.max(0, cloneOverload - 0.004f * org.academycraft.academycraft.ability.data.CpData.cloneMaxOverload(getCloneLevel()));
        }
        // Main hand shows main slot 0 (same stack instance; drop chances are 0, so no duplication).
        if (getMainHandItem() != inventory.getItem(0)) {
            setItemSlot(EquipmentSlot.MAINHAND, inventory.getItem(0));
        }
        if (tickCount % REGISTRY_REFRESH_TICKS == 0) {
            UUID owner = getOwnerId();
            if (owner != null && level() instanceof ServerLevel serverLevel) {
                CloneRegistry.CloneRecord record = CloneRegistry.get(serverLevel.getServer()).find(owner, getUUID());
                if (record != null && record.dead) {
                    sacrifice(); // Sacrificed while unloaded -- finish dying now (drops its gear here).
                    return;
                }
                if (record != null) {
                    applyName(record.name); // Renamed in the network screen while unloaded.
                }
            }
            refreshRecord();
            Player ownerPlayer = getOwner();
            if (ownerPlayer != null) {
                linked = ownerPlayer.getData(ModAttachments.ABILITY_DATA).isSkillLearned(RADIO_NOISE_ID);
            }
        }
    }

    public static final net.minecraft.resources.ResourceLocation RADIO_NOISE_ID =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(org.academycraft.academycraft.Academycraft.MODID, "radio_noise");

    public void refreshRecord() {
        UUID owner = getOwnerId();
        if (owner != null && level() instanceof ServerLevel serverLevel) {
            CloneRegistry.get(serverLevel.getServer()).update(owner, getUUID(), getCloneLevel(),
                    serverLevel.dimension(), blockPosition(), getHealth(), getMaxHealth(), getMode().ordinal());
        }
    }

    /** Shows the network-screen name on the clone's name tag ("" removes it). */
    public void applyName(String name) {
        Component wanted = name == null || name.isEmpty() ? null : Component.literal(name);
        if (!java.util.Objects.equals(wanted, getCustomName())) {
            setCustomName(wanted);
        }
    }

    private Component networkLabel() {
        Component name = getCustomName();
        return org.academycraft.academycraft.ability.clone.CloneNetwork.label(name == null ? null : name.getString());
    }

    /** Absorbed its owner's overload: dies on the spot with a burst of sparks, dropping its gear. */
    public void sacrifice() {
        if (sacrificed || !isAlive()) {
            return;
        }
        sacrificed = true;
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                    getX(), getY() + getBbHeight() / 2, getZ(), 40, 0.3, 0.6, 0.3, 0.4);
            serverLevel.playSound(null, getX(), getY(), getZ(), net.minecraft.sounds.SoundEvents.BEACON_DEACTIVATE,
                    net.minecraft.sounds.SoundSource.NEUTRAL, 1f, 1.4f);
        }
        kill();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        UUID owner = getOwnerId();
        if (!level().isClientSide && owner != null && level() instanceof ServerLevel serverLevel) {
            CloneRegistry.get(serverLevel.getServer()).remove(owner, getUUID());
            if (!sacrificed && getOwner() instanceof ServerPlayer ownerPlayer) {
                ownerPlayer.displayClientMessage(Component.translatable("gui.academycraft.clone.died", networkLabel(),
                        blockPosition().getX(), blockPosition().getY(), blockPosition().getZ()), false);
            }
        }
    }

    @Override
    protected void dropEquipment() {
        // Inventory + worn equipment, exactly once (main hand is main slot 0, so skip it).
        setItemSlot(EquipmentSlot.MAINHAND, net.minecraft.world.item.ItemStack.EMPTY);
        Containers.dropContents(level(), this, inventory);
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.OFFHAND}) {
            spawnAtLocation(getItemBySlot(slot));
            setItemSlot(slot, net.minecraft.world.item.ItemStack.EMPTY);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---- interaction ----

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).isEmpty() || !isOwnedBy(player)) {
            return super.mobInteract(player, hand);
        }
        if (!level().isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (player.isShiftKeyDown()) {
                serverPlayer.openMenu(new SimpleMenuProvider(
                        (id, playerInventory, p) -> new ChestMenu(net.minecraft.world.inventory.MenuType.GENERIC_9x4, id, playerInventory, inventory, 4),
                        Component.translatable("gui.academycraft.clone.inventory")));
            } else {
                Mode next = Mode.values()[(getMode().ordinal() + 1) % Mode.values().length];
                setMode(next);
                serverPlayer.displayClientMessage(Component.translatable("gui.academycraft.clone.mode." + next.name().toLowerCase()), true);
            }
        }
        return InteractionResult.sidedSuccess(level().isClientSide);
    }

    // ---- AI ----

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new ArcAttackGoal());
        goalSelector.addGoal(2, new FollowOwnerGoal());
        goalSelector.addGoal(3, new ReturnToGuardGoal());
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8f));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));

        targetSelector.addGoal(1, new DefendOwnerGoal());
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
                e -> e instanceof Enemy && canFight()));
    }

    private boolean canFight() {
        return linked;
    }

    private boolean withinGuardArea(Entity e) {
        return getMode() != Mode.GUARD || guardPos == null || e.blockPosition().closerThan(guardPos, GUARD_RADIUS + 6);
    }

    /** Zaps the current target with a small arc (Arc Generation-like), moving into range unless staying. */
    private final class ArcAttackGoal extends Goal {
        private int cooldown;

        ArcAttackGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return canFight() && target != null && target.isAlive() && withinGuardArea(target);
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) {
                return;
            }
            getLookControl().setLookAt(target, 30f, 30f);
            double dist = distanceTo(target);
            boolean canSee = getSensing().hasLineOfSight(target);
            double keep = getMainHandItem().getItem() instanceof org.academycraft.academycraft.weapon.GunItem ? GUN_RANGE * 0.6 : ARC_RANGE * 0.8;
            if ((dist > keep || !canSee) && getMode() != Mode.STAY) {
                getNavigation().moveTo(target, 1.15);
            } else {
                getNavigation().stop();
            }
            // Phase 6: a clone holding a gun shoots it (unlimited ammo, half the player's fire rate) from further away.
            if (getMainHandItem().getItem() instanceof org.academycraft.academycraft.weapon.GunItem gun) {
                if (--cooldown <= 0 && dist <= GUN_RANGE && canSee) {
                    cooldown = Math.max(6, gun.type().cooldown * 2);
                    org.academycraft.academycraft.weapon.GunItem.fireAt(CloneEntity.this, target);
                }
                return;
            }
            if (--cooldown <= 0 && dist <= ARC_RANGE && canSee) {
                int lvl = getCloneLevel();
                cooldown = lvl >= 2 ? 20 : 30;
                Vec3 eye = getEyePosition();
                Vec3 aim = target.position().add(0, target.getBbHeight() * 0.5, 0);
                Vec3 dir = aim.subtract(eye).normalize();
                level().addFreshEntity(ArcEffectEntity.spawn(level(), eye, dir, (float) eye.distanceTo(aim)));
                // The clone is the attacker, so mobs retaliate against it, not the owner.
                target.hurt(org.academycraft.academycraft.ability.ModDamageTypes.electric(CloneEntity.this), lvl >= 2 ? 6f : 4f);
                level().playSound(null, getX(), getY(), getZ(), ModSounds.EM_ARC_WEAK.get(), SoundSource.NEUTRAL, 0.6f, 1.1f);
            }
        }
    }

    private final class FollowOwnerGoal extends Goal {
        FollowOwnerGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            Player owner = getOwner();
            return getMode() == Mode.FOLLOW && canFight() && owner != null && !owner.isSpectator()
                    && distanceToSqr(owner) > 16;
        }

        @Override
        public boolean canContinueToUse() {
            Player owner = getOwner();
            return getMode() == Mode.FOLLOW && owner != null && distanceToSqr(owner) > 6 && !getNavigation().isDone();
        }

        @Override
        public void start() {
            Player owner = getOwner();
            if (owner == null) {
                return;
            }
            if (distanceToSqr(owner) > 24 * 24) {
                moveTo(owner.getX(), owner.getY(), owner.getZ(), getYRot(), getXRot());
                getNavigation().stop();
            } else {
                getNavigation().moveTo(owner, 1.2);
            }
        }

        @Override
        public void stop() {
            getNavigation().stop();
        }
    }

    private final class ReturnToGuardGoal extends Goal {
        ReturnToGuardGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return getMode() == Mode.GUARD && guardPos != null && getTarget() == null
                    && !blockPosition().closerThan(guardPos, 3);
        }

        @Override
        public void start() {
            getNavigation().moveTo(guardPos.getX() + 0.5, guardPos.getY(), guardPos.getZ() + 0.5, 1.0);
        }
    }

    /** Targets whatever last hurt the owner or the owner last attacked (vanilla tamed-wolf behaviour). */
    private final class DefendOwnerGoal extends TargetGoal {
        private int lastSeenTimestamp;

        DefendOwnerGoal() {
            super(CloneEntity.this, false);
            setFlags(EnumSet.of(Flag.TARGET));
        }

        @Override
        public boolean canUse() {
            Player owner = getOwner();
            if (owner == null || !canFight() || getMode() == Mode.STAY) {
                return false;
            }
            LivingEntity attacker = owner.getLastHurtByMob();
            if (attacker != null && owner.getLastHurtByMobTimestamp() != lastSeenTimestamp && !isAlliedTo(attacker)
                    && canAttack(attacker, TargetingConditions.DEFAULT)) {
                lastSeenTimestamp = owner.getLastHurtByMobTimestamp();
                mob.setTarget(attacker);
                return true;
            }
            LivingEntity victim = owner.getLastHurtMob();
            if (victim != null && victim.isAlive() && owner.getLastHurtMobTimestamp() != lastSeenTimestamp
                    && !isAlliedTo(victim) && !(victim instanceof Player) && canAttack(victim, TargetingConditions.DEFAULT)) {
                lastSeenTimestamp = owner.getLastHurtMobTimestamp();
                mob.setTarget(victim);
                return true;
            }
            return false;
        }
    }

    // ---- persistence ----

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        UUID owner = getOwnerId();
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putInt("CloneLevel", getCloneLevel());
        tag.putByte("Mode", (byte) getMode().ordinal());
        tag.putBoolean("Linked", linked);
        tag.putFloat("CloneCp", cloneCp);
        tag.putFloat("CloneOverload", cloneOverload);
        if (guardPos != null) {
            tag.putIntArray("GuardPos", new int[]{guardPos.getX(), guardPos.getY(), guardPos.getZ()});
        }
        tag.put("CloneInventory", inventory.createTag(registryAccess()));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Owner")) {
            setOwner(tag.getUUID("Owner"));
        }
        setCloneLevel(tag.getInt("CloneLevel"));
        entityData.set(DATA_MODE, tag.getByte("Mode"));
        linked = !tag.contains("Linked") || tag.getBoolean("Linked");
        cloneCp = tag.contains("CloneCp") ? tag.getFloat("CloneCp") : -1f;
        cloneOverload = tag.getFloat("CloneOverload");
        int[] g = tag.getIntArray("GuardPos");
        guardPos = g.length == 3 ? new BlockPos(g[0], g[1], g[2]) : null;
        inventory.fromTag(tag.getList("CloneInventory", net.minecraft.nbt.Tag.TAG_COMPOUND), registryAccess());
    }
}

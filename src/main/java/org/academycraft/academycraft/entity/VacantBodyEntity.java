package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.ability.clone.PossessionManager;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * The owner's real body, left standing still while they control a clone through Radio Noise. Purely
 * a stand-in: the real inventory/health/position live in the player's persisted possession stash
 * (see {@code ability.clone.PossessionManager}), never here -- this entity is {@code noSave}, wears
 * only cosmetic copies of the owner's armour, and drops nothing.
 * <p>
 * Any damage to it ends the possession and is dealt to the real player, back in this spot. If the
 * owner isn't possessing through it any more (crash/relog), it removes itself.
 */
public final class VacantBodyEntity extends Mob implements SkinnedHumanoid {

    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(VacantBodyEntity.class, EntityDataSerializers.OPTIONAL_UUID);

    private static final double AGGRO_RADIUS = 12;

    public VacantBodyEntity(EntityType<? extends VacantBodyEntity> type, Level level) {
        super(type, level);
        setNoAi(true);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            setDropChance(slot, 0f);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20);
    }

    public static VacantBodyEntity spawn(ServerPlayer owner) {
        VacantBodyEntity body = new VacantBodyEntity(ModEntityTypes.VACANT_BODY.get(), owner.level());
        body.entityData.set(DATA_OWNER, Optional.of(owner.getUUID()));
        body.moveTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot());
        body.setYHeadRot(owner.getYHeadRot());
        body.yBodyRot = owner.yBodyRot;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            body.setItemSlot(slot, owner.getItemBySlot(slot).copy()); // Looks only.
        }
        owner.level().addFreshEntity(body);
        return body;
    }

    @Override
    @Nullable
    public UUID getSkinOwner() {
        return entityData.get(DATA_OWNER).orElse(null);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_OWNER, Optional.empty());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source)) {
            return false;
        }
        UUID ownerId = getSkinOwner();
        ServerPlayer owner = ownerId == null ? null : ((ServerLevel) level()).getServer().getPlayerList().getPlayer(ownerId);
        if (owner == null || !PossessionManager.isPossessingThrough(owner, getUUID())) {
            discard();
            return false;
        }
        PossessionManager.end(owner, PossessionManager.EndReason.BODY_HURT);
        return owner.hurt(source, amount);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount % 20 == 0) {
            UUID ownerId = getSkinOwner();
            ServerPlayer owner = ownerId == null ? null : ((ServerLevel) level()).getServer().getPlayerList().getPlayer(ownerId);
            if (owner == null || !PossessionManager.isPossessingThrough(owner, getUUID())) {
                discard(); // Orphaned (owner relogged/ended elsewhere).
                return;
            }
            // Still and vulnerable: idle hostiles nearby go for the empty body.
            for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(AGGRO_RADIUS),
                    m -> m instanceof net.minecraft.world.entity.monster.Enemy && m.getTarget() == null && m.isAlive())) {
                mob.setTarget(this);
            }
        }
    }

    @Override
    protected void dropEquipment() {
        // Cosmetic copies only -- never drop.
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
    }
}

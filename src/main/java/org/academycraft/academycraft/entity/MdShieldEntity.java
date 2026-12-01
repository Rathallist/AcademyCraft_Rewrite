package org.academycraft.academycraft.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * Light Shield's visual -- port of the original's {@code EntityMdShield}: a spinning disc of electrons held one block in
 * front of the caster's chest, facing where they look. Server spawned for the duration of the shield (the skill
 * {@link #discard}s it), never saved. Client side it also starts the original {@code md.shield_loop} hum, bound to
 * this entity's life (see {@code client.MeltdownerClient}). Rendered by {@code client.renderer.MdShieldRenderer}.
 */
public final class MdShieldEntity extends Entity {

    public static final float SIZE = 1.8f;
    private static final int MAX_LIFE = 20 * 30;

    private static final EntityDataAccessor<Integer> DATA_OWNER =
            SynchedEntityData.defineId(MdShieldEntity.class, EntityDataSerializers.INT);

    private boolean soundStarted;

    public MdShieldEntity(EntityType<? extends MdShieldEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public static MdShieldEntity spawn(Player owner) {
        MdShieldEntity shield = new MdShieldEntity(ModEntityTypes.MD_SHIELD.get(), owner.level());
        shield.entityData.set(DATA_OWNER, owner.getId());
        shield.follow(owner);
        owner.level().addFreshEntity(shield);
        return shield;
    }

    @Nullable
    public Entity getOwner() {
        int id = entityData.get(DATA_OWNER);
        return id < 0 ? null : level().getEntity(id);
    }

    /** Disc centre for an owner position / look (the original: pos + look x1, +1.1 up). */
    public static Vec3 centre(Vec3 ownerPos, Vec3 look) {
        return ownerPos.add(look).add(0, 1.1, 0);
    }

    private void follow(Entity owner) {
        setPos(centre(owner.position(), owner.getLookAngle()));
        setYRot(owner.getYHeadRot());
        setXRot(owner.getXRot());
    }

    @Override
    public void tick() {
        super.tick();
        Entity owner = getOwner();
        if (owner != null) {
            follow(owner);
        }
        if (level().isClientSide) {
            if (!soundStarted && owner != null) {
                soundStarted = true;
                org.academycraft.academycraft.client.MeltdownerClient.onShieldAppear(this, owner);
            }
            return;
        }
        if (owner == null || !owner.isAlive() || tickCount > MAX_LIFE) {
            discard();
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 64 * 64;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, -1);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

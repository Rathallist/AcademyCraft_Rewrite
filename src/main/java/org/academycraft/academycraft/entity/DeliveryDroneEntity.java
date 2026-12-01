package org.academycraft.academycraft.entity;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.academycraft.academycraft.contract.ShopData;
import org.academycraft.academycraft.contract.ShopService;

/**
 * Shop app delivery drone (Phase 5b): flies in from a distance to its customer, hands the order over through
 * {@link ShopService#deliver} (the order itself lives in the player's ShopData, so a drone that never arrives just
 * gets re-dispatched), then climbs away and vanishes. Pure presentation: no physics, can't be hurt, never saved,
 * not a robot (Data Wipe / Magnetic Manipulation ignore it).
 */
public class DeliveryDroneEntity extends Entity {

    private static final EntityDataAccessor<ItemStack> CARGO = SynchedEntityData.defineId(DeliveryDroneEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final double SPEED = 0.7, LEAVE_SPEED = 0.5;
    private static final int LIFETIME = 1200, LEAVE_TICKS = 80;

    @Nullable
    private UUID owner;
    private long orderId;
    private int leaving = -1;

    public DeliveryDroneEntity(EntityType<? extends DeliveryDroneEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** Sends a drone with {@code order} toward {@code player}. */
    public static boolean dispatch(ServerPlayer player, ShopData.Order order) {
        Level level = player.level();
        DeliveryDroneEntity d = new DeliveryDroneEntity(ModEntityTypes.DELIVERY_DRONE.get(), level);
        double a = player.getRandom().nextDouble() * Math.PI * 2;
        double y = Math.min(player.getY() + 18, level.getMaxBuildHeight() - 4);
        d.setPos(player.getX() + Math.cos(a) * 36, y, player.getZ() + Math.sin(a) * 36);
        d.owner = player.getUUID();
        d.orderId = order.id();
        d.entityData.set(CARGO, order.stack().copy());
        return level.addFreshEntity(d);
    }

    public ItemStack cargo() {
        return entityData.get(CARGO);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CARGO, ItemStack.EMPTY);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            serverTick();
        }
        setPos(position().add(getDeltaMovement()));
    }

    private void serverTick() {
        if (tickCount > LIFETIME) {
            discard();
            return;
        }
        if (leaving >= 0) {
            if (++leaving > LEAVE_TICKS) {
                discard();
            }
            return;
        }
        Player p = owner == null ? null : level().getPlayerByUUID(owner);
        if (!(p instanceof ServerPlayer player) || !player.isAlive()) {
            leave();
            return;
        }
        Vec3 target = player.position().add(0, 2.6, 0);
        Vec3 to = target.subtract(position());
        double dist = to.length();
        if (dist < 1.2) {
            ShopService.deliver(player, orderId, position());
            entityData.set(CARGO, ItemStack.EMPTY);
            leave();
            return;
        }
        Vec3 v = to.scale(Math.min(SPEED, dist) / dist);
        setDeltaMovement(v);
        hasImpulse = true;
        setYRot((float) (Math.atan2(-v.x, v.z) * 180 / Math.PI));
    }

    private void leave() {
        leaving = 0;
        Vec3 h = getDeltaMovement().multiply(1, 0, 1);
        Vec3 dir = h.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : h.normalize();
        setDeltaMovement(dir.scale(LEAVE_SPEED).add(0, 0.35, 0));
        hasImpulse = true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

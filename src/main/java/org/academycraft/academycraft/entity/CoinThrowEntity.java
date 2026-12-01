package org.academycraft.academycraft.entity;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.academycraft.academycraft.Config;
import org.academycraft.academycraft.item.ModItems;

import javax.annotation.Nullable;
import java.util.Optional;
import java.util.UUID;

/**
 * Mirrors {@code cn.academy.entity.EntityCoinThrowing} — a purely cosmetic coin toss: flies up
 * above the owner, follows their X/Z as they walk, falls back under gravity, then either returns
 * the Coin to their inventory (or drops it if the inventory's full) and despawns. The original
 * spawned two totally independent, unsynced copies of this entity (one on each logical side,
 * "not syncing for render effect purpose") since 1.12's networking made a real synced throwaway
 * entity awkward; this port instead uses one ordinary server-authoritative {@link Entity} with
 * standard automatic client-side position interpolation -- simpler and more robust than
 * replicating that dual-spawn hack. The one thing the original's two independent copies bought
 * that a single server-owned entity doesn't get for free is a place to show the "heads or tails"
 * chat message specifically to the throwing player's own client, gated on their own local
 * {@link Config#headsOrTails()} preference (a per-client config value the server can't read for a
 * remote player) -- ported instead via a synced result flag consumed in {@link #onClientRemoval()},
 * which fires only client-side when this entity's removal is received (see
 * {@code ClientLevel#tick} -> {@code entity.onClientRemoval()}).
 */
public class CoinThrowEntity extends Entity {

    private static final EntityDataAccessor<Optional<UUID>> DATA_OWNER =
            SynchedEntityData.defineId(CoinThrowEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    // Tri-state toss result: RESULT_NONE (default -- never landed, e.g. consumed mid-air as Railgun
    // ammo), RESULT_HEADS, RESULT_TAILS. Was a boolean, which made a coin removed without landing
    // read as "tails" on the client.
    private static final EntityDataAccessor<Byte> DATA_RESULT =
            SynchedEntityData.defineId(CoinThrowEntity.class, EntityDataSerializers.BYTE);
    private static final byte RESULT_NONE = 0, RESULT_HEADS = 1, RESULT_TAILS = 2;

    // EntityCoinThrowing's own constants: INITVEL (initial upward speed), Rigidbody.gravity
    // (downward acceleration/tick), MAXLIFE (ticks before forcing a landing even mid-air).
    private static final double INITIAL_VELOCITY = 0.92;
    private static final double GRAVITY = 0.06;
    private static final int MAX_LIFE = 120;

    // Server-only direct reference (this entity never outlives the owner's session by more than a
    // few seconds, so a plain field is fine -- no need for the UUID-resolution machinery
    // Projectile#getOwner uses for entities that might reload from disk with a stale owner).
    @Nullable
    private Player owner;
    private boolean landed;
    // For getProgress() -- EntityCoinThrowing's own initHt/maxHt bookkeeping.
    private double initY;
    private double maxY;

    public CoinThrowEntity(EntityType<? extends CoinThrowEntity> type, Level level) {
        super(type, level);
    }

    public static CoinThrowEntity throwFrom(Level level, Player player) {
        CoinThrowEntity entity = new CoinThrowEntity(ModEntityTypes.COIN_THROW.get(), level);
        entity.owner = player;
        entity.setPos(player.getX(), player.getY(), player.getZ());
        entity.initY = player.getY();
        entity.maxY = player.getY();
        entity.setDeltaMovement(0, player.getDeltaMovement().y + INITIAL_VELOCITY, 0);
        entity.entityData.set(DATA_OWNER, Optional.of(player.getUUID()));
        return entity;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_OWNER, Optional.empty());
        builder.define(DATA_RESULT, RESULT_NONE);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            return;
        }
        // Landed last tick -- discard *now*, one tick after the DATA_RESULT/DATA_OWNER sync below,
        // rather than in the same tick that set it. The per-tick entity tracker flushes dirty
        // synced data and processes removals as two separate passes over the tracked-entity list;
        // discarding immediately after entityData.set() marked this entity removed before that
        // tick's data-sync pass ran, so the client's OPTIONAL_UUID/BOOLEAN fields never left their
        // defineSynchedData() defaults (Optional.empty()/false) -- which is exactly "always tails,
        // never heads" (false = tails), regardless of what random.nextBoolean() actually rolled.
        if (landed) {
            discard();
            return;
        }
        if (owner == null || !owner.isAlive()) {
            discard();
            return;
        }

        setDeltaMovement(getDeltaMovement().subtract(0, GRAVITY, 0));
        double newY = getY() + getDeltaMovement().y;
        setPos(owner.getX(), newY, owner.getZ());
        maxY = Math.max(maxY, newY);

        // Matches KeepPosition.onUpdate's own landing check: falling back below the owner's own
        // feet, or a hard ticksExisted cap so it can't hang in the air forever (e.g. owner fell
        // into a hole deeper than the toss).
        boolean fellPastOwner = newY < owner.getY() && getDeltaMovement().y < 0;
        if (fellPastOwner || tickCount > MAX_LIFE) {
            landed = true;
            boolean heads = random.nextBoolean();
            entityData.set(DATA_RESULT, heads ? RESULT_HEADS : RESULT_TAILS);
            if (!owner.getAbilities().instabuild) {
                ItemStack coin = new ItemStack(ModItems.COIN.get());
                if (!owner.getInventory().add(coin)) {
                    owner.drop(coin, false);
                }
            }
        }
    }

    /**
     * Toss progress, 0 at launch, 0.5 at the apex, 1 when back at the starting height -- the original's
     * {@code EntityCoinThrowing.getProgress()}. Server-side only (the heights aren't synced).
     */
    public double getProgress() {
        double vy = getDeltaMovement().y;
        if (vy > 0) {
            return Math.max(0, (INITIAL_VELOCITY - vy) / INITIAL_VELOCITY * 0.5);
        }
        double span = maxY - initY;
        return span <= 1.0E-3 ? 1.0 : Math.min(1.0, 0.5 + (maxY - getY()) / span * 0.5);
    }

    /** Server: is this coin still airborne and owned by {@code player}? */
    public boolean isInFlightFor(Player player) {
        return !landed && !isRemoved() && owner == player;
    }

    /** Server: Railgun caught this coin mid-air -- remove it without the landing refund or a heads/tails message. */
    public void consumeAsAmmo() {
        landed = true;
        discard();
    }

    // Client-only (see class doc) -- safe to reference Minecraft here specifically because this
    // method is never invoked on a dedicated server (ClientLevel is the only caller), unlike a
    // payload-handler lambda captured at common-code registration time, which forces eager
    // resolution regardless of whether it's ever invoked.
    @Override
    public void onClientRemoval() {
        if (!Config.headsOrTails()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Optional<UUID> ownerId = entityData.get(DATA_OWNER);
        byte result = entityData.get(DATA_RESULT);
        if (result != RESULT_NONE && mc.player != null && ownerId.isPresent() && ownerId.get().equals(mc.player.getUUID())) {
            boolean heads = result == RESULT_HEADS;
            mc.player.displayClientMessage(Component.translatable(
                    heads ? "message.academycraft.coin_heads" : "message.academycraft.coin_tails"), false);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}

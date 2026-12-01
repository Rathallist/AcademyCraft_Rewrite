package org.academycraft.academycraft.ability.clone;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.CloneEntity;
import org.academycraft.academycraft.entity.VacantBodyEntity;
import org.academycraft.academycraft.sound.ModSounds;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.UUID;

/**
 * Radio Noise possession by <b>body swap</b>: the player stays the controlled entity (so movement,
 * inventory, skills and the camera all just work) but is moved into the clone's place with the
 * clone's inventory and health, capped to the clone's level; a {@link VacantBodyEntity} stands in
 * where they were. The real state goes to the persisted {@link PossessionData} stash, and every exit
 * path swaps back from it:
 * <ul>
 *   <li>pressing Radio Noise again ({@link EndReason#VOLUNTARY}) -- the clone reappears where you are,
 *   carrying whatever you now hold, at your current health;</li>
 *   <li>dying as the clone ({@link EndReason#CLONE_DIED}) -- the death is cancelled for the player, the
 *   clone dies instead and drops its inventory there;</li>
 *   <li>the vacant body being hurt ({@link EndReason#BODY_HURT}) -- you snap back and take the hit;</li>
 *   <li>changing dimension, logging out (the logout event fires before the player is saved), or
 *   logging in with a leftover stash after a crash.</li>
 * </ul>
 * The body's chunk is kept loaded with a non-persistent ticket so it stays hittable.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class PossessionManager {

    public enum EndReason { VOLUNTARY, CLONE_DIED, BODY_HURT, DIMENSION, LOGOUT, LOGIN_RECOVERY }

    private static final TicketType<ChunkPos> BODY_TICKET =
            TicketType.create(Academycraft.MODID + "_vacant_body", Comparator.comparingLong(ChunkPos::toLong));

    /** Re-entrancy guard: the swap-back teleport can itself fire a dimension-change event. */
    private static boolean ending;

    private PossessionManager() {
    }

    public static boolean isPossessing(ServerPlayer player) {
        return player.getData(ModAttachments.POSSESSION_DATA).isActive();
    }

    public static boolean isPossessingThrough(ServerPlayer player, UUID bodyId) {
        CompoundTag stash = player.getData(ModAttachments.POSSESSION_DATA).getStash();
        return stash != null && stash.hasUUID("Body") && stash.getUUID("Body").equals(bodyId);
    }

    /** The level skills and CP pools should use: the clone's while possessing, else the real one. */
    public static int effectiveLevel(ServerPlayer player, int realLevel) {
        CompoundTag stash = player.getData(ModAttachments.POSSESSION_DATA).getStash();
        return stash == null ? realLevel : Math.min(realLevel, stash.getInt("CloneLevel"));
    }

    /** Swap into {@code clone}. Caller has validated ownership/range/cost. */
    public static boolean begin(ServerPlayer player, CloneEntity clone) {
        if (isPossessing(player) || clone.level() != player.level() || !clone.isAlive()) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        stopRunningEffects(player);

        CompoundTag stash = new CompoundTag();
        stash.put("Inventory", player.getInventory().save(new ListTag()));
        stash.putInt("Selected", player.getInventory().selected);
        stash.putString("Dim", level.dimension().location().toString());
        stash.putDouble("X", player.getX());
        stash.putDouble("Y", player.getY());
        stash.putDouble("Z", player.getZ());
        stash.putFloat("Yaw", player.getYRot());
        stash.putFloat("Pitch", player.getXRot());
        stash.putFloat("Health", player.getHealth());
        stash.putInt("Food", player.getFoodData().getFoodLevel());
        stash.putFloat("Saturation", player.getFoodData().getSaturationLevel());
        CpData cp = player.getData(ModAttachments.CP_DATA);
        stash.putFloat("Cp", cp.getCp());
        stash.putFloat("MaxCp", cp.getBaseMaxCp());
        stash.putFloat("Overload", cp.getOverload());
        stash.putFloat("MaxOverload", cp.getBaseMaxOverload());
        stash.putBoolean("OverloadFine", !cp.isOverloaded());
        stash.putInt("CloneLevel", clone.getCloneLevel());
        CompoundTag cloneTag = new CompoundTag();
        clone.save(cloneTag);
        stash.put("Clone", cloneTag);

        VacantBodyEntity body = VacantBodyEntity.spawn(player);
        stash.putUUID("Body", body.getUUID());
        ChunkPos bodyChunk = new ChunkPos(body.blockPosition());
        level.getChunkSource().addRegionTicket(BODY_TICKET, bodyChunk, 2, bodyChunk);
        player.getData(ModAttachments.POSSESSION_DATA).setStash(stash);

        // Become the clone: its inventory, health and place.
        Inventory inv = player.getInventory();
        inv.clearContent();
        for (int i = 0; i < CloneEntity.INVENTORY_SIZE; i++) {
            inv.items.set(i, clone.getInventory().getItem(i).copy());
        }
        inv.armor.set(0, clone.getItemBySlot(EquipmentSlot.FEET).copy());
        inv.armor.set(1, clone.getItemBySlot(EquipmentSlot.LEGS).copy());
        inv.armor.set(2, clone.getItemBySlot(EquipmentSlot.CHEST).copy());
        inv.armor.set(3, clone.getItemBySlot(EquipmentSlot.HEAD).copy());
        inv.offhand.set(0, clone.getItemBySlot(EquipmentSlot.OFFHAND).copy());
        CloneRegistry.get(level.getServer()).setPossessed(player.getUUID(), clone.getUUID(), true);
        double cx = clone.getX(), cy = clone.getY(), cz = clone.getZ();
        float cyaw = clone.getYRot();
        float health = clone.getHealth();
        clone.discard();
        player.teleportTo(level, cx, cy, cz, cyaw, 0f);
        player.resetFallDistance();
        player.clearFire();
        player.setHealth(Math.min(player.getMaxHealth(), Math.max(1f, health)));
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5f);
        // The clone's own, weaker gauges (CpData.tick keeps these maxes while possessing -- no refill).
        int cloneLevel = clone.getCloneLevel();
        float cloneMaxOverload = CpData.cloneMaxOverload(cloneLevel);
        cp.restoreSnapshot(player, CpData.cloneMaxCp(cloneLevel), clone.getCloneCp(), cloneMaxOverload,
                clone.getCloneOverload(), clone.getCloneOverload() < cloneMaxOverload);
        player.getData(ModAttachments.ABILITY_DATA).setExpFrozen(true);
        player.inventoryMenu.broadcastChanges();
        level.playSound(null, cx, cy, cz, ModSounds.EM_ARC_STRONG.get(), SoundSource.PLAYERS, 0.6f, 1.6f);
        player.displayClientMessage(Component.translatable("gui.academycraft.clone.possess_start", clone.getCloneLevel()), true);
        return true;
    }

    /** Swap back to the real body. Safe to call when not possessing. */
    public static void end(ServerPlayer player, EndReason reason) {
        PossessionData data = player.getData(ModAttachments.POSSESSION_DATA);
        CompoundTag stash = data.getStash();
        if (stash == null || ending) {
            return;
        }
        ending = true;
        try {
            data.clear(); // First, so nothing below re-enters (CP tick, body tick); the ending flag blocks the rest.
            player.getData(ModAttachments.ABILITY_DATA).setExpFrozen(false);
            ServerLevel here = player.serverLevel();
            CloneRegistry registry = CloneRegistry.get(here.getServer());
            CompoundTag cloneTag = stash.getCompound("Clone");
            UUID cloneId = cloneTag.hasUUID("UUID") ? cloneTag.getUUID("UUID") : null;
            Inventory inv = player.getInventory();

            if (reason == EndReason.CLONE_DIED) {
                inv.dropAll(); // The clone's belongings fall where it died.
                if (cloneId != null) {
                    registry.remove(player.getUUID(), cloneId);
                }
            } else {
                // The clone steps back out where you stand, carrying what you hold now.
                Entity e = EntityType.create(cloneTag, here).orElse(null);
                if (e instanceof CloneEntity clone) {
                    clone.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0f);
                    for (int i = 0; i < CloneEntity.INVENTORY_SIZE; i++) {
                        clone.getInventory().setItem(i, inv.items.get(i).copy());
                    }
                    clone.setItemSlot(EquipmentSlot.FEET, inv.armor.get(0).copy());
                    clone.setItemSlot(EquipmentSlot.LEGS, inv.armor.get(1).copy());
                    clone.setItemSlot(EquipmentSlot.CHEST, inv.armor.get(2).copy());
                    clone.setItemSlot(EquipmentSlot.HEAD, inv.armor.get(3).copy());
                    clone.setItemSlot(EquipmentSlot.OFFHAND, inv.offhand.get(0).copy());
                    clone.setHealth(Math.max(1f, Math.min(clone.getMaxHealth(), player.getHealth())));
                    CpData used = player.getData(ModAttachments.CP_DATA);
                    clone.setGauges(used.getCp(), used.getOverload());
                    clone.setMode(CloneEntity.Mode.STAY);
                    here.addFreshEntity(clone);
                    clone.refreshRecord();
                    registry.setPossessed(player.getUUID(), clone.getUUID(), false);
                }
            }

            // Restore the real body.
            inv.clearContent();
            inv.load(stash.getList("Inventory", Tag.TAG_COMPOUND));
            ResourceKey<Level> dimKey = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(stash.getString("Dim")));
            ServerLevel home = here.getServer().getLevel(dimKey);
            if (home == null) {
                home = here.getServer().overworld();
            }
            UUID bodyId = stash.hasUUID("Body") ? stash.getUUID("Body") : null;
            if (bodyId != null && home.getEntity(bodyId) instanceof VacantBodyEntity body) {
                body.discard();
            }
            ChunkPos bodyChunk = new ChunkPos(net.minecraft.core.BlockPos.containing(stash.getDouble("X"), stash.getDouble("Y"), stash.getDouble("Z")));
            home.getChunkSource().removeRegionTicket(BODY_TICKET, bodyChunk, 2, bodyChunk);
            player.teleportTo(home, stash.getDouble("X"), stash.getDouble("Y"), stash.getDouble("Z"),
                    stash.getFloat("Yaw"), stash.getFloat("Pitch"));
            player.resetFallDistance();
            player.clearFire();
            player.setHealth(Math.max(1f, stash.getFloat("Health")));
            player.getFoodData().setFoodLevel(stash.getInt("Food"));
            player.getFoodData().setSaturation(stash.getFloat("Saturation"));
            player.getData(ModAttachments.CP_DATA).restoreSnapshot(player, stash.getFloat("MaxCp"), stash.getFloat("Cp"),
                    stash.getFloat("MaxOverload"), stash.getFloat("Overload"), stash.getBoolean("OverloadFine"));
            player.inventoryMenu.broadcastChanges();
            if (reason != EndReason.LOGOUT) {
                player.displayClientMessage(Component.translatable("gui.academycraft.clone.possess_end." + reason.name().toLowerCase()), true);
            }
        } catch (RuntimeException e) {
            // Never lose the real body's state: put the stash back so the next login/attempt retries.
            data.setStash(stash);
            org.slf4j.LoggerFactory.getLogger(PossessionManager.class).error("Failed to end Radio Noise possession for {}", player.getName().getString(), e);
        } finally {
            ending = false;
        }
    }

    /** Toggles/channels that shouldn't carry over into (or survive) the swap. */
    private static void stopRunningEffects(ServerPlayer player) {
        UUID id = player.getUUID();
        org.academycraft.academycraft.ability.ChannelTracker.onLogout(id);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.TempestActiveTracker.onLogout(id);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.SwordArmyTracker.onLogout(id);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.MagnetCannonSkill.onLogout(id);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.CurrentWingTracker.onLogout(player);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.BodyStimulationTracker.onLogout(player);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.IonSheathTracker.onLogout(player);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.RampageDressTracker.onLogout(player);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.BrainModdingTracker.onLogout(player);
        org.academycraft.academycraft.ability.vanilla.electromaster.skill.WallGravityTracker.onLogout(player);
        org.academycraft.academycraft.ability.vanilla.electromaster.IronSandSources.onLogout(id);
        org.academycraft.academycraft.ability.vanilla.vecmanip.VecManipEvents.stopToggles(player);
    }

    @Nullable
    public static Integer possessedCloneLevel(ServerPlayer player) {
        CompoundTag stash = player.getData(ModAttachments.POSSESSION_DATA).getStash();
        return stash == null ? null : stash.getInt("CloneLevel");
    }

    /** Hard guard: your own clones' attacks never hurt you or your vacant body, whatever targeted what. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onIncomingDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof CloneEntity clone)) {
            return;
        }
        UUID owner = clone.getOwnerId();
        if (owner == null) {
            return;
        }
        if (event.getEntity().getUUID().equals(owner)
                || (event.getEntity() instanceof VacantBodyEntity body && owner.equals(body.getSkinOwner()))) {
            event.setCanceled(true);
        }
    }

    // ---- exit paths ----

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && isPossessing(player)) {
            event.setCanceled(true);
            player.setHealth(1f);
            end(player, EndReason.CLONE_DIED);
        }
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player, EndReason.DIMENSION);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player, EndReason.LOGOUT);
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            end(player, EndReason.LOGIN_RECOVERY);
        }
    }
}

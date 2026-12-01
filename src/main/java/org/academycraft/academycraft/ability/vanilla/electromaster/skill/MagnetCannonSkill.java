package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.entity.MagnetChargeEntity;
import org.academycraft.academycraft.entity.MagnetSlugEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Magnetism path, level 4 -- "a tamer railgun" (new content, user design 2026-11-11: hold to charge
 * a slug). Hold the bound key with an iron nugget (preferred) or iron ingot in your main hand; release
 * to fire a {@link MagnetSlugEntity}. Releasing before {@link #MIN_CHARGE_TICKS} fizzles for free; the
 * charge caps at {@link #MAX_CHARGE_TICKS} (a chime plays) but never fires by itself -- it only fires
 * on release (user feedback 2026-11-11). While charging, the ammo item floats and spins in front of the
 * caster, faster as the charge builds ({@link MagnetChargeEntity}), the slug itself launches from the eye.
 * Charge fraction scales speed, damage and cost. No block destruction at all -- that stays Railgun's thing.
 * <p>
 * Ammo is checked at start (so you get feedback right away) but only consumed when the shot actually
 * fires, so an early release or a failed CP check costs nothing.
 * <p>
 * Costs follow the Magnetism-path rule (low CP, high overload -- see {@code ElectromasterSkills}):
 * overload {@code lerp(exp, 380, 280)} / CP {@code lerp(exp, 90, 50)} at full charge, half that at
 * minimum charge. The worst case (380) clears the L4 overload pool (620) with ~40% headroom, per the
 * "only a level-5 skill may overload in one use" rule in {@code CpData}.
 * <p>
 * All numbers below are this port's own invention (new skill, no original to port from) -- tune freely.
 * Max slug speed is kept under the ~3.9 blocks/tick per-axis clamp in vanilla's entity spawn packet.
 */
public final class MagnetCannonSkill extends Skill {

    private static final int MIN_CHARGE_TICKS = 10;
    private static final int MAX_CHARGE_TICKS = 40;

    private static final float SPEED_MIN = 1.5f, SPEED_MAX = 3.5f;
    private static final float DAMAGE_MIN_EXP = 10f, DAMAGE_MAX_EXP = 16f;
    private static final float DAMAGE_MIN_CHARGE_FACTOR = 0.4f;

    private static final float OVERLOAD_MIN_EXP = 380f, OVERLOAD_MAX_EXP = 280f;
    private static final float CP_MIN_EXP = 90f, CP_MAX_EXP = 50f;
    private static final float COST_MIN_CHARGE_FACTOR = 0.5f;

    private static final float COOLDOWN_MIN_EXP = 40f, COOLDOWN_MAX_EXP = 25f;
    private static final float EXP_PER_SHOT = 0.006f;

    private static final int EFFECT_INTERVAL_TICKS = 5;

    /** The floating ammo visual per charging player -- discarded on release; its own TTL covers logout. */
    private static final Map<UUID, MagnetChargeEntity> CHARGE_VISUALS = new ConcurrentHashMap<>();

    public MagnetCannonSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return false;
        }
        if (findAmmo(player) == null) {
            player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.no_slug_ammo"), true);
            return false;
        }
        MagnetChargeEntity old = CHARGE_VISUALS.put(player.getUUID(),
                MagnetChargeEntity.spawn(player.level(), player, findAmmo(player), MAX_CHARGE_TICKS));
        if (old != null) {
            old.discard();
        }
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        MagneticManipulationSkill held = HELD.get(player.getUUID());
        if (held != null) {
            return tickHeld(player, data, elapsedTicks, held);
        }
        if (findAmmo(player) == null) {
            return false; // Ammo left the main hand mid-charge -- nothing to fire.
        }
        MagnetChargeEntity visual = CHARGE_VISUALS.get(player.getUUID());
        if (visual != null) {
            visual.refresh(player);
        }
        if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
            ArcEffectEntity.spawnSurround(player.level(), player, 1);
        }
        if (elapsedTicks == MAX_CHARGE_TICKS) {
            // Fully charged: chime + a burst of arcs. Keeps holding until the key is released.
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0f, 1.6f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.8f);
            ArcEffectEntity.spawnSurround(player.level(), player, 3);
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        MagneticManipulationSkill held = HELD.remove(player.getUUID());
        if (held != null) {
            fireHeld(player, data, elapsedTicks, held);
            return;
        }
        MagnetChargeEntity visual = CHARGE_VISUALS.remove(player.getUUID());
        if (visual != null) {
            visual.discard();
        }
        if (elapsedTicks < MIN_CHARGE_TICKS) {
            return;
        }
        ItemStack ammo = findAmmo(player);
        if (ammo == null) {
            return;
        }
        float exp = data.getSkillExp(getId());
        float charge = Mth.clamp((float) (elapsedTicks - MIN_CHARGE_TICKS) / (MAX_CHARGE_TICKS - MIN_CHARGE_TICKS), 0f, 1f);
        float costFactor = Mth.lerp(charge, COST_MIN_CHARGE_FACTOR, 1f);

        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consumeMagnetism(player, Mth.lerp(exp, OVERLOAD_MIN_EXP, OVERLOAD_MAX_EXP) * costFactor,
                Mth.lerp(exp, CP_MIN_EXP, CP_MAX_EXP) * costFactor)) {
            return;
        }
        if (!player.isCreative()) {
            ammo.shrink(1);
        }

        Level level = player.level();
        float damage = Mth.lerp(exp, DAMAGE_MIN_EXP, DAMAGE_MAX_EXP) * Mth.lerp(charge, DAMAGE_MIN_CHARGE_FACTOR, 1f);
        MagnetSlugEntity slug = new MagnetSlugEntity(level, player, damage);
        // Launch from the eye, not the floating item (which is 0.85 blocks ahead -- a slug spawned there
        // would skip a mob in melee range or a pane/door right in front of you). The item is cosmetic.
        slug.setPos(player.getX(), player.getEyeY() - 0.1, player.getZ());
        slug.shootFromRotation(player, player.getXRot(), player.getYRot(), 0f, Mth.lerp(charge, SPEED_MIN, SPEED_MAX), 0f);
        level.addFreshEntity(slug);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_SHOOT,
                SoundSource.PLAYERS, 1.0f, 1.4f + charge * 0.4f);

        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        data.addSkillExp(this, EXP_PER_SHOT);
        player.syncData(ModAttachments.ABILITY_DATA);
        CooldownTracker.setCooldown(player.getUUID(), getId(), level.getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldownTicks));
    }

    /** Players charging a Magnetic Manipulation hold as cannon ammo (combo), -> the manipulation skill holding it. */
    private static final Map<UUID, MagneticManipulationSkill> HELD = new ConcurrentHashMap<>();

    /**
     * Combo start: Magnet Cannon pressed while Magnetic Manipulation holds a block/creature. The cannon session
     * replaces the manipulation one but keeps the hold hovering (see onChannelTick) while it charges like a normal
     * shot; releasing fires the held thing (onChannelEnd). No ammo needed.
     */
    public boolean startHeldCharge(ServerPlayer player, MagneticManipulationSkill manip) {
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return false;
        }
        HELD.put(player.getUUID(), manip);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 0.6f, 1.8f);
        return true;
    }

    private boolean tickHeld(ServerPlayer player, AbilityData data, int elapsedTicks, MagneticManipulationSkill manip) {
        if (!manip.onChannelTick(player, data, elapsedTicks)) {
            HELD.remove(player.getUUID());
            return false; // the held block/creature is gone
        }
        if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
            ArcEffectEntity.spawnSurround(player.level(), player, 1);
        }
        if (elapsedTicks == MAX_CHARGE_TICKS) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0f, 1.6f);
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.2f, 1.8f);
            ArcEffectEntity.spawnSurround(player.level(), player, 3);
        }
        return true;
    }

    /** Combo release: fire the held thing with charge-scaled speed (1.5..3.5), damage (x1.0..x1.5) and cost. */
    private void fireHeld(ServerPlayer player, AbilityData data, int elapsedTicks, MagneticManipulationSkill manip) {
        float exp = data.getSkillExp(getId());
        float charge = Mth.clamp((float) (elapsedTicks - MIN_CHARGE_TICKS) / (MAX_CHARGE_TICKS - MIN_CHARGE_TICKS), 0f, 1f);
        float costFactor = Mth.lerp(charge, COST_MIN_CHARGE_FACTOR, 1f);
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consumeMagnetism(player, Mth.lerp(exp, OVERLOAD_MIN_EXP, OVERLOAD_MAX_EXP) * costFactor,
                Mth.lerp(exp, CP_MIN_EXP, CP_MAX_EXP) * costFactor)) {
            // Can't pay the cannon: it's an ordinary Magnetic Manipulation throw instead (its own cost).
            manip.onChannelEnd(player, data, elapsedTicks);
            return;
        }
        if (!manip.cannonThrow(player, Mth.lerp(charge, SPEED_MIN, SPEED_MAX), Mth.lerp(charge, 1.0f, 1.5f))) {
            return;
        }
        Level level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS,
                1.0f, 0.8f + charge * 0.3f);
        ArcEffectEntity.spawnSurround(level, player, 3);
        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        data.addSkillExp(this, EXP_PER_SHOT);
        player.syncData(ModAttachments.ABILITY_DATA);
        CooldownTracker.setCooldown(player.getUUID(), getId(), level.getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldownTicks));
    }

    /** Drops the visual handle on logout ({@code ChannelTracker.onLogout} skips onChannelEnd; the entity's own TTL removes it). */
    public static void onLogout(UUID playerId) {
        CHARGE_VISUALS.remove(playerId);
        HELD.remove(playerId);
    }

    /** Main-hand iron nugget, else main-hand iron ingot (same "ammo in hand" convention as {@link RailgunSkill}). */
    private static ItemStack findAmmo(ServerPlayer player) {
        ItemStack main = player.getMainHandItem();
        return main.is(Items.IRON_NUGGET) || main.is(Items.IRON_INGOT) ? main : null;
    }
}

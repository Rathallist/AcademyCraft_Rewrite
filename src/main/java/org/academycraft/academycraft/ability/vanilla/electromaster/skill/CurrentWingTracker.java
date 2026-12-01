package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.CurrentWingEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side driver for {@link CurrentWingSkill}: same plain-static-map, transient, dropped-on-logout
 * shape as {@link SwordArmyTracker}. Each tick: keeps the wing visual alive, clears fall distance,
 * drains CP/overload once the wings are formed (shuts off on starvation/overload), grants exp.
 * <p>
 * <b>Flight permission:</b> movement is client-authoritative, so the client flies the player
 * ({@code client.CurrentWingController}); the server's only job is not to kick them for floating.
 * Like the original StormWing's {@code allowFlying = true}, but via a <i>transient</i> modifier on
 * NeoForge's {@code CREATIVE_FLIGHT} attribute (which {@code Player.mayFly()} -- the server's floating
 * check, and fall damage -- honours): transient modifiers are never saved, so a crash mid-flight can't
 * leave a survival player with permanent flight. {@code flying} is forced off every tick (here and
 * client-side) so a double-tap of Space can't turn this into creative flight.
 * <p>
 * Numbers are new content (the original's StormWing drained 40->25 CP/tick from a much smaller
 * pool), sized against this port's L5 pool (4200 CP / 700 overload) for roughly 20-35 seconds of
 * flight, CP being the limit -- an Electrokinetic skill, so CP-heavy rather than overload-heavy.
 */
public final class CurrentWingTracker {

    static final int CHARGE_TICKS_MIN_EXP = 40, CHARGE_TICKS_MAX_EXP = 20;
    static final float SPEED_MIN_EXP = 1.0f, SPEED_MAX_EXP = 2.2f;

    private static final float UPFRONT_OVERLOAD_MIN_EXP = 180f, UPFRONT_OVERLOAD_MAX_EXP = 120f;
    private static final float PER_TICK_CP_MIN_EXP = 10f, PER_TICK_CP_MAX_EXP = 6f;
    private static final float PER_TICK_OVERLOAD_MIN_EXP = 0.8f, PER_TICK_OVERLOAD_MAX_EXP = 0.5f;
    private static final float COOLDOWN_MIN_EXP = 60f, COOLDOWN_MAX_EXP = 20f;
    private static final float EXP_PER_TICK = 0.0001f;
    private static final int HUM_INTERVAL_TICKS = 24;

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final CurrentWingSkill skill;
        final int chargeTicks;
        final float speed;
        CurrentWingEntity wings;
        int ticks;

        Session(CurrentWingSkill skill, int chargeTicks, float speed) {
            this.skill = skill;
            this.chargeTicks = chargeTicks;
            this.speed = speed;
        }
    }

    private CurrentWingTracker() {
    }

    static boolean isActive(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    static void start(ServerPlayer player, CurrentWingSkill skill, float exp) {
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, UPFRONT_OVERLOAD_MIN_EXP, UPFRONT_OVERLOAD_MAX_EXP), 0f)) {
            return;
        }
        int chargeTicks = Math.round(Mth.lerp(exp, CHARGE_TICKS_MIN_EXP, CHARGE_TICKS_MAX_EXP));
        float speed = Mth.lerp(exp, SPEED_MIN_EXP, SPEED_MAX_EXP);
        Session session = new Session(skill, chargeTicks, speed);
        session.wings = CurrentWingEntity.spawn(player.level(), player, chargeTicks, speed);
        ACTIVE.put(player.getUUID(), session);
        setFlightAllowed(player, true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_STRONG.get(),
                SoundSource.PLAYERS, 0.8f, 1.3f);
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.current_wing_on"), true);
    }

    /** Folds the wings, restores flight permission, grants cooldown. Safe to call when not active. */
    static void stop(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        if (session.wings != null) {
            session.wings.discard();
        }
        setFlightAllowed(player, false);
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        ResourceLocation id = session.skill.getId();
        int cooldownTicks = Math.round(Mth.lerp(data.getSkillExp(id), COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        CooldownTracker.setCooldown(player.getUUID(), id, player.level().getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), id, cooldownTicks));
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.current_wing_off"), true);
    }

    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (!player.isAlive() || player.isSpectator()) {
            stop(player);
            return;
        }
        session.ticks++;
        if (session.wings == null || session.wings.isRemoved() || session.wings.level() != player.level()) {
            // Changed dimension (or the visual got unloaded) -- re-grow it there, already formed.
            session.wings = CurrentWingEntity.spawn(player.level(), player, 0, session.speed);
        }
        session.wings.refresh(player);
        player.resetFallDistance();
        if (!player.getAbilities().mayfly && player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        if (session.ticks < session.chargeTicks) {
            return;
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        float exp = data.getSkillExp(session.skill.getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, PER_TICK_OVERLOAD_MIN_EXP, PER_TICK_OVERLOAD_MAX_EXP),
                Mth.lerp(exp, PER_TICK_CP_MIN_EXP, PER_TICK_CP_MAX_EXP)) || cpData.isOverloaded()) {
            stop(player);
            return;
        }
        if (session.ticks % HUM_INTERVAL_TICKS == 0) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                    SoundSource.PLAYERS, 0.35f, 0.8f + player.getRandom().nextFloat() * 0.3f);
        }
        if (session.ticks % 20 == 0) {
            data.addSkillExp(session.skill, EXP_PER_TICK * 20);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }

    private static final ResourceLocation FLIGHT_MODIFIER =
            ResourceLocation.fromNamespaceAndPath(org.academycraft.academycraft.Academycraft.MODID, "current_wing_flight");

    private static void setFlightAllowed(ServerPlayer player, boolean allowed) {
        net.minecraft.world.entity.ai.attributes.AttributeInstance flight =
                player.getAttribute(net.neoforged.neoforge.common.NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null) {
            return;
        }
        if (allowed) {
            flight.addOrUpdateTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                    FLIGHT_MODIFIER, 1.0, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        } else {
            flight.removeModifier(FLIGHT_MODIFIER);
            if (!player.getAbilities().mayfly && player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    public static void onLogout(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session != null) {
            if (session.wings != null) {
                session.wings.discard();
            }
            setFlightAllowed(player, false);
        }
    }
}

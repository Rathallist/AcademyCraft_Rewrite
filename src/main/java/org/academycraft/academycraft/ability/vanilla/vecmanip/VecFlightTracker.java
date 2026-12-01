package org.academycraft.academycraft.ability.vanilla.vecmanip;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.entity.CurrentWingEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Vector Manipulation L3 -- Flight (user design: "like the old one", the original's StormWing). Same machinery as
 * Electromaster's Current Wing (CurrentWingTracker): a {@link CurrentWingEntity} carries the session to the owner's
 * client, whose CurrentWingController does the (client-authoritative) flying -- WASD toward the look, Space up,
 * Shift down, hover otherwise -- here in {@link CurrentWingEntity#STYLE_VECTOR} (air vortices, no bolts). Flight
 * permission = a transient CREATIVE_FLIGHT modifier (own id), never saved.
 * <p>
 * Costs go through VecManip.consume (cheaper with analysis); overload-heavier than Current Wing, CP lighter. ALL
 * tuning here. Ticked from VecManipEvents.onPlayerTick, stopped by VecManipEvents.stopToggles (logout, body swap).
 */
public final class VecFlightTracker {

    private static final float CHARGE_MIN_EXP = 30, CHARGE_MAX_EXP = 12;
    private static final float SPEED_MIN_EXP = 1.0f, SPEED_MAX_EXP = 2.4f;
    private static final float UPFRONT_OL_MIN_EXP = 100f, UPFRONT_OL_MAX_EXP = 60f;
    private static final float TICK_CP_MIN_EXP = 8f, TICK_CP_MAX_EXP = 5f;
    private static final float TICK_OL_MIN_EXP = 0.6f, TICK_OL_MAX_EXP = 0.35f;
    private static final float COOLDOWN_MIN_EXP = 60f, COOLDOWN_MAX_EXP = 15f;
    private static final float EXP_PER_SECOND = 0.002f;

    private static final ResourceLocation FLIGHT_MODIFIER = VecManip.skillId("vec_flight");
    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final Skill skill;
        final int chargeTicks;
        final float speed;
        CurrentWingEntity wings;
        int ticks;

        Session(Skill skill, int chargeTicks, float speed) {
            this.skill = skill;
            this.chargeTicks = chargeTicks;
            this.speed = speed;
        }
    }

    private VecFlightTracker() {
    }

    public static boolean isActive(UUID id) {
        return ACTIVE.containsKey(id);
    }

    /** The skill key: start, or stop if already flying. */
    public static void toggle(ServerPlayer player, Skill skill, AbilityData data) {
        if (ACTIVE.containsKey(player.getUUID())) {
            stop(player, true);
            return;
        }
        if (!CooldownTracker.isReady(player.getUUID(), skill.getId(), player.level().getGameTime())) {
            return;
        }
        float exp = data.getSkillExp(skill.getId());
        if (!VecManip.consume(player, Mth.lerp(exp, UPFRONT_OL_MIN_EXP, UPFRONT_OL_MAX_EXP), 0f)) {
            return;
        }
        Session s = new Session(skill, Math.round(Mth.lerp(exp, CHARGE_MIN_EXP, CHARGE_MAX_EXP)), Mth.lerp(exp, SPEED_MIN_EXP, SPEED_MAX_EXP));
        s.wings = CurrentWingEntity.spawn(player.level(), player, s.chargeTicks, s.speed, CurrentWingEntity.STYLE_VECTOR);
        ACTIVE.put(player.getUUID(), s);
        setFlightAllowed(player, true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BREEZE_CHARGE, SoundSource.PLAYERS, 0.9f, 0.8f);
        player.displayClientMessage(Component.translatable("vecmanip.academycraft.flight_on").withStyle(ChatFormatting.AQUA), true);
    }

    /** Ends the flight; {@code cooldown} = false for logout / body swap. Safe when not flying. */
    public static void stop(ServerPlayer player, boolean cooldown) {
        Session s = ACTIVE.remove(player.getUUID());
        if (s == null) {
            return;
        }
        if (s.wings != null) {
            s.wings.discard();
        }
        setFlightAllowed(player, false);
        if (cooldown) {
            float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(s.skill.getId());
            int ticks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
            CooldownTracker.setCooldown(player.getUUID(), s.skill.getId(), player.level().getGameTime(), ticks);
            PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), s.skill.getId(), ticks));
            player.displayClientMessage(Component.translatable("vecmanip.academycraft.flight_off").withStyle(ChatFormatting.GRAY), true);
        }
        // Landing after the flight: no fall damage.
        VecManipEvents.startLandingWindow(player);
    }

    static void tick(ServerPlayer player) {
        Session s = ACTIVE.get(player.getUUID());
        if (s == null) {
            return;
        }
        if (!player.isAlive() || player.isSpectator() || !VecManip.learned(player, VecManip.FLIGHT)) {
            stop(player, player.isAlive());
            return;
        }
        s.ticks++;
        if (s.wings == null || s.wings.isRemoved() || s.wings.level() != player.level()) {
            s.wings = CurrentWingEntity.spawn(player.level(), player, 0, s.speed, CurrentWingEntity.STYLE_VECTOR);
        }
        s.wings.refresh(player);
        player.resetFallDistance();
        if (!player.getAbilities().mayfly && player.getAbilities().flying) {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
        }
        if (s.ticks < s.chargeTicks) {
            return;
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        float exp = data.getSkillExp(s.skill.getId());
        if (!VecManip.consume(player, Mth.lerp(exp, TICK_OL_MIN_EXP, TICK_OL_MAX_EXP), Mth.lerp(exp, TICK_CP_MIN_EXP, TICK_CP_MAX_EXP))
                || player.getData(ModAttachments.CP_DATA).isOverloaded()) {
            stop(player, true);
            return;
        }
        if (s.ticks % 20 == 0) {
            data.addSkillExp(s.skill, EXP_PER_SECOND);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }

    private static void setFlightAllowed(ServerPlayer player, boolean allowed) {
        AttributeInstance flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null) {
            return;
        }
        if (allowed) {
            flight.addOrUpdateTransientModifier(new AttributeModifier(FLIGHT_MODIFIER, 1.0, AttributeModifier.Operation.ADD_VALUE));
        } else {
            flight.removeModifier(FLIGHT_MODIFIER);
            if (!player.getAbilities().mayfly && player.getAbilities().flying) {
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }
}

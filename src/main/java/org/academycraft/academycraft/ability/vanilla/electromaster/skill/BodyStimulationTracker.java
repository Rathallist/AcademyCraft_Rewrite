package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side driver for {@link BodyStimulationSkill} -- same transient static-map shape as
 * {@link CurrentWingTracker} (dropped on logout / possession swap / death).
 * <p>
 * <b>Buffs</b> (scale with skill exp). Project rule (user, 2026-11-13): skill buffs must STACK with
 * potions, so never grant them as the vanilla effect -- speed/attack speed are our own transient
 * attribute modifiers (separate ids from the potion's, never saved), regeneration is our own heal
 * timer. Night vision is the one exception (no other hook without mixins); it is applied hidden and
 * refreshed long before vanilla's flicker window. Regeneration only while food &gt; 6.
 * <p>
 * <b>Risk</b> (user design: "risk rising the longer it stays on" + "starvation damage faster too, so it
 * is really dangerous"):
 * <ul>
 *   <li>Exhaustion every tick = base * (1 + secondsOn / RAMP_SECONDS): at base 0.025 a full bar
 *   (20 food + 20 saturation = 160 exhaustion) lasts ~95 s from the start.</li>
 *   <li>While food is 0, the body consumes itself: 1 starvation damage every
 *   {@code STARVE_INTERVAL_START} ticks, shrinking by 2 ticks per second spent starving down to
 *   {@code STARVE_INTERVAL_MIN} (2 HP/s). Vanilla starvation is 1 HP / 80 ticks and stops at 10 HP
 *   (easy: 1 HP) below hard; this one ignores difficulty and kills. It does NOT auto-shut off when
 *   starving -- forgetting it on is the danger.</li>
 * </ul>
 * CP/overload: Body Electric low-overload rule -- small upfront overload, small CP trickle. At the L3
 * pool (2600 CP) the trickle alone would last 15-30 min, so hunger is the real limit.
 */
public final class BodyStimulationTracker {

    private static final float UPFRONT_OVERLOAD_MIN_EXP = 30f, UPFRONT_OVERLOAD_MAX_EXP = 20f;
    private static final float PER_TICK_CP_MIN_EXP = 0.08f, PER_TICK_CP_MAX_EXP = 0.04f;
    private static final float COOLDOWN_MIN_EXP = 60f, COOLDOWN_MAX_EXP = 20f;
    private static final float EXP_PER_SECOND = 0.002f;

    private static final float SPEED_BONUS_MIN_EXP = 0.15f, SPEED_BONUS_MAX_EXP = 0.30f;
    private static final float ATTACK_SPEED_BONUS_MIN_EXP = 0.10f, ATTACK_SPEED_BONUS_MAX_EXP = 0.25f;
    private static final float REGEN_INTERVAL_MIN_EXP = 40f, REGEN_INTERVAL_MAX_EXP = 20f;
    /** Regeneration needs a body with something to burn: stops at or below 3 drumsticks (the vanilla
     *  can't-sprint threshold), well before the self-consuming starvation at 0. */
    private static final int REGEN_MIN_FOOD = 6;

    private static final float EXHAUSTION_BASE_MIN_EXP = 0.025f, EXHAUSTION_BASE_MAX_EXP = 0.018f;
    private static final float RAMP_SECONDS = 20f;
    private static final int STARVE_INTERVAL_START = 30, STARVE_INTERVAL_MIN = 10;

    /** Our night vision is refreshed to this before it drops under vanilla's 200-tick flicker window;
     *  removed on stop only if it still looks like ours (ambient, no particles, no icon -- also what
     *  the client-side IClientMobEffectExtensions uses to hide it from HUD and inventory). */
    private static final int NIGHT_VISION_TICKS = 400, NIGHT_VISION_REFRESH_BELOW = 300;

    private static final ResourceLocation SPEED_MODIFIER = rl("body_stimulation_speed");
    private static final ResourceLocation ATTACK_SPEED_MODIFIER = rl("body_stimulation_attack_speed");

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final BodyStimulationSkill skill;
        int ticks;
        int starvingTicks;
        int sinceStarveHit;
        int sinceRegen;

        Session(BodyStimulationSkill skill) {
            this.skill = skill;
        }
    }

    private BodyStimulationTracker() {
    }

    public static boolean isActive(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    static void start(ServerPlayer player, BodyStimulationSkill skill) {
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(skill.getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, UPFRONT_OVERLOAD_MIN_EXP, UPFRONT_OVERLOAD_MAX_EXP), 0f)) {
            return;
        }
        ACTIVE.put(player.getUUID(), new Session(skill));
        applyModifiers(player, exp);
        syncSound(player, true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                SoundSource.PLAYERS, 0.3f, 1.6f);
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.body_stimulation_on"), true);
    }

    /** Turns it off, removes the buffs, starts the cooldown. Safe to call when not active. */
    static void stop(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        clearEffects(player);
        ResourceLocation id = session.skill.getId();
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(id);
        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        CooldownTracker.setCooldown(player.getUUID(), id, player.level().getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), id, cooldownTicks));
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.body_stimulation_off"), true);
    }

    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (!player.isAlive() || player.isSpectator()) {
            ACTIVE.remove(player.getUUID());
            clearEffects(player);
            return;
        }
        session.ticks++;
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        float exp = data.getSkillExp(session.skill.getId());

        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, 0f, Mth.lerp(exp, PER_TICK_CP_MIN_EXP, PER_TICK_CP_MAX_EXP)) || cpData.isOverloaded()) {
            stop(player);
            return;
        }

        // Buffs. Modifiers re-applied every second so exp growth is picked up live.
        if (session.ticks % 20 == 0) {
            applyModifiers(player, exp);
        }
        refreshHiddenNightVision(player);

        // Hunger: the longer it's on, the hungrier.
        float seconds = session.ticks / 20f;
        float base = Mth.lerp(exp, EXHAUSTION_BASE_MIN_EXP, EXHAUSTION_BASE_MAX_EXP);
        player.causeFoodExhaustion(base * (1f + seconds / RAMP_SECONDS));

        boolean starving = player.getFoodData().getFoodLevel() <= 0;
        if (starving) {
            if (session.starvingTicks == 0) {
                player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.body_stimulation_starving")
                        .withStyle(net.minecraft.ChatFormatting.RED), false);
            }
            session.starvingTicks++;
            session.sinceStarveHit++;
            int interval = Math.max(STARVE_INTERVAL_MIN, STARVE_INTERVAL_START - 2 * (session.starvingTicks / 20));
            if (session.sinceStarveHit >= interval) {
                session.sinceStarveHit = 0;
                // Bypass the hurt-cooldown so vanilla starvation/other hits can't swallow ours.
                player.invulnerableTime = 0;
                player.hurt(player.damageSources().starve(), IonSheathTracker.selfDamageFactor(player));
            }
            session.sinceRegen = 0;
        } else {
            session.starvingTicks = 0;
            session.sinceStarveHit = 0;
        }
        if (player.getFoodData().getFoodLevel() <= REGEN_MIN_FOOD) {
            session.sinceRegen = 0;
        } else {
            session.sinceRegen++;
            int regenInterval = Math.round(Mth.lerp(exp, REGEN_INTERVAL_MIN_EXP, REGEN_INTERVAL_MAX_EXP));
            if (session.sinceRegen >= regenInterval) {
                session.sinceRegen = 0;
                if (player.getHealth() < player.getMaxHealth()) {
                    player.heal(1.0f);
                }
            }
        }
        if (!player.isAlive()) {
            ACTIVE.remove(player.getUUID());
            clearEffects(player);
            return;
        }

        if (session.ticks % BodyEffects.RESYNC_TICKS == 0) {
            syncSound(player, true); // late trackers / culled sound instances
        }
        if (session.ticks % 20 == 0) {
            data.addSkillExp(session.skill, EXP_PER_SECOND);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }

    private static void applyModifiers(ServerPlayer player, float exp) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.addOrUpdateTransientModifier(new AttributeModifier(SPEED_MODIFIER,
                    Mth.lerp(exp, SPEED_BONUS_MIN_EXP, SPEED_BONUS_MAX_EXP), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        AttributeInstance attackSpeed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attackSpeed != null) {
            attackSpeed.addOrUpdateTransientModifier(new AttributeModifier(ATTACK_SPEED_MODIFIER,
                    Mth.lerp(exp, ATTACK_SPEED_BONUS_MIN_EXP, ATTACK_SPEED_BONUS_MAX_EXP), AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    private static void syncSound(ServerPlayer player, boolean active) {
        BodyEffects.setActive(player, BodyEffects.STIMULATION, active);
    }

    private static void clearEffects(ServerPlayer player) {
        syncSound(player, false);
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SPEED_MODIFIER);
        }
        AttributeInstance attackSpeed = player.getAttribute(Attributes.ATTACK_SPEED);
        if (attackSpeed != null) {
            attackSpeed.removeModifier(ATTACK_SPEED_MODIFIER);
        }
        clearHiddenNightVision(player);
    }

    /** Hidden (ambient, no particles, no icon) night vision kept above vanilla's flicker window. Shared
     *  with Heavenly Garment. */
    static void refreshHiddenNightVision(ServerPlayer player) {
        MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
        if (nv == null || nv.getDuration() < NIGHT_VISION_REFRESH_BELOW) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, NIGHT_VISION_TICKS, 0, true, false, false));
        }
    }

    /** Removes our night vision if it still looks like ours. */
    static void clearHiddenNightVision(ServerPlayer player) {
        MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
        if (nv != null && nv.isAmbient() && !nv.isVisible() && nv.getDuration() <= NIGHT_VISION_TICKS) {
            player.removeEffect(MobEffects.NIGHT_VISION);
        }
    }

    public static void onLogout(ServerPlayer player) {
        if (ACTIVE.remove(player.getUUID()) != null) {
            clearEffects(player);
        }
    }

    private static ResourceLocation rl(String path) {
        return ResourceLocation.fromNamespaceAndPath(Academycraft.MODID, path);
    }
}

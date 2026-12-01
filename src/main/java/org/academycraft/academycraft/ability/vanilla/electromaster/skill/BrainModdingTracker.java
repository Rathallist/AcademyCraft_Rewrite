package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.BrainModData;
import org.academycraft.academycraft.ability.data.BrainModData.Module;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side driver for {@link BrainModdingSkill} (transient static-map toggle, like the other body
 * effects). Modules ({@link BrainModData}, chosen in the tuning menu), all scaling with skill exp:
 * <ul>
 *   <li>{@link Module#PAIN_REDUCTION} (user 2026-11-14, like Tensura's Pain Resistance): SELF-HARM only --
 *   overexertion (Rampage/Heavenly tearing + recoil) and starvation -25..50%; other damage untouched. Client
 *   side, the hurt camera shake/red tint is suppressed ({@code client.BrainModdingClient}).</li>
 *   <li>{@link Module#WIDER_FOV}: client-only -- camera FOV +10..20 degrees and through-wall outlines on
 *   hostiles within 16..24 blocks ({@code client.BrainModdingClient}).</li>
 *   <li>{@link Module#FAST_COOLDOWN}: every skill cooldown x0.75..0.5 ({@link #cooldownFactor}, applied
 *   centrally in {@link CooldownTracker}).</li>
 *   <li>{@link Module#OVERLOAD_TOLERANCE}: max overload +15..30% ({@link #overloadBonus}, added to
 *   {@link CpData}'s transient bonus).</li>
 * </ul>
 * CP drain per tick = per-module cost x enabled modules (user design). Body Electric low-overload rule.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class BrainModdingTracker {

    private static final float UPFRONT_OVERLOAD_MIN_EXP = 20f, UPFRONT_OVERLOAD_MAX_EXP = 12f;
    private static final float CP_PER_MODULE_MIN_EXP = 0.15f, CP_PER_MODULE_MAX_EXP = 0.08f;
    private static final float COOLDOWN_MIN_EXP = 60f, COOLDOWN_MAX_EXP = 20f;
    private static final float EXP_PER_SECOND = 0.0012f;

    private static final float PAIN_MIN_EXP = 0.25f, PAIN_MAX_EXP = 0.50f;
    private static final float COOLDOWN_FACTOR_MIN_EXP = 0.75f, COOLDOWN_FACTOR_MAX_EXP = 0.5f;
    private static final float OVERLOAD_BONUS_MIN_EXP = 0.15f, OVERLOAD_BONUS_MAX_EXP = 0.30f;

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final BrainModdingSkill skill;
        ServerPlayer player;
        int ticks;

        Session(BrainModdingSkill skill, ServerPlayer player) {
            this.skill = skill;
            this.player = player;
        }
    }

    private BrainModdingTracker() {
    }

    public static boolean isActive(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    private static float exp(ServerPlayer player, Session session) {
        return player.getData(ModAttachments.ABILITY_DATA).getSkillExp(session.skill.getId());
    }

    private static boolean moduleOn(ServerPlayer player, Module module) {
        return player.getData(ModAttachments.BRAIN_MOD_DATA).has(module);
    }

    /** Cooldown multiplier for {@code playerId}: 1 unless Brain Modding is on with FAST_COOLDOWN. */
    public static float cooldownFactor(UUID playerId) {
        Session session = ACTIVE.get(playerId);
        if (session == null || session.player == null) {
            return 1f;
        }
        ServerPlayer player = session.player;
        if (!moduleOn(player, Module.FAST_COOLDOWN)) {
            return 1f;
        }
        return Mth.lerp(exp(player, session), COOLDOWN_FACTOR_MIN_EXP, COOLDOWN_FACTOR_MAX_EXP);
    }

    /** Extra max-overload fraction (0 when off / module disabled); read by CpData's bonus refresh. */
    public static float overloadBonus(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null || !moduleOn(player, Module.OVERLOAD_TOLERANCE)) {
            return 0f;
        }
        return Mth.lerp(exp(player, session), OVERLOAD_BONUS_MIN_EXP, OVERLOAD_BONUS_MAX_EXP);
    }

    static void start(ServerPlayer player, BrainModdingSkill skill) {
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(skill.getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, UPFRONT_OVERLOAD_MIN_EXP, UPFRONT_OVERLOAD_MAX_EXP), 0f)) {
            return;
        }
        ACTIVE.put(player.getUUID(), new Session(skill, player));
        cpData.requestBonusRefresh();
        BodyEffects.setActive(player, BodyEffects.BRAIN, true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                SoundSource.PLAYERS, 0.3f, 2.0f);
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.brain_modding_on"), true);
    }

    static void stop(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
        BodyEffects.setActive(player, BodyEffects.BRAIN, false);
        ResourceLocation id = session.skill.getId();
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(id);
        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        CooldownTracker.setCooldown(player.getUUID(), id, player.level().getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), id, cooldownTicks));
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.brain_modding_off"), true);
    }

    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (session.player != player) {
            session.player = player; // Respawn / possession swap gave us a new player object.
        }
        if (!player.isAlive() || player.isSpectator()) {
            onLogout(player);
            return;
        }
        session.ticks++;
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        float exp = data.getSkillExp(session.skill.getId());
        int modules = Math.max(1, player.getData(ModAttachments.BRAIN_MOD_DATA).count());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, 0f, modules * Mth.lerp(exp, CP_PER_MODULE_MIN_EXP, CP_PER_MODULE_MAX_EXP))
                || cpData.isOverloaded()) {
            stop(player);
            return;
        }
        if (session.ticks % BodyEffects.RESYNC_TICKS == 0) {
            BodyEffects.setActive(player, BodyEffects.BRAIN, true);
        }
        if (session.ticks % 20 == 0) {
            data.addSkillExp(session.skill, EXP_PER_SECOND);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }

    /** Called when the tuning menu changes the modules (bonus may change). */
    public static void onModulesChanged(ServerPlayer player) {
        player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
    }

    /** Pain reduction: self-harm only (overexertion, starvation). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0f
                || !(event.getSource().is(org.academycraft.academycraft.ability.ModDamageTypes.OVEREXERTION)
                     || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.STARVE))) {
            return;
        }
        Session session = ACTIVE.get(player.getUUID());
        if (session == null || !moduleOn(player, Module.PAIN_REDUCTION)) {
            return;
        }
        event.setAmount(event.getAmount() * (1f - Mth.lerp(exp(player, session), PAIN_MIN_EXP, PAIN_MAX_EXP)));
    }

    public static void onLogout(ServerPlayer player) {
        if (ACTIVE.remove(player.getUUID()) != null) {
            player.getData(ModAttachments.CP_DATA).requestBonusRefresh();
            BodyEffects.setActive(player, BodyEffects.BRAIN, false);
        }
    }
}

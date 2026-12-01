package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.Academycraft;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.ModDamageTypes;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;
import org.academycraft.academycraft.sound.ModSounds;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-side driver for {@link IonSheathSkill} (same transient static-map toggle shape as
 * {@link BodyStimulationTracker}).
 * <ul>
 *   <li><b>Protection</b> -- melee ({@code mob_attack}, {@code player_attack}, ...) and projectile
 *   ({@code #is_projectile}) damage reduced by {@link #REDUCTION_MIN_EXP}-{@link #REDUCTION_MAX_EXP};
 *   each blocked hit costs {@link #CP_PER_HIT} + {@link #CP_PER_BLOCKED} per point blocked. Not enough CP -> the shell collapses (turns off)
 *   and that hit lands in full.</li>
 *   <li><b>Shock</b> -- a melee attacker takes a small electric zap and is pushed back.</li>
 *   <li><b>Self-damage softening</b> -- {@link #selfDamageFactor} is applied by Rampage Dress (strain,
 *   recoil) and Body Stimulation (starvation).</li>
 * </ul>
 * Body Electric low-overload rule: small upfront overload, tiny CP trickle; the real cost is per hit.
 */
@EventBusSubscriber(modid = Academycraft.MODID)
public final class IonSheathTracker {

    private static final float UPFRONT_OVERLOAD_MIN_EXP = 25f, UPFRONT_OVERLOAD_MAX_EXP = 15f;
    private static final float PER_TICK_CP_MIN_EXP = 0.1f, PER_TICK_CP_MAX_EXP = 0.05f;
    private static final float COOLDOWN_MIN_EXP = 40f, COOLDOWN_MAX_EXP = 20f;

    static final float REDUCTION_MIN_EXP = 0.30f, REDUCTION_MAX_EXP = 0.55f;
    private static final float SELF_REDUCTION_MIN_EXP = 0.25f, SELF_REDUCTION_MAX_EXP = 0.50f;
    /** Per blocked hit: CP_PER_HIT flat + CP_PER_BLOCKED per point blocked. Sized to be clearly visible on
     *  the CP bar (user feedback 2026-11-13: 12/pt alone was ~0.4% of the L4 pool per zombie hit): a zombie
     *  hit (~3 dmg) costs ~60 CP, a skeleton arrow ~70, so a full L4 pool (3200) holds ~50 hits. */
    private static final float CP_PER_HIT = 20f;
    private static final float CP_PER_BLOCKED = 40f;
    private static final float OVERLOAD_PER_HIT = 0.5f;
    private static final float SHOCK_DAMAGE_MIN_EXP = 1.0f, SHOCK_DAMAGE_MAX_EXP = 2.0f;
    private static final double SHOCK_KNOCKBACK = 0.4;

    private static final float EXP_PER_SECOND = 0.0005f;
    private static final float EXP_PER_BLOCKED = 0.002f;

    private static final Map<UUID, Session> ACTIVE = new ConcurrentHashMap<>();

    private static final class Session {
        final IonSheathSkill skill;
        int ticks;

        Session(IonSheathSkill skill) {
            this.skill = skill;
        }
    }

    private IonSheathTracker() {
    }

    public static boolean isActive(UUID playerId) {
        return ACTIVE.containsKey(playerId);
    }

    /** Multiplier for the player's OWN technique self-damage: 1 without the sheath, 0.75-0.5 with it. */
    public static float selfDamageFactor(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return 1f;
        }
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(session.skill.getId());
        return 1f - Mth.lerp(exp, SELF_REDUCTION_MIN_EXP, SELF_REDUCTION_MAX_EXP);
    }

    static void start(ServerPlayer player, IonSheathSkill skill) {
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(skill.getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, UPFRONT_OVERLOAD_MIN_EXP, UPFRONT_OVERLOAD_MAX_EXP), 0f)) {
            return;
        }
        ACTIVE.put(player.getUUID(), new Session(skill));
        BodyEffects.setActive(player, BodyEffects.ION_SHEATH, true);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                SoundSource.PLAYERS, 0.4f, 1.2f);
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.ion_sheath_on"), true);
    }

    static void stop(ServerPlayer player) {
        Session session = ACTIVE.remove(player.getUUID());
        if (session == null) {
            return;
        }
        BodyEffects.setActive(player, BodyEffects.ION_SHEATH, false);
        ResourceLocation id = session.skill.getId();
        float exp = player.getData(ModAttachments.ABILITY_DATA).getSkillExp(id);
        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        CooldownTracker.setCooldown(player.getUUID(), id, player.level().getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), id, cooldownTicks));
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.ion_sheath_off"), true);
    }

    public static void tick(ServerPlayer player) {
        Session session = ACTIVE.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (!player.isAlive() || player.isSpectator()) {
            onLogout(player);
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
        if (session.ticks % BodyEffects.RESYNC_TICKS == 0) {
            BodyEffects.setActive(player, BodyEffects.ION_SHEATH, true);
        }
        if (session.ticks % 20 == 0) {
            data.addSkillExp(session.skill, EXP_PER_SECOND);
            player.syncData(ModAttachments.ABILITY_DATA);
        }
    }

    private static boolean isMelee(DamageSource source) {
        return source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.STING);
    }

    /** LOW priority: runs after AIM (default priority) so the two don't fight over the same hit. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0f) {
            return;
        }
        // Ion Sheath itself, or Heavenly Garment's built-in sheath.
        Session session = ACTIVE.get(player.getUUID());
        RampageDressTracker.Protection heavenly = session == null ? RampageDressTracker.heavenlyProtection(player) : null;
        if (session == null && heavenly == null) {
            return;
        }
        DamageSource source = event.getSource();
        boolean melee = isMelee(source);
        if (!melee && !source.is(DamageTypeTags.IS_PROJECTILE)) {
            return;
        }
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        float reduction, cpPerHit, cpPerBlocked, shock;
        org.academycraft.academycraft.ability.Skill expSkill;
        if (session != null) {
            float exp = data.getSkillExp(session.skill.getId());
            reduction = Mth.lerp(exp, REDUCTION_MIN_EXP, REDUCTION_MAX_EXP);
            cpPerHit = CP_PER_HIT;
            cpPerBlocked = CP_PER_BLOCKED;
            shock = Mth.lerp(exp, SHOCK_DAMAGE_MIN_EXP, SHOCK_DAMAGE_MAX_EXP);
            expSkill = session.skill;
        } else {
            reduction = heavenly.reduction();
            cpPerHit = heavenly.cpPerHit();
            cpPerBlocked = heavenly.cpPerBlocked();
            shock = heavenly.shock();
            expSkill = null; // Heavenly Garment earns its exp from time on / hits.
        }
        float blocked = event.getAmount() * reduction;
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, OVERLOAD_PER_HIT, cpPerHit + blocked * cpPerBlocked)) {
            if (session != null) {
                stop(player); // Shell collapses; this hit lands in full.
            }
            return;
        }
        event.setAmount(event.getAmount() - blocked);
        if (expSkill != null) {
            data.addSkillExp(expSkill, EXP_PER_BLOCKED * blocked);
            player.syncData(ModAttachments.ABILITY_DATA);
        }

        Entity hitter = source.getDirectEntity() != null ? source.getDirectEntity() : source.getEntity();
        Vec3 dir = hitter != null ? hitter.position().subtract(player.position()) : Vec3.ZERO;
        BodyEffects.burst(player, session != null ? BodyEffects.ION_SHEATH : BodyEffects.HEAVENLY, dir.x, dir.z);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), ModSounds.EM_ARC_WEAK.get(),
                SoundSource.PLAYERS, 0.5f, 1.5f + player.getRandom().nextFloat() * 0.3f);

        if (melee && source.getEntity() instanceof LivingEntity attacker && attacker != player
                && attacker.distanceToSqr(player) < 25) {
            attacker.hurt(ModDamageTypes.electric(player), shock);
            attacker.knockback(SHOCK_KNOCKBACK, player.getX() - attacker.getX(), player.getZ() - attacker.getZ());
        }
    }

    public static void onLogout(ServerPlayer player) {
        if (ACTIVE.remove(player.getUUID()) != null) {
            BodyEffects.setActive(player, BodyEffects.ION_SHEATH, false);
        }
    }
}

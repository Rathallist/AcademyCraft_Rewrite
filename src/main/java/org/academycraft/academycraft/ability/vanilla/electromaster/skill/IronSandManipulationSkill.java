package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.electromaster.IronSandSources;
import org.academycraft.academycraft.network.ClientboundIronSandFxPayload;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Magnetism path, level 4 -- new content (user design 2026-11-11): "draw the iron out of nearby sand
 * and hurl it in a barrage at everything around you, consuming the sand as you go."
 * <p>
 * Channeled, auto-targeting: while the key is held, every {@link #BURST_INTERVAL_TICKS} a burst hits
 * up to {@code lerp(exp, MIN_TARGETS, MAX_TARGETS)} of the nearest hostile mobs ({@link Enemy} --
 * catches slimes/ghasts/phantoms that {@code Monster} would miss) within {@link #TARGET_RADIUS} that
 * the caster has line of sight to. Each target hit costs one iron-sand unit from
 * {@link IronSandSources} (sand/red sand/gravel/iron sand layers nearby); no sand left, the channel
 * ends. Players and passive mobs are never targeted. A burst with no valid target costs nothing.
 * <p>
 * The interval is 10 ticks on purpose -- exactly vanilla's post-hit invulnerability window, so every
 * burst actually lands instead of half of them being swallowed by i-frames.
 * <p>
 * Costs (Magnetism rule: low CP, high overload): small upfront overload {@code lerp(exp, 60, 40)} to
 * start, then per burst that fires overload {@code lerp(exp, 30, 20)} / CP {@code lerp(exp, 15, 10)}.
 * That's a graceful drain, not an atomic cost -- a long hold against a crowd WILL overload you (around
 * 20 bursts / 10 seconds at 0 exp against the L4 pool of 620), which ends the channel. Exp and cooldown
 * are granted on release only if at least one burst fired. All numbers are new and tunable.
 */
public final class IronSandManipulationSkill extends Skill {

    private static final int BURST_INTERVAL_TICKS = 10;
    private static final int AURA_INTERVAL_TICKS = 4;
    private static final double TARGET_RADIUS = 10;
    private static final int MIN_TARGETS = 2, MAX_TARGETS = 4;
    private static final float DAMAGE_MIN_EXP = 5f, DAMAGE_MAX_EXP = 8f;

    private static final float UPFRONT_OVERLOAD_MIN_EXP = 60f, UPFRONT_OVERLOAD_MAX_EXP = 40f;
    private static final float BURST_OVERLOAD_MIN_EXP = 30f, BURST_OVERLOAD_MAX_EXP = 20f;
    private static final float BURST_CP_MIN_EXP = 15f, BURST_CP_MAX_EXP = 10f;

    private static final float COOLDOWN_MIN_EXP = 60f, COOLDOWN_MAX_EXP = 30f;
    private static final float EXP_PER_BURST = 0.002f;

    private static final Map<UUID, Integer> BURSTS_FIRED = new ConcurrentHashMap<>();

    public IronSandManipulationSkill(ResourceLocation id, int level) {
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
        if (!IronSandSources.hasAny(player)) {
            player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.no_iron_sand"), true);
            return false;
        }
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consumeMagnetism(player, Mth.lerp(exp, UPFRONT_OVERLOAD_MIN_EXP, UPFRONT_OVERLOAD_MAX_EXP), 0f)) {
            return false;
        }
        BURSTS_FIRED.put(player.getUUID(), 0);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks % AURA_INTERVAL_TICKS == 1) {
            ClientboundIronSandFxPayload.aura(player);
        }
        if (elapsedTicks % BURST_INTERVAL_TICKS != 0) {
            return true;
        }
        float exp = data.getSkillExp(getId());
        List<LivingEntity> targets = findTargets(player, Math.round(Mth.lerp(exp, MIN_TARGETS, MAX_TARGETS)));
        if (targets.isEmpty()) {
            return true;
        }
        if (!IronSandSources.hasAny(player)) {
            // Out of sand -- end the channel before charging for a burst that can't fire.
            return false;
        }
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consumeMagnetism(player, Mth.lerp(exp, BURST_OVERLOAD_MIN_EXP, BURST_OVERLOAD_MAX_EXP),
                Mth.lerp(exp, BURST_CP_MIN_EXP, BURST_CP_MAX_EXP))) {
            return false;
        }

        ServerLevel level = player.serverLevel();
        float damage = Mth.lerp(exp, DAMAGE_MIN_EXP, DAMAGE_MAX_EXP);
        boolean hitAny = false;
        boolean ranDry = false;
        for (LivingEntity target : targets) {
            if (!IronSandSources.draw(player, 1)) {
                ranDry = true;
                break;
            }
            // Whip out of the ground beside the caster, arcing into the target (reference footage).
            double theta = player.getRandom().nextDouble() * Math.PI * 2;
            Vec3 from = player.position().add(Math.cos(theta) * 0.9, 0.2, Math.sin(theta) * 0.9);
            IronSandSources.streamParticles(player, from, target.position().add(0, target.getBbHeight() * 0.5, 0));
            if (target.hurt(org.academycraft.academycraft.ability.ModDamageTypes.magnetic(player, player), damage)) {
                hitAny = true;
            } else {
                // Swallowed by i-frames / immunity -- don't charge sand for a hit that didn't land.
                IronSandSources.refund(player, 1);
            }
        }
        if (!hitAny) {
            // Ran dry mid-hold ends the channel; a burst fully swallowed by i-frames just keeps going.
            return !ranDry && !cpData.isOverloaded();
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SAND_HIT,
                SoundSource.PLAYERS, 1.0f, 0.6f);
        BURSTS_FIRED.merge(player.getUUID(), 1, Integer::sum);
        return !cpData.isOverloaded();
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        Integer bursts = BURSTS_FIRED.remove(player.getUUID());
        if (bursts == null || bursts == 0) {
            return;
        }
        float exp = data.getSkillExp(getId());
        int cooldownTicks = Math.round(Mth.lerp(exp, COOLDOWN_MIN_EXP, COOLDOWN_MAX_EXP));
        data.addSkillExp(this, EXP_PER_BURST * bursts);
        player.syncData(ModAttachments.ABILITY_DATA);
        CooldownTracker.setCooldown(player.getUUID(), getId(), player.level().getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), getId(), cooldownTicks));
    }

    /** Nearest {@code cap} hostile mobs in range with a clear line of sight from the caster. */
    static List<LivingEntity> findTargets(ServerPlayer player, int cap) {
        List<LivingEntity> candidates = player.level().getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(TARGET_RADIUS),
                e -> e instanceof Enemy && e.isAlive() && player.distanceToSqr(e) <= TARGET_RADIUS * TARGET_RADIUS
                        && player.hasLineOfSight(e));
        candidates.sort(Comparator.comparingDouble(player::distanceToSqr));
        return candidates.size() > cap ? candidates.subList(0, cap) : candidates;
    }
}

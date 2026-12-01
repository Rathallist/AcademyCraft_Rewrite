package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

import java.util.Comparator;
import java.util.List;

/**
 * Electrokinetic path, level 5 -- the tree's storm-path capstone (parented on both
 * {@link ThunderClapSkill} and {@link WeatherChangeSkill}, see {@code ElectromasterSkills}).
 * <p>
 * Two-phase lifecycle, split across two different trackers:
 * <ol>
 *   <li><b>Canalisation</b> (held): a normal {@link org.academycraft.academycraft.ability.ChannelTracker}
 *   "hold to charge" session, same shape as {@link ThunderClapSkill} -- {@link #onChannelStart} gates
 *   on a real thunderstorm ({@link ServerLevel#isThundering()}, the first weather-gated activation in
 *   this port) plus cooldown plus a heavy upfront overload cost; {@link #onChannelTick} drains CP/
 *   overload every tick while held. The player only needs to hold the key for {@link #CANALISATION_TICKS}
 *   (3.5s) -- {@link #onChannelTick} forces the channel closed the instant that's reached (returns
 *   {@code false} regardless of whether the key is still down), so holding longer buys nothing and
 *   releasing early (before the threshold) aborts the whole attempt with no effect/cooldown/exp, same
 *   "released too early" convention as Thunder Clap.</li>
 *   <li><b>Active</b> (passive, NOT tied to the key): once canalisation completes,
 *   {@link #onChannelEnd} hands off to {@link TempestActiveTracker}, a second tracker that keeps
 *   ticking the storm on its own for {@link #ACTIVE_DURATION_MIN_TICKS}-{@link #ACTIVE_DURATION_MAX_TICKS}
 *   (10s-30s, scaled by skill exp) regardless of what the player does with the ability key afterward --
 *   this can't live on {@code ChannelTracker} since that ends the instant the key is released. Real
 *   per-tick CP/overload drain continues through this phase too (see {@link #tickActive}), so the
 *   storm still self-cancels early via {@link CpData#isOverloaded()} or plain CP starvation exactly
 *   like the canalisation phase does -- "heavy overheat cost" applies for the skill's whole use, not
 *   just the part where the key is held.</li>
 * </ol>
 * Every {@link #STRIKE_INTERVAL_TICKS} during the active phase, {@link #strikeWave} picks up to a
 * capped number of nearby living entities (excluding the caster) -- {@link #MIN_TARGETS} at 0 exp
 * scaling up to {@link #MAX_TARGETS}, nearest-first -- and gives each its own vanilla
 * {@link LightningBolt} (visual-only) plus a small splash-damage AOE. Per-hit damage
 * ({@link #STRIKE_DAMAGE}) and the splash/search radii are deliberately flat, NOT scaled by exp
 * (unlike the target cap and active duration) -- exp buys the storm more reach and more staying
 * power, not a harder-hitting bolt; each individual strike stays a lesser version of Thunder Clap's
 * single hit no matter how mastered the skill is.
 */
public final class TempestSkill extends Skill {

    private static final int CANALISATION_TICKS = 70;
    private static final int STRIKE_INTERVAL_TICKS = 25;

    private static final int MIN_TARGETS = 3;
    private static final int MAX_TARGETS = 10;

    private static final int ACTIVE_DURATION_MIN_TICKS = 200;
    private static final int ACTIVE_DURATION_MAX_TICKS = 600;

    private static final double STRIKE_SEARCH_RADIUS = 16;
    private static final float STRIKE_DAMAGE = 16f;
    private static final double STRIKE_SPLASH_RADIUS = 7;

    private static final int EFFECT_INTERVAL_TICKS = 4;
    private static final int EFFECT_COUNT = 2;

    private static final float UPFRONT_OVERLOAD_MIN = 480f, UPFRONT_OVERLOAD_MAX = 350f;
    private static final float PER_TICK_OVERLOAD_MIN = 6f, PER_TICK_OVERLOAD_MAX = 3f;
    private static final float PER_TICK_CP_MIN = 35f, PER_TICK_CP_MAX = 22f;

    private static final float COOLDOWN_PER_TICK_MIN = 3f, COOLDOWN_PER_TICK_MAX = 1.5f;

    public TempestSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean isChanneled() {
        return true;
    }

    @Override
    public boolean onChannelStart(ServerPlayer player, AbilityData data) {
        if (!(player.level() instanceof ServerLevel level) || !level.isThundering()) {
            player.sendSystemMessage(Component.translatable("gui.academycraft.ability_mode.needs_storm"));
            return false;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), level.getGameTime())) {
            return false;
        }
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, UPFRONT_OVERLOAD_MIN, UPFRONT_OVERLOAD_MAX), 0f)) {
            return false;
        }
        ArcEffectEntity.spawnSurround(level, player, EFFECT_COUNT);
        return true;
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks >= CANALISATION_TICKS) {
            // Windup's done -- the storm keeps going on its own from here (see onChannelEnd), so the
            // channel closes now regardless of whether the key is still held.
            return false;
        }
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, PER_TICK_OVERLOAD_MIN, PER_TICK_OVERLOAD_MAX),
                Mth.lerp(exp, PER_TICK_CP_MIN, PER_TICK_CP_MAX))) {
            return false;
        }
        if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
            ArcEffectEntity.spawnSurround(player.level(), player, EFFECT_COUNT);
        }
        return true;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks < CANALISATION_TICKS) {
            // Released (or starved out of CP) before the storm ever broke -- no effect, no
            // cooldown/exp, same outcome as ThunderClapSkill's early release.
            return;
        }
        float exp = data.getSkillExp(getId());
        int durationTicks = Math.round(Mth.lerp(exp, ACTIVE_DURATION_MIN_TICKS, ACTIVE_DURATION_MAX_TICKS));
        TempestActiveTracker.start(player, this, exp, durationTicks);
    }

    /**
     * One active-phase tick, called by {@link TempestActiveTracker#tick} regardless of the ability
     * key's state. Returns whether the storm should keep going next tick -- {@code false} on CP
     * starvation, overheat, or reaching {@code durationTicks}.
     */
    boolean tickActive(ServerPlayer player, int elapsedTicks, int durationTicks, float exp) {
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, Mth.lerp(exp, PER_TICK_OVERLOAD_MIN, PER_TICK_OVERLOAD_MAX),
                Mth.lerp(exp, PER_TICK_CP_MIN, PER_TICK_CP_MAX))) {
            return false;
        }
        if ((elapsedTicks - 1) % STRIKE_INTERVAL_TICKS == 0) {
            strikeWave(player, exp);
        }
        return elapsedTicks < durationTicks && !cpData.isOverloaded();
    }

    /** Called once by {@link TempestActiveTracker} when the active phase ends -- naturally or cut
     *  short by overheat/CP starvation, either way the storm already broke, so exp/cooldown are
     *  granted unconditionally here (mirrors Thunder Clap only ever checking its threshold once). */
    void finishActive(ServerPlayer player, float exp, int durationTicks) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        ResourceLocation skillId = getId();
        int cooldownTicks = Math.round((CANALISATION_TICKS + durationTicks)
                * Mth.lerp(exp, COOLDOWN_PER_TICK_MIN, COOLDOWN_PER_TICK_MAX));

        data.addSkillExp(this, 0.004f);
        player.syncData(ModAttachments.ABILITY_DATA);

        CooldownTracker.setCooldown(player.getUUID(), skillId, player.level().getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skillId, cooldownTicks));
    }

    /** One wave: the nearest {@code lerp(exp, MIN_TARGETS, MAX_TARGETS)} living entities (excluding
     *  the caster) within {@link #STRIKE_SEARCH_RADIUS} each take their own bolt + splash. */
    private void strikeWave(ServerPlayer player, float exp) {
        Level level = player.level();
        int targetCap = Math.round(Mth.lerp(exp, MIN_TARGETS, MAX_TARGETS));

        List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(STRIKE_SEARCH_RADIUS), e -> e != player && e.isAlive());
        candidates.sort(Comparator.comparingDouble(player::distanceToSqr));
        List<LivingEntity> targets = candidates.size() > targetCap ? candidates.subList(0, targetCap) : candidates;

        for (LivingEntity target : targets) {
            Vec3 pos = target.position();

            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
            if (bolt != null) {
                bolt.moveTo(pos);
                bolt.setVisualOnly(true);
                level.addFreshEntity(bolt);
            }

            List<LivingEntity> splash = level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(pos, pos).inflate(STRIKE_SPLASH_RADIUS), e -> e != player && e.isAlive());
            for (LivingEntity victim : splash) {
                victim.hurt(org.academycraft.academycraft.ability.ModDamageTypes.electric(player), STRIKE_DAMAGE);
            }
        }
    }
}

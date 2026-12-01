package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.entity.ArcEffectEntity;
import org.academycraft.academycraft.network.ClientboundSkillCooldownPayload;

/**
 * Electrokinetic path, level 4. Brand-new content, not a port of anything in the original mod (see
 * {@code ElectromasterSkills}'s class doc for how new-content tree nodes are marked) -- matches the
 * tree's own flavor text: "Seed or disperse the clouds with a controlled electrical discharge --
 * clears a storm, or calls one in from clear skies." A channeled toggle, following
 * {@link ThunderClapSkill}'s "hold to charge, release to resolve" shape (min/max hold via
 * {@link org.academycraft.academycraft.ability.ChannelTracker}) rather than an instant press --
 * changing the weather is dramatic enough that it should take a deliberate, interruptible ritual, not
 * a single keypress.
 * <p>
 * Costs {@code overload lerp(exp, 480, 320)} paid once up front in {@link #onChannelStart} (aborts
 * the whole session if unaffordable, exactly like {@link ThunderClapSkill}), then a second, much
 * heavier {@code CP lerp(exp, 2600, 1800)} burst charged in {@link #onChannelEnd} -- only once the
 * hold clears {@link #MIN_TICKS}, and only if the player can actually still afford it (an unaffordable
 * finish fizzles with no weather change, the same "consume failed, no effect" outcome every other
 * skill uses). Deliberately "cheap to start charging, expensive to actually finish" rather than a
 * per-tick drain like {@link CurrentChargingSkill}'s -- the whole point of gating this behind a heavy
 * one-time cost is that it should hurt to use, not be spammable.
 * <p>
 * <b>Scope cuts</b> (documented, not silent):
 * <ul>
 *   <li>Pure global-weather toggle (clear &harr; thunderstorm) via
 *   {@link ServerLevel#setWeatherParameters} -- no localized/positional weather, no rain-only
 *   (non-thunder) state.</li>
 *   <li>Visual reuses {@link ArcEffectEntity#spawnSurround} (the same charging-up crackle every other
 *   Electrokinetic channel uses) rather than a dedicated storm-summoning effect -- a later art pass.</li>
 * </ul>
 */
public final class WeatherChangeSkill extends Skill {

    private static final int MIN_TICKS = 60;
    private static final int MAX_TICKS = 100;
    private static final int EFFECT_INTERVAL_TICKS = 5;
    private static final int EFFECT_COUNT = 3;
    private static final int WEATHER_DURATION_TICKS = 6000;

    public WeatherChangeSkill(ResourceLocation id, int level) {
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
        float exp = data.getSkillExp(getId());
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        return cpData.consume(player, Mth.lerp(exp, 480f, 320f), 0f);
    }

    @Override
    public boolean onChannelTick(ServerPlayer player, AbilityData data, int elapsedTicks) {
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 6, 2, false, false));
        if (elapsedTicks % EFFECT_INTERVAL_TICKS == 0) {
            ArcEffectEntity.spawnSurround(player.level(), player, EFFECT_COUNT);
        }
        return elapsedTicks < MAX_TICKS;
    }

    @Override
    public void onChannelEnd(ServerPlayer player, AbilityData data, int elapsedTicks) {
        if (elapsedTicks < MIN_TICKS) {
            // Released too early -- matches ThunderClapSkill's own "no strike" bail-out. The upfront
            // overload paid in onChannelStart is NOT refunded, same as the original never refunds a
            // committed consume.
            return;
        }

        ResourceLocation skillId = getId();
        float exp = data.getSkillExp(skillId);
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consume(player, 0f, Mth.lerp(exp, 2600f, 1800f))) {
            return;
        }

        ServerLevel level = (ServerLevel) player.level();
        if (level.isRaining()) {
            level.setWeatherParameters(WEATHER_DURATION_TICKS, 0, false, false);
        } else {
            level.setWeatherParameters(0, WEATHER_DURATION_TICKS, true, true);
        }

        int cooldownTicks = Math.round(Mth.lerp(exp, 6000f, 3000f));
        data.addSkillExp(this, 0.008f);
        player.syncData(ModAttachments.ABILITY_DATA);

        CooldownTracker.setCooldown(player.getUUID(), skillId, level.getGameTime(), cooldownTicks);
        PacketDistributor.sendToPlayer(player, ClientboundSkillCooldownPayload.scaled(player.getUUID(), skillId, cooldownTicks));

        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 1.0f, 0.6f);
    }
}

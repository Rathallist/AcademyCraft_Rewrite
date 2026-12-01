package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.data.CpData;
import org.academycraft.academycraft.ability.vanilla.electromaster.IronSandSources;

/**
 * Magnetism path, level 5 -- new content (user design 2026-11-11): "forge nearby sand into a swarm of
 * iron blades that orbit you and strike enemies on their own." A plain instant {@link Skill} acting
 * as a toggle (same shape as {@link MagneticMovementSkill}): press to summon, press again to dismiss.
 * All the per-tick work lives in {@link SwordArmyTracker}.
 * <p>
 * Summoning needs sand: blades cost {@link SwordArmyTracker#UNITS_PER_BLADE} units each from
 * {@link IronSandSources}; you get as many as you can afford up to {@code lerp(exp, 3, 8)}, at least
 * one or nothing happens (and nothing is charged). Upfront cost overload {@code lerp(exp, 300, 220)} /
 * CP {@code lerp(exp, 120, 80)} -- Magnetism skew, well under the L5 pools (700 / 4200) on its own;
 * the real price is the tracker's continuous drain, which overloads you after roughly 15-30 seconds
 * depending on mastery and shuts the swarm down. Dismissing (manually or by overload) starts the
 * cooldown. Cooldown is checked only when summoning, never when dismissing.
 */
public final class IronSandSwordArmySkill extends Skill {

    private static final float OVERLOAD_MIN_EXP = 300f, OVERLOAD_MAX_EXP = 220f;
    private static final float CP_MIN_EXP = 120f, CP_MAX_EXP = 80f;

    public IronSandSwordArmySkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (SwordArmyTracker.isActive(player.getUUID())) {
            SwordArmyTracker.stop(player);
            return true;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        float exp = data.getSkillExp(getId());
        int maxBlades = SwordArmyTracker.maxBlades(exp);
        int forged = 0;
        while (forged < maxBlades && IronSandSources.draw(player, SwordArmyTracker.UNITS_PER_BLADE)) {
            forged++;
        }
        if (forged == 0) {
            player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.no_iron_sand"), true);
            return true;
        }
        CpData cpData = player.getData(ModAttachments.CP_DATA);
        if (!cpData.consumeMagnetism(player, Mth.lerp(exp, OVERLOAD_MIN_EXP, OVERLOAD_MAX_EXP), Mth.lerp(exp, CP_MIN_EXP, CP_MAX_EXP))) {
            // Not enough CP / overloaded -- hand the drawn sand back to the reserve rather than wasting it.
            IronSandSources.refund(player, forged * SwordArmyTracker.UNITS_PER_BLADE);
            return true;
        }
        SwordArmyTracker.start(player, this, forged);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ANVIL_USE,
                SoundSource.PLAYERS, 0.6f, 1.6f);
        player.displayClientMessage(Component.translatable("gui.academycraft.ability_mode.sword_army_on"), true);
        return true;
    }
}

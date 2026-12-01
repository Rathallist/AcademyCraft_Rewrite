package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;

/**
 * Body Electric path, level 4 -- new content (user design 2026-11-11/13): a toggle that overdrives the
 * body's musculature. Big physical boosts (damage, speed, jump, mining, knockback, toughness) plus a
 * double-tap dash (from the user's Fate addon Mana Burst), paid for in self-damage that rises the longer
 * it stays on: muscle tearing after a grace period, and recoil on every melee hit landed. See
 * {@link RampageDressTracker} ({@link RampageDressTracker.Profile#RAMPAGE_DRESS}).
 */
public final class RampageDressSkill extends Skill {

    private final RampageDressTracker.Profile profile;

    public RampageDressSkill(ResourceLocation id, int level, RampageDressTracker.Profile profile) {
        super(id, level);
        this.profile = profile;
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (RampageDressTracker.isActive(player.getUUID(), this)) {
            RampageDressTracker.stop(player);
            return true;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        if (profile.extras() != null) {
            // Heavenly Garment: the culmination -- only from a clean slate (user design).
            if (BodyStimulationTracker.isActive(player.getUUID()) || IonSheathTracker.isActive(player.getUUID())
                    || RampageDressTracker.isActive(player.getUUID())) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "gui.academycraft.ability_mode.heavenly_garment_needs_clear"), true);
                return true;
            }
        } else if (RampageDressTracker.isHeavenly(player.getUUID())) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "gui.academycraft.ability_mode.heavenly_garment_blocks"), true);
            return true;
        }
        RampageDressTracker.start(player, this, profile);
        return true;
    }
}

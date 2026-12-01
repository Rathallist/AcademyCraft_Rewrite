package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;

/**
 * Electrokinetic path, level 5 -- new content (user design 2026-11-11): "behave like the Accelerator's
 * flight ability; visually, wing-like structures of electricity on your back." Modelled on the
 * original's {@code vecmanip.skill.StormWing}: press to unfold the wings (a short charge while they
 * form), press again to fold them. While active you hover; WASD flies toward where you look, Space
 * climbs, Shift descends; no fall damage. Continuous CP drain -- see {@link CurrentWingTracker} for
 * the numbers and the flight-permission handling, {@code client.CurrentWingController} for the
 * (client-authoritative, like all player movement) flight itself and
 * {@code entity.CurrentWingEntity} for the wings.
 */
public final class CurrentWingSkill extends Skill {

    public CurrentWingSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (CurrentWingTracker.isActive(player.getUUID())) {
            CurrentWingTracker.stop(player);
            return true;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        CurrentWingTracker.start(player, this, data.getSkillExp(getId()));
        return true;
    }
}

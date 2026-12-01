package org.academycraft.academycraft.ability.vanilla.electromaster.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.CooldownTracker;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;

/**
 * Body Electric path, level 3 -- new content (user design 2026-11-11/13): a toggle that drives the
 * caster's own bioelectricity for regeneration, awareness (night vision) and speed. Press to turn on,
 * press again to turn off. The real cost is the body, not CP: hunger drains faster the longer it stays
 * on, and once starving the stimulated body eats itself -- starvation damage much faster than vanilla,
 * ignoring the difficulty floor (it CAN kill). See {@link BodyStimulationTracker} for the numbers.
 */
public final class BodyStimulationSkill extends Skill {

    public BodyStimulationSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        if (BodyStimulationTracker.isActive(player.getUUID())) {
            BodyStimulationTracker.stop(player);
            return true;
        }
        if (!CooldownTracker.isReady(player.getUUID(), getId(), player.level().getGameTime())) {
            return true;
        }
        if (RampageDressTracker.isHeavenly(player.getUUID())) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "gui.academycraft.ability_mode.heavenly_garment_blocks"), true);
            return true;
        }
        BodyStimulationTracker.start(player, this);
        return true;
    }
}

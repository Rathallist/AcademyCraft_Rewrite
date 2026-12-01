package org.academycraft.academycraft.ability.vanilla.vecmanip.skill;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.vanilla.vecmanip.VecFlightTracker;

/** Vector Manipulation L3 -- Flight: press to take off, press again to land. Everything is in VecFlightTracker. */
public final class FlightSkill extends Skill {

    public FlightSkill(ResourceLocation id, int level) {
        super(id, level);
    }

    @Override
    public boolean activate(ServerPlayer player, AbilityData data) {
        VecFlightTracker.toggle(player, this, data);
        return true;
    }
}

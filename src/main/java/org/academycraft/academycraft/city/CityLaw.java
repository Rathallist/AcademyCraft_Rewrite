package org.academycraft.academycraft.city;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Single hook the working-city law enforcement (security robots now, Anti-Skill / alert codes later) asks
 * "should I go after this entity on sight?". Phase 3 (reputation/crime, user design 2026-11-14) will back
 * this with the per-player city reputation; until then nobody is wanted, so security robots only react to
 * being attacked (or to a city robot being attacked near them).
 */
public final class CityLaw {

    private CityLaw() {
    }

    public static boolean isWanted(LivingEntity entity) {
        if (!(entity instanceof Player player) || player.isCreative() || player.isSpectator()) {
            return false;
        }
        // Code Orange and up: city robots attack on sight (Phase 3, per-player alert code from bad reputation).
        // Prisoners serving their sentence aren't hunted.
        return !Reformatory.isImprisoned(player) && CityCrimes.codeOf(player).atLeast(AlertCode.ORANGE);
    }
}

package org.academycraft.academycraft.ability.develop;

import org.academycraft.academycraft.block.DeveloperTier;

/**
 * Mirrors {@code cn.academy.ability.develop.IDeveloper} -- the abstraction {@link DevelopData}'s
 * timed tick loop pulls energy from, regardless of whether it's backed by a stationary
 * {@code AbilityDeveloperBlockEntity} or a held {@code DeveloperPortableItem} stack. Trimmed to the
 * 2 members {@link DevelopData#tick} and the reset action's gate actually read -- the original's
 * {@code getEnergy}/{@code getMaxEnergy} (display-only) and {@code onGuiClosed} default aren't
 * needed since this port's progress display is driven by {@link DevelopData}'s own synced state,
 * not a live read of the developer.
 */
public interface IDeveloper {

    DeveloperTier tier();

    boolean tryPullEnergy(double amount);
}

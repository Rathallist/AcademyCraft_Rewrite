package org.academycraft.academycraft.ability.develop;

import net.minecraft.server.level.ServerPlayer;

/**
 * Mirrors {@code cn.academy.ability.develop.action.IDevelopAction} verbatim (same 3 members, same
 * contract) -- a single kind of process {@link DevelopData} can run a player through: level up
 * (join a category, or advance one), learn a specific skill, or reset (switch category). See
 * {@code ability.develop.action.DevelopActionLevel}/{@code DevelopActionSkill}/{@code
 * DevelopActionReset} for the 3 real implementations.
 */
public interface IDevelopAction {

    int getStimulations(ServerPlayer player);

    /**
     * @param player    Target player
     * @param developer The developer performing this action
     * @return Whether the action can REALLY be completed right now. Checked once the develop
     * session reaches {@code maxStim} -- constraints may have changed since {@link DevelopData#startDeveloping}
     * (e.g. someone else took the last slot), so this is re-validated rather than assumed.
     */
    boolean validate(ServerPlayer player, IDeveloper developer);

    /**
     * The mutation performed once really learned (i.e. {@link #validate} just returned {@code true}).
     */
    void onLearned(ServerPlayer player);
}

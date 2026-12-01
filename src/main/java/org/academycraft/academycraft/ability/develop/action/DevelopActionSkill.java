package org.academycraft.academycraft.ability.develop.action;

import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.LearningHelper;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.Skill;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.develop.IDeveloper;
import org.academycraft.academycraft.ability.develop.IDevelopAction;

/**
 * Mirrors {@code cn.academy.ability.develop.action.DevelopActionSkill} — learns one specific
 * skill. Stimulation count is {@code 5 * skill.getLevel()}, the same shape
 * {@code AbilityDeveloperBlockEntity.learnCost} already used for the (now-replaced) instant cost —
 * the original's own {@code Skill.getLearningStims()} has no equivalent field on this port's
 * {@link Skill}, whose level already stands in for it 1:1.
 */
public final class DevelopActionSkill implements IDevelopAction {

    private final Skill skill;

    public DevelopActionSkill(Skill skill) {
        this.skill = skill;
    }

    @Override
    public int getStimulations(ServerPlayer player) {
        return 5 * skill.getLevel();
    }

    @Override
    public boolean validate(ServerPlayer player, IDeveloper developer) {
        return LearningHelper.canLearn(player, player.getData(ModAttachments.ABILITY_DATA), skill);
    }

    @Override
    public void onLearned(ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        data.learnSkill(skill);
        player.syncData(ModAttachments.ABILITY_DATA);
    }
}

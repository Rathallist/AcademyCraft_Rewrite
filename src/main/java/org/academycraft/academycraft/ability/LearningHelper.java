package org.academycraft.academycraft.ability;

import org.academycraft.academycraft.ability.data.AbilityData;

/**
 * Judging utilities about ability learning, shared by server-side validation
 * ({@link AbilityActions#requestLearnSkill}) and client-side skill-tree rendering (locked /
 * learnable / learned node states). Available on both sides — only reads {@link AbilityData} and
 * {@link Skill}, no world/server state.
 * <p>
 * Mirrors {@code cn.academy.ability.develop.LearningHelper} from the original mod
 * (reference/AcademyCraft-original/src/main/java/cn/academy/ability/develop/LearningHelper.java),
 * with the original's pluggable {@code IDevCondition} list collapsed into the two conditions this
 * port's {@link Skill} actually has: a level requirement, and the required-exp thresholds on the
 * parent + any extra {@link Skill#addSkillDep} dependencies.
 */
public final class LearningHelper {

    private LearningHelper() {
    }

    /**
     * Whether {@code skill} is eligible to be learned right now: not already learned, player level
     * meets the skill's own level, and every prerequisite (parent + extra deps) is learned with at
     * least its required exp.
     */
    /** {@link #canLearn(AbilityData, Skill)} plus the skill's own extra requirement (Skill#extraRequirementMet). */
    public static boolean canLearn(net.minecraft.world.entity.player.Player player, AbilityData data, Skill skill) {
        return canLearn(data, skill) && skill.extraRequirementMet(player);
    }

    public static boolean canLearn(AbilityData data, Skill skill) {
        if (data.isSkillLearned(skill.getId())) {
            return false;
        }
        if (data.getLevel() < skill.getLevel()) {
            return false;
        }
        if (data.isAbandoned(skill)) {
            return false;
        }
        Skill parent = skill.getParent();
        if (parent != null && !meetsThreshold(data, parent, skill.getParentRequiredExp())) {
            return false;
        }
        for (Skill.Dependency dep : skill.getDependencies()) {
            if (!meetsThreshold(data, dep.skill(), dep.requiredExp())) {
                return false;
            }
        }
        return true;
    }

    /**
     * Weaker than {@link #canLearn} — whether a skill node should be shown as reachable at all
     * (vs. fully hidden/greyed) on the skill tree: player level is high enough, or the skill (or
     * its parent) is already learned. Mirrors {@code canBePotentiallyLearned}.
     */
    public static boolean canBePotentiallyLearned(AbilityData data, Skill skill) {
        if (data.isAbandoned(skill)) {
            return false;
        }
        return data.getLevel() >= skill.getLevel()
                || data.isSkillLearned(skill.getId())
                || skill.getParent() == null
                || data.isSkillLearned(skill.getParent().getId());
    }

    private static boolean meetsThreshold(AbilityData data, Skill prerequisite, float requiredExp) {
        return data.isSkillLearned(prerequisite.getId()) && data.getSkillExp(prerequisite.getId()) >= requiredExp;
    }
}

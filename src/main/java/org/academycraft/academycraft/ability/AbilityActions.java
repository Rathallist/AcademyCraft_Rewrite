package org.academycraft.academycraft.ability;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.academycraft.academycraft.ability.data.AbilityData;

import java.util.List;

/**
 * Server-side entry points for ability actions (level up / learn skill). Shared by the network
 * payload handlers ({@code org.academycraft.academycraft.network}) and the {@code /academycraft}
 * debug command — both are just different ways of triggering the same server-authoritative
 * mutation, mirroring the original's {@code DevelopActionLevel}/{@code DevelopActionSkill}
 * ({@code onLearned} branch only — the timed "developing" minigame itself isn't reproduced yet).
 */
public final class AbilityActions {

    private AbilityActions() {
    }

    public sealed interface Result {
        String message();

        record Success(String message) implements Result {
        }

        record Failure(String message) implements Result {
        }
    }

    public static Result requestLevelUp(ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);

        if (!data.hasCategory()) {
            Category chosen = Aptitude.get(player); // first-login aptitude, not a fresh roll
            if (chosen == null) {
                return new Result.Failure("No category has skills yet.");
            }
            data.assignCategory(chosen.getId());
            player.syncData(ModAttachments.ABILITY_DATA);
            return new Result.Success("Joined category " + chosen.getId() + ", now level " + data.getLevel() + ".");
        }

        if (!data.canLevelUp()) {
            return new Result.Failure("Cannot level up right now (not enough progress, or already max level).");
        }
        data.levelUp();
        player.syncData(ModAttachments.ABILITY_DATA);
        return new Result.Success("Leveled up to " + data.getLevel() + ".");
    }

    public static Result requestLearnSkill(ServerPlayer player, ResourceLocation skillId) {
        Skill skill = CategoryManager.INSTANCE.findSkill(skillId);
        if (skill == null) {
            return new Result.Failure("No such skill: " + skillId);
        }

        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        ResourceLocation skillCategoryId = skill.getCategory().getId();
        if (!skillCategoryId.equals(data.getCategory())) {
            return new Result.Failure("Player has not joined category " + skillCategoryId + ".");
        }
        if (data.isSkillLearned(skillId)) {
            return new Result.Failure("Already learned skill " + skillId + ".");
        }
        if (!LearningHelper.canLearn(player, data, skill)) {
            return new Result.Failure("Cannot learn skill " + skillId + " yet (level or prerequisites not met).");
        }

        data.learnSkill(skill);
        player.syncData(ModAttachments.ABILITY_DATA);
        return new Result.Success("Learned skill " + skillId + ".");
    }
}

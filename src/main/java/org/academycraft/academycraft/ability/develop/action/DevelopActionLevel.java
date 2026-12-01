package org.academycraft.academycraft.ability.develop.action;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.CategoryManager;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.develop.IDeveloper;
import org.academycraft.academycraft.ability.develop.IDevelopAction;
import org.academycraft.academycraft.item.InductionFactorItem;

import java.util.List;
import java.util.Optional;

/**
 * Mirrors {@code cn.academy.ability.develop.action.DevelopActionLevel} — the "learn" command's
 * action: joins a category (first time) or advances one level within the current one.
 */
public final class DevelopActionLevel implements IDevelopAction {

    @Override
    public int getStimulations(ServerPlayer player) {
        return 5 * (player.getData(ModAttachments.ABILITY_DATA).getLevel() + 1);
    }

    @Override
    public boolean validate(ServerPlayer player, IDeveloper developer) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        return !data.hasCategory() || data.canLevelUp();
    }

    @Override
    public void onLearned(ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        if (!data.hasCategory()) {
            data.assignCategory(chooseCategory(player).getId());
        } else {
            data.levelUp();
        }
        player.syncData(ModAttachments.ABILITY_DATA);
    }

    /** If the player holds an Induction Factor, consumes one and uses its category; else the screened
     *  category, else the player's first-login aptitude (ability.Aptitude). Mirrors the original's own
     *  {@code chooseCategory}, reusing {@link DevelopActionReset#getFactor} for the inventory scan. */
    private Category chooseCategory(ServerPlayer player) {
        Optional<ItemStack> factor = DevelopActionReset.getFactor(player);
        if (factor.isPresent()) {
            ItemStack stack = factor.get();
            Category category = ((InductionFactorItem) stack.getItem()).getCategory();
            stack.shrink(1);
            return category;
        }
        // Power Curriculum: the Screening Device already told the player what they'd get -- grant exactly that.
        var screened = player.getData(org.academycraft.academycraft.ability.ModAttachments.AFFILIATION_DATA).screened();
        if (screened != null && CategoryManager.INSTANCE.get(screened) != null) {
            return CategoryManager.INSTANCE.get(screened);
        }
        // Not screened: still the aptitude rolled on first login (ability.Aptitude), never a fresh roll.
        Category aptitude = org.academycraft.academycraft.ability.Aptitude.get(player);
        if (aptitude != null) {
            return aptitude;
        }
        List<Category> categories = List.copyOf(CategoryManager.INSTANCE.all());
        return categories.get(player.getRandom().nextInt(categories.size()));
    }
}

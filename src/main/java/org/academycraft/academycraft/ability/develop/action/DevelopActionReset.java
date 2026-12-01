package org.academycraft.academycraft.ability.develop.action;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.academycraft.academycraft.ability.Category;
import org.academycraft.academycraft.ability.ModAttachments;
import org.academycraft.academycraft.ability.data.AbilityData;
import org.academycraft.academycraft.ability.develop.IDeveloper;
import org.academycraft.academycraft.ability.develop.IDevelopAction;
import org.academycraft.academycraft.block.DeveloperTier;
import org.academycraft.academycraft.item.InductionFactorItem;
import org.academycraft.academycraft.item.MagneticCoilItem;

import java.util.Optional;

/**
 * Mirrors {@code cn.academy.ability.develop.action.DevelopActionReset} — switches the player's
 * category entirely, at the cost of dropping one level. Gated on a real ADVANCED-tier developer
 * (checked via {@link IDeveloper#tier()}, not just any developer), a Magnetic Coil in the main
 * hand, and an Induction Factor of a DIFFERENT category somewhere in the inventory.
 * <p>
 * Deviation from the original (per explicit user decision): {@link #onLearned} shrinks the coil by
 * 1 rather than clearing the entire held stack ({@code player.setHeldItem(MAIN_HAND, ItemStack.EMPTY)}
 * in the original — a real bug there, not a deliberate design choice, so not worth reproducing).
 * <p>
 * Scope cut: the original fires a cancelable {@code TransformCategoryEvent} before applying the
 * mutation; nothing in this port listens for one, so that step is simply omitted.
 */
public final class DevelopActionReset implements IDevelopAction {

    public static boolean canReset(ServerPlayer player, IDeveloper developer) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        ItemStack equipped = player.getMainHandItem();
        return data.getLevel() >= 3
                && developer.tier() == DeveloperTier.ADVANCED
                && !equipped.isEmpty() && equipped.getItem() instanceof MagneticCoilItem
                && getResetFactor(player).isPresent();
    }

    /** First Induction Factor in the inventory, ANY category -- including your current one (user
     *  request 2026-11-11: resetting into the same category is how you restart it and pick different
     *  paths). */
    static Optional<ItemStack> getResetFactor(ServerPlayer player) {
        for (ItemStack stack : player.getInventory().items) {
            if (!stack.isEmpty() && stack.getItem() instanceof InductionFactorItem) {
                return Optional.of(stack);
            }
        }
        return Optional.empty();
    }

    /** First inventory stack of an {@link InductionFactorItem} whose category differs from the
     *  player's current one (or any factor at all, if the player has no category yet). */
    static Optional<ItemStack> getFactor(ServerPlayer player) {
        ResourceLocation playerCategory = player.getData(ModAttachments.ABILITY_DATA).getCategory();
        for (ItemStack stack : player.getInventory().items) {
            if (!stack.isEmpty() && stack.getItem() instanceof InductionFactorItem factorItem
                    && !factorItem.getCategory().getId().equals(playerCategory)) {
                return Optional.of(stack);
            }
        }
        return Optional.empty();
    }

    @Override
    public int getStimulations(ServerPlayer player) {
        return player.getData(ModAttachments.ABILITY_DATA).getLevel() * 10;
    }

    @Override
    public boolean validate(ServerPlayer player, IDeveloper developer) {
        return canReset(player, developer);
    }

    @Override
    public void onLearned(ServerPlayer player) {
        AbilityData data = player.getData(ModAttachments.ABILITY_DATA);
        Optional<ItemStack> factorOpt = getResetFactor(player);
        if (factorOpt.isEmpty()) {
            return; // validate() just re-checked this, but the inventory is mutable up to this point
        }
        ItemStack factor = factorOpt.get();
        Category newCategory = ((InductionFactorItem) factor.getItem()).getCategory();
        int prevLevel = data.getLevel() - 1;

        data.resetTo(newCategory.getId(), prevLevel);
        // Vector analysis belongs to the old category's training: it goes with it.
        player.getData(ModAttachments.VECMANIP_DATA).clear();
        player.syncData(ModAttachments.VECMANIP_DATA);
        player.getMainHandItem().shrink(1);
        factor.shrink(1);
        player.syncData(ModAttachments.ABILITY_DATA);
    }
}

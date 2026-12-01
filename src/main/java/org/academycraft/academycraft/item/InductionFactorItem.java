package org.academycraft.academycraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.academycraft.academycraft.ability.Category;

import java.util.List;

/**
 * Mirrors {@code cn.academy.item.ItemInductionFactor} — a rare dungeon-loot item biasing the next
 * {@code learn} towards a specific {@link Category} (see the Level develop action) and, alongside a
 * {@link MagneticCoilItem}, letting an ADVANCED-tier developer switch category entirely (see the
 * Reset develop action). The original used one item with 4 damage-value subtypes; this port follows
 * its own established per-variant-item convention instead (see {@link MediaTrackItem}'s class doc),
 * one {@code InductionFactorItem} instance per {@link org.academycraft.academycraft.ability.vanilla.VanillaCategories}
 * constant, all sharing the same display name ("Ability Induction Factor") with the category shown
 * only in the tooltip — matching the original's own UX (single {@code item.ac_induction_factor.name},
 * dynamic per-stack tooltip).
 */
public class InductionFactorItem extends Item {

    private final Category category;

    public InductionFactorItem(Category category, Properties properties) {
        super(properties.stacksTo(1));
        this.category = category;
    }

    public Category getCategory() {
        return category;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(category.getTranslationKey()));
    }
}
